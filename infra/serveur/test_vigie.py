"""python3 -m unittest discover infra/serveur. Avec restic installé, la sauvegarde est essayée pour de vrai."""
import contextlib, io, json, pathlib, shutil, socketserver, sqlite3, struct, tempfile, threading, unittest
from unittest import mock

import vigie


class Jeu(socketserver.ThreadingTCPServer):
    """Un serveur qui ne sait que répondre par RCON."""
    allow_reuse_address = daemon_threads = True

    def __init__(self):
        super().__init__(("127.0.0.1", 0), Poignee)
        self.ordres, self.sourd = [], False
        threading.Thread(target=self.serve_forever, daemon=True).start()


class Poignee(socketserver.StreamRequestHandler):
    def handle(self):
        while taille := self.rfile.read(4):
            lu = self.rfile.read(struct.unpack("<i", taille)[0])
            numero, genre = struct.unpack("<ii", lu[:8])
            texte = lu[8:-2].decode()
            if genre == 3:
                numero, dit = (numero if texte == "mot" else -1), ""
            else:
                if self.server.sourd:
                    return
                self.server.ordres.append(texte)
                dit = {"list": "There are 0 of a max of 20 players online: ",
                       "save-all flush": "Saving the game (this may take a moment!)Saved the game"}.get(texte, "")
            corps = struct.pack("<ii", numero, 0) + dit.encode() + b"\0\0"
            self.wfile.write(struct.pack("<i", len(corps)) + corps)


