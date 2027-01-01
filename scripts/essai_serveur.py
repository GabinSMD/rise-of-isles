#!/usr/bin/env python3
"""Essai du mod sur un vrai serveur Forge, sans joueur.

Installe Forge, Valkyrien Skies et Kotlin for Forge aux versions du manifeste, y pose le jar
construit, puis déroule par RCON ce qu'un joueur ferait : lancer un navire, hisser, percer,
reboucher, désassembler. Bibliothèque standard seulement.

    python3 scripts/essai_serveur.py forge/build/libs/waterline-forge-0.60.0.jar [dossier] [--joueur]

Avec --joueur, un vrai client Minecraft rejoint le serveur (il faut un écran, réel ou Xvfb, xdotool
et ImageMagick). Un navire dort tant que personne n'est à proximité : sans joueur, l'essai vérifie
seulement que le mod se charge et qu'un navire endormi ne ralentit pas le serveur. Des captures sont
posées dans le dossier.

Avec --ports, seul l'essai des ports, des contrats et de la capitainerie est déroulé ; avec --canons, seul celui des
canons, de la pompe et du naufrage ; avec --iles, seul celui des îles et de la couronne. Avec --barre, seul
celui de la barre.
Avec --equipe, LuckPerms est ajouté, et seuls les droits tirés des rôles Discord et la modération sont
essayés.
Avec --panel, un second client rejoint aussi : le panel de l'équipe est joué à la souris, en modérateur puis en admin.
Avec --reveil, le serveur redémarre sur un monde où la boîte d'un navire est fausse : les navires doivent
se réveiller à flot, avec leur eau.
Avec --bataille, un second client rejoint : blocus puis bataille entre deux équipages, et une maison détruite
puis rendue parce que l'assaut est annulé. Hors de l'essai
automatique, car deux clients demandent une bonne machine.

Avec --annonces, il reçoit seulement ce que le jeu écrit par-dessus le monde, à regarder sur les captures.

Avec --rang, il gagne de l'expérience de saison, prend ses pavillons, porte un perroquet, et change de saison.

Ne remplace pas l'essai en jeu : personne ne juge ici si c'est amusant.
"""
import base64, gzip, hashlib, http.client, http.server, json, math, os, pathlib, re, shutil, signal, socket, struct, subprocess, sys, threading, time, urllib.request, uuid

ROOT = pathlib.Path(__file__).resolve().parent.parent
PLAYER = "--joueur" in sys.argv
PORTS_ONLY = "--ports" in sys.argv
GUNS_ONLY = "--canons" in sys.argv
ISLES_ONLY = "--iles" in sys.argv
HELM_ONLY = "--barre" in sys.argv
BATTLE = "--bataille" in sys.argv
WELCOME = "--accueil" in sys.argv
TEAM_ONLY = "--equipe" in sys.argv
RANK_ONLY = "--rang" in sys.argv
PANEL = "--panel" in sys.argv
NOTICES = "--annonces" in sys.argv
LUCKPERMS = ("https://cdn.modrinth.com/data/Vebnzrzj/versions/AudvOzqV/LuckPerms-Forge-5.4.102.jar",
             "935beff65a4d248880e004ccb5fc2f1cc5d63d3f24870ff8d472cbefa31016da")
WAKE_ONLY = PLAYER and "--reveil" in sys.argv
ARGS = [a for a in sys.argv[1:] if not a.startswith("--")]
JAR = pathlib.Path(ARGS[0]).resolve()
HOME = pathlib.Path(ARGS[1] if len(ARGS) > 1 else "essai-serveur").resolve()
MANIFEST = json.loads((ROOT / "infra/manifest/manifest.json").read_text())
PASS = "5a" * 32
# D'autres mods du pack, posés sur le serveur et chez le client : MODS=<dossier de jars>.
MODS = pathlib.Path(os.environ["MODS"]).resolve() if "MODS" in os.environ else None
failures = []


def check(label, ok, detail=""):
    print(f"{'OK   ' if ok else 'ÉCHEC'} {label}{' : ' + str(detail) if detail != '' else ''}", flush=True)
    if not ok:
        failures.append(label)


def fetch(url, target, sha256=None):
    request = urllib.request.Request(url, headers={"User-Agent": "essai-serveur"})
    for left in (2, 1, 0):  # un dépôt distant coupe parfois en plein téléchargement
        try:
            with urllib.request.urlopen(request, timeout=120) as r:
                data = r.read()
            break
        except (OSError, http.client.HTTPException) as cut:
            if not left:
                raise
            print(f"téléchargement coupé, on reprend : {url} ({cut})", flush=True)
            time.sleep(10)
    if sha256 and hashlib.sha256(data).hexdigest() != sha256:
        sys.exit(f"empreinte inattendue : {url}")
    target.write_bytes(data)


class Harbour(http.server.BaseHTTPRequestHandler):
    """Une fausse capitainerie : garde les rapports du jeu et lui donne les ordres en attente."""
    reports, orders, links, passes = [], [], [], []
    team = None  # ce que Discord dit de l'équipe ; None, il n'est pas branché

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        allowed = self.headers["Authorization"] == "Bearer essai"
        if self.path == "/v1/jeu/lien":
            self.links.append(body)
            answer = {"code": "ABCD2345", "limite": 0}
        elif self.path == "/v1/jeu/passe":
            self.passes.append(body)
            answer = {"compte": "Anne"}
        else:
            for result in body.get("resultats", []):
                self.orders[:] = [o for o in self.orders if o["id"] != result["ordre"]]
            answer = {"ordres": list(self.orders), "complet": not self.reports}
            if self.team is not None:
                answer["equipe"] = self.team
            self.reports.append(body)
        data = json.dumps(answer).encode()
        self.send_response(200 if allowed else 401)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *_):
        pass

    @classmethod
    def told(cls, field):
        return [x for r in cls.reports for x in r.get(field, [])]


# Version de Forge, empreinte publiée de son installeur, empreinte de ce qu'il installe (voir forge_digest).
FORGE = ("1.20.1-47.4.2", "4d11ae75b8cac931684093622a205c4b1b94de5547203583c4eb0cd23216ad0f",
         "1f94c847c9ecd98cc57a07082955c7de74d67157a75cc1b37b1a9aff3008eeba")
# Où garder Forge d'un essai à l'autre : il télécharge des dizaines de bibliothèques, et une seule qui manque arrête tout.
FORGE_STORE = pathlib.Path(os.environ["FORGE_EN_RESERVE"]) if os.environ.get("FORGE_EN_RESERVE") else None


def forge_digest(home):
    """L'empreinte de tous les fichiers installés, noms compris : rien ne manque, rien n'a changé, rien ne s'ajoute."""
    whole = hashlib.sha256()
    for file in sorted([home / "run.sh", *(f for f in (home / "libraries").rglob("*") if f.is_file())]):
        if file.is_file():
            whole.update(f"{file.relative_to(home).as_posix()} {hashlib.sha256(file.read_bytes()).hexdigest()}\n".encode())
    return whole.hexdigest()


def copy_forge(source, target):
    target.mkdir(parents=True, exist_ok=True)
    shutil.copytree(source / "libraries", target / "libraries", dirs_exist_ok=True)
    shutil.copy(source / "run.sh", target)


