#!/usr/bin/env python3
"""Essai du monde Rise of Isles sur un vrai serveur Forge.

Crée un monde « waterline:archipel », puis vérifie par RCON ce qu'un joueur y trouverait : les deux
ports fondés, des îles à leur place, un chenal devant chaque quai, la carte rangée avec la
sauvegarde, et au large des îles de tous les climats. Mesure aussi le temps de génération.

    python3 scripts/essai_monde.py forge/build/libs/waterline-forge-0.66.0.jar [dossier] [--joueur] [--conquete] [--traversee] [--carte] [--mer] [--trafic] [--appels] [--course] [--fantome] [--galion] [--galion-canon] [--vent] [--marins] [--pieces] [--accessoires] [--kraken] [--monstres] [--chantier] [--accueil] [--panel] [--faune] [--proues] [--familiers] [--longue-vue] [--coffres] [--equilibre] [--phares]

Avec --joueur, un vrai client visite les îles, leurs mâts se dressent, et des captures sont posées dans le dossier.
Avec --conquete en plus, il les prend, les ravitaille par mer, et la couronne survit à un redémarrage.
Avec --traversee à la place, il joue une cargaison entière, d'un port à l'autre, à la souris et au clavier.
Avec --carte à la place, il ouvre la carte des mers, la déplace, la zoome, et y suit ses îles et son navire.
Avec --mer à la place, un pirate l'attaque, un convoi passe, la tempête se lève et une carte mène à un trésor.
Avec --trafic à la place, des marchands passent, la Marine le secourt d'un pirate, puis le chasse à son tour.
Avec --vent à la place, il tient la barre par tous les vents, puis dans la tempête.
Avec --appels à la place, il cherche l'épave au trésor et la cargaison abandonnée, annoncées à tous.
Avec --marins à la place, il engage des marins, qui mènent son navire, le défendent et le réparent.
Avec --kraken à la place, le kraken attaque son navire, et il en vient à bout.
Avec --monstres à la place, il affronte le serpent, les noyés et le grand crabe, et parle à la sirène.
Avec --pieces à la place, il porte ses récompenses de rang et hisse un pavillon en haut d'un mât.
Avec --accessoires à la place, il équipe les accessoires de pirate dans leur onglet, les montre et les perd en mourant.
Avec --chantier à la place, il achète des plans de navires, les fait construire et prend la mer avec chacun.
Avec --equilibre à la place, on mesure la vitesse, le virage et le naufrage de chaque navire.
Avec --faune à la place, il croise les bêtes de passage, cueille, vend et cuisine ; MODS=<dossier> ajoute Alex's Mobs.
Avec --phares à la place, des phares signalent les navires, et chacun lit les siens sur la carte.
Avec --proues à la place, il regarde la figure de proue de chaque navire, en pose et en reprend.
Avec --familiers à la place, il apprivoise un singe qui ramasse et chaparde, un perroquet et un bernard-l'ermite.
Avec --accueil à la place, un nouveau venu accepte les règles, puis suit le guide jusqu'à sa première paie.
Avec --panel à la place, l'équipe amène, bannit, gracie et expulse un second joueur, puis lance un événement en mer.
Avec --longue-vue à la place, il lit un navire à la longue-vue, de loin puis de près, à flot puis en train de couler.
Avec --coffres à la place, deux marins posent leurs coffres à bord, et l'un force celui de l'autre.
"""
import http.server, json, math, os, re, signal, subprocess, sys, threading, time

import essai_accueil
import essai_appels
import essai_chantier
import essai_coffres
import essai_equilibre
import essai_familiers
import essai_faune
import essai_longue_vue
import essai_marins
import essai_mer
import essai_kraken
import essai_monstres
import essai_panel
import essai_phares
import essai_pieces
import essai_accessoires
import essai_proues
import essai_serveur as essai
import essai_trafic
import essai_vent
from essai_serveur import HOME, PLAYER, WELCOME, check

CONQUEST = "--conquete" in sys.argv
CROSSING = "--traversee" in sys.argv
CHART = "--carte" in sys.argv
EVENTS = "--mer" in sys.argv
WIND = "--vent" in sys.argv
CALLS = "--appels" in sys.argv
RACE = "--course" in sys.argv
GHOST = "--fantome" in sys.argv
GALLEON = "--galion" in sys.argv or "--galion-canon" in sys.argv
YARD = "--chantier" in sys.argv
PANEL = "--panel" in sys.argv
SPYGLASS = "--longue-vue" in sys.argv
TRAFFIC = "--trafic" in sys.argv
HANDS = "--marins" in sys.argv
PIECES = "--pieces" in sys.argv
TRINKETS = "--accessoires" in sys.argv
KRAKEN = "--kraken" in sys.argv
PROWS = "--proues" in sys.argv
FAUNA = "--faune" in sys.argv
LIGHTS = "--phares" in sys.argv
CHESTS = "--coffres" in sys.argv
PETS = "--familiers" in sys.argv
MONSTERS = next((arg.partition("=")[2] or ",".join(essai_monstres.PARTS)
                 for arg in sys.argv if arg.startswith("--monstres")), None)
BALANCE = next((arg.partition("=")[2] or ",".join(essai_equilibre.PARTS)
                for arg in sys.argv if arg.startswith("--equilibre")), None)
