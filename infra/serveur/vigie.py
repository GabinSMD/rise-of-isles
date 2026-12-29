#!/usr/bin/env python3
"""La vigie : sauvegarde, surveille et mesure le serveur Minecraft, depuis la machine où il tourne.

    vigie verifier                     ce qui est en place, sans rien changer
    vigie sauver [--garder NOM]        une sauvegarde ; avec un nom, elle n'est jamais effacée
    vigie liste                        les sauvegardes
    vigie restaurer QUOI DOSSIER       dans un dossier neuf, jamais par-dessus le serveur
    vigie veiller                      un tour de garde, lancé chaque minute par systemd
    vigie mesurer [--minutes 60] [--nom essai]
    vigie bilan FICHIER                ce que la mesure dit de la machine à louer

Les sauvegardes sont faites par restic. Bibliothèque standard de Python 3.11 pour le reste.
"""
import argparse, contextlib, csv, datetime, fcntl, json, os, pathlib, re, shutil, signal, socket, sqlite3
import statistics, struct, subprocess, sys, time, tomllib, urllib.error, urllib.request

CONF = pathlib.Path(os.environ.get("VIGIE_CONF", "/etc/waterline-vigie.conf"))
DEFAUTS = {
    "RACINE": "/opt/waterline-server", "SERVICE": "waterline-server",
    "DEPOT": "/opt/waterline-sauvegardes", "CLE": "/etc/waterline-vigie.cle",
    "MEMOIRE": "/var/lib/waterline-vigie", "MESURES": "/opt/waterline-mesures",
    # Un second dépôt restic, sur une autre machine. Vide : pas de copie ailleurs.
    "AILLEURS": "", "PLAFOND_GO": "8",
    "LIBRE_MINI_GO": "2",
}
# Sans intérêt après une panne, ou déjà une sauvegarde.
SAUTES = ["backup", "libraries", "logs", "crash-reports", "cache", "debug", "*.jar.old", "session.lock"]
GARDER = ["--keep-hourly", "24", "--keep-daily", "7", "--keep-weekly", "8", "--keep-tag", "garder"]
AILLEURS_TOUTES_LES = 20 * 3600
ECHECS, REPIT, RELANCES_MAX, FENETRE = 3, 300, 3, 6 * 3600


class Souci(Exception):
    """Une panne à dire en une phrase."""


class SansDepot(Souci):
    """Le dépôt restic n'existe pas encore."""


def reglages():
    lus = dict(DEFAUTS)
    if CONF.exists():
        for ligne in CONF.read_text().splitlines():
            cle, egal, valeur = ligne.partition("=")
            if egal and not ligne.lstrip().startswith("#"):
                lus[cle.strip()] = valeur.strip().strip('"')
    return lus


def proprietes(racine):
    lignes = (pathlib.Path(racine) / "server.properties").read_text(errors="replace").splitlines()
    return dict(l.split("=", 1) for l in lignes if "=" in l and not l.startswith("#"))


class Rcon:
    def __init__(self, racine, delai=10):
        p = proprietes(racine)
        if p.get("enable-rcon") != "true":
            raise Souci("RCON est éteint dans server.properties.")
        self.prise = socket.create_connection(("127.0.0.1", int(p.get("rcon.port", 25575))), timeout=delai)
        try:
            if self._envoyer(3, p.get("rcon.password", ""))[0] == -1:
                raise Souci("RCON refuse le mot de passe.")
        except BaseException:
            self.prise.close()
            raise

    def __enter__(self):
        return self

    def __exit__(self, *_):
        self.prise.close()

    def _lire(self, n):
        lu = b""
        while len(lu) < n:
            morceau = self.prise.recv(n - len(lu))
            if not morceau:
                raise ConnectionError("le serveur a coupé")
            lu += morceau
        return lu

    def _envoyer(self, genre, texte):
        corps = struct.pack("<ii", 7, genre) + texte.encode() + b"\0\0"
        self.prise.sendall(struct.pack("<i", len(corps)) + corps)
        rendu = self._lire(struct.unpack("<i", self._lire(4))[0])
        return struct.unpack("<i", rendu[:4])[0], rendu[8:-2].decode(errors="replace")

    def __call__(self, commande, delai=None):
        if delai:
            self.prise.settimeout(delai)
        return self._envoyer(2, commande)[1]