def install_forge():
    version, installer_digest, digest = FORGE
    wanted = f'{MANIFEST["minecraft"]["version"]}-{MANIFEST["minecraft"]["forge"]}'
    if wanted != version:
        sys.exit(f"le manifeste demande Forge {wanted} : mettre à jour FORGE et ses deux empreintes")
    if FORGE_STORE and FORGE_STORE.is_dir():
        if forge_digest(FORGE_STORE) == digest:
            copy_forge(FORGE_STORE, HOME)
            print("Forge vient de la réserve, empreinte vérifiée", flush=True)
            return
        print("la réserve de Forge n'a pas la bonne empreinte : on réinstalle", flush=True)
        shutil.rmtree(FORGE_STORE)
    installer = HOME / "installer.jar"
    fetch(f"https://maven.minecraftforge.net/net/minecraftforge/forge/{version}/forge-{version}-installer.jar",
          installer, installer_digest)
    for left in (3, 2, 1, 0):  # ce qui est déjà téléchargé reste acquis
        done = subprocess.run(["java", "-jar", str(installer), "--installServer"], cwd=HOME, text=True,
                              stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        if done.returncode == 0:
            break
        print("l'installation de Forge a échoué :", *done.stdout.splitlines()[-15:], sep="\n", flush=True)
        if not left:
            sys.exit("Forge ne s'installe pas")
        time.sleep(20)
    found = forge_digest(HOME)
    if found != digest:
        print(f"Forge installé, mais d'empreinte inattendue, donc pas gardé : {found}", flush=True)
    elif FORGE_STORE:
        copy_forge(HOME, FORGE_STORE)


def install():
    (HOME / "mods").mkdir(parents=True, exist_ok=True)
    install_forge()
    for mod in MANIFEST["mods"]:
        if mod["id"] != "waterline":
            fetch(mod["url"], HOME / "mods" / mod["file"], mod["sha256"])
    shutil.copy(JAR, HOME / "mods")
    for mod in MODS.glob("*.jar") if MODS else ():
        shutil.copy(mod, HOME / "mods")
    if TEAM_ONLY or PANEL:
        fetch(LUCKPERMS[0], HOME / "mods/luckperms.jar", LUCKPERMS[1])
    (HOME / "eula.txt").write_text("eula=true\n")
    (HOME / "server.properties").write_text(
        "online-mode=false\nenable-rcon=true\nrcon.password=essai\nrcon.port=25575\n"
        "server-ip=127.0.0.1\nlevel-type=minecraft\\:flat\ngenerate-structures=false\n"
        "spawn-monsters=false\nspawn-animals=false\nmax-tick-time=-1\nsync-chunk-writes=false\n")
    (HOME / "config").mkdir(exist_ok=True)
    (HOME / "config/waterline-common.toml").write_text(
        '[capitainerie]\nadresse = "http://127.0.0.1:8788"\ncle = "essai"\n')
    settings = HOME / "world/serverconfig"
    settings.mkdir(parents=True, exist_ok=True)
    if not WELCOME:  # les règles couvriraient l'écran de tous les autres essais
        (settings / "waterline-accueil.toml").write_text("[regles]\nactives = false\n[premiersPas]\nactifs = false\n")
    if BATTLE:
        (settings / "waterline-server.toml").write_text(
            "[conquete]\nminutesDeBlocus = 1\nsecondesAuMat = 15\n")
    (HOME / "user_jvm_args.txt").write_text("-Xmx4G\n")


class Rcon:
    def __init__(self):
        self.sock = socket.create_connection(("127.0.0.1", 25575), timeout=60)
        self._send(3, "essai")

    def _read(self, n):
        data = b""
        while len(data) < n:
            chunk = self.sock.recv(n - len(data))
            if not chunk:
                raise ConnectionError("le serveur a coupé")
            data += chunk
        return data

    def _send(self, kind, text):
        body = struct.pack("<ii", 7, kind) + text.encode() + b"\0\0"
        self.sock.sendall(struct.pack("<i", len(body)) + body)
        size = struct.unpack("<i", self._read(4))[0]
        return self._read(size)[8:-2].decode(errors="replace")

    def quiet(self, command):
        return self._send(2, command)

    def __call__(self, command):
        answer = self.quiet(command)
        print(f"> {command}\n{answer}", flush=True)
        return answer


def number(pattern, text):
    found = re.search(pattern, text)
    return float(found.group(1).replace(",", ".")) if found else None


def water(debug):
    return sum(float(v.replace(",", ".")) for v in re.findall(r"eau ([\d.,]+) m³", debug))


def hold_water(debug):
    """L'eau des deux vraies cales : le logement du gouvernail, ouvert, monte et descend avec la houle."""
    return sum(float(v) for v in re.findall(r"— 7\d m³, eau ([\d.]+) m³", debug))


def launch(rcon, x, z):
    rcon(f"setblock {x} 119 {z} minecraft:stone")
    if PLAYER:
        rcon(f"tp Essai {x}.5 120 {z}.5 180 30")
        time.sleep(6)
    answer = rcon(f"execute positioned {x} 120 {z} run naval testhull rigged")
    ship = re.search(r"navire gréé (\d+)", answer)
    if not ship:
        sys.exit("le navire d'essai n'a pas été lancé")
    time.sleep(12)
    # Sur une machine chargée, ses morceaux mettent plus longtemps à s'éveiller.
    for _ in range(60):
        if mass(rcon, ship.group(1)) is not None:
            break
        time.sleep(1)
    return ship.group(1)


def sump(debug):
    return tuple(map(int, re.findall(r"point bas \((-?\d+),(-?\d+),(-?\d+)\) — 70", debug)[0]))


def hold_breaches(debug):
    """Brèches des deux vraies cales, sans les cases d'un bloc au bout du gréement."""
    return sum(int(n) for n in re.findall(r"— 7[01] m³, .*?, (\d+) brèche", debug))


def hoist(rcon, debug):
    x, y, z = sump(debug)
    rcon(f"fill {x - 8} {y} {z - 8} {x + 12} {y + 9} {z + 16} "
         "waterline:sail[hoisted=true] replace waterline:sail")


def speed(debug):
    return number(r"marche : erre (-?[\d.,]+)", debug)


def picture(name):
    if PLAYER:
        shot = HOME / f"{name}.png"
        subprocess.run(["import", "-window", "root", str(shot)], check=False)
        # En petit dans le journal aussi : une session cloud lit le journal, pas les artefacts.
        small = subprocess.run(["convert", str(shot), "-resize", "640x", "-quality", "60", "jpg:-"],
                               capture_output=True, check=False).stdout
        print(f"CAPTURE {name} {base64.b64encode(small).decode()}", flush=True)


def click(button="3"):
    subprocess.run(["xdotool", "click", button], check=False)
    time.sleep(1)


def flotation(rcon):
    """Un navire flotte, avance, se fait percer, se fait reboucher."""
    ship = launch(rcon, 0, 0)
    calm = rcon(f"naval debug {ship}")
    heel = number(r"gîte ([\d.,]+)", calm)
    check("le navire flotte sans toucher le fond", "sous la quille" in calm)
    check("il reste droit", heel is not None and heel < 5, f"{heel}°")
    margin, weight = number(r"marge ([+-]?\d+) N", calm), number(r"sur ([\d.,]+) kg", calm) * 9.81
    check("seule la poussée du mod le porte", abs(margin) < 0.1 * weight, f"{margin:.0f} N")
    check("deux cales de 70 m³", calm.count("— 70 m³") == 2)
    picture("1-a-flot")

    # Sans joueur à proximité, Valkyrien Skies n'intègre pas le mouvement : rien ne bougerait.
    hoist(rcon, calm)
    time.sleep(12)  # il file ensuite vers 3 m/s, et le bassin ne fait que 112 blocs
    sailing = rcon(f"naval debug {ship}")
    check("trois voiles relues", "3 hissé(s)" in sailing)
    if PLAYER:
        check("il avance sous voiles", (speed(sailing) or 0) > 1.5, f"{speed(sailing)} m/s")
    picture("2-sous-voiles")

    mass = number(r"sur ([\d.,]+) kg", sailing)
    hole = re.search(r"brèche ouverte en \((-?\d+),(-?\d+),(-?\d+)\)", rcon(f"naval breach {ship}"))
    # Les pompes du bord tiennent un trou seul : cinq de plus dans la muraille de la même cale.
    x, y, z = sump(calm)
    leak = f"fill {x - 1} {y} {z} {x - 1} {y} {z + 4} minecraft"
    rcon(f"{leak}:air")
    time.sleep(15)
    heavy = rcon(f"naval debug {ship}")
    check("la cale percée se remplit", water(heavy) > 2, f"{water(heavy)} m³")
    check("l'eau est posée en blocs", re.search(r"brèche\(s\), [2-9]\d* bloc\(s\) peint", heavy))
    check("l'eau alourdit le navire", number(r"sur ([\d.,]+) kg", heavy) > mass)
    print(f"MESURE {speed(sailing)} m/s avant la brèche, {speed(heavy)} m/s 15 s après, "
          f"{water(heavy)} m³ embarqués, gîte {number(r'gîte ([0-9.,]+)', heavy)}°")
    picture("3-percee")

    rcon(f"{leak}:oak_planks")
    at = " ".join(hole.groups())
    rcon(f"setblock {at} minecraft:torch")
    time.sleep(2)
    check("une torche ne bouche pas la brèche", hold_breaches(rcon(f"naval debug {ship}")) == 1)
    rcon(f"setblock {at} minecraft:oak_planks")
    time.sleep(2)
    check("une planche la bouche", hold_breaches(rcon(f"naval debug {ship}")) == 0)
    rcon(f"naval scuttle {ship}")


def steering(rcon):
    """Un vrai clic droit sur le gouvernail, puis le navire doit virer sur tribord."""
    ship = launch(rcon, 100, 0)
    # Le gouvernail est au deuxième rang de la coque, trois blocs devant le quai.
    keel = number(r"coque monde y ([\d.,]+)", rcon(f"naval debug {ship}"))
    down = math.degrees(math.atan2(121.62 - (keel + 1.5), 3.1))
    rcon(f"tp Essai 100.5 120 -0.4 180 {down:.1f}")
    time.sleep(2)
    for _ in range(3):
        click()
    turned = rcon(f"naval debug {ship}")
    check("un clic droit tourne la barre", (number(r"· barre ([\d.,]+)°", turned) or 0) > 0)
    picture("4-gouvernail")
    hoist(rcon, turned)
    for _ in range(12):  # au-delà, il touche déjà le bord du bassin
        time.sleep(1)
        turning = rcon.quiet(f"naval debug {ship}")
        heading = number(r"cap (\d+)°", turning)
        if "sur tribord" in turning and 20 < heading < 180:
            break
    check("le navire vire sur tribord", "sur tribord" in turning and 5 < heading < 180,
          f"cap {heading:.0f}°, {speed(turning)} m/s")
    picture("5-en-virage")
    refused = rcon(f"naval disassemble {ship}")
    print(f"MESURE désassemblage en virage : {refused}")
    rcon(f"naval scuttle {ship}")


def helm(rcon):
    """La vraie façon de barrer : assis derrière la roue, avec les touches gauche et droite."""
    ship = launch(rcon, 200, 0)
    # Debout sur le pont, juste derrière la roue.
    keel = number(r"coque monde y ([\d.,]+)", rcon(f"naval debug {ship}"))
    rcon(f"tp Essai 200.5 {keel + 4.1:.1f} -5.4 180 45")
    time.sleep(3)
    picture("6-roue")
    click()
    time.sleep(2)
    check("un clic assoit derrière la barre",
          "has the following" in rcon("data get entity Essai RootVehicle"))
    picture("6-a-la-barre")

    def rudder():
        found = re.search(r"· barre (\d+° \w+)", rcon(f"naval debug {ship}"))
        return found.group(1) if found else "au milieu"

    # Le temps d'une vraie pression : plus brève qu'une image, le client ne la verrait pas.
    subprocess.run(["xdotool", "keydown", "d", "sleep", "0.12", "keyup", "d"], check=False)
    time.sleep(1)
    check("une pression donne un cran à tribord", rudder() == "9° tribord", rudder())
    subprocess.run(["xdotool", "keydown", "a"], check=False)
    time.sleep(3)
    subprocess.run(["xdotool", "keyup", "a"], check=False)
    check("la touche gardée va jusqu'au bout, à bâbord", rudder() == "45° bâbord", rudder())
    time.sleep(1)
    check("la barre reste où on la laisse", rudder() == "45° bâbord", rudder())
    hoist(rcon, rcon(f"naval debug {ship}"))
    time.sleep(12)
    turning = rcon(f"naval debug {ship}")
    check("le navire vire sur bâbord", "sur bâbord" in turning, speed(turning))
    picture("6-vire-a-la-barre")
    rcon("ride Essai dismount")
    rcon(f"naval scuttle {ship}")


def disassembly(rcon):
    """Désassemblé, le navire rend tous ses blocs et le contenu de ses coffres."""
    ship = launch(rcon, 200, 0)
    x, y, z = sump(rcon(f"naval debug {ship}"))
    rcon(f"setblock {x} {y} {z} minecraft:chest"
         "{Items:[{Slot:0b,id:\"minecraft:diamond\",Count:7b}]}")
    time.sleep(2)
    rcon("kill @e[type=item]")
    check("le navire se désassemble", "désassemblé" in rcon(f"naval disassemble {ship}"))
    time.sleep(2)
    loose = rcon("execute if entity @e[type=item]")
    check("aucun objet répandu", "failed" in loose.lower(), loose)
    picture("6-desassemble")
    # Le bassin commence à z = -2 ; le navire est resté près de son point de lancement.
    zone = "185 105 -40 215 130 -1"
    planks = rcon(f"fill {zone} minecraft:spruce_planks replace minecraft:oak_planks")
    check("les 328 planches sont là", number(r"(\d+) block", planks) == 328, planks)
    parts = sum(int(number(r"(\d+) block", rcon(f"fill {zone} minecraft:stone replace waterline:{p}")) or 0)
                for p in ("mast", "yard", "sail", "helm", "rudder", "anchor"))
    check("les 12 pièces de gréement aussi", parts == 12, parts)
    found = chest_contents(rcon)
    check("le coffre a gardé ses diamants", "diamond" in found and "Count: 7b" in found, found)


def sailor(rcon, command):
    return rcon(f"execute as Essai at Essai run {command}")


def held(rcon, item):
    """Combien d'exemplaires le joueur a sur lui. « clear … 0 » compte sans rien retirer."""
    return int(number(r"(\d+) matching", rcon(f"clear Essai {item} 0")) or 0)


def screen_click(x, y):
    """Clic gauche en coordonnées d'interface (échelle 2), dans la fenêtre du jeu."""
    window = subprocess.run("xdotool search --name Minecraft | tail -1", shell=True,
                            capture_output=True, text=True).stdout.strip()
    subprocess.run(["xdotool", "mousemove", "--window", window, str(x * 2), str(y * 2)], check=False)
    time.sleep(1)
    click("1")


def wreck_crate(rcon):
    """Va chercher la caisse que le contrat désigne, comme un plongeur qui la casse."""
    found = re.search(r"\((-?\d+), (-?\d+)\)", sailor(rcon, "contrat cap"))
    x, z = found.groups()
    if "passed" not in rcon(f"execute if block {x} 110 {z} waterline:crate"):
        return False
    rcon(f"loot give Essai mine {x} 110 {z}")
    rcon(f"setblock {x} 110 {z} minecraft:water")
    return True


def counter(rcon, deck):
    """Le comptoir, à l'écran puis à la commande. Pose quatre caisses de sucre à bord, rend leur prix."""
    rcon("clear Essai waterline:doubloon")
    rcon("tp Essai 308.5 120 0.0 0 90")
    time.sleep(2)
    click("1")
    check("le quai ne se démonte pas", "passed" in rcon("execute if block 308 119 0 minecraft:spruce_planks"))
    check("pas de crédit", "Il faut" in sailor(rcon, "comptoir acheter sucre 4"))
    rcon("give Essai waterline:doubloon 200")
    rcon("tp Essai 308.5 120 0.0 0 25")
    time.sleep(2)
    click()
    time.sleep(1)
    screen_click(316, 201)
    time.sleep(1)
    picture("11-comptoir")
    screen_click(247, 67)
    time.sleep(1)
    picture("12-sucre-achete")
    spent = 200 - held(rcon, "waterline:doubloon")
    check("huit caisses de sucre achetées à l'écran", held(rcon, "waterline:crate") == 8 and spent > 60, spent)
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    check("une caisse de rhum", "1 caisse de rhum pour" in sailor(rcon, "comptoir acheter rhum"))
    check("les épices viennent d'en face", "à acheter à Fort-Galet" in sailor(rcon, "comptoir acheter epices"))
    news = sailor(rcon, "comptoir cours")
    check("les cours des deux ports", all(word in news for word in ("Rhum", "Épices", "→", "Encore")), news)
    check("le canot est offert", "offert" in sailor(rcon, "comptoir prendre canot"))
    check("un seul canot", "déjà" in sailor(rcon, "comptoir prendre canot"))
    sailor(rcon, "comptoir prendre planches")
    check("trente-deux planches", held(rcon, "minecraft:oak_planks") == 32)
    check("un équipage se fonde", "fondé" in sailor(rcon, "equipage fonder Les Embruns"))
    check("son nom est affiché", "passed" in rcon("execute if entity @a[name=Essai,team=waterline_1]"))
    x, y, z = deck
    for i in range(4):
        rcon(f"setblock {x + i % 2} {y} {z + 2 + i // 2} waterline:crate{{Marchandise:\"sucre\"}}")
    rcon("clear Essai waterline:crate")
    rcon("clear Essai waterline:doubloon")
    return spent // 2


def ports(rcon):
    """Deux ports, puis les trois contrats, dont une vraie traversée avec six caisses à bord."""
    rcon("setblock 300 119 0 minecraft:stone")
    if PLAYER:
        rcon("tp Essai 300.5 120 0.5 180 30")
        time.sleep(6)
    ship = re.search(r"navire gréé (\d+)", rcon("execute positioned 300 120 0 run naval testhull ports"))
    ship = ship.group(1)
    check("Port-Braise a son tableau", "passed" in rcon("execute if block 308 120 2 waterline:port_board"))
    check("Fort-Galet a son tableau", "passed" in rcon("execute if block 300 120 -117 waterline:port_board"))
    time.sleep(12)
    if not PLAYER:
        rcon(f"naval scuttle {ship}")
        return
    light = rcon(f"naval debug {ship}")

    # Le tableau s'ouvre d'un vrai clic, et le bouton du milieu accepte la cargaison.
    rcon("tp Essai 308.5 120 0.0 0 25")
    time.sleep(3)
    click()
    time.sleep(1)
    picture("7-tableau")
    screen_click(213, 171)
    time.sleep(1)
    picture("8-contrat-accepte")
    check("le bouton accepte la cargaison", "0 sur 6" in sailor(rcon, "contrat cap"))
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    check("six caisses remises", held(rcon, "waterline:crate") == 6)
    check("un seul contrat à la fois", "en cours" in sailor(rcon, "contrat accepter courrier"))
    check("pas de livraison au port de départ", "Fort-Galet" in sailor(rcon, "contrat livrer"))
    sailor(rcon, "contrat")
    time.sleep(2)
    picture("8-contrat-en-cours")
    subprocess.run(["xdotool", "key", "Escape"], check=False)

    # Posée à la main, une caisse garde son contrat ; cassée, elle le rend.
    rcon("setblock 304 119 1 minecraft:stone")
    rcon("tp Essai 304.5 120 -0.5 0 45")
    time.sleep(2)
    click()
    placed = rcon("data get block 304 120 1 Contrat")
    if "has the following" not in placed:
        placed = rcon("data get block 304 120 0 Contrat")
    picture("9-caisse-posee")
    contract = number(r"data: (\d+)", placed)
    check("une caisse posée garde son contrat", bool(contract), placed)
    rcon("loot replace entity Essai weapon.offhand mine " + ("304 120 1" if "304, 120, 1 " in placed else "304 120 0"))
    check("une caisse cassée aussi", "Contrat" in rcon("data get entity Essai Inventory[{Slot:-106b}]"))
    rcon("fill 304 120 0 304 120 1 minecraft:air")

    # Sur le pont, toutes du même bord : le pire chargement qu'un joueur pressé puisse faire. La
    # console les pose, mais les blocs sont les mêmes que posés à la main.
    x, y, z = sump(light)
    y += 3
    for i in range(6):
        rcon(f"setblock {x + i % 3} {y} {z + i // 3} waterline:crate{{Contrat:{contract:.0f}}}")
    rcon("clear Essai waterline:crate")
    time.sleep(3)
    heavy = rcon(f"naval debug {ship}")
    gain = number(r"sur ([\d.,]+) kg", heavy) - number(r"sur ([\d.,]+) kg", light)
    check("la cargaison pèse 200 kg par caisse", abs(gain - 1200) < 100, f"{gain:.0f} kg")
    sugar = counter(rcon, (x, y, z))
    rcon("tp Essai 300.5 120 -115.5 180 10")
    time.sleep(4)
    check("rien à livrer tant que le navire est au large", "à bord" in sailor(rcon, "contrat livrer"))
    hoist(rcon, light)
    for _ in range(30):
        time.sleep(3)
        if "honoré" in sailor(rcon, "contrat livrer"):
            break
    sailed = rcon(f"naval debug {ship}")
    picture("10-arrivee")
    heel = number(r"gîte ([\d.,]+)", sailed)
    check("le navire chargé arrive droit", heel < 10, f"{heel}°")
    check("la cargaison est payée", held(rcon, "waterline:doubloon") > 40, held(rcon, "waterline:doubloon"))
    before = held(rcon, "waterline:doubloon")
    check("on ne revend pas là où on produit", "en produit" in sailor(rcon, "comptoir vendre bois"))
    check("le sucre se vend en face", "4 caisses de sucre" in sailor(rcon, "comptoir vendre sucre"))
    gain = held(rcon, "waterline:doubloon") - before
    check("la traversée rapporte", gain > sugar, f"{gain} doublons pour {sugar} payés")
    check("rien à vendre deux fois", "Aucune caisse" in sailor(rcon, "comptoir vendre sucre"))
    check("le pont est vidé", "passed" not in rcon(f"execute if block {x} {y} {z} waterline:crate"))
    rcon(f"naval scuttle {ship}")

    # L'épave, puis le courrier dans l'autre sens.
    before = held(rcon, "waterline:doubloon")
    check("une épave est signalée", "Caisse au fond" in sailor(rcon, "contrat accepter epave"))
    check("quatre caisses au fond", all([wreck_crate(rcon) for _ in range(4)]))
    sailor(rcon, "contrat livrer")
    check("l'épave est payée", held(rcon, "waterline:doubloon") == before + 60)
    sailor(rcon, "contrat accepter courrier")
    check("des lettres remises", held(rcon, "waterline:letter") == 5)
    sailor(rcon, "contrat")
    time.sleep(2)
    screen_click(259, 203)
    check("un seul clic n'abandonne rien", held(rcon, "waterline:letter") == 5)
    screen_click(259, 203)
    check("abandonner reprend les lettres", held(rcon, "waterline:letter") == 0)
    picture("14-sans-contrat")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    sailor(rcon, "contrat accepter courrier")
    rcon("tp Essai 308.5 120 0.0 0 25")
    time.sleep(2)
    check("le courrier est payé", "honoré" in sailor(rcon, "contrat livrer"))
    check("plus rien en cours", "Aucun contrat" in sailor(rcon, "contrat cap"))


def harbour(rcon):
    """Le jeu raconte à la capitainerie, et exécute les ordres du panel une seule fois."""
    Harbour.orders += [{"id": 1, "genre": "inviter", "joueur": "Morvan"},
                       {"id": 2, "genre": "annonce", "texte": "Blocus ce soir"},
                       {"id": 3, "genre": "expulser", "joueur": "Personne", "raison": ""},
                       {"id": 4, "genre": "op", "joueur": "Morvan"}]
    if PLAYER:
        sailor(rcon, "lier")
    time.sleep(25)  # un rapport pour recevoir les ordres, un autre pour rendre les résultats
    results = {r["ordre"]: r["reussi"] for r in Harbour.told("resultats")}
    check("les ordres du panel sont exécutés ou refusés",
          results == {1: True, 2: True, 3: False, 4: False}, Harbour.told("resultats"))
    check("l'invité est sur la liste", "Morvan" in rcon("whitelist list"))
    server = Harbour.reports[-1]["serveur"]
    check("le rapport dit la cadence et les navires", 0 < server["tps"] <= 20 and "navires" in server, server)
    if PLAYER:
        check("le joueur est à bord", [p["nom"] for p in server["joueurs"]] == ["Essai"])
        check("sa fiche suit ses contrats", Harbour.told("capitaines")[-1]["contratsHonores"] == 3)
        card = Harbour.told("capitaines")[-1]
        deeds = {one["id"]: one["nombre"] for one in card.get("exploits", [])}
        check("ses exploits sont comptés et publics", sum(deeds.values()) >= 3 and "courrier" in deeds, card)
        secret = card.get("prive", {})
        check("son carnet privé est à part", {"minutes", "route", "navires", "perdus", "reputation", "familiers"}
              <= secret.keys() and not {"minutes", "route", "familiers"} & card.keys(), card)
        check("son équipage est connu", [(c["nom"], c["membres"]) for c in Harbour.told("equipages")][-1:]
              == [("Les Embruns", 1)] and Harbour.told("capitaines")[-1].get("role") == "capitaine")
        check("sa fondation est racontée",
              [e["genre"] for e in Harbour.told("evenements")].count("equipage-fonde") == 1)
        told = [e["id"] for e in Harbour.told("evenements") if e["genre"] == "contrat-honore"]
        check("trois contrats honorés racontés, une fois chacun", len(told) == len(set(told)) == 3, told)
        check("/lier demande un code", [l["nom"] for l in Harbour.links] == ["Essai"])
        picture("13-lier")


def offline_id(name):
    """Sans compte vérifié, Minecraft tire l'identifiant du pseudo."""
    return str(uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{name}".encode()).digest(), version=3))


def team(rcon):
    """Les droits en jeu suivent les rôles Discord : le joueur tape ses commandes lui-même."""
    essai = offline_id("Essai")

    def types(command):
        subprocess.run(["xdotool", "key", "t"], check=True)
        time.sleep(1)
        subprocess.run(["xdotool", "type", "--delay", "40", command], check=True)
        subprocess.run(["xdotool", "key", "Return"], check=True)
        time.sleep(2)

    def says(rank):
        """Discord annonce ce rang, et le jeu l'a su deux rapports plus tard."""
        Harbour.team = [{"uuid": essai, "rang": rank}] if rank else []
        time.sleep(22)

    def invites(name):
        types(f"/whitelist add {name}")
        return name in rcon("whitelist list")

    def hour():
        return int(number(r"(\d+)", rcon("time query daytime")))

    check("un simple joueur ne peut inviter personne", not invites("Avant"))
    says("moderateur")
    check("un modérateur invite", invites("Morvan"))
    types("/avertir Essai au port")
    types("/muet Essai 1h essai")
    types("chut")
    types("/me chuchote")
    types("/parole Essai")
    types("enfin")
    said = (HOME / "console.log").read_text(errors="replace")
    check("muet, il ne parle plus", "<Essai> chut" not in said and "chuchote" not in said)
    check("la parole rendue, il parle", "<Essai> enfin" in said)
    time.sleep(11)
    kinds = [line["genre"] for line in Harbour.told("dossier")]
    check("tout est au dossier", kinds == ["avertir", "muet", "parole"], kinds)
    types("/time set midnight")
    check("un modérateur ne change pas l'heure", hour() < 17000)
    says("admin")
    types("/time set 18000")
    check("un admin change l'heure", 18000 <= hour() < 19000)
    types("/op Essai")
    check("un admin ne se fait pas opérateur", "Essai" not in (HOME / "ops.json").read_text())
    says(None)
    check("sans rôle, plus aucun droit", not invites("Trop"))
    rcon("lp user Essai parent add moderateur")
    time.sleep(3)
    check("LuckPerms donne un droit à la main", invites("Main"))
    time.sleep(75)
    check("ce droit ne reste pas", not invites("Apres"))


def asleep(rcon):
    """Un navire que personne ne regarde ne doit rien faire charger, donc rien coûter."""
    rcon("forceload add 560 -130 640 10")
    time.sleep(5)
    rcon("setblock 600 119 0 minecraft:stone")
    launched = rcon("execute positioned 600 120 0 run naval testhull rigged")
    rcon("forceload remove all")
    time.sleep(30)
    tick = number(r"Overall: Mean tick time: ([\d.,]+)", rcon("forge tps").replace("\n", " "))
    check("un navire endormi ne ralentit pas le serveur",
          "navire gréé" in launched and tick is not None and tick < 15, f"{tick} ms par tour")


def cannon(rcon, at):
    """Une charge complète à la main, et le canonnier s'assoit. « at » : la pièce, au chantier."""
    if "FOUL" in rcon(f"data get block {at} etape"):
        rcon("item replace entity Essai weapon.mainhand with minecraft:air")
        click()
    rcon("item replace entity Essai weapon.mainhand with waterline:powder_charge 16")
    time.sleep(1)
    click()
    click()
    rcon("item replace entity Essai weapon.mainhand with waterline:round_shot 16")
    time.sleep(1)
    click()
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    time.sleep(1)


def mass(rcon, ship):
    return number(r"sur ([\d.,]+) kg", rcon(f"naval debug {ship}"))


def gametime(rcon):
    return number(r"time is (\d+)", rcon("time query gametime"))


def gunnery(rcon):
    """Charger, s'asseoir, tirer, pomper, et couler une cible, qui doit être annoncée perdue."""
    rcon("setblock 400 119 0 minecraft:stone")
    if PLAYER:
        rcon("tp Essai 400.5 120 0.5 180 30")
        time.sleep(6)
    answer = rcon("execute positioned 400 120 0 run naval testhull canons")
    ship = re.search(r"navire gréé (\d+)", answer).group(1)
    target = re.search(r"cible (\d+)", answer).group(1)
    time.sleep(12)
    armed = rcon(f"naval debug {ship}")
    heel = number(r"gîte ([\d.,]+)", armed)
    check("le navire armé flotte droit", heel is not None and heel < 5, f"{heel}°")
    whole = mass(rcon, target)
    dry = water(rcon(f"naval debug {target}"))
    if PLAYER:
        x, y, z = sump(armed)
        gun = f"{x + 6} {y + 3} {z + 8}"
        check("un canon à tribord", "passed" in rcon(f"execute if block {gun} waterline:cannon[facing=east]"))
        # Le regard se garde en s'asseyant : à 12° sous l'horizon, la flottaison de la cible.
        rcon("tp Essai 399.9 122 -7.5 -90 12")
        time.sleep(3)
        cannon(rcon, gun)
        loaded = rcon(f"data get block {gun}")
        check("deux gargousses et un boulet", 'etape: "LOADED"' in loaded and "gargousses: 2" in loaded, loaded)
        picture("13-canon-charge")
        click()
        seated = "execute if entity @e[type=valkyrienskies:ship_mounting_entity]"
        check("le canonnier s'assoit", "passed" in rcon(seated))
        picture("14-canonnier")
        click("1")
        picture("15-feu")
        check("le coup part", "FOUL" in rcon(f"data get block {gun} etape"))
        ready = number(r"data: (\d+)L", rcon(f"data get block {gun} pret"))
        check("la pièce doit refroidir", ready is not None and ready > gametime(rcon), ready)
        # Sur une machine chargée, le boulet met plusieurs secondes à arriver et la masse à suivre.
        for _ in range(10):
            time.sleep(1)
            struck = rcon(f"naval debug {target}")
            hit, breaches = number(r"sur ([\d.,]+) kg", struck), hold_breaches(struck)
            # L'eau peinte dans la cale pèse plus que le bois perdu : la brèche le dit alors.
            if hit < whole or breaches:
                break
        check("la cible est touchée", hit < whole or breaches > 0,
              f"{whole} puis {hit} kg, {breaches} brèche(s)")
        cannon(rcon, gun)
        # Sur une machine lente, recharger dure plus que refroidir : on repart d'une pièce chaude.
        ready = int(gametime(rcon)) + 200
        rcon(f"data merge block {gun} {{pret:{ready}L}}")
        click("1")
        check("la pièce chauffe encore", "LOADED" in rcon(f"data get block {gun} etape"))
        while gametime(rcon) <= ready:
            time.sleep(1)
        picture("15b-recharge-assis")
        # Au même pointage, le second boulet passait parfois par le trou du premier sans rien ouvrir de plus.
        # Plus bas, il se perd dans l'eau : on vise la même hauteur, un bloc à côté.
        yaw = lambda: number(r"\[(-?[\d.]+)f,", rcon("data get entity Essai Rotation"))
        before = yaw()
        for _ in range(8):
            subprocess.run(["xdotool", "mousemove_relative", "--", "-13", "0"], check=False)
            time.sleep(0.5)
            turned = (before - yaw()) % 360
            if 5 <= turned < 180:
                break
        check("le canonnier tourne sa pièce d'un bloc", 5 <= turned < 9, f"{turned:.1f}°")
        click("1")
        check("puis elle tire de nouveau", "FOUL" in rcon(f"data get block {gun} etape"))
        # Les pompes du bord retiennent deux trous, et la houle les découvre : on guette l'eau au lieu de la mesurer une fois.
        for _ in range(30):
            time.sleep(1)
            leaking = water(rcon.quiet(f"naval debug {target}"))
            if leaking > dry + 0.3:
                break
        check("deux coups à bout portant font entrer l'eau", leaking > dry + 0.3, f"{dry} puis {leaking} m³")
        rcon("ride Essai dismount")
        pumping(rcon, ship, (x, y, z))
    # La coque de la cible va de 413 à 422. Des coups droits vers le bas, à travers le pont puis le fond
    # de ses deux cales. Au ras de la flottaison, un centimètre de tirant d'eau décidait du naufrage.
    def pierce(shift):
        for x in (416.0, 419.0):
            for side in (-8.5, -13.5):
                rcon(f"naval fire {x + shift} 124.5 {side} {x + shift} 118.0 {side} 3")
                time.sleep(1)

    pierce(0)
    time.sleep(10)
    # Une cale met au moins cent secondes à se remplir : cinq tonnes n'y sont pas toujours en dix.
    for _ in range(20):
        hit = rcon.quiet(f"naval debug {target}")
        if water(hit) > 5:
            break
        time.sleep(1)
    # Trop ouverte, une cale n'en est plus une : elle ne porte plus, au lieu de se remplir. La marge
    # change de signe à chaque vague : une forte gîte dit la même chose sans dépendre de l'instant.
    check("la cible prend l'eau, se couche ou ne porte plus",
          water(hit) > 5 or number(r"gîte ([\d.,]+)", hit) > 10
          or number(r"marge ([+-]?\d+) N", hit) < -50_000, hit.splitlines()[0])
    sunk = ""
    for turn in range(90):  # une cale éventrée met au moins cent secondes à se remplir, et ses pompes la retiennent
        if turn in (10, 20):  # comme au combat, les coups continuent de pleuvoir
            pierce(turn / 10 - 3)
        time.sleep(4)
        sunk = "\n".join(l for l in (HOME / "console.log").read_text(errors="replace").splitlines()
                         if f"naufrage du navire {target}" in l)
        if sunk:
            break
    picture("17-naufrage")
    rcon(f"naval debug {target}")
    check("le naufrage est annoncé", sunk.count("naufrage") == 1, sunk)
    if PLAYER:
        check("et crédité au canonnier", re.search(r"Essai\b.* a coulé", sunk) is not None)
    check("le tireur flotte toujours", "sous la quille" in rcon(f"naval debug {ship}"))
    for one in (ship, target):
        rcon(f"naval scuttle {one}")


def pumping(rcon, ship, sump_at):
    """Une brèche, une planche, puis la pompe, bouton gardé enfoncé."""
    x, y, z = sump_at
    # Huit tonnes d'eau de mer entrent par le flanc bâbord de la cale arrière.
    leak = f"fill {x - 1} {y} {z + 6} {x - 1} {y} {z + 10} minecraft"
    rcon(f"{leak}:air")
    for _ in range(90):
        time.sleep(1)
        if hold_water(rcon.quiet(f"naval debug {ship}")) > 8:
            break
    rcon(f"{leak}:oak_planks")
    time.sleep(2)
    before = hold_water(rcon(f"naval debug {ship}"))
    pump = (x + 5, y + 3, z + 6)
    check("une pompe sur le pont", "passed" in rcon("execute if block %d %d %d waterline:pump" % pump))
    rcon("tp Essai 402.5 122 -7.9 180 30")
    time.sleep(2)
    subprocess.run(["xdotool", "mousedown", "3"], check=False)
    time.sleep(4)
    picture("16-pompe")
    subprocess.run(["xdotool", "mouseup", "3"], check=False)
    time.sleep(1)
    after = hold_water(rcon(f"naval debug {ship}"))
    # Les pompes du bord n'en sortent que quatre dans ce temps-là.
    check("la pompe vide la cale", after < before - 5, f"{before} puis {after} m³")


ISLES = {"le-croc": ("Le Croc", 503, 2), "la-faucille": ("La Faucille", 530, -60),
         "sable-noir": ("Sable-Noir", 470, -90), "cap-gris": ("Cap-Gris", 525, -115),
         "les-soeurs": ("Les Sœurs", 480, -40), "la-dent": ("La Dent", 466, 4)}


def isles(rcon):
    """Prendre six îles, les ravitailler par mer, faire la loi, puis être couronné."""
    if not PLAYER:
        return
    rcon("fill 498 119 0 508 119 5 minecraft:stone")
    rcon("tp Essai 500.5 120 0.5 180 30")
    time.sleep(6)
    launched = sailor(rcon, "naval testhull rigged")
    ship = re.search(r"navire gréé (\d+)", launched).group(1)
    time.sleep(12)
    for key, (name, x, z) in ISLES.items():
        rcon(f"execute positioned {x} 120 {z} run naval ile {key} {name}")
        rcon(f"fill {x - 1} 119 {z - 2} {x + 1} 119 {z - 1} minecraft:stone")
    check("un mât se dresse", "passed" in rcon("execute if block 503 120 2 waterline:flag_mast[flag=none]"))
    sailor(rcon, "equipage")
    time.sleep(1)
    subprocess.run(["xdotool", "type", "--delay", "60", "Les Embruns"], check=False)
    picture("18-fonder-un-equipage")
    subprocess.run(["xdotool", "key", "Return"], check=False)
    time.sleep(2)
    check("un équipage se fonde à l'écran", "passed" in rcon("execute if entity @a[name=Essai,team=waterline_1]"))
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    rcon("tp Essai 503.5 120 0.3 0 35")
    time.sleep(2)
    click()
    time.sleep(1)
    picture("18-ile-libre")
    screen_click(327, 222)
    time.sleep(1)
    picture("19-pavillon-hisse")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    check("le pavillon est hissé", "passed" not in rcon("execute if block 503 120 2 waterline:flag_mast[flag=none]"))
    check("rien à toucher le premier jour", "Rien" in sailor(rcon, "ile toucher"))
    for key, (name, x, z) in list(ISLES.items())[1:]:
        rcon(f"tp Essai {x}.5 120 {z - 1}.5 0 30")
        time.sleep(1)
        check(f"{name} est prise", "flotte" in sailor(rcon, "ile hisser"))
    check("sans caisse à bord, rien à livrer", "Aucune caisse" in sailor(rcon, "ile ravitailler"))
    x, y, z = sump(rcon(f"naval debug {ship}"))
    for i in range(10):
        rcon(f"setblock {x + i % 5} {y + 3} {z + i // 5} waterline:crate{{Marchandise:\"sucre\"}}")
    check("cinq caisses pour la sixième île", "5 caisses livrées. Tout y est" in sailor(rcon, "ile ravitailler"))
    rcon("tp Essai 480.5 120 -40.5 0 30")
    time.sleep(1)
    check("quatre pour la cinquième, sur place", "4 caisses livrées. Tout y est" in sailor(rcon, "ile ravitailler"))
    rcon("tp Essai 503.5 120 0.3 0 35")
    time.sleep(1)
    check("rien pour les quatre premières", "tout ce qu'il lui faut" in sailor(rcon, "ile ravitailler"))
    check("le meneur fait la loi", "proclamée" in sailor(rcon, "couronne loi Pas de voiles noires au nord"))
    sailor(rcon, "couronne")
    time.sleep(2)
    picture("20-couronne")
    screen_click(270, 18)
    time.sleep(1)
    picture("20-equipage")
    screen_click(335, 220)
    check("un seul clic ne dissout rien", "passed" in rcon("execute if entity @a[name=Essai,team=waterline_1]"))
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    # Sans second joueur : une maison vidée puis rendue par le journal, coffre compris.
    chest = "data get block 507 120 4 Items"
    rcon("setblock 507 120 4 minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",Count:7b}]}")
    rcon("summon minecraft:tnt 507.5 121 3.5 {Fuse:1}")
    time.sleep(2)
    check("une île tenue ne craint pas la poudre", "7b" in rcon(chest))
    check("les dernières minutes se défont", "remis" in rcon("naval restaurer minutes 1 le-croc")
          and "7b" not in rcon(chest))
    check("et se refont, coffre plein", "remis" in rcon("naval restaurer defaire le-croc") and "7b" in rcon(chest))
    crowning(rcon)
    log = (HOME / "console.log").read_text(errors="replace")
    check("le roi est couronné", "Couronne de la saison 1 : Les Embruns, avec 6 îles" in log)
    check("les îles se libèrent", "passed" in rcon("execute if block 503 120 2 waterline:flag_mast[flag=none]"))
    time.sleep(12)  # le temps d'un rapport
    known = Harbour.told("iles")
    check("les autres outils voient les îles", {i["nom"] for i in known} == {n for n, _, _ in ISLES.values()}
          and any(i["equipage"] for i in known) and known[-1]["equipage"] is None, known[-1:])
    kinds = [e["genre"] for e in Harbour.told("evenements")]
    check("et les événements", kinds.count("ile-prise") == 6 and "couronne" in kinds and "loi" in kinds, kinds)
    rcon(f"naval scuttle {ship}")