SEED = os.environ.get("GRAINE", "2017")


def passed(rcon, test):
    return "passed" in rcon.quiet(f"execute if {test}")


def load(rcon, x, z, reach):
    """Génère un carré autour d'un point et rend le nombre de tronçons par seconde."""
    started = time.time()
    rcon.quiet(f"forceload add {x - reach} {z - reach} {x + reach} {z + reach}")
    corners = [(x + a * reach, z + b * reach) for a in (-1, 1) for b in (-1, 1)]
    while not all(passed(rcon, f"loaded {a} 64 {b}") for a, b in corners):
        if time.time() - started > 180:
            check("génération en moins de trois minutes", False)
            break
        time.sleep(0.2)
    return (2 * reach // 16 + 1) ** 2 / (time.time() - started)


# À 3 blocs par seconde et 10 tronçons de vue, un navire en découvre 4 par seconde. On veut le double.
ENOUGH = 8


def overall(rates):
    """Le débit d'ensemble de carrés de même taille : l'un d'eux déjà prêt ne gonfle pas le résultat."""
    return len(rates) / sum(1 / rate for rate in rates) if rates else 0


def look(rcon, isles, homes):
    rates = []
    for isle in isles:
        port = isle["port"]
        rates.append(load(rcon, port["x"], port["z"], 48))
        x, y, z = port["x"], port["y"], port["z"]
        founded = isle["id"] in homes
        check(f"{isle['nom']} : {'un tableau' if founded else 'pas de tableau'}",
              passed(rcon, f"block {x} {y} {z} waterline:port_board") == founded)
        if founded:
            check(f"{isle['nom']} : un mât libre", free(rcon, masts()[isle["nom"]]))
            check(f"{isle['nom']} : des habitants", passed(
                rcon, f"entity @e[type=waterline:townsman,tag=waterline_habitant,x={x},y={y},z={z},distance=..90,limit=1]"))
        # Le quai est ferme, et rien n'a poussé à hauteur d'homme devant le tableau.
        check(f"{isle['nom']} : sol du port", not passed(rcon, f"block {x} {y - 1} {z} minecraft:air")
              and not passed(rcon, f"block {x} {y - 1} {z} minecraft:water"))
        sea = [(dx, dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))
               if passed(rcon, f"block {x + 12 * dx} 62 {z + 12 * dz} minecraft:water")
               and passed(rcon, f"block {x + 12 * dx} 55 {z + 12 * dz} minecraft:water")]
        check(f"{isle['nom']} : de l'eau profonde à quai", len(sea) >= 1, sea)
        rcon.quiet("forceload remove all")
    rate = overall(rates)
    print(f"MESURE génération : {rate:.0f} tronçons par seconde en tout, {min(rates):.0f} au pire")
    check("génération assez rapide pour naviguer", rate > ENOUGH, f"{rate:.0f}/s")


def masts():
    """Les mâts dressés jusqu'ici : nom de l'île, place."""
    log = (HOME / "console.log").read_text(errors="replace")
    return {name: at.replace(",", "") for name, at in re.findall(
        r"archipel : (.+) est à prendre : mât en (-?\d+, -?\d+, -?\d+)", log)}


def raised(name):
    """Attend le mât d'une île : il vient quand son terrain est chargé, plus tard sur une machine chargée."""
    start = time.time()
    while name not in masts() and time.time() - start < 60:
        time.sleep(1)
    print(f"MESURE mât de {name} : {time.time() - start:.0f} s après la pose")
    return name in masts()


def free(rcon, mast):
    return passed(rcon, f"block {mast} waterline:flag_mast[flag=none]")


def read_chart():
    folder = HOME / "world/carte"
    for _ in range(60):
        if (folder / "iles.json").exists():
            break
        time.sleep(1)
    check("la carte est rangée avec la sauvegarde", (folder / "carte.png").exists())
    return json.loads((folder / "iles.json").read_text())


def trial(rcon):
    chart = read_chart()
    check("la graine du monde est celle de la carte", chart["graine"] == re.search(
        r"\[(-?\d+)\]", rcon("seed")).group(1))
    check("au moins douze îles sur la carte", len(chart["iles"]) >= 12, len(chart["iles"]))
    check("chaque île a son nom", len({isle["nom"] for isle in chart["iles"]}) == len(chart["iles"]))
    log = (HOME / "console.log").read_text(errors="replace")
    check("deux ports fondés", len(re.findall(r"archipel : (Port-Braise|Fort-Galet) fondé", log)) == 2)
    check("deux villes entières", len(re.findall(r"port : (Port-Braise|Fort-Galet) est bâti : 18 ouvrages\.", log)) == 2)
    rebuilt = rcon("naval port rebatir confirmer")
    check("démontées puis rebâties, les villes sont entières", len(re.findall(
        r"(Port-Braise|Fort-Galet) est bâti : 18 ouvrages\.", rebuilt)) == 2)
    # Les plus proches du départ : les autres sont faites pareil, et l'essai reste court.
    isles = chart["iles"][:12]
    raised = masts()
    homes = {isle["id"]: isle for isle in isles if isle["nom"] in raised}
    check("les îles des deux ports sont à prendre aussi", len(raised) == 2 and len(homes) == 2, raised)
    look(rcon, isles, homes)
    return isles, homes, roam(rcon, chart["rayon"])