# ---------- La mémoire de la vigie ----------

def se_souvenir(r):
    try:
        return json.loads((pathlib.Path(r["MEMOIRE"]) / "etat.json").read_text())
    except (FileNotFoundError, ValueError):
        return {}


@contextlib.contextmanager
def memoire(r):
    """L'état, relu et réécrit d'un bloc : la garde et une sauvegarde peuvent se croiser."""
    dossier = pathlib.Path(r["MEMOIRE"])
    dossier.mkdir(parents=True, exist_ok=True)
    with open(dossier / "verrou-etat", "w") as verrou:
        fcntl.flock(verrou, fcntl.LOCK_EX)
        etat = se_souvenir(r)
        yield etat
        neuf = dossier / "etat.neuf"
        neuf.write_text(json.dumps(etat, ensure_ascii=False, indent=1))
        neuf.replace(dossier / "etat.json")


# ---------- systemd ----------

def service(r):
    sortie = subprocess.run(["systemctl", "show", r["SERVICE"], "-p",
                             "ActiveState,SubState,NRestarts,ActiveEnterTimestampMonotonic,ControlGroup,Result"],
                            capture_output=True, text=True, check=True).stdout
    return dict(l.split("=", 1) for l in sortie.splitlines() if "=" in l)


def java(s):
    """Le processus du jeu : le service peut le lancer à travers un script."""
    for proc in pathlib.Path("/proc").glob("[0-9]*"):
        with contextlib.suppress(OSError):
            if (proc / "comm").read_text().strip() == "java" and s.get("ControlGroup") \
                    and re.search(rf":{re.escape(s['ControlGroup'])}(/|$)", (proc / "cgroup").read_text(), re.M):
                return int(proc.name)
    return None


# ---------- Sauver ----------

def restic(r, *arguments, depot=None, lire=False):
    env = {**os.environ, **{c: v for c, v in r.items() if c.startswith(("AWS_", "RESTIC_", "RCLONE_"))},
           "RESTIC_CACHE_DIR": f"{r['MEMOIRE']}/cache"}
    fait = subprocess.run(["restic", "-r", depot or r["DEPOT"], "--password-file", r["CLE"], *arguments],
                          env=env, capture_output=True, text=True)
    # 3 : un fichier a disparu ou n'a pas pu être lu. Une sauvegarde à trous n'est pas une sauvegarde.
    if fait.returncode:
        dit = [l for l in fait.stderr.splitlines() if l.strip()]
        # 10 : depuis restic 0.17. Avant, seule la phrase le dit.
        if fait.returncode == 10 or "Is there a repository" in fait.stderr:
            raise SansDepot(f"pas de dépôt restic dans {depot or r['DEPOT']}")
        raise Souci(f"restic {arguments[0]} : {dit[-1] if dit else fait.returncode}")
    return json.loads(fait.stdout) if lire else fait.stdout


def bases(racine):
    """Les bases SQLite du serveur : copiées en pleine écriture, elles pourraient être illisibles."""
    for dossier, sous, fichiers in os.walk(racine):
        if pathlib.Path(dossier) == racine:
            sous[:] = [d for d in sous if d not in SAUTES]
        for nom in fichiers:
            chemin = pathlib.Path(dossier) / nom
            if chemin.suffix in (".db", ".sqlite", ".sqlite3") and chemin.is_file():
                with open(chemin, "rb") as f:
                    if f.read(16) == b"SQLite format 3\0":
                        yield chemin


def copier_bases(r, racine):
    a_part = pathlib.Path(r["MEMOIRE"]) / "bases"
    shutil.rmtree(a_part, ignore_errors=True)
    a_part.mkdir(parents=True)
    copiees = []
    for base in bases(racine):
        copie = a_part / base.relative_to(racine)
        copie.parent.mkdir(parents=True, exist_ok=True)
        with contextlib.closing(sqlite3.connect(f"file:{base}?mode=ro", uri=True, timeout=30)) as source, \
                contextlib.closing(sqlite3.connect(copie)) as vers:
            source.backup(vers)
        droits = base.stat()
        os.chown(copie, droits.st_uid, droits.st_gid)
        copie.chmod(droits.st_mode & 0o777)
        copiees.append(base)
    return a_part, copiees


