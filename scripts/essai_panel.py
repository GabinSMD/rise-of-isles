"""Le panel de l'équipe, joué par deux vrais clients : l'un a le rang, l'autre subit. Lancé par essai_serveur.py --panel."""
import re, subprocess, time

import essai_serveur as essai
from essai_serveur import HOME, Harbour, check, offline_id

LEFT, TOP = 640 - 316, 360 - 220  # l'écran fait 316 sur 220, au milieu d'une fenêtre de 1280 sur 720, à l'échelle 2


def log(name="console"):
    return (HOME / f"{name}.log").read_text(errors="replace")


def window(name):
    """La fenêtre de ce joueur : son client porte son nom dans sa ligne de commande."""
    for found in subprocess.run("xdotool search --name Minecraft", shell=True, capture_output=True, text=True).stdout.split():
        pid = subprocess.run(["xdotool", "getwindowpid", found], capture_output=True, text=True).stdout.strip()
        if pid and name in open(f"/proc/{pid}/cmdline").read():
            return found


class Hand:
    """La souris et le clavier d'un joueur."""

    def __init__(self, name):
        self.window = window(name)
        subprocess.run(["xdotool", "windowmove", self.window, "0", "0", "windowsize", self.window, "1280", "720"], check=False)
        time.sleep(2)

    def focus(self):
        subprocess.run(["xdotool", "windowraise", self.window, "windowfocus", self.window], check=False)
        time.sleep(.5)

    def press(self, x, y, wait=1.2):
        """Un clic gauche, en coordonnées de l'écran du panel."""
        subprocess.run(["xdotool", "mousemove", "--window", self.window, str(LEFT + 2 * x), str(TOP + 2 * y), "sleep", ".2",
                        "mousedown", "1", "sleep", ".1", "mouseup", "1"], check=False)
        time.sleep(wait)

    def key(self, *keys):
        subprocess.run(["xdotool", "key", *keys], check=False)
        time.sleep(1)

    def type(self, text):
        subprocess.run(["xdotool", "type", "--delay", "40", text], check=False)
        time.sleep(.6)

    def command(self, text):
        self.key("t")
        self.type(text)
        self.key("Return")


def rank(rcon, name):
    Harbour.team = [{"uuid": offline_id("Essai"), "rang": name}] if name else []
    time.sleep(22)


def mode(rcon, who):
    return essai.number(r"data: (\d)", rcon.quiet(f"data get entity {who} playerGameType"))


def place(rcon, who):
    return [round(float(v)) for v in re.findall(r"(-?[\d.]+)d", rcon.quiet(f"data get entity {who} Pos"))]