def sail(rcon, isles, homes, wild):
    visit(rcon, isles, homes)
    for name, (x, z) in wild.items():
        photograph(rcon, name, x, z, -60, 60, 125)


# Des climats de partout, des glaces aux terres rouges.
FAR = ("mushroom_fields", "ice_spikes", "jagged_peaks", "swamp", "eroded_badlands", "meadow", "frozen_ocean")


def roam(rcon, radius):
    """Prend le large : les îles continuent, et leur terrain se génère."""
    found, rates = {}, []
    for name in FAR:
        started = time.time()
        # Minecraft ne cherche qu'à 6 400 blocs, et un tour des climats en fait 24 000 : on cherche du nord au sud, puis plus loin.
        for east, south in ((e, s) for e in range(4) for s in (0, -9000, 9000, -18000, 18000)):
            answer = rcon.quiet(f"execute positioned {radius + 1500 + 9000 * east} 64 {south} run locate biome minecraft:{name}")
            spot = re.search(r"\[(-?\d+), (-?\d+), (-?\d+)\]", answer)
            if spot:
                break
        check(f"au large : {name}", bool(spot), answer)
        if spot:
            x, z = int(spot.group(1)), int(spot.group(3))
            print(f"MESURE recherche de {name} : {time.time() - started:.0f} s")
            # Le premier carré prépare aussi ses abords : le suivant dit ce que vit un navire qui avance.
            load(rcon, x, z, 48)
            rates.append(load(rcon, x + 112, z, 48))
            # Minecraft brouille les limites de quelques blocs, et la recherche s'arrête à la première.
            check(f"{name} : le bon climat", any(
                passed(rcon, f"biome {x + dx} 64 {z + dz} minecraft:{name}")
                for dx in (-4, 0, 4) for dz in (-4, 0, 4)))
            rcon.quiet("forceload remove all")
            found[name] = (x, z)
    rate = overall(rates)
    check("au large : génération assez rapide pour naviguer", rate > ENOUGH, f"{rate:.0f}/s")
    return found


def photograph(rcon, name, x, z, dx, dz, y):
    rcon.quiet(f"tp Essai {x + dx} {y} {z + dz} facing {x} 70 {z}")
    time.sleep(int(os.environ.get("POSE", "12")))
    essai.picture(f"monde-{name}")


def visit(rcon, isles, homes):
    here = rcon("data get entity Essai Pos")
    at = [float(v) for v in re.findall(r"(-?[\d.]+)d", here)]
    check("le joueur apparaît sur un quai", any(
        abs(at[0] - isle["port"]["x"]) < 30 and abs(at[2] - isle["port"]["z"]) < 30 for isle in homes.values()), here)
    essai.picture("monde-0-arrivee")
    rcon("gamemode spectator Essai")
    subprocess.run(["xdotool", "key", "F1"], check=False)
    for isle in isles:
        # Du large, un peu de côté : le port, puis les terres derrière lui.
        port = isle["port"]
        dx, dz = port["x"] - isle["x"], port["z"] - isle["z"]
        far = (dx * dx + dz * dz) ** 0.5
        ux, uz = dx / far, dz / far
        x, z = port["x"] + 90 * ux - 60 * uz, port["z"] + 90 * uz + 60 * ux
        rcon.quiet(f"tp Essai {x:.0f} 118 {z:.0f} facing {port['x'] - 60 * ux:.0f} 66 {port['z'] - 60 * uz:.0f}")
        time.sleep(int(os.environ.get("POSE", "12")))
        essai.picture(f"monde-{isle['id']}")
        check(f"{isle['nom']} : son mât se dresse quand on arrive",
              raised(isle["nom"]) and free(rcon, masts()[isle["nom"]]))


def conquer(rcon, isles):
    """Six îles découvertes et prises une à une ; les deux dernières se ravitaillent sur place."""
    essai.sailor(rcon, "equipage fonder Les Embruns")
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    for n, isle in enumerate(isles):
        name, port = isle["nom"], isle["port"]
        rcon(f"tp Essai {port['x'] + .5} 66 {port['z'] + .5}")
        if not raised(name):
            check(f"{name} : son mât se dresse", False)
            continue
        foot(rcon, name)
        check(f"{name} est prise", "flotte" in essai.sailor(rcon, "ile hisser"))
        check(f"{name} : le mât porte le pavillon", not free(rcon, masts()[name]))
        owed = max(0, n - 3) and n
        if not owed:
            check(f"{name} : rien à livrer", "tout ce qu'il lui faut" in essai.sailor(rcon, "ile ravitailler"))
            continue
        ship = anchor(rcon, isle, owed)
        foot(rcon, name)
        check(f"{name} : {owed} caisses livrées depuis un navire au large",
              f"{owed} caisse(s) livrée(s). Tout y est" in essai.sailor(rcon, "ile ravitailler"))
        rcon(f"naval scuttle {ship}")
    essai.sailor(rcon, "couronne")
    time.sleep(2)
    essai.picture("conquete-couronne")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    time.sleep(12)  # le temps d'un rapport
    held = {i["nom"] for i in essai.Harbour.told("iles") if i["equipage"]}
    check("les autres outils voient les six îles tenues", held == {i["nom"] for i in isles}, held)


