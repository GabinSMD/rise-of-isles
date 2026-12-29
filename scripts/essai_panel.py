"""Le panel de l'équipe, joué par deux vrais clients : l'un a le rang, l'autre subit. Lancé par essai_serveur.py --panel ;
la suite, dans le monde Rise of Isles, par essai_monde.py --panel."""
import os, re, signal, subprocess, time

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


def until(test, seconds):
    end = time.time() + seconds
    while True:
        found = test()  # une seule fois par tour : un test peut presser un bouton
        if found or time.time() > end:
            return found
        time.sleep(1)


def online(rcon):
    return "Rival" in rcon.quiet("list")


def at_sea(rcon, others):
    """Ce qui écarte un joueur, puis un événement : il faut un second client à relancer, et le large."""
    first, second, third = 28 + 64 + 7, 28 + 64 + 18 + 7, 28 + 64 + 36 + 7  # les trois rangées de la fiche
    confirm = (110 + 100, 28 + 94 + 13)

    def back(done):
        """Il ferme son jeu et le relance. Forge plante parfois au démarrage, avant d'ouvrir sa fenêtre : trois essais."""
        for _ in range(3):
            game = others.pop()
            if game.poll() is None:
                os.killpg(game.pid, signal.SIGTERM)
                game.wait()
            time.sleep(3)
            others.append(essai.open_client("Rival"))
            until(lambda: done() or others[0].poll() is not None, 180)
            if done():
                return True
        return False

    essai_ = Hand("Essai")
    rank(rcon, "moderateur")
    essai_.focus()
    here = place(rcon, "Essai")
    rcon(f"tp Rival {here[0] + 40} 120 {here[2]}")
    rcon("effect give Rival minecraft:slow_falling 60")
    essai_.key("k")
    essai_.press(50, 28 + 29 + 14 + 7)
    essai_.press(213, first, 2)
    there, here = place(rcon, "Rival"), place(rcon, "Essai")
    check("un bouton l'amène", max(abs(a - b) for a, b in zip(there, here)) <= 2, f"{there} près de {here}")

    essai_.press(213, third)
    essai_.type("triche")
    essai.picture("panel-14-bannir")
    essai_.press(*confirm, 3)
    check("banni, il est mis dehors", not online(rcon) and "Rival" in rcon("banlist") and "triche" in rcon("banlist"))
    check("banni, il ne rentre pas", back(lambda: "banned from this server" in log()) and not online(rcon))
    # Absent, sa fiche s'ouvre par son pseudo.
    essai_.focus()
    essai_.press(50, 28 + 16)
    essai_.type("Rival")
    essai_.key("Return")
    essai.picture("panel-15-banni")
    essai_.press(213, third, 2)
    check("gracié, il n'est plus banni", "Rival" not in rcon("banlist"))
    check("gracié, il rentre", back(lambda: online(rcon)))
    time.sleep(5)

    essai_.focus()
    essai_.press(150, third)
    essai_.type("calme-toi")
    essai_.press(*confirm, 3)
    check("un bouton l'expulse, sans le bannir", not online(rcon) and "Rival" not in rcon("banlist"))

    rank(rcon, "admin")
    rcon("gamemode spectator Essai")
    rcon("tp Essai 700 75 1100 90 0")  # le large, loin des deux ports de la graine 2017
    time.sleep(12)
    essai_.focus()
    tabs(essai_, 2, 5)

    def pirate():
        essai_.press(144 + 26, 28 + 96 + 7, 2)
        return "événement « pirate » près de Essai : lancé" in log()

    check("un bouton lance un pirate", until(pirate, 60))
    essai.picture("panel-16-pirate")
    storm, calm = (144 + 2 * 55 + 26, 28 + 96 + 7), (144 + 55 + 26, 28 + 96 + 36 + 7)
    gathered = "événement « tempete » près de Essai : lancé"
    essai_.press(*storm, 3)
    check("un bouton lève la tempête", log().count(gathered) == 1 and "Le ciel se charge" in log("client-Essai"))
    essai_.press(*storm, 3)
    check("elle ne se lève pas deux fois", log().count(gathered) == 1)
    essai_.press(*calm, 3)
    essai_.press(*storm, 3)
    check("« Calmer » la chasse : une autre peut venir", log().count(gathered) == 2)
    essai_.press(*calm, 3)
    time.sleep(11)
    # Le pirate peut venir deux fois : sa mise à l'eau fige le jeu, et le bouton est pressé encore.
    launched = len(re.findall(r"mer : événement « \w+ » près de Essai : lancé", log())) + 2  # et deux fois « Calmer »
    kinds = [a["genre"] for a in Harbour.told("actions")]
    check("le registre du site a tout reçu", kinds[:4] == ["amener", "bannir", "gracier", "expulser"]
          and kinds[4:] == ["evenement"] * launched, kinds)


# Le milieu de chaque onglet, mesuré sur les captures : la rangée est centrée et dépend des noms.
TABS = {3: (90, 157, 225), 5: (38, 105, 172, 224, 277)}


def tabs(hand, index, shown):
    hand.press(TABS[shown][index], 10)