def crowning(rcon):
    """La saison s'achève, se reprend, puis s'achève pour de bon. La stèle des rois se dresse au port."""
    check("sans saison finie, rien à reprendre", "Aucun couronnement" in rcon("naval decouronner"))
    rcon("fill 516 119 -8 534 119 8 minecraft:stone")
    rcon("execute positioned 525 120 0 rotated 180 0 run naval port braise")
    stele = [side for side in (523, 527) if "passed" in rcon(f"execute if block {side} 121 0 minecraft:air")]
    check("la place de la stèle est libre", len(stele) == 2, stele)
    rcon("tp Essai 525.5 120 -4.5 0 5")
    time.sleep(6)  # assez pour qu'une stèle se dresse, s'il y avait déjà un roi
    check("pas de stèle avant le premier roi", graven(rcon) is None)
    rcon("naval couronner")
    time.sleep(3)
    picture("21-couronnement")
    check("le roi porte la couronne devant son nom", "♛" in rcon("tp Essai 525.5 120 -4.5 0 5"))
    check("la stèle porte son nom", "Les Embruns" in rcon(f"data get block {graven(rcon)} front_text"))
    check("une saison ne se finit pas deux fois", "Aucune saison en cours" in rcon("naval couronner"))
    rcon("tp Essai 503.5 120 0.3 0 35")
    time.sleep(1)
    check("entre deux saisons, on ne hisse pas", "La saison 2 s'ouvre" in sailor(rcon, "ile hisser"))
    check("un couronnement se reprend", "reprend" in rcon("naval decouronner"))
    check("chacun retrouve ses îles", "passed" not in rcon("execute if block 503 120 2 waterline:flag_mast[flag=none]"))
    rcon("tp Essai 525.5 120 -4.5 0 5")
    time.sleep(6)
    check("la stèle s'en va avec lui", graven(rcon) is None)
    rcon("naval couronner")
    time.sleep(7)
    x, y, z = map(int, graven(rcon).split())
    rcon(f"tp Essai {x}.5 120 {z - 2}.5 0 2")
    time.sleep(1)
    picture("22-stele")
    click()
    time.sleep(1)
    screen_click(324, 47)
    picture("23-palmares")
    subprocess.run(["xdotool", "key", "Escape"], check=False)