def foot(rcon, name):
    x, y, z = map(int, masts()[name].split())
    rcon(f"tp Essai {x}.5 {y} {z - 2}.5 0 20")
    time.sleep(2)


def anchor(rcon, isle, crates):
    """Un navire mouille au large du port, ses caisses en cale."""
    port = isle["port"]
    dx, dz = port["x"] - isle["x"], port["z"] - isle["z"]
    far = (dx * dx + dz * dz) ** 0.5
    x, z = round(port["x"] + 130 * dx / far), round(port["z"] + 130 * dz / far)
    rcon(f"tp Essai {x} 90 {z}")
    time.sleep(15)
    launched = rcon(f"execute as Essai positioned {x} 64 {z} run naval testhull rigged")
    ship = re.search(r"navire gréé (\d+)", launched).group(1)
    time.sleep(12)
    x, y, z = essai.sump(rcon(f"naval debug {ship}"))
    for i in range(crates):
        rcon(f"setblock {x + i % 5} {y + 3} {z + i // 5} waterline:crate{{Marchandise:\"sucre\"}}")
    return ship


class Pilot:
    """Tient la barre d'un vrai navire, au clavier, et sait où sont ses pièces dans le monde."""

    # Autour du milieu du navire d'essai, l'étrave devant soi : travers, hauteur du pont, long.
    YARD, ANCHOR, HELM = (0, 3.7, -1.1), (0, .5, -5), (0, .5, 4)

    def __init__(self, rcon, ship):
        self.rcon, self.ship = rcon, ship
        self.track = []
        self.read()

    def read(self):
        self.debug = debug = self.rcon.quiet(f"naval debug {self.ship}")
        found = re.search(r"marche : erre (-?[\d.,]+).*?cap (\d+)°.*?à (-?[\d.]+), (-?[\d.]+)", debug)
        self.speed, self.cap = float(found.group(1).replace(",", ".")), int(found.group(2))
        self.x, self.z = float(found.group(3)), float(found.group(4))
        rudder = re.search(r"· barre (\d+)°(?: (tribord|bâbord))?", debug)
        self.rudder = int(rudder.group(1)) * (-1 if rudder.group(2) == "bâbord" else 1)
        self.track.append((self.x, self.z))

    def at(self, part, aside=0., up=0., along=0.):
        """Une pièce du navire, en coordonnées du monde, avec un décalage dans le sens du navire."""
        x, y, z = part[0] + aside, part[1] + up, part[2] + along
        a = math.radians(self.cap)
        return (self.x + x * math.cos(a) - z * math.sin(a), 64.4 + y,
                self.z + x * math.sin(a) + z * math.cos(a))

    def touch(self, part, aside, along):
        """Debout sur le pont près d'une pièce, le regard dessus, un vrai clic droit."""
        self.read()
        feet, eye = self.at((part[0], 0, part[2]), aside, .1, along), self.at(part)
        self.rcon.quiet("execute anchored eyes run tp Essai {:.2f} {:.2f} {:.2f} facing {:.2f} {:.2f} {:.2f}".format(*feet, *eye))
        time.sleep(.5)
        essai.click()

    def steer(self, want):
        """Quelques pressions sur les touches, comme un joueur : un cran de neuf degrés chacune."""
        off = (want - self.cap + 180) % 360 - 180
        turn = max(-5, min(5, round(off / 9))) - round(self.rudder / 9)
        for _ in range(abs(turn)):
            subprocess.run(["xdotool", "keydown", "d" if turn > 0 else "a", "sleep", "0.12",
                            "keyup", "d" if turn > 0 else "a", "sleep", "0.08"], check=False)
        return off


def bearing(dx, dz):
    return math.degrees(math.atan2(dx, -dz)) % 360


def course(x, z, goal, isles):
    """Le cap vers le but, ou le bord le plus proche de l'île qui barre la route."""
    straight = bearing(goal[0] - x, goal[1] - z)
    left = math.dist((x, z), goal)
    for isle in sorted(isles, key=lambda i: math.dist((x, z), (i["x"], i["z"]))):
        # Au-delà des caps et de leurs hauts-fonds : c'est là que sont les phares.
        keep = isle["rayon"] + 125
        d = math.dist((x, z), (isle["x"], isle["z"]))
        middle = bearing(isle["x"] - x, isle["z"] - z)
        half = math.degrees(math.asin(keep / d)) if d > keep else 90 + min(40, 2 * (keep - d))
        off = (straight - middle + 180) % 360 - 180
        if abs(off) < half and (d <= keep or left > math.sqrt(d * d - keep * keep)):
            return (middle + math.copysign(half + 2, off)) % 360
    return straight


def seaward(port, chart):
    """Vers le large, d'après l'île."""
    isle = next(i for i in chart["iles"] if i["port"] == port)
    dx, dz = port["x"] - isle["x"], port["z"] - isle["z"]
    return ((dx > 0) - (dx < 0), 0) if abs(dx) > abs(dz) else (0, (dz > 0) - (dz < 0))


def gaze(rcon, x, y, z, tx, ty, tz):
    rcon.quiet(f"execute anchored eyes run tp Essai {x} {y} {z} facing {tx} {ty} {tz}")
    time.sleep(1)


def where(rcon):
    return [float(v) for v in re.findall(r"(-?[\d.]+)d", rcon.quiet("data get entity Essai Pos"))]


