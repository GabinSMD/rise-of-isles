"""Le chantier naval, joué par un vrai client : on regarde, on achète, on fait construire et on prend la mer.
Lancé par essai_monde.py --chantier."""
import math, os, re, subprocess, time

import essai_serveur as essai
from essai_mer import log, until
from essai_serveur import check

# Prix du plan et d'une construction, puis où sont sur le plan la barre, l'ancre et le centre de gravité.
FLEET = {
    "yole": (10, 5, (2, 4, 8), (2, 4, 1), (2.5, 5.8)),
    "pinasse": (30, 20, (4, 5, 17), (4, 5, 5), (4.5, 11.2)),
    "sloop": (100, 200, (6, 11, 19), (5, 8, 4), (6.5, 13.6)),
    "cotre": (150, 300, (5, 9, 39), (4, 8, 25), (5.7, 29.3)),
    "brick": (250, 150, (7, 14, 35), (6, 11, 13), (7.4, 24.2)),
    "corvette": (400, 500, (7, 11, 30), (7, 11, 18), (7.3, 25.5)),
    "fregate": (600, 750, (9, 14, 46), (8, 11, 14), (9.5, 33.3)),
    "trois_mats": (800, 1000, (9, 11, 35), (8, 8, 12), (9.5, 27.9)),
    "galion": (1500, 1800, (11, 20, 63), (10, 13, 16), (11.5, 39)),
}
# NAVIRES=yole,galion : la pinasse, puis ceux-là seulement.
CHOSEN = [name for name in FLEET if name in os.environ.get("NAVIRES", ",".join(FLEET)).split(",") or name == "pinasse"]
CHOSEN.sort(key=lambda name: name != "pinasse")  # achetée à la souris, elle attend déjà au quai


class Helm:
    """Un navire du chantier, dont les pièces sont données par leur place sur le plan."""

    def __init__(self, rcon, ship, middle):
        self.rcon, self.ship, self.middle = rcon, ship, middle
        self.read()

    def read(self):
        self.debug = self.rcon.quiet(f"naval debug {self.ship}")
        found = re.search(r"marche : erre (-?[\d.,]+).*?cap (\d+)°.*?à (-?[\d.]+), (-?[\d.]+)", self.debug)
        self.speed, self.cap = float(found.group(1).replace(",", ".")), int(found.group(2))
        self.x, self.z = float(found.group(3)), float(found.group(4))

    def reach(self, part, behind):
        """Debout sur le pont derrière une pièce, le regard dessus, un vrai clic droit."""
        self.read()
        keel = float(re.search(r"coque monde y (-?[\d.]+)", self.debug).group(1))
        a = math.radians(self.cap)

        def at(y, along):
            x, z = part[0] + .5 - self.middle[0], part[2] + .5 + along - self.middle[1]
            return (self.x + x * math.cos(a) - z * math.sin(a), keel + part[1] + y,
                    self.z + x * math.sin(a) + z * math.cos(a))

        self.rcon.quiet("execute anchored eyes run tp Essai {:.2f} {:.2f} {:.2f} facing {:.2f} {:.2f} {:.2f}".format(
            *at(0, behind), *at(.5, 0)))
        time.sleep(1)
        essai.click()
        time.sleep(1)


def press(x, y):
    """Un clic gauche, en pixels de la fenêtre."""
    window = subprocess.run("xdotool search --name Minecraft | tail -1", shell=True, capture_output=True,
                            text=True).stdout.strip()
    subprocess.run(["xdotool", "mousemove", "--window", window, str(x), str(y), "sleep", ".3", "mousedown", "1",
                    "sleep", ".1", "mouseup", "1"], check=False)
    time.sleep(1.5)


def purse(rcon):
    return essai.held(rcon, "waterline:doubloon")


def quay(rcon, port):
    rcon.quiet("ride Essai dismount")
    rcon.quiet("gamemode creative Essai")
    rcon.quiet(f"tp Essai {port[0]}.5 {port[1] + 1} {port[2] + 2}.5")
    time.sleep(8)


def window():
    """La taille de la fenêtre du jeu, pour y trouver les boutons."""
    size = subprocess.run("xdotool getwindowgeometry --shell $(xdotool search --name Minecraft | tail -1)", shell=True,
                          capture_output=True, text=True).stdout
    return [int(re.search(rf"{side}=(\d+)", size).group(1)) for side in ("WIDTH", "HEIGHT")]


FACES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}