def graven(rcon):
    """Le panneau de la stèle, ou rien."""
    return next((at for at in ("523 121 -1", "527 121 -1")
                 if "passed" in rcon(f"execute if block {at} minecraft:dark_oak_wall_sign")), None)


def rival(rcon, command):
    return rcon(f"execute as Rival at Rival run {command}")


def enlist(rcon):
    """Le capitaine invite, puis débarque, depuis son écran. Rival répond à la commande."""
    aboard = "execute if entity @a[name=Rival,team=waterline_1]"
    sailor(rcon, "equipage")
    time.sleep(1)
    screen_click(259, 220)
    time.sleep(1)
    picture("20-inviter")
    screen_click(212, 87)
    check("l'invitation part de l'écran", "Bienvenue" in rival(rcon, "equipage rejoindre Les Embruns"))
    time.sleep(1)
    screen_click(259, 220)
    time.sleep(1)
    picture("20-deux-marins")
    screen_click(227, 101)
    check("un seul clic ne débarque personne", "passed" in rcon(aboard))
    screen_click(227, 101)
    time.sleep(1)
    check("deux clics débarquent", "passed" not in rcon(aboard))
    subprocess.run(["xdotool", "key", "Escape"], check=False)


def battle(rcon):
    """Deux vrais joueurs, deux équipages : blocus, défenseur au mât, puis prise."""
    rcon("forceload add 460 -130 600 10")
    rcon("fill 498 119 0 508 119 5 minecraft:stone")
    rcon("execute positioned 503 120 2 run naval ile le-croc Le Croc")
    rcon("tp Essai 503.5 120 0.3 0 35")
    rcon("setblock 560 119 0 minecraft:stone")
    rcon("tp Rival 560.5 120 0.5 180 30")
    time.sleep(6)
    sailor(rcon, "equipage fonder Les Embruns")
    enlist(rcon)
    rival(rcon, "equipage fonder Les Cendreux")
    check("les Embruns tiennent Le Croc", "flotte" in sailor(rcon, "ile hisser"))
    rcon("tp Rival 505.5 120 1.5")
    time.sleep(1)
    check("pas de blocus sans navire", "navires dans les eaux" in rival(rcon, "ile hisser"))
    rcon("tp Rival 560.5 120 0.5 180 30")
    time.sleep(1)
    ship = re.search(r"navire gréé (\d+)", rival(rcon, "naval testhull rigged")).group(1)
    time.sleep(8)
    rcon("tp Rival 505.5 120 1.5 90 20")
    time.sleep(1)
    check("le blocus commence", "Blocus commencé" in rival(rcon, "ile hisser"))
    time.sleep(3)
    picture("21-blocus")
    time.sleep(62)
    log = (HOME / "console.log").read_text(errors="replace")
    check("la bataille est annoncée à une heure", re.search(r"Bataille pour Le Croc \S+ à 21 h 00", log))
    rcon("naval bataille le-croc")
    time.sleep(20)
    flag = "execute if block 503 120 2 waterline:flag_mast[flag=red]"
    check("un défenseur au mât tient l'île", "passed" in rcon(flag))
    rcon("tp Essai 530.5 120 0.3 90 0")
    time.sleep(20)
    check("sans lui, l'île change de main", "passed" in rcon(flag.replace("red", "blue")))
    log = (HOME / "console.log").read_text(errors="replace")
    check("et tout le monde l'apprend", "Le Croc prise par Les Cendreux, perdue par Les Embruns" in log)
    rcon("tp Essai 503.5 120 0.3 0 35")
    time.sleep(1)
    check("trêve après la bataille", "Trêve" in sailor(rcon, "ile hisser"))
    rcon(f"naval scuttle {ship}")
    assault(rcon)