def crossing(rcon, chart):
    """Une cargaison de Port-Braise à Fort-Galet : le tableau, les caisses, la barre, le quai, la paie."""
    log = (HOME / "console.log").read_text(errors="replace")
    ports = {}
    for name in ("Port-Braise", "Fort-Galet"):
        x, z = map(int, re.search(name + r" fondé en (-?\d+), -?\d+, (-?\d+)", log).groups())
        ports[name] = next(i for i in chart["iles"] if i["port"]["x"] == x and i["port"]["z"] == z)["port"]
    home, away = ports["Port-Braise"], ports["Fort-Galet"]
    here = where(rcon)
    check("on arrive sur le ponton de Port-Braise", 5 < math.dist((here[0], here[2]), (home["x"], home["z"])) < 32
          and 63.5 < here[1] < 65, here)
    essai.picture("traversee-0-arrivee")
    rcon("gamemode survival Essai")
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")

    ux, uz = seaward(home, chart)
    x, z = home["x"] + .5, home["z"] + .5
    gaze(rcon, x + 1.8 * ux, 64, z + 1.8 * uz, x, 64.6, z)
    essai.click()
    time.sleep(1)
    essai.picture("traversee-1-tableau")
    essai.screen_click(213, 171)
    time.sleep(1)
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    time.sleep(1)
    check("la cargaison est acceptée au tableau", essai.held(rcon, "waterline:crate") == 6)

    # Au bout du ponton, en travers, l'étrave du côté où rien n'est amarré.
    x, z = home["x"] + 35 * ux, home["z"] + 35 * uz
    ahead = max(((uz, ux), (-uz, -ux)), key=lambda way: sum(
        passed(rcon, f"block {x + way[0] * out} {y} {z + way[1] * out} minecraft:air")
        for out in range(8, 40, 3) for y in (63, 66)))
    launched = rcon(f"execute as Essai positioned {x} 63 {z} rotated {bearing(*ahead) - 180:.0f} 0 "
                    "run naval testhull mouillage")
    ship = re.search(r"navire gréé (\d+)", launched).group(1)
    time.sleep(12)
    pilot = Pilot(rcon, ship)
    x, z = home["x"] + .5, home["z"] + .5
    gaze(rcon, x + 27.5 * ux, 64, z + 27.5 * uz, x + 31.2 * ux, 63.7, z + 31.2 * uz)
    essai.picture("traversee-2-a-quai")
    rcon.quiet("item replace entity Essai hotbar.8 with minecraft:air")
    subprocess.run(["xdotool", "key", "9"], check=False)
    time.sleep(1)
    essai.click()
    feet = where(rcon)
    check("un clic sur la coque, et l'on est à bord", abs(feet[0] - pilot.x) < 5 and abs(feet[2] - pilot.z) < 8
          and feet[1] > 64.2, feet)

    # Les caisses, posées une à une sur le pont, trois de chaque bord.
    slot = re.search(r"Slot: (\d)b, id: \"waterline:crate\"|id: \"waterline:crate\".*?Slot: (\d)b",
                     rcon.quiet("data get entity Essai Inventory"))
    subprocess.run(["xdotool", "key", str(int(next((g for g in (slot.groups() if slot else ()) if g), 0)) + 1)],
                   check=False)
    for along in (-3, -2, -1):
        for aside in (-3, 3):
            stand, deck = pilot.at((aside / 3, 0, along), 0, .1), pilot.at((aside, -.4, along))
            gaze(rcon, *(round(v, 2) for v in stand + deck))
            essai.click()
    essai.picture("traversee-3-caisses")
    check("six caisses posées à la main sur le pont", essai.held(rcon, "waterline:crate") == 0,
          essai.held(rcon, "waterline:crate"))
    subprocess.run(["xdotool", "key", "9"], check=False)

    pilot.touch(Pilot.YARD, 1.9, 0)
    pilot.read()
    check("un clic sur la vergue hisse la toile", "3 hissé(s)" in pilot.debug)
    pilot.touch(Pilot.HELM, 0, 1.6)
    time.sleep(1)
    check("un clic assoit à la barre", "has the following" in rcon("data get entity Essai RootVehicle"))
    essai.picture("traversee-4-a-la-barre")

    # Sortir par la passe, contourner les îles au large, rentrer par l'autre passe.
    legs = [(home["x"] + 130 * ux, home["z"] + 130 * uz)]
    ux, uz = seaward(away, chart)
    goal = (away["x"] + 38 * ux, away["z"] + 38 * uz)
    legs += [(away["x"] + 140 * ux, away["z"] + 140 * uz), goal]
    started = time.time()
    while time.time() - started < 1500:
        pilot.read()
        left = math.dist((pilot.x, pilot.z), goal)
        if left < 15:  # toile affalée, il court encore une douzaine de blocs
            break
        if len(legs) > 1 and math.dist((pilot.x, pilot.z), legs[0]) < 25:
            legs.pop(0)
        want = course(pilot.x, pilot.z, legs[0], chart["iles"] if len(legs) == 2 else [])
        pilot.steer(want)
        if len(pilot.track) % 15 == 0:
            print(f"  {time.time() - started:4.0f} s · {pilot.x:.0f}, {pilot.z:.0f} · cap {pilot.cap}° pour {want:.0f}°"
                  f" · barre {pilot.rudder}° · {pilot.speed} m/s · reste {left:.0f}", flush=True)
        if len(pilot.track) == 60:
            essai.picture("traversee-5-en-mer")
        time.sleep(.6)
    took = time.time() - started
    trip = sum(math.dist(a, b) for a, b in zip(pilot.track[::10], pilot.track[10::10]))
    print(f"MESURE traversée : {trip:.0f} blocs en {took:.0f} s, {trip / took:.1f} m/s")
    check("le navire arrive devant Fort-Galet", left < 15, f"reste {left:.0f} blocs")
    essai.picture("traversee-6-en-vue")

    # On quitte la barre, on affale, on laisse courir, on mouille au plus près.
    rcon("ride Essai dismount")
    pilot.touch(Pilot.YARD, 1.9, 0)
    pilot.read()
    check("un clic sur la vergue affale la toile", " 0 hissé(s)" in pilot.debug)
    best = 1e9
    for _ in range(90):
        pilot.read()
        left = math.dist((pilot.x, pilot.z), goal)
        if left > best + 1 or pilot.speed < .15:
            break
        best = min(best, left)
        time.sleep(.5)
    pilot.touch(Pilot.ANCHOR, 0, 1.8)
    print(f"MESURE mouillage à {left:.0f} blocs du bout du ponton")
    check("un clic mouille l'ancre", "à l'ancre" in rcon(f"naval debug {ship}"))
    check("les six caisses sont encore à bord, le navire est droit",
          (essai.number(r"gîte ([\d.,]+)", pilot.debug) or 0) < 10)
    essai.picture("traversee-7-au-mouillage")

    # Le ponton, puis le port à pied jusqu'au tableau.
    x, z = away["x"] + .5, away["z"] + .5
    gaze(rcon, x + 27 * ux, 64, z + 27 * uz, x, 65.6, z)
    essai.picture("traversee-8-le-port")
    subprocess.run(["xdotool", "keydown", "w", "sleep", "5.4", "keyup", "w"], check=False)
    here = where(rcon)
    check("on marche du bout du ponton au tableau", math.dist((here[0], here[2]), (x, z)) < 6, here)
    gaze(rcon, x + 1.8 * ux, 64, z + 1.8 * uz, x, 64.6, z)
    essai.click()
    time.sleep(1)
    essai.picture("traversee-9-tableau")
    essai.screen_click(213, 171)
    time.sleep(1)
    essai.picture("traversee-10-paie")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    check("la cargaison est livrée et payée", essai.held(rcon, "waterline:doubloon") > 40,
          essai.held(rcon, "waterline:doubloon"))