def trial(rcon):
    rcon("gamemode survival Essai")
    rcon("gamemode survival Rival")
    rcon("tp Rival 30 -60 30")
    rcon("tp Essai 0 -60 0")
    essai_, rival = Hand("Essai"), Hand("Rival")
    rival.focus()
    rival.command("/panel")
    rival.command("/signaler Essai il triche")
    check("un simple joueur n'ouvre rien", "Unknown or incomplete command" in log("client-Rival"))
    essai_.focus()
    essai_.command("/signaler Rival il insulte tout le monde au port")

    rank(rcon, "moderateur")
    essai_.focus()
    essai_.key("k")
    essai.picture("panel-1-moderateur")
    # Rival est le second de la liste, par ordre alphabétique.
    essai_.press(50, 28 + 29 + 14 + 7)
    essai.picture("panel-2-fiche")
    essai_.press(110 + 10 + 63 + 30, 28 + 64 + 18 + 7)  # Muet
    essai_.type("insultes")
    essai.picture("panel-3-muet")
    essai_.press(110 + 100, 28 + 94 + 13)
    essai.picture("panel-4-fiche-muet")
    rival.focus()
    rival.command("chut")
    check("un bouton rend muet", "<Rival> chut" not in log())
    essai_.focus()

    # Observer : sa place, puis retour.
    before = place(rcon, "Essai")
    essai_.press(110 + 10 + 126 + 30, 28 + 64 + 7, 3)
    check("il observe en spectateur, près du joueur", mode(rcon, "Essai") == 3 and place(rcon, "Essai")[0] > 25,
          place(rcon, "Essai"))
    rival.focus()
    rival.command("/list")
    said = log("client-Rival").rsplit("There are", 1)[-1][:80]
    check("/list ne le nomme plus", "1 of a max" in said and "Essai" not in said, said)
    subprocess.run(["xdotool", "keydown", "Tab"], check=False)
    time.sleep(1)
    essai.picture("panel-5-vu-par-le-joueur")
    subprocess.run(["xdotool", "keyup", "Tab"], check=False)
    time.sleep(11)
    check("le site ne le montre plus", [p["nom"] for p in Harbour.reports[-1]["serveur"]["joueurs"]] == ["Rival"])
    essai_.focus()
    essai_.key("k")
    essai.picture("panel-6-observe")
    essai_.press(280, 28 + 172 + 10, 3)
    check("il retrouve sa place et son mode", mode(rcon, "Essai") == 0 and place(rcon, "Essai") == before,
          place(rcon, "Essai"))
    rival.focus()
    rival.command("/list")
    check("on le revoit", "2 of a max" in log("client-Rival").rsplit("There are", 1)[-1][:80])

    essai_.focus()
    tabs(essai_, 1, 3)
    essai.picture("panel-7-signalements")
    # À voir sur l'image : un seul signalement, celui qui vise Essai ne lui est pas montré.
    essai_.press(316 - 31, 28 + 13 + 7)
    tabs(essai_, 2, 3)
    essai.picture("panel-8-registre")

    rank(rcon, "admin")
    essai_.focus()
    essai_.key("Escape")
    essai_.key("k")
    tabs(essai_, 2, 5)
    essai.picture("panel-9-serveur")
    essai_.press(10 + 74 + 17, 28 + 105 + 7)
    essai_.press(66 + 26, 28 + 123 + 7)
    check("un admin fait venir l'orage et la nuit", 13_000 <= essai.number(r"(\d+)", rcon("time query daytime")) < 14_000)
    essai_.press(200, 28 + 23 + 8)
    essai_.type("Blocus ce soir")
    essai_.press(200, 28 + 43 + 10)
    check("il annonce", "Blocus ce soir" in log("client-Rival"))
    tabs(essai_, 3, 5)
    essai_.press(316 - 18, 28 + 9 + 19 + 7)
    settings = (HOME / "world/serverconfig/waterline-mer.toml").read_text()
    check("il change un réglage, dans son fichier", "minutesEntreDeuxMin = 6" in settings)
    essai_.press(316 - 38, 28 + 9 + 7)
    check("et coupe les événements de mer",
          "actifs = false" in (HOME / "world/serverconfig/waterline-mer.toml").read_text())
    essai.picture("panel-10-reglages")
    tabs(essai_, 4, 5)
    essai.picture("panel-11-registre-admin")
    time.sleep(11)
    kinds = [a["genre"] for a in Harbour.told("actions")]
    check("le site reçoit toutes ces actions, une fois", kinds == ["muet", "observer", "regler", "meteo", "heure", "annonce",
                                                                "reglage", "reglage"], kinds)

    # Un écran resté ouvert sur les réglages, un rang perdu entre-temps : le bouton part, le serveur le refuse.
    tabs(essai_, 3, 5)
    rank(rcon, "moderateur")
    essai_.press(316 - 18, 28 + 9 + 19 + 7)
    essai.picture("panel-13-refus")
    check("sans le rang, le serveur refuse le bouton d'un admin", "SET refusé à Essai" in log()
          and "minutesEntreDeuxMin = 6" in (HOME / "world/serverconfig/waterline-mer.toml").read_text())
    tabs(essai_, 2, 3)

    Harbour.orders += [{"id": 9, "genre": "parole", "joueur": "Rival", "par": "Anne"}]
    time.sleep(22)
    essai_.press(316 - 60, 28 + 80)
    essai.picture("panel-12-registre-avec-le-site")
    check("un ordre du site ne lui revient pas en action", "parole" not in [a["genre"] for a in Harbour.told("actions")])


# Le milieu de chaque onglet, mesuré sur les captures : la rangée est centrée et dépend des noms.
TABS = {3: (90, 157, 225), 5: (38, 105, 172, 224, 277)}


def tabs(hand, index, shown):
    hand.press(TABS[shown][index], 10)