HOUSE = [(x, y, 14) for x in range(719, 724) for y in (120, 121, 122)]


def standing(rcon):
    """Combien de planches de la maison tiennent encore."""
    return sum("passed" in rcon.quiet(f"execute if block {x} {y} {z} minecraft:oak_planks") for x, y, z in HOUSE)


def assault(rcon):
    """La maison d'un autre : intouchable en paix, prenable en bataille, rendue si l'assaut est annulé."""
    rcon("forceload add 700 -130 820 40")
    time.sleep(3)
    rcon("fill 714 119 0 728 119 20 minecraft:stone")
    rcon("execute positioned 720 120 2 run naval ile la-dent La Dent")
    rcon("fill 719 120 14 723 122 14 minecraft:oak_planks")
    rcon("setblock 721 120 15 minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",Count:7b}]}")
    rcon("setblock 720 121 13 minecraft:wall_torch[facing=north]")
    rcon("tp Rival 720.5 120 0.5")
    time.sleep(2)
    check("les Cendreux tiennent La Dent", "flotte" in rival(rcon, "ile hisser"))
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    rcon("tp Essai 721.5 120 11.5 0 10")
    time.sleep(5)
    click("1")
    click("1")
    picture("22-maison-protegee")
    check("en paix, on ne casse rien chez les autres", standing(rcon) == 15, standing(rcon))
    rcon("tp Essai 721.5 120 18.0 180 35")
    time.sleep(2)
    click()
    check("ni n'ouvre leurs coffres", "7b" in rcon("data get block 721 120 15 Items"))
    picture("23-coffre-ferme")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    time.sleep(1)
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    blast = "summon minecraft:tnt 721.5 120 12.5 {Fuse:1}"
    rcon(blast)
    time.sleep(2)
    check("une explosion non plus", standing(rcon) == 15, standing(rcon))
    # Un bloc hors des eaux de l'île, un bloc dedans : la limite est là, pas au bord d'un tronçon.
    rcon("setblock 820 120 2 minecraft:oak_planks")
    rcon("setblock 819 120 2 minecraft:oak_planks")
    for x in (819, 820):
        rcon(f"summon minecraft:tnt {x}.5 121 2.5 {{Fuse:1}}")
    time.sleep(2)
    check("la limite passe entre deux blocs", "passed" in rcon("execute if block 819 120 2 minecraft:oak_planks")
          and "passed" not in rcon("execute if block 820 120 2 minecraft:oak_planks"))

    rcon("setblock 780 119 0 minecraft:stone")
    rcon("tp Essai 780.5 120 0.5 180 30")
    time.sleep(3)
    ship = re.search(r"navire gréé (\d+)", sailor(rcon, "naval testhull rigged")).group(1)
    time.sleep(8)
    rcon("tp Essai 721.5 120 1.5 0 10")
    time.sleep(1)
    check("l'assaut est lancé", "Blocus commencé" in sailor(rcon, "ile hisser"))
    rcon("naval bataille la-dent")
    rcon("tp Essai 721.5 120 11.5 0 10")
    time.sleep(4)
    sailor(rcon, "naval fire 719.5 120.5 -10 719.5 120.4 14 2")
    time.sleep(3)
    shelled = standing(rcon)
    check("en bataille, le canon ouvre la maison", shelled < 15, shelled)
    click("1")
    axed = standing(rcon)
    check("et la main aussi", axed == shelled - 1, axed)
    rcon(blast)
    time.sleep(2)
    ruined = standing(rcon)
    check("l'explosion fait le reste", ruined < axed and "passed" not in rcon(
        "execute if block 720 121 13 minecraft:wall_torch"), ruined)
    # On ouvre, on vide, puis on détruit : c'est le coffre plein qui doit revenir.
    rcon("tp Essai 721.5 120 18.0 180 35")
    time.sleep(2)
    click()
    picture("24-coffre-pille")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    rcon("item replace block 721 120 15 container.0 with minecraft:air")
    rcon(blast.replace("12.5", "16.5"))
    time.sleep(2)
    check("le coffre est vidé et détruit", "passed" not in rcon("execute if block 721 120 15 minecraft:chest"))
    picture("24-maison-en-ruine")
    rcon("tp Rival 700.5 125 30.5")
    rcon("tp Essai 721.5 120 1.5 0 10")
    time.sleep(20)
    flag = "execute if block 720 120 2 waterline:flag_mast[flag={}]"
    check("l'île est prise", "passed" in rcon(flag.format("red")))

    print(rcon("execute positioned 721 120 10 run naval restaurer"))
    rcon("tp Essai 721.5 120 9.5 0 10")
    answer = rcon("naval restaurer assaut la-dent")
    check("l'assaut est annulé", "bloc(s) remis" in answer, answer)
    whole = lambda: (standing(rcon) == 15 and "7b" in rcon("data get block 721 120 15 Items")
                     and "passed" in rcon("execute if block 720 121 13 minecraft:wall_torch"))
    check("la maison, la torche et le coffre plein sont revenus", whole())
    check("l'île aussi", "passed" in rcon(flag.format("blue")))
    time.sleep(2)
    picture("25-maison-rendue")
    check("le navire de l'assaillant n'a pas bougé", "gîte" in rcon(f"naval debug {ship}"))
    rcon("naval restaurer defaire la-dent")
    check("on peut défaire", standing(rcon) == ruined, standing(rcon))
    rcon("execute positioned 721 120 10 run naval restaurer defaire")
    check("et refaire", whole())
    rcon("kill @e[type=minecraft:item]")
    rcon(f"naval scuttle {ship}")