def colours(name):
    """Les couleurs d'une capture et leur nombre de pixels, dans le cadre de la carte."""
    text = subprocess.run(["convert", str(HOME / f"{name}.png"), "-crop", "1180x560+50+85", "-depth", "8",
                           "-format", "%c", "histogram:info:-"], capture_output=True, text=True).stdout
    return {m[1].upper(): int(m[0]) for m in re.findall(r"(\d+): \([^)]*\) #([0-9A-Fa-f]{6})", text)}


def key(name, wait=1.):
    subprocess.run(["xdotool", "key", name], check=False)
    time.sleep(wait)


def charting(rcon, chart):
    """La carte des mers : ce qu'on y voit, ce qu'elle tait, et ce qu'elle apprend en jouant."""
    sea, blank, sail = "10304A", "CEB684", "F1E8D5"  # la mer, le parchemin après son voyage, la voile
    key("n", 6)
    essai.picture("carte-1-ouverte")
    first = colours("carte-1-ouverte")
    check("la touche N ouvre la carte", first.get(sea, 0) > 20_000, first.get(sea))
    window = subprocess.run("xdotool search --name Minecraft | tail -1", shell=True,
                            capture_output=True, text=True).stdout.strip()
    subprocess.run(["xdotool", "mousemove", "--window", window, "420", "240"], check=False)
    for _ in range(3):
        essai.click("5")
    time.sleep(9)
    essai.picture("carte-2-de-loin")
    far = colours("carte-2-de-loin")
    check("la molette éloigne la carte, et une terre inconnue n'est que du parchemin",
          far.get(blank, 0) > 5000 and far.get(sea, 0) > 100_000, (far.get(blank), far.get(sea)))
    subprocess.run(["xdotool", "mousedown", "1", "mousemove_relative", "--sync", "60", "30", "sleep", ".3",
                    "mousemove_relative", "--sync", "60", "20", "sleep", ".3", "mouseup", "1"], check=False)
    time.sleep(5)
    essai.picture("carte-3-glissee")
    moved = subprocess.run(["compare", "-metric", "AE", str(HOME / "carte-2-de-loin.png"),
                            str(HOME / "carte-3-glissee.png"), "null:"], capture_output=True, text=True).stderr
    check("la souris fait glisser la carte", float(moved.split()[0]) > 40_000, moved)
    key("n")
    essai.picture("carte-4-fermee")
    check("la même touche la referme", colours("carte-4-fermee").get(sea, 0) < 2000)

    rcon("gamemode survival Essai")  # les onglets ne sont pas sur l'inventaire du mode créatif
    key("e", 2)
    essai.picture("carte-4-inventaire")
    key("Escape")
    rcon("gamemode creative Essai")
    key("Escape", 2)
    essai.picture("carte-4-pause")
    for x, name in ((243, "BORDEAUX"), (225, "GOUDRON")):
        essai.screen_click(x, 35)
        settings = (essai.ROOT / "forge/run/config/waterline-client.toml").read_text()
        check(f"une pastille change la couleur des écrans ({name.lower()})", f'couleur = "{name}"' in settings)
        essai.picture(f"carte-4-{name.lower()}")
    essai.screen_click(54, 121)
    time.sleep(3)
    essai.picture("carte-4-par-le-menu")
    check("le bouton Carte du menu pause l'ouvre", colours("carte-4-par-le-menu").get(sea, 0) > 20_000)
    key("n")

    # Une île découverte, prise, et un navire au large.
    essai.sailor(rcon, "equipage fonder Les Embruns")
    isles = chart["iles"][:4]
    for isle in isles:
        rcon(f"tp Essai {isle['port']['x'] + .5} 66 {isle['port']['z'] + .5}")
        check(f"{isle['nom']} : son mât se dresse", raised(isle["nom"]))
        if isle in isles[1:3]:
            foot(rcon, isle["nom"])
            check(f"{isle['nom']} est prise", "flotte" in essai.sailor(rcon, "ile hisser"))
    dx, dz = isles[0]["port"]["x"] - isles[0]["x"], isles[0]["port"]["z"] - isles[0]["z"]
    far = math.hypot(dx, dz)
    x, z = round(isles[0]["port"]["x"] + 130 * dx / far), round(isles[0]["port"]["z"] + 130 * dz / far)
    rcon(f"tp Essai {x} 90 {z}")
    time.sleep(12)
    launched = rcon(f"execute as Essai positioned {x} 63 {z} rotated 45 0 run naval testhull mouillage")
    ship = re.search(r"navire gréé (\d+)", launched).group(1)
    time.sleep(12)
    pilot = Pilot(rcon, ship)
    pilot.touch(Pilot.HELM, 0, 1.6)
    time.sleep(1)
    check("un clic assoit à la barre", "has the following" in rcon("data get entity Essai RootVehicle"))
    key("n", 9)
    essai.picture("carte-5-a-la-barre")
    check("le navire du joueur est sur la carte", colours("carte-5-a-la-barre").get(sail, 0) > 100)
    subprocess.run(["xdotool", "mousemove", "--window", window, "420", "240"], check=False)
    essai.click("4")
    essai.click("4")
    time.sleep(6)
    essai.picture("carte-6-de-pres")
    key("n")

    # Un second joueur à bord, sans le maître du navire : la carte ne doit pas dire où il est.
    rcon("ride Essai dismount")
    pilot.read()
    rcon(f"tp Essai {pilot.x + 100:.0f} 80 {pilot.z:.0f}")
    rival = essai.join(rcon, "Rival")
    try:
        rcon("gamemode spectator Essai")  # il ne tombe pas à l'eau pendant qu'il regarde
        subprocess.run(["xdotool", "windowraise", window, "windowfocus", window], check=False)

        def sails(name):
            key("n", 6)
            essai.picture(name)
            seen = colours(name).get(sail, 0)
            key("n")
            return seen

        alone = sails("carte-7-navire-seul")
        x, y, z = pilot.at((0, 0, 0), 0, .1)
        rcon(f"tp Rival {x:.2f} {y:.2f} {z:.2f}")
        taken = sails("carte-8-un-autre-a-bord")
        check("le navire se tait quand un autre est à bord sans son maître", alone - taken > 100, (alone, taken))
    finally:
        os.killpg(rival.pid, signal.SIGTERM)


