"""Les coffres de bord, avec deux vrais clients. Lancé par essai_monde.py --coffres.

Deux marins d'un même équipage posent leurs coffres, s'en servent, puis l'un trahit et force la serrure. Le navire est
enfin coulé, et l'on vérifie ce qui est perdu et ce qui suit son maître.
"""
import re, subprocess, time

import essai_mer
import essai_serveur as essai
from essai_chantier import window as size
from essai_marins import aboard, key, yard
from essai_serveur import check

WINDOWS = {}
FRONT = []


def newest():
    return subprocess.run("xdotool search --name Minecraft | tail -1", shell=True, capture_output=True, text=True).stdout.strip()


def to(who):
    """Le clavier et la souris passent à ce joueur."""
    FRONT[:] = [WINDOWS[who]]
    subprocess.run(["xdotool", "windowraise", WINDOWS[who], "windowfocus", WINDOWS[who]], check=False)
    time.sleep(.5)
    wide, high = size()
    subprocess.run(["xdotool", "mousemove", "--window", WINDOWS[who], str(wide // 2), str(high // 2)], check=False)
    time.sleep(.5)


class Deck:
    """Le pont du navire d'essai, dans les cases de son plan : la barre est en (4, 4, 10)."""

    def __init__(self, rcon, ship, pilot):
        self.rcon, self.pilot = rcon, pilot
        self.hull = yard(rcon, ship)

    def spot(self, x, z, y=4):
        return tuple(a + b for a, b in zip(self.hull, (x, y, z)))

    def holds(self, x, z, block):
        return "passed" in self.rcon.quiet("execute if block {} {} {} {}".format(*self.spot(x, z), block))

    def face(self, who, x, z, up=0., back=2.2):
        """Debout sur le pont au sud de la case, le regard dessus."""
        self.pilot.read()
        part = (x - 4, up, z - 6)
        feet, eye = self.pilot.at((part[0], 0, part[2]), 0, .1, back), self.pilot.at(part)
        self.rcon.quiet("execute as {} anchored eyes run tp @s {:.2f} {:.2f} {:.2f} facing {:.2f} {:.2f} {:.2f}".format(
            who, *feet, *eye))
        time.sleep(1)

    def put(self, who, item, x, z):
        self.rcon.quiet(f"item replace entity {who} weapon.mainhand with {item} 1")
        self.face(who, x, z)
        essai.click()
        time.sleep(.5)

    def use(self, who, x, z):
        self.rcon.quiet(f"item replace entity {who} weapon.mainhand with minecraft:air")
        self.face(who, x, z, .5)
        essai.click()
        time.sleep(1)


def slot(rows, index):
    """Majuscule et clic gauche sur une case : d'abord celles du coffre, puis le sac, puis la ceinture."""
    wide, high = size()
    left, tall = (wide // 2 - 176) // 2, 114 + 18 * rows
    top = (high // 2 - tall) // 2
    line, column = divmod(index, 9)
    y = top + 17 + 18 * line if line < rows else top + tall - 83 + 18 * (line - rows) + 4 * (line - rows == 3)
    spot = str(2 * (left + 16 + 18 * column)), str(2 * (y + 8))
    subprocess.run(["xdotool", "mousemove", "--window", FRONT[0], *spot, "sleep", ".3", "keydown", "shift",
                    "sleep", ".1", "click", "1", "sleep", ".2", "keyup", "shift"], check=False)
    time.sleep(.7)


BELT = 27  # la première case de la ceinture, après le sac


def crewed(rcon, deck):
    """Qui pose quoi, et combien."""
    check("le capitaine pose un coffre d'équipage", placed(deck, "Essai", "crew_chest", 2, 3))
    essai.picture("coffres-1-pose")
    check("et un second", placed(deck, "Essai", "crew_chest", 4, 2))
    check("pas un troisième sur un petit navire", not placed(deck, "Essai", "crew_chest", 6, 3))
    essai.picture("coffres-2-plus-de-place")
    check("il pose le sien", placed(deck, "Essai", "locker", 2, 8))
    check("et n'en a qu'un", not placed(deck, "Essai", "locker", 6, 3))
    essai.sailor(rcon, "equipage")
    time.sleep(1.5)
    essai.picture("coffres-3-roles")
    key("Escape")
    deck.face("Essai", 2, 8)  # sa tête boucherait la vue de l'autre
    to("Rival")
    rcon.quiet("setblock {} {} {} minecraft:air".format(*deck.spot(4, 2)))
    check("un matelot ne pose pas de coffre d'équipage", not placed(deck, "Rival", "crew_chest", 4, 2))
    check("mais il pose le sien", placed(deck, "Rival", "locker", 6, 3))
    check("le capitaine le nomme quartier-maître", "quartier-maître" in essai.sailor(rcon, "equipage nommer Rival"))
    check("il peut alors en poser un", placed(deck, "Rival", "crew_chest", 4, 2))


def placed(deck, who, block, x, z):
    deck.put(who, f"waterline:{block}", x, z)
    for _ in range(6):  # un serveur chargé répond parfois plus tard
        if deck.holds(x, z, f"waterline:{block}"):
            return True
        time.sleep(.5)
    essai.picture(f"coffres-refus-{who}-{x}-{z}")
    return False


def stowed(rcon, deck):
    """Ranger et reprendre, à la souris."""
    to("Essai")
    rcon.quiet("clear Essai")
    for n, item in enumerate(("gold_ingot 10", "diamond 3")):
        rcon.quiet(f"item replace entity Essai hotbar.{n + 1} with minecraft:{item}")
    rcon.quiet("item replace entity Essai hotbar.3 with waterline:crate 2")
    deck.use("Essai", 2, 3)
    check("le couvercle se lève", deck.holds(2, 3, "waterline:crew_chest[open=true]"))
    slot(6, 54 + BELT + 1)
    slot(6, 54 + BELT + 3)
    essai.picture("coffres-4-equipage-ouvert")
    key("Escape")
    time.sleep(1)
    check("et se rabat", deck.holds(2, 3, "waterline:crew_chest[open=false]"))
    inside = rcon.quiet("data get block {} {} {} Items".format(*deck.spot(2, 3)))
    check("l'or est dans le coffre d'équipage", "gold_ingot" in inside and "10b" in inside, inside)
    check("les caisses restent dehors", "crate" not in inside and essai.held(rcon, "waterline:crate") == 2, inside)
    deck.use("Essai", 2, 8)
    slot(3, 27 + BELT + 2)
    essai.picture("coffres-5-marin-ouvert")
    key("Escape")
    check("les diamants sont dans son coffre", essai.held(rcon, "minecraft:diamond") == 0)
    to("Rival")
    deck.use("Rival", 2, 8)
    time.sleep(1)
    check("personne d'autre ne l'ouvre", deck.holds(2, 8, "waterline:locker[open=false]"))
    essai.picture("coffres-6-pas-le-votre")


def robbed(rcon, deck):
    """Passé à l'ennemi, il doit forcer la serrure, et rester devant."""
    essai.rival(rcon, "equipage quitter")
    time.sleep(1)
    rcon.quiet("clear Rival")
    rcon("gamemode survival Rival")
    deck.face("Rival", 2, 3, .5)
    subprocess.run(["xdotool", "mousedown", "1", "sleep", "6", "mouseup", "1"], check=False)
    check("un étranger ne casse pas le coffre", deck.holds(2, 3, "waterline:crew_chest"))
    deck.use("Rival", 2, 3)
    time.sleep(3)
    essai.picture("coffres-7-serrure")
    check("la serrure tient encore", deck.holds(2, 3, "waterline:crew_chest[open=false]"))
    said = (essai.ROOT / "forge/run/logs/latest.log").read_text(errors="replace")
    check("le capitaine est prévenu", "On force un coffre" in said)
    for _ in range(12):  # il se tient devant, même si le navire bouge
        deck.face("Rival", 2, 3, .5)
        if deck.holds(2, 3, "waterline:crew_chest[open=true]"):
            break
    essai.picture("coffres-7-cede")
    check("elle cède après dix secondes", deck.holds(2, 3, "waterline:crew_chest[open=true]"))
    deck.use("Rival", 2, 3)
    slot(6, 0)
    essai.picture("coffres-8-pille")
    key("Escape")
    check("et l'or change de mains", "10 matching" in rcon("clear Rival minecraft:gold_ingot 0"))
    rcon("gamemode creative Rival")


def shown(rcon, deck):
    """De près, pour juger des modèles."""
    to("Essai")
    rcon.quiet("clear Essai")
    rcon.quiet("kill @e[type=item]")
    rcon.quiet("tp Rival ~ 120 ~")
    key("F1")
    for n, (x, z, back) in enumerate(((3, 3, 2.3), (2, 8, 1.8))):
        for up, name in ((.6, "face"), (.3, "haut")):
            deck.face("Essai", x, z, up if name == "face" else -.2, back)
            essai.picture(f"coffres-9-{n}-{name}")
    key("F1")


def lost(rcon, deck, ship):
    """Le navire disparaît : ses coffres aussi, mais pas les affaires du marin."""
    rcon(f"naval scuttle {ship}")
    time.sleep(3)
    other, fresh = board(rcon, 300)
    check("sur un autre navire, il repose son coffre", placed(fresh, "Essai", "locker", 2, 8))
    rcon.quiet("clear Essai")
    fresh.use("Essai", 2, 8)
    essai.picture("coffres-10-retrouve")
    slot(3, 0)
    key("Escape")
    check("et y retrouve ses diamants", essai.held(rcon, "minecraft:diamond") == 3, essai.held(rcon, "minecraft:diamond"))


def shop(rcon):
    """Au comptoir d'un port, les deux coffres ont leur place sur l'étagère."""
    rcon("gamemode creative Essai")
    rcon("tp Essai 300.5 130 0.5 180 30")
    time.sleep(4)
    rcon("execute positioned 300 120 0 run naval testhull ports")
    rcon("give Essai waterline:doubloon 100")
    rcon("tp Essai 308.5 120 0.0 0 25")
    time.sleep(4)
    essai.click()
    time.sleep(1)
    subprocess.run(["xdotool", "mousemove", "--window", FRONT[0], "632", "402", "sleep", ".5", "click", "1"], check=False)
    time.sleep(1.5)
    essai.picture("coffres-11-comptoir")
    key("Escape")
    essai.sailor(rcon, "comptoir prendre coffre_equipage")
    essai.sailor(rcon, "comptoir prendre coffre_marin")
    check("les deux coffres s'achètent", essai.held(rcon, "waterline:crew_chest") == 1
          and essai.held(rcon, "waterline:locker") == 1 and essai.held(rcon, "waterline:doubloon") == 82)


def board(rcon, aside=0):
    import essai_monde
    x, z = essai_mer.SEA
    ship = aboard(rcon, x + aside, z)
    return ship, Deck(rcon, ship, essai_monde.Pilot(rcon, ship))


def trial(rcon):
    WINDOWS["Essai"] = newest()
    essai.sailor(rcon, "equipage fonder Les Embruns")
    rival = essai.join(rcon, "Rival")
    WINDOWS["Rival"] = newest()
    return rival, lambda: played(rcon)


def played(rcon):
    time.sleep(1)
    essai.sailor(rcon, "equipage inviter Rival")
    check("Rival rejoint l'équipage", "Bienvenue" in essai.rival(rcon, "equipage rejoindre Les Embruns"))
    to("Essai")
    ship, deck = board(rcon)
    x, _, z = re.findall(r"(-?[\d.]+)d", rcon("data get entity Essai Pos"))
    rcon(f"tp Rival {x} 70 {z}")
    time.sleep(8)
    crewed(rcon, deck)
    stowed(rcon, deck)
    shown(rcon, deck)
    to("Rival")
    robbed(rcon, deck)
    to("Essai")
    lost(rcon, deck, ship)
    shop(rcon)