def trial(rcon):
    for x in (0, 100, 200, 300, 400, 500):
        rcon(f"forceload add {x - 40} -130 {x + 40} 10")
    time.sleep(5)
    if BATTLE:
        battle(rcon)
        return
    if RANK_ONLY:
        sys.modules["essai_serveur"] = sys.modules[__name__]  # une seule liste d'échecs
        import essai_rang
        essai_rang.trial(rcon)
        return
    chosen = PORTS_ONLY or GUNS_ONLY or ISLES_ONLY or HELM_ONLY
    if PORTS_ONLY or not chosen:
        ports(rcon)
        harbour(rcon)
    if GUNS_ONLY or not chosen:
        gunnery(rcon)
    if ISLES_ONLY or not chosen:
        isles(rcon)
    if PLAYER and (HELM_ONLY or not chosen):
        helm(rcon)
    if chosen:
        return
    flotation(rcon)
    if PLAYER:
        steering(rcon)
    disassembly(rcon)


def chest_contents(rcon):
    """Cherche le coffre dans la coque : le mouvement du navire décale sa place d'un bloc ou deux."""
    for x in range(194, 207):
        for y in range(113, 121):
            for z in range(-22, -2):
                if "passed" in rcon.quiet(f"execute if block {x} {y} {z} minecraft:chest"):
                    return rcon(f"data get block {x} {y} {z} Items")
    return "coffre introuvable"