def crown_in_towns(rcon, towns):
    for x, _, z in towns:
        rcon.quiet(f"forceload add {x - 16} {z - 16} {x + 16} {z + 16}")
    time.sleep(4)
    rcon("naval couronner")
    # Le panneau est à deux cases du tableau, et une vers la mer, d'un côté ou de l'autre.
    around = [(a, b) for a in (-2, -1, 1, 2) for b in (-2, -1, 1, 2) if abs(a) != abs(b)]
    raised = [any(passed(rcon, f"block {x + dx} {y + 1} {z + dz} minecraft:dark_oak_wall_sign")
                  for dx, dz in around) for x, y, z in towns]
    check("la stèle des rois se dresse dans les deux villes", raised == [True, True], raised)


def main():
    essai.install()
    if CALLS or RACE or GHOST or GALLEON:
        essai_appels.settings(slow="--galion-canon" in sys.argv)
    properties = HOME / "server.properties"
    properties.write_text(properties.read_text()
                          .replace("level-type=minecraft\\:flat", f"level-type=waterline\\:archipel\nlevel-seed={SEED}")
                          .replace("generate-structures=false", "generate-structures=true")
                          # Le serveur efface tout animal quand cette ligne dit non.
                          .replace("spawn-animals=false", f"spawn-animals={str(FAUNA).lower()}")
                          + f"view-distance={os.environ.get('VUE', '10')}\n")
    if LIGHTS:
        essai_phares.settings()
    if PLAYER:
        threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                         daemon=True).start()
    if PETS:
        essai_familiers.settings()
    client = None
    others = []
    log = open(HOME / "console.log", "w")
    server = subprocess.Popen(["bash", "run.sh", "nogui"], cwd=HOME, stdout=log,
                              stderr=subprocess.STDOUT, stdin=subprocess.PIPE, text=True)
    try:
        started = time.time()
        while "Done (" not in (HOME / "console.log").read_text(errors="replace"):
            if server.poll() is not None or time.time() - started > 300:
                sys.exit("le serveur n'a pas démarré :\n"
                         + (HOME / "console.log").read_text(errors="replace")[-4000:])
            time.sleep(1)
        time.sleep(2)
        rcon = essai.Rcon()
        if CONQUEST:
            isles = read_chart()["iles"][:6]
            client = essai.join(rcon)
            conquer(rcon, isles)
            towns = [tuple(map(int, at)) for at in re.findall(  # avant l'arrêt : le journal repart de zéro
                r"(?:Port-Braise|Fort-Galet) fondé en (-?\d+), (-?\d+), (-?\d+)",
                (HOME / "console.log").read_text(errors="replace"))]
            os.killpg(client.pid, signal.SIGTERM)
            client = None
            server.communicate("stop\n", timeout=90)
            server = essai.start()
            crown_in_towns(essai.Rcon(), towns)
            check("après un redémarrage, le roi a bien ses six îles", "Couronne de la saison 1 : Les Embruns, avec 6 îles"
                  in (HOME / "console.log").read_text(errors="replace"))
        elif CROSSING:
            chart = read_chart()
            client = essai.join(rcon)
            crossing(rcon, chart)
        elif CHART:
            chart = read_chart()
            client = essai.join(rcon)
            charting(rcon, chart)
        elif BALANCE:
            client = essai.join(rcon)
            essai_equilibre.trial(rcon, BALANCE.split(","))
        elif PIECES:
            client = essai.join(rcon)
            essai_pieces.trial(rcon)
        elif TRINKETS:
            client = essai.join(rcon)
            essai_accessoires.trial(rcon)
        elif PROWS:
            client = essai.join(rcon)
            essai_proues.trial(rcon)
        elif KRAKEN:
            client = essai.join(rcon)
            essai_kraken.trial(rcon)
        elif MONSTERS:
            client = essai.join(rcon)
            essai_monstres.trial(rcon, parts=MONSTERS.split(","))
        elif FAUNA:
            chart = read_chart()
            client = essai.join(rcon)
            essai_faune.trial(rcon, chart["iles"])
        elif LIGHTS:
            chart = read_chart()
            client = essai.join(rcon)
            essai_phares.trial(rcon, chart, others)
        elif PETS:
            chart = read_chart()
            if set(essai_familiers.PARTS) & {"vol", "perroquet", "poses"}:
                others.append(essai.join(rcon, "Rival"))
            client = essai.join(rcon)
            essai_familiers.trial(rcon, chart["iles"])
        elif EVENTS:
            client = essai.join(rcon)
            essai_mer.trial(rcon)
        elif TRAFFIC:
            client = essai.join(rcon)
            essai_trafic.trial(rcon)
        elif WIND:
            client = essai.join(rcon)
            essai_vent.trial(rcon)
        elif CALLS:
            client = essai.join(rcon)
            essai_appels.trial(rcon)
        elif GALLEON:
            client = essai.join(rcon)
            (essai_appels.sink if "--galion-canon" in sys.argv else essai_appels.gold)(rcon)
        elif GHOST:
            client = essai.join(rcon)
            essai_appels.night(rcon)
        elif RACE:
            client = essai.join(rcon)
            essai_appels.peaceful(rcon, Pilot, bearing)
        elif YARD:
            client = essai.join(rcon)
            essai_chantier.trial(rcon)
        elif HANDS:
            client = essai.join(rcon)
            essai_marins.trial(rcon)
        elif PANEL:
            others.append(essai.join(rcon, "Rival"))
            client = essai.join(rcon)
            essai_panel.at_sea(rcon, others)
        elif CHESTS:
            client = essai.join(rcon)
            rival, play = essai_coffres.trial(rcon)
            others.append(rival)
            play()
        elif SPYGLASS:
            client = essai.join(rcon)
            essai_longue_vue.trial(rcon, Pilot)
        elif WELCOME:
            client = essai.join(rcon)
            essai_accueil.trial(rcon)
        else:
            found = trial(rcon)
        if PLAYER and not (BALANCE or CONQUEST or CROSSING or CHART or EVENTS or TRAFFIC or WIND or CALLS or RACE or GHOST or GALLEON or KRAKEN or HANDS or PIECES or TRINKETS or YARD or WELCOME or PANEL or FAUNA or PROWS or PETS or SPYGLASS or CHESTS or LIGHTS):
            # Le joueur vient après : chercher un climat au loin fige le serveur, et il serait déconnecté.
            client = essai.join(rcon)
            sail(rcon, *found)
        check("le serveur tourne toujours", server.poll() is None)
    finally:
        for one in others + [client] * bool(client):
            if one.poll() is None:
                os.killpg(one.pid, signal.SIGTERM)
        if server.poll() is None:
            server.communicate("stop\n", timeout=90)
        text = (HOME / "console.log").read_text(errors="replace")
        errors = [l for l in text.splitlines() if "ERROR" in l or "aterline" in l and "xception" in l]
        print("\n".join(["--- erreurs du journal"] + errors[-30:] + ["--- fin du journal"]))
    print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {f}" for f in essai.failures))
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