@contextlib.contextmanager
def monde_fige(r):
    """Le jeu écrit tout ce qu'il a, puis n'écrit plus rien jusqu'à la fin du bloc."""
    if service(r)["ActiveState"] in ("inactive", "failed"):
        yield
        return
    try:
        with Rcon(r["RACINE"], 60) as rcon:
            rcon("save-off")
            dit = rcon("save-all flush", 300)
            if "Saved the game" not in dit:
                raise Souci(f"le jeu n'a pas enregistré le monde : {dit or 'sans réponse'}")
    except OSError as e:
        reprendre(r)
        raise Souci(f"le jeu ne répond pas : {e}") from e
    except Souci:
        reprendre(r)
        raise
    try:
        yield
    finally:
        reprendre(r)


def reprendre(r):
    """Le jeu enregistre de nouveau. Sans cela, une panne perdrait tout depuis la sauvegarde."""
    for _ in range(3):
        if service(r)["ActiveState"] in ("inactive", "failed"):
            return
        try:
            with Rcon(r["RACINE"], 60) as rcon:
                rcon("save-on")
            return
        except (OSError, Souci):
            time.sleep(5)
    print("Attention : le jeu n'a pas repris l'enregistrement automatique (save-on).", file=sys.stderr)


def sauver(r, nom=None):
    racine = pathlib.Path(r["RACINE"])
    dossier = pathlib.Path(r["MEMOIRE"])
    dossier.mkdir(parents=True, exist_ok=True)
    with open(dossier / "verrou-sauvegarde", "w") as verrou:
        try:
            fcntl.flock(verrou, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            raise Souci("une sauvegarde est déjà en cours.")
        try:
            libre = shutil.disk_usage(r["DEPOT"]).free / 1e9
            if libre < float(r["LIBRE_MINI_GO"]):
                raise Souci(f"plus que {libre:.1f} Go libres, il en faut {r['LIBRE_MINI_GO']}.")
            restic(r, "unlock")  # seulement les verrous abandonnés par une panne
            with monde_fige(r):
                a_part, copiees = copier_bases(r, racine)
                exclus = [f"{racine}/{s}" for s in SAUTES[:-2]] + SAUTES[-2:]
                exclus += [f"{b}{suite}" for b in copiees for suite in ("", "-wal", "-shm", "-journal")]
                restic(r, "backup", str(racine), str(a_part), "--host", "waterline", "--tag", "waterline",
                       *(["--tag", "garder", "--tag", nom] if nom else []),
                       *[x for e in exclus for x in ("--exclude", e)])
            restic(r, "forget", "--host", "waterline", "--group-by", "host", *GARDER, "--prune")
            octets = restic(r, "stats", "--mode", "raw-data", "--json", lire=True)["total_size"]
            fait = {"reussie": int(time.time()), "erreur": None, "octets": octets}
            print(f"Sauvegarde faite, {octets / 1e6:.0f} Mo pour toutes.")
        except Exception as e:
            with memoire(r) as etat:
                etat["sauvegarde"] = {**etat.get("sauvegarde", {"reussie": None}), "erreur": str(e)[:200]}
            raise
        with memoire(r) as etat:
            etat["sauvegarde"] = fait
        if r["AILLEURS"]:
            envoyer_ailleurs(r)
        if time.time() - se_souvenir(r).get("relue", 0) > 7 * 86400:
            restic(r, "check", "--read-data-subset=25%")
            with memoire(r) as etat:
                etat["relue"] = int(time.time())
            print("Dépôt relu, rien d'abîmé.")


def envoyer_ailleurs(r):
    """Une copie par jour, sur une autre machine. Le plafond évite de sortir d'une offre gratuite."""
    avant = se_souvenir(r).get("ailleurs", {})
    if time.time() - (avant.get("reussie") or 0) < AILLEURS_TOUTES_LES:
        return
    la_bas = r["AILLEURS"]
    try:
        try:
            restic(r, "cat", "config", depot=la_bas)
        except SansDepot:
            restic(r, "init", "--from-repo", r["DEPOT"], "--from-password-file", r["CLE"],
                   "--copy-chunker-params", depot=la_bas)
        restic(r, "unlock", depot=la_bas)
        taille = lambda: restic(r, "stats", "--mode", "raw-data", "--json", depot=la_bas, lire=True)["total_size"]
        ici = restic(r, "stats", "latest", "--mode", "raw-data", "--json", lire=True)["total_size"]
        # Au pire, rien n'est commun aux deux dépôts et tout part.
        if taille() + ici > float(r["PLAFOND_GO"]) * 1e9:
            restic(r, "forget", "--group-by", "host", *GARDER, "--prune", depot=la_bas)
            if taille() + ici > float(r["PLAFOND_GO"]) * 1e9:
                raise Souci(f"la copie ailleurs dépasserait {r['PLAFOND_GO']} Go : rien n'est parti.")
        restic(r, "copy", "latest", "--from-repo", r["DEPOT"], "--from-password-file", r["CLE"], depot=la_bas)
        restic(r, "forget", "--group-by", "host", *GARDER, "--prune", depot=la_bas)
    except Souci as e:
        with memoire(r) as etat:
            etat["ailleurs"] = {"reussie": avant.get("reussie"), "erreur": str(e)[:200]}
        raise
    with memoire(r) as etat:
        etat["ailleurs"] = {"reussie": int(time.time()), "erreur": None}
    print("Copie ailleurs faite.")


def restaurer(r, quoi, vers, ailleurs=False):
    vers = pathlib.Path(vers).resolve()
    racine = pathlib.Path(r["RACINE"]).resolve()
    if vers == racine or racine in vers.parents or (vers.exists() and any(vers.iterdir())):
        raise Souci("donne un dossier neuf, hors du serveur : la vigie n'écrase jamais rien.")
    restic(r, "restore", quoi, "--target", str(vers), depot=r["AILLEURS"] if ailleurs else None)
    # Tout revient sous son ancien chemin complet : on remet le serveur à la racine, puis ses bases.
    dedans = lambda chemin: vers / str(chemin).lstrip("/")
    serveur, a_part = dedans(racine), dedans(pathlib.Path(r["MEMOIRE"]) / "bases")
    if a_part.exists():
        shutil.copytree(a_part, serveur, dirs_exist_ok=True, copy_function=copier_avec_droits)
    print(f"Serveur rendu dans {serveur}")
    return serveur


def copier_avec_droits(source, vers):
    shutil.copy2(source, vers)
    droits = os.stat(source)
    os.chown(vers, droits.st_uid, droits.st_gid)


# ---------- Veiller ----------

def repond(r):
    try:
        with Rcon(r["RACINE"], 15) as rcon:
            return "players online" in rcon("list")
    except (OSError, Souci):
        return False


def veiller(r, maintenant=None, monotone=None):
    maintenant, s = int(maintenant or time.time()), service(r)
    monotone = monotone or time.clock_gettime(time.CLOCK_MONOTONIC)
    debout = s["ActiveState"] == "active"
    depuis = monotone - int(s.get("ActiveEnterTimestampMonotonic") or 0) / 1e6
    bon = debout and repond(r)
    relancer = False
    with memoire(r) as etat:
        avant = etat.get("nrestarts", 0)
        etat["nrestarts"] = int(s.get("NRestarts") or 0)
        if etat["nrestarts"] > avant:
            etat["relance"] = {"quand": maintenant, "raison": "le jeu s'était arrêté"}
        # Un démarrage prend du temps, un arrêt voulu n'est pas une panne.
        etat["echecs"] = 0 if bon or not debout or depuis < REPIT else etat.get("echecs", 0) + 1
        passees = [t for t in etat.get("relances", []) if maintenant - t < FENETRE]
        if etat["echecs"] >= ECHECS and len(passees) < RELANCES_MAX:
            relancer = True
            etat.update(echecs=0, relance={"quand": maintenant, "raison": "le jeu ne répondait plus"})
            passees.append(maintenant)
        etat["relances"] = passees
    if relancer:
        print("Le jeu ne répond plus : je note où il est bloqué, puis je le relance.", flush=True)
        if pid := java(s):
            os.kill(pid, signal.SIGQUIT)  # la pile de chaque fil, dans le journal du service
            time.sleep(3)
        subprocess.run(["systemctl", "restart", "--no-block", r["SERVICE"]], check=True)
    if relancer or maintenant // 60 % 5 == 0:
        rapporter(r)


def capitainerie(r):
    try:
        lu = tomllib.loads((pathlib.Path(r["RACINE"]) / "config/waterline-common.toml").read_text())["capitainerie"]
    except (FileNotFoundError, KeyError, tomllib.TOMLDecodeError):
        return None
    return (lu["adresse"].rstrip("/"), lu["cle"]) if lu.get("adresse") and lu.get("cle") else None


def fiche(r):
    etat, disque = se_souvenir(r), shutil.disk_usage(r["RACINE"])
    ms = lambda quand: quand and quand * 1000
    vers = lambda nom: {"reussie": ms(etat[nom].get("reussie")), "erreur": etat[nom].get("erreur")} if nom in etat else None
    relance = etat.get("relance")
    return {"sauvegarde": vers("sauvegarde"), "ailleurs": vers("ailleurs") if r["AILLEURS"] else None,
            "disque": {"libre": disque.free, "total": disque.used + disque.free},
            "relance": relance and {"quand": ms(relance["quand"]), "raison": relance["raison"]}}


def appeler(adresse, cle=None, corps=None):
    demande = urllib.request.Request(adresse, data=corps and json.dumps(corps).encode(), headers={
        "user-agent": "waterline-vigie/1", **({"authorization": f"Bearer {cle}"} if cle else {}),
        **({"content-type": "application/json"} if corps else {})})
    with urllib.request.urlopen(demande, timeout=10) as reponse:
        return json.load(reponse)


def rapporter(r):
    """Dit l'état de la machine à la capitainerie, qui alerte sur Discord. Une panne d'elle n'est pas la nôtre."""
    if service_lie := capitainerie(r):
        try:
            appeler(f"{service_lie[0]}/v1/jeu/machine", service_lie[1], fiche(r))
        except (OSError, ValueError) as e:
            print(f"La capitainerie n'a pas reçu l'état de la machine : {e}", file=sys.stderr)


# ---------- Mesurer ----------

COLONNES = ["quand", "joueurs", "navires", "ms", "tps", "coeurs", "ram_mo", "envoye_ko_s", "recu_ko_s"]


def lire_tps(texte):
    trouve = re.search(r"Overall\s*:\s*Mean tick time:\s*([\d.,]+)\s*ms\.?\s*Mean TPS:\s*([\d.,]+)", texte)
    return tuple(float(x.replace(",", ".")) for x in trouve.groups()) if trouve else (None, None)


def reseau():
    recu = envoye = 0
    for ligne in pathlib.Path("/proc/net/dev").read_text().splitlines()[2:]:
        nom, chiffres = ligne.split(":", 1)
        # Un paquet passé par le tunnel est déjà compté sur la vraie carte.
        if nom.strip().startswith(("eth", "en")):
            c = chiffres.split()
            recu, envoye = recu + int(c[0]), envoye + int(c[8])
    return recu, envoye


def compteurs(pid):
    champs = pathlib.Path(f"/proc/{pid}/stat").read_text().rsplit(")", 1)[1].split()
    ram = int(pathlib.Path(f"/proc/{pid}/statm").read_text().split()[1]) * os.sysconf("SC_PAGE_SIZE")
    return (int(champs[11]) + int(champs[12])) / os.sysconf("SC_CLK_TCK"), ram, reseau(), time.monotonic()


def navires(lien):
    try:
        return appeler(f"{lien[0]}/v1/etat").get("navires") if lien else None
    except (OSError, ValueError):
        return None


def mesurer(r, minutes, nom, pas=5):
    pathlib.Path(r["MESURES"]).mkdir(parents=True, exist_ok=True)
    fichier = pathlib.Path(r["MESURES"]) / f"{datetime.datetime.now():%Y-%m-%d-%Hh%M}-{re.sub(r'[^a-z0-9-]+', '-', nom.lower())}.csv"
    fin, avant, lien, compte, tour = time.monotonic() + minutes * 60, None, capitainerie(r), None, 0
    print(f"Je mesure toutes les {pas} s pendant {minutes:g} min dans {fichier}. Ctrl+C arrête sans rien perdre.", flush=True)
    with open(fichier, "x", newline="") as f, contextlib.suppress(KeyboardInterrupt):
        ecrit = csv.writer(f)
        ecrit.writerow(COLONNES)
        while time.monotonic() < fin:
            debut = time.monotonic()
            if tour % max(1, round(30 / pas)) == 0:
                compte = navires(lien)
            tour += 1
            try:
                pid = java(service(r))
                with Rcon(r["RACINE"]) as rcon:
                    joueurs = re.search(r"There are (\d+)", rcon("list"))
                    ms, tps = lire_tps(rcon("forge tps"))
                if not pid:
                    raise Souci("le jeu ne tourne pas dans son service.")
                la = (pid, *compteurs(pid))
            except (OSError, Souci) as e:
                print(f"Pas de mesure cette fois : {e}", file=sys.stderr)
                avant = None
            else:
                if avant and avant[0] == la[0]:
                    duree = la[4] - avant[4]
                    ecrit.writerow([int(time.time()), joueurs and joueurs[1], compte, ms, tps,
                                    round((la[1] - avant[1]) / duree, 2), round(la[2] / 1e6),
                                    round((la[3][1] - avant[3][1]) / 1000 / duree, 1),
                                    round((la[3][0] - avant[3][0]) / 1000 / duree, 1)])
                    f.flush()
                avant = la
            time.sleep(max(0, pas - (time.monotonic() - debut)))
    print(bilan(fichier))
    return fichier


def bilan(fichier):
    """Ce que chaque nombre de joueurs a coûté. Un tour de jeu doit tenir en 50 ms ; au-delà, tout ralentit."""
    with open(fichier, newline="") as f:
        lignes = [{c: float(v) if v else None for c, v in l.items()} for l in csv.DictReader(f)]
    groupes = {}
    for l in lignes:
        if l["joueurs"] is not None and l["ms"] is not None:
            groupes.setdefault(int(l["joueurs"]), []).append(l)
    if not groupes:
        return "Aucune mesure lisible."
    haut = lambda l, c: max((x[c] for x in l if x[c] is not None), default=None)
    chiffre = lambda v, d=0: "–" if v is None else f"{v:.{d}f}".replace(".", ",")
    p95 = lambda v: sorted(v)[max(0, -(-len(v) * 95 // 100) - 1)]
    rendu = ["| Joueurs | Mesures | Navires, au plus | Tour, médian | Tour, 95 % sous | Cœurs, 95 % sous | Mémoire | Envoi par joueur |",
             "|---|---|---|---|---|---|---|---|"]
    points = []
    for n, l in sorted(groupes.items()):
        ms = [x["ms"] for x in l]
        points.append((n, statistics.median(ms), p95(ms), len(ms)))
        rendu.append(f"| {n} | {len(l)} | {chiffre(haut(l, 'navires'))} | {chiffre(points[-1][1], 1)} ms | {chiffre(points[-1][2], 1)} ms "
                     f"| {chiffre(p95([x['coeurs'] for x in l]), 1)} | {chiffre(haut(l, 'ram_mo') / 1000, 1)} Go "
                     f"| {chiffre(statistics.median(x['envoye_ko_s'] for x in l) / n, 0) + ' ko/s' if n else '–'} |")
    pire = max(p for _, _, p, _ in points)
    rendu.append("\n" + ("La machine a tenu avec de la marge (moins de 40 ms par tour, 95 % du temps)." if pire < 40
                         else "La machine était à la limite (40 à 50 ms par tour)." if pire < 50
                         else "La machine n'a pas suivi (plus de 50 ms par tour) : le jeu a ralenti."))
    # Une minute au moins par palier, sinon un simple passage décide de la pente.
    solides = [(n, p) for n, _, p, combien in points if combien >= 12]
    if len(solides) >= 3:
        pente, depart = statistics.linear_regression(*zip(*solides))
        if pente > 0:
            rendu.append(f"À ce rythme, environ {max(0, int((40 - depart) / pente))} joueurs avant 40 ms. C'est une droite tirée "
                         "de peu de points : un combat naval ou beaucoup de navires la feront mentir.")
    else:
        rendu.append("Pas assez de paliers pour estimer un maximum : il en faut trois, d'une minute au moins chacun.")
    return "\n".join(rendu)


# ---------- Vérifier ----------

def verifier(r):
    dire = lambda nom, valeur: print(f"{nom:<22} {valeur}")
    commande = lambda *c: subprocess.run(c, capture_output=True, text=True).stdout.strip()
    s, racine = service(r), pathlib.Path(r["RACINE"])
    dire("Jeu", f"{s['ActiveState']} ({s['SubState']}), répond : {'oui' if repond(r) else 'NON'}")
    dire("Se relance seul", commande("systemctl", "show", r["SERVICE"], "-p", "Restart", "--value"))
    port = proprietes(racine).get("rcon.port", "25575")
    ouvert = [l.split()[3] for l in commande("ss", "-Hltn", f"sport = :{port}").splitlines()]
    mur = subprocess.run(["nft", "list", "table", "inet", "waterline_rcon"], capture_output=True).returncode == 0 \
        if shutil.which("nft") else False
    locale = all(o.startswith(("127.", "[::1]", "[::ffff:127.")) for o in ouvert)
    dire("RCON", f"écoute sur {', '.join(ouvert) or 'rien'}, fermé aux autres machines : {'oui' if mur or locale else 'NON'}")
    d = shutil.disk_usage(racine)
    dire("Disque", f"{d.free / 1e9:.1f} Go libres sur {(d.used + d.free) / 1e9:.1f}")
    dire("Taille du serveur", commande("du", "-sh", "--exclude=backup", str(racine)).split("\t")[0])
    etat = se_souvenir(r)
    for nom, cle in (("Sauvegarde", "sauvegarde"), ("Copie ailleurs", "ailleurs")):
        quand = etat.get(cle, {}).get("reussie")
        dire(nom, (f"{datetime.datetime.fromtimestamp(quand):%d/%m %H:%M}" if quand else "jamais")
             + (f", dernier souci : {e}" if (e := etat.get(cle, {}).get("erreur")) else ""))
    dire("Capitainerie", "reliée" if capitainerie(r) else "pas reliée")
    for minuterie in ("waterline-vigie.timer", "waterline-sauvegarde.timer"):
        dire(minuterie, commande("systemctl", "is-active", minuterie) or "absente")


def main():
    p = argparse.ArgumentParser(prog="vigie", description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    c = p.add_subparsers(dest="ordre", required=True)
    for simple in ("verifier", "liste", "veiller", "reprendre"):
        c.add_parser(simple)
    c.add_parser("sauver").add_argument("--garder", metavar="NOM")
    x = c.add_parser("restaurer")
    x.add_argument("quoi", help="un numéro de `vigie liste`, ou latest")
    x.add_argument("dossier")
    x.add_argument("--ailleurs", action="store_true")
    x = c.add_parser("mesurer")
    x.add_argument("--minutes", type=float, default=60)
    x.add_argument("--nom", default="essai")
    c.add_parser("bilan").add_argument("fichier")
    a, r = p.parse_args(), reglages()
    try:
        match a.ordre:
            case "sauver": sauver(r, a.garder)
            case "restaurer": restaurer(r, a.quoi, a.dossier, a.ailleurs)
            case "liste": print(restic(r, "snapshots"))
            case "mesurer": mesurer(r, a.minutes, a.nom)
            case "bilan": print(bilan(a.fichier))
            case _: globals()[a.ordre](r)
    except (Souci, subprocess.CalledProcessError, OSError) as e:
        sys.exit(f"Souci : {e}")


if __name__ == "__main__":
    main()