class Vigie(unittest.TestCase):
    def setUp(self):
        self.jeu = Jeu()
        self.addCleanup(self.jeu.server_close)
        self.addCleanup(self.jeu.shutdown)
        temporaire = tempfile.TemporaryDirectory()
        self.addCleanup(temporaire.cleanup)
        self.ici = pathlib.Path(temporaire.name)
        self.racine = self.ici / "serveur"
        (self.racine / "world").mkdir(parents=True)
        (self.racine / "world/level.dat").write_text("monde")
        self.regler("mot")
        (self.ici / "cle").write_text("secret")
        (self.ici / "depot").mkdir()
        self.r = {**vigie.DEFAUTS, "RACINE": str(self.racine), "DEPOT": str(self.ici / "depot"), "CLE": str(self.ici / "cle"),
                  "MEMOIRE": str(self.ici / "memoire"), "MESURES": str(self.ici / "mesures"), "LIBRE_MINI_GO": "0"}
        self.etat = {"ActiveState": "active", "NRestarts": "0", "ActiveEnterTimestampMonotonic": "0"}
        self.systemctl = []
        for cible, par in (("service", lambda r: self.etat), ("rapporter", lambda r: None), ("java", lambda s: None)):
            self.remplacer(vigie, cible, par)
        self.vrai_lancement = vigie.subprocess.run
        self.remplacer(vigie.subprocess, "run", self.lancer)
        self.sortie = io.StringIO()
        capte = contextlib.redirect_stdout(self.sortie)
        capte.__enter__()
        self.addCleanup(capte.__exit__, None, None, None)

    def remplacer(self, quoi, nom, par):
        m = mock.patch.object(quoi, nom, par)
        m.start()
        self.addCleanup(m.stop)

    def regler(self, mot):
        (self.racine / "server.properties").write_text(
            f"enable-rcon=true\nrcon.port={self.jeu.server_address[1]}\nrcon.password={mot}\n")

    def lancer(self, commande, **options):
        if commande[0] == "systemctl":
            return self.systemctl.append(commande[1:])
        return self.vrai_lancement(commande, **options)

    def tours(self, combien, debut=1_000_000, monotone=10_000):
        for i in range(combien):
            vigie.veiller(self.r, debut + 60 * i, monotone + 60 * i)

    def test_un_jeu_sourd_est_relance_au_troisieme_tour(self):
        self.jeu.sourd = True
        self.tours(2)
        self.assertEqual(self.systemctl, [])
        self.tours(1, 1_000_120)
        self.assertEqual(self.systemctl, [["restart", "--no-block", "waterline-server"]])
        self.assertEqual(vigie.se_souvenir(self.r)["relance"]["raison"], "le jeu ne répondait plus")

    def test_pas_de_relances_sans_fin(self):
        self.jeu.sourd = True
        self.tours(60)
        self.assertEqual(len(self.systemctl), 3)

    def test_ni_un_demarrage_ni_un_arret_voulu_ni_un_a_coup(self):
        self.jeu.sourd = True
        self.tours(4, monotone=60)
        self.etat["ActiveState"] = "inactive"
        self.tours(10)
        self.etat["ActiveState"] = "active"
        for _ in range(5):
            self.jeu.sourd = True
            self.tours(2)
            self.jeu.sourd = False
            self.tours(1)
        self.assertEqual(self.systemctl, [])

    def test_une_relance_de_systemd_se_raconte_une_fois(self):
        self.tours(1)
        self.etat["NRestarts"] = "1"
        self.tours(1, 2_000_000)
        self.tours(1, 3_000_000)
        self.assertEqual(vigie.se_souvenir(self.r)["relance"], {"quand": 2_000_000, "raison": "le jeu s'était arrêté"})

    def test_mauvais_mot_de_passe(self):
        self.regler("autre")
        with self.assertRaisesRegex(vigie.Souci, "mot de passe"):
            vigie.Rcon(self.racine)

    def test_une_sauvegarde_ratee_rend_la_main_au_jeu_et_se_note(self):
        with mock.patch.object(vigie, "copier_bases", side_effect=vigie.Souci("disque fatigué")), \
                mock.patch.object(vigie, "restic"), self.assertRaises(vigie.Souci):
            vigie.sauver(self.r)
        self.assertEqual(self.jeu.ordres, ["save-off", "save-all flush", "save-on"])
        self.assertEqual(vigie.se_souvenir(self.r)["sauvegarde"], {"reussie": None, "erreur": "disque fatigué"})

    @unittest.skipUnless(shutil.which("restic"), "restic n'est pas installé")
    def test_sauver_copier_ailleurs_et_rendre(self):
        vigie.restic(self.r, "init")
        base = sqlite3.connect(self.racine / "journal.db")
        self.addCleanup(base.close)
        base.executescript("PRAGMA journal_mode=WAL; CREATE TABLE t (n); INSERT INTO t VALUES (42);")
        (self.racine / "backup").mkdir()
        (self.racine / "backup/vieux").write_text("x")
        self.r["AILLEURS"] = str(self.ici / "ailleurs")
        vigie.sauver(self.r, "avant-la-mise-a-jour")
        for ailleurs in (False, True):
            rendu = vigie.restaurer(self.r, "latest", self.ici / f"rendu-{ailleurs}", ailleurs)
            self.assertEqual((rendu / "world/level.dat").read_text(), "monde")
            self.assertFalse((rendu / "backup").exists())
            lue = sqlite3.connect(rendu / "journal.db")
            self.assertEqual(lue.execute("SELECT n FROM t").fetchall(), [(42,)])
            lue.close()
        with self.assertRaises(vigie.Souci):
            vigie.restaurer(self.r, "latest", self.racine / "dedans")

        with vigie.memoire(self.r) as etat:
            etat["ailleurs"]["reussie"] = 0
        self.r["PLAFOND_GO"] = "0"
        with self.assertRaisesRegex(vigie.Souci, "rien n'est parti"):
            vigie.sauver(self.r)
        fiche = vigie.fiche(self.r)
        self.assertIsNone(fiche["sauvegarde"]["erreur"])
        self.assertIn("rien n'est parti", fiche["ailleurs"]["erreur"])

    def test_lire_la_cadence(self):
        self.assertEqual(vigie.lire_tps("Dim a: Mean tick time: 9.0 ms. Mean TPS: 20.000\nOverall: Mean tick time: 0.706 ms. Mean TPS: 19.5"), (0.706, 19.5))
        self.assertEqual(vigie.lire_tps(""), (None, None))

    def bilan(self, paliers):
        fichier = self.ici / "m.csv"
        lignes = [",".join(vigie.COLONNES)] + [f"0,{n},4,{ms},20,1.5,3000,{n * 40},5" for n, ms, combien in paliers for _ in range(combien)]
        fichier.write_text("\n".join(lignes))
        return vigie.bilan(fichier)

    def test_le_bilan_estime_seulement_avec_assez_de_paliers(self):
        dit = self.bilan([(0, 5, 20), (2, 10, 20), (4, 15, 20)])
        self.assertIn("| 4 | 20 | 4 | 15,0 ms | 15,0 ms | 1,5 | 3,0 Go | 40 ko/s |", dit)
        self.assertIn("environ 14 joueurs", dit)
        self.assertIn("Pas assez de paliers", self.bilan([(0, 5, 20), (2, 10, 20), (4, 60, 3)]))
        self.assertIn("n'a pas suivi", self.bilan([(4, 60, 20)]))


if __name__ == "__main__":
    unittest.main()