def open_client(name="Essai"):
    """Lance le client de développement, qui rejoint le serveur tout seul."""
    run = ROOT / ("forge/run" if name == "Essai" else f"forge/run-{name.lower()}")
    run.mkdir(exist_ok=True)
    (run / "options.txt").write_text(
        "onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\n"
        f"tutorialStep:none\nrenderDistance:{os.environ.get('VUE', '8')}\nmaxFps:30\ngraphicsMode:{os.environ.get('GRAPHISMES', '0')}\n"
        f"guiScale:{os.environ.get('ECHELLE', '2')}\nfov:{(int(os.environ.get('CHAMP', '70')) - 70) / 40}\n")
    if name == "Essai":  # ce que laisse le launcher à un joueur connecté à Discord
        (run / "waterline-passe").write_text(f"127.0.0.1:25565\n{PASS}\n")
    return subprocess.Popen(
        ["./gradlew", ":forge:runClient", "-Prejoindre=127.0.0.1:25565",
         f"-Pmarin={name}"] + ([f"-PmodsEssai={MODS}"] if MODS else []), cwd=ROOT,
        stdout=open(HOME / f"client-{name}.log", "w"), stderr=subprocess.STDOUT, start_new_session=True)


def join(rcon, name="Essai"):
    """Lance un client et attend qu'il soit en jeu."""
    run = ROOT / ("forge/run" if name == "Essai" else f"forge/run-{name.lower()}")
    client = open_client(name)
    for _ in range(420):
        # Son rang et son équipage s'écrivent autour de son nom.
        if re.search(rf"\b{name}\b.* joined the game", (HOME / "console.log").read_text(errors="replace")):
            break
        if client.poll() is not None:
            break
        time.sleep(1)
    else:
        print("le client n'a pas rejoint à temps")
    if name not in rcon("list"):
        picture("0-client")
        print("\n".join((HOME / f"client-{name}.log").read_text(errors="replace").splitlines()[-60:]))
        sys.exit("le client n'a pas rejoint le serveur")
    rcon(f"gamemode creative {name}")
    rcon("time set noon")
    time.sleep(15)
    # La dernière fenêtre ouverte : avec deux clients, l'autre garderait la souris.
    subprocess.run("xdotool windowfocus $(xdotool search --name Minecraft | tail -1)", shell=True, check=False)
    if name == "Essai":
        check("le laissez-passer du launcher part au serveur, une fois",
              Harbour.passes[-1:] == [{"uuid": offline_id(name), "nom": name, "passe": PASS}]
              and not (run / "waterline-passe").exists())
    return client