def stall(name):
    """Où se tient le marchand d'un étal, et le côté qu'il regarde."""
    found = until(lambda: re.findall(rf"étal : « {name} » monté en (-?\d+), (-?\d+), (-?\d+), face (\w+)", log()), 60)
    check(f"un étal s'est monté : {name}", bool(found))
    *at, face = found[-1]
    return tuple(map(int, at)), FACES[face]


def visit(rcon, name):
    """Devant le comptoir, le regard sur le marchand, un vrai clic droit."""
    (x, y, z), (toX, toZ) = stall(name)
    rcon.quiet(f"tp Essai {x + .5 + 3.3 * toX} {y} {z + .5 + 3.3 * toZ}")
    time.sleep(8)
    rcon.quiet("execute as Essai at Essai anchored eyes run tp Essai ~ ~ ~ facing "
               f"{x + .5 + .2 * toX} {y + 1.5} {z + .5 + .2 * toZ}")
    time.sleep(1)
    essai.click()
    time.sleep(1)


def by_hand(rcon):
    """La pinasse, à la souris : parler au marchand de l'étal, la choisir, acheter son plan, la faire construire."""
    rcon.quiet("give Essai waterline:doubloon 60")
    rcon.quiet("gamemode survival Essai")  # en créatif, on a le bras plus long
    visit(rcon, "braise")
    essai.picture("chantier-0-etal")
    wide, high = window()
    press(wide // 2 - 168, high - 85)  # « Voir les navires »
    left, top = wide // 2 - 316, high // 2 - 226  # l'écran fait 316 sur 226, à l'échelle 2
    press(left + 100, top + 146)
    essai.picture("chantier-1-plan")
    press(left + 510, top + 426)
    check("un clic achète le plan", purse(rcon) == 30, purse(rcon))
    press(left + 510, top + 426)
    essai.picture("chantier-2-construit")
    check("un second clic fait construire", purse(rcon) == 10, purse(rcon))
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    rcon.quiet("gamemode creative Essai")


def moving(rcon):
    """L'opérateur retire un étal, puis le remet en face de lui."""
    (x, y, z), (toX, toZ) = stall("braise")
    here = f"execute as Essai at Essai positioned {x + .5 + 5 * toX} {y} {z + .5 + 5 * toZ} facing {x + .5} {y} {z + .5} run "
    keeper = "execute if entity @e[tag=waterline_charpentier,distance=..40]"
    rcon.quiet(f"tp Essai {x + .5 + 5 * toX} {y} {z + .5 + 5 * toZ}")
    time.sleep(3)
    around = keeper.replace("if", f"positioned {x} {y} {z} if")
    check("un seul marchand à l'étal", "count: 1" in rcon.quiet(around), rcon.quiet(around))
    check("un opérateur retire l'étal", "démonté" in rcon.quiet(here + "naval etal retirer"))
    time.sleep(3)
    check("le marchand part avec lui", "failed" in rcon.quiet(around), rcon.quiet(around))
    check("et le remet", "posé" in rcon.quiet(here + "naval etal poser"))
    check("sans rien perdre au passage", "failed" in rcon.quiet(
        f"execute positioned {x} {y} {z} if entity @e[type=item,distance=..12]"))


def ship():
    found = re.findall(r"chantier : Essai fait construire « \w+ » \(navire (\d+)\)", log())
    return found[-1] if found else None


def cruise(rcon, name):
    """Lève l'ancre, prend la barre, file droit puis vire."""
    _, _, helm, anchor, middle = FLEET[name]
    until(lambda: "marche : erre" in rcon.quiet(f"naval debug {ship()}"), 30, 1)  # le galion s'assemble en plusieurs secondes
    boat = Helm(rcon, ship(), middle)
    check(f"{name} : attend à l'ancre, bien droit", "STATIQUE" in boat.debug and re.search("gîte 0,0°", boat.debug))
    for _ in range(3):  # un grand navire met quelques secondes à s'afficher : le clic part alors dans le vide
        boat.reach(anchor, 1.7)
        boat.read()
        if "STATIQUE" not in boat.debug:
            break
    check(f"{name} : un clic lève l'ancre", "STATIQUE" not in boat.debug)
    for behind in (1.4, 1.4, 1.1, .8, 1.4, 1.1):  # le navire file déjà : on peut retomber un bloc ou deux plus à l'arrière
        boat.reach(helm, behind)
        if "has the following" in rcon.quiet("data get entity Essai RootVehicle"):
            break
    check(f"{name} : un clic assoit à la barre", "has the following" in rcon.quiet("data get entity Essai RootVehicle"))
    time.sleep(6)
    boat.read()
    before = boat.cap
    check(f"{name} : il marche", 1.5 < boat.speed < 9, boat.speed)
    for _ in range(5):
        subprocess.run(["xdotool", "keydown", "d", "sleep", ".12", "keyup", "d", "sleep", ".1"], check=False)
    time.sleep(9)
    boat.read()
    essai.picture(f"chantier-3-{name}")
    turned = (boat.cap - before) % 360
    check(f"{name} : il vire", 20 < turned < 200, turned)
    heel = float(re.search(r"gîte ([\d,.]+)", boat.debug).group(1).replace(",", "."))
    check(f"{name} : il reste droit", heel < 9, heel)
    check(f"{name} : la cale est sèche", all(float(sea) == 0 for sea in re.findall(r"eau ([\d.]+) m³ \(", boat.debug)))
    return boat


def draw_near(rcon, told):
    """À plus de cent vingt blocs, Valkyrien Skies ne charge pas le navire : on fait la moitié du chemin annoncé."""
    away, way = re.search(r"(\d+) blocs? (.+?)\.", told).groups()
    if int(away) > 90:
        rose = ["au nord", "au nord-est", "à l'est", "au sud-est", "au sud", "au sud-ouest", "à l'ouest", "au nord-ouest"]
        a = math.radians(45 * rose.index(way))
        rcon.quiet("execute as Essai at Essai run tp Essai ~{:.0f} 80 ~{:.0f}".format(
            int(away) / 2 * math.sin(a), -int(away) / 2 * math.cos(a)))


def trial(rcon):
    port = until(lambda: re.search(r"Port-Braise fondé en (-?\d+), (-?\d+), (-?\d+)", log()), 60)
    port = tuple(map(int, port.groups()))
    rcon.quiet(f"tp Essai {port[0] + 400} 90 {port[2] + 400}")
    check("pas de chantier loin des ports", "dans les ports" in essai.sailor(rcon, "chantier"))
    quay(rcon, port)
    rcon.quiet("clear Essai")
    check("pas de navire sans son plan", "d'abord ce plan" in essai.sailor(rcon, "chantier construire pinasse"))
    check("pas de plan sans doublons", "manque 30" in essai.sailor(rcon, "chantier acheter pinasse"))
    by_hand(rcon)
    moving(rcon)
    check("un plan ne s'achète qu'une fois", "déjà ce plan" in essai.sailor(rcon, "chantier acheter pinasse"))
    rcon.quiet("give Essai waterline:doubloon 20")
    check("un seul navire neuf à la fois", "encore au port" in essai.sailor(rcon, "chantier construire pinasse"))
    check("et ce refus ne coûte rien", purse(rcon) == 30, purse(rcon))
    for name in CHOSEN:
        plan, labour, *_ = FLEET[name]
        if name != "pinasse":
            quay(rcon, port)
            rcon.quiet("clear Essai")
            rcon.quiet(f"give Essai waterline:doubloon {plan}")
            essai.sailor(rcon, f"chantier acheter {name}")
            rcon.quiet(f"give Essai waterline:doubloon {labour}")  # en deux fois : tout ne tiendrait pas dans les poches
            told = essai.sailor(rcon, f"chantier construire {name}")
            check(f"{name} : construit", "À l'ancre" in told)
            check(f"{name} : payé au juste prix", purse(rcon) == 0, purse(rcon))
            draw_near(rcon, told)
            time.sleep(4)
        boat = cruise(rcon, name)
        # Il quitte la baie : sinon le suivant viendrait s'y frotter.
        rcon.quiet("ride Essai dismount")
        rcon.quiet(f"naval scuttle {boat.ship}")
    fort = until(lambda: re.search(r"Fort-Galet fondé en (-?\d+), (-?\d+), (-?\d+)", log()), 5)
    quay(rcon, tuple(map(int, fort.groups())))
    stall("galet")
    if "trois_mats" not in CHOSEN:  # sinon son plan est déjà acheté
        rcon.quiet("give Essai waterline:doubloon 800")
        essai.sailor(rcon, "chantier acheter trois_mats")
    rcon.quiet("give Essai waterline:doubloon 1000")
    check("Fort-Galet : un trois-mâts y trouve sa place",
          "À l'ancre" in essai.sailor(rcon, "chantier construire trois_mats"))