def start():
    """Démarre le serveur et rend la main quand il répond."""
    server = subprocess.Popen(["bash", "run.sh", "nogui"], cwd=HOME, stdout=open(HOME / "console.log", "w"),
                              stderr=subprocess.STDOUT, stdin=subprocess.PIPE, text=True)
    for _ in range(300):
        if server.poll() is not None or "Done (" in (HOME / "console.log").read_text(errors="replace"):
            break
        time.sleep(1)
    if server.poll() is not None:
        sys.exit("le serveur s'est arrêté au démarrage")
    time.sleep(2)
    return server


def shrink_box(ship):
    """Donne au navire, dans la sauvegarde, la boîte d'un seul bloc vue sur un vrai serveur."""
    path = HOME / "world/data/vs_ship_data.dat"
    raw = gzip.decompress(path.read_bytes())
    box = re.compile(rb'("id":%s,"name".*?"shipAABB":)(\{"minX":(-?\d+),"minY":(-?\d+),"minZ":(-?\d+),.*?\})'
                     % ship.encode(), re.S)

    def one_block(found):
        x, y, z = (int(v) for v in found.groups()[2:])
        small = json.dumps({"minX": x, "minY": y, "minZ": z, "maxX": x + 1, "maxY": y + 1, "maxZ": z + 1})
        # Des espaces gardent la longueur, que le fichier annonce en tête.
        return found[1] + small.replace(" ", "").encode().ljust(len(found[2]))

    changed, count = box.subn(one_block, raw)
    path.write_bytes(gzip.compress(changed))
    return count == 1 and len(changed) == len(raw)


def awakening(rcon, restart):
    """Un navire sauvegardé avec une boîte fausse se réveille à flot, et garde l'eau de ses cales."""
    whole = launch(rcon, 0, 0)
    leaking = launch(rcon, 100, 0)
    hole = re.search(r"brèche ouverte en \((-?\d+),(-?\d+),(-?\d+)\)", rcon(f"naval breach {leaking}"))
    time.sleep(20)
    rcon(f"setblock {' '.join(hole.groups())} minecraft:oak_planks")
    time.sleep(3)
    before = hold_water(rcon(f"naval debug {leaking}"))
    check("la cale a pris l'eau avant l'arrêt", before > 2, f"{before} m³")
    rcon = restart(lambda: check("la boîte est faussée", shrink_box(whole)))
    for ship, x in ((whole, 0), (leaking, 100)):
        rcon(f"tp Essai {x}.5 120 0.5 180 30")
        time.sleep(12)
        debug = rcon(f"naval debug {ship}")
        heel = number(r"gîte ([\d.,]+)", debug)
        check(f"le navire {ship} se réveille avec ses deux cales", debug.count("— 70 m³") == 2)
        check("il flotte droit", "force(s)" in debug and heel is not None and heel < 12, f"{heel}°")
    after = hold_water(rcon(f"naval debug {leaking}"))
    check("il a gardé son eau", abs(after - before) < 0.5, f"{before} puis {after} m³")
    check("aucun naufrage", "naufrage" not in (HOME / "console.log").read_text(errors="replace"))


def main():
    install()
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), Harbour).serve_forever,
                     daemon=True).start()
    clients = []
    server = None
    try:
        if WAKE_ONLY:  # sans pompes du bord : elles videraient l'eau dont on veut voir si elle survit à l'arrêt
            settings = HOME / "world/serverconfig/waterline-navires.toml"
            settings.parent.mkdir(parents=True, exist_ok=True)
            settings.write_text("[navires]\nsecondesPourViderUneCale = 0\n")
        server = start()
        rcon = Rcon()
        if WAKE_ONLY:
            for x in (0, 100):
                rcon(f"forceload add {x - 40} -130 {x + 40} 10")
            clients.append(join(rcon))

            def restart(meanwhile):
                nonlocal server
                os.killpg(clients.pop().pid, signal.SIGTERM)
                server.communicate("stop\n", timeout=90)
                meanwhile()
                server = start()
                again = Rcon()
                clients.append(join(again))
                return again

            awakening(rcon, restart)
        else:
            asleep(rcon)
        if PLAYER and not WAKE_ONLY:
            if BATTLE or PANEL:
                clients.append(join(rcon, "Rival"))
            clients.append(join(rcon))
            if PANEL:
                sys.modules["essai_serveur"] = sys.modules[__name__]  # lancé en direct, ce module s'appelle __main__
                import essai_panel
                essai_panel.trial(rcon)
            elif NOTICES:
                sys.modules["essai_serveur"] = sys.modules[__name__]
                import essai_annonces
                essai_annonces.trial(rcon)
            else:
                (team if TEAM_ONLY else trial)(rcon)
        check("le serveur tourne toujours", server.poll() is None)
    finally:
        for client in clients:
            os.killpg(client.pid, signal.SIGTERM)
        if server and server.poll() is None:
            server.communicate("stop\n", timeout=90)
        text = (HOME / "console.log").read_text(errors="replace")
        errors = [l for l in text.splitlines() if "ERROR" in l or "aterline" in l and "xception" in l]
        print("\n".join(["--- erreurs du journal"] + errors[-30:] + ["--- fin du journal"]
                        + text.splitlines()[-25:]))
    print(f"{len(failures)} échec(s)" + "".join(f"\n - {f}" for f in failures))
    sys.exit(bool(failures))


if __name__ == "__main__":
    main()
