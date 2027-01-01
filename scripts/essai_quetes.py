#!/usr/bin/env python3
"""Joue les quêtes d'une île de départ, du début à la fin, avec un vrai serveur et un vrai client.

    xvfb-run -a -s "-screen 0 1280x720x24" python3 scripts/essai_quetes.py forge/build/libs/waterline-forge-X.jar [dossier] --ile DOSSIER --joueur [--seulement a,b]

« --ile » est le paquet de données de l'île, avec son quetes.json : l'essai lit les quêtes et fait ce qu'elles demandent.
Il parle à chacun en cliquant, essaie d'abord les mauvaises réponses, apporte, chasse, attrape, rame, barre et tire. Il livre une
cargaison, déterre un coffre, combat au-dessus de l'épave et prend une île. CHOIX=1 prend la deuxième réponse là où le jeu s'en souvient.
"""
import http.server, json, math, os, pathlib, re, shutil, signal, subprocess, sys, threading, time

AT = sys.argv.index("--ile")
ISLE = pathlib.Path(sys.argv[AT + 1]).resolve()
del sys.argv[AT:AT + 2]
ONLY = None
CHOICE = int(os.environ.get("CHOIX", 0))
if "--seulement" in sys.argv:
    AT = sys.argv.index("--seulement")
    ONLY = sys.argv[AT + 1].split(",")
    del sys.argv[AT:AT + 2]

import essai_serveur as essai
from essai_serveur import HOME, check
from essai_import import reread
from essai_kraken import ARM, HEAD, spot
from essai_monde import seaward
from essai_mer import until
from essai_monstres import CAPTAIN, CRAB, SAILORS, none, strike

FOLDER = ISLE / "data/waterline/structures/depart"
OPEN = ("air", "structure_void", "torch", "carpet", "flower", "grass", "fern", "water", "button", "lever", "sign", "banner", "rail")

# Barre, canon : en pleine mer sur la graine 2017.
OFFSHORE = {False: (760, 60), True: (760, 180)}


class Isle:
    def __init__(self, left, top):
        self.index, self.cells, _ = reread(FOLDER)
        self.left, self.top = left, top

    def solid(self, x, y, z):
        kind = self.cells.get((x + self.index["origine"][0], y, z + self.index["origine"][1]), ("minecraft:air",))[0]
        return kind.split(":")[1] != "grass_block" and not any(word in kind for word in OPEN) or "grass_block" in kind

    def beside(self, at):
        """Une case libre d'où l'on voit l'habitant, à deux pas."""
        x, y, z = at
        found = []
        for a in range(-3, 4):
            for c in range(-3, 4):
                far = math.hypot(a, c)
                for d in (0, 1, -1):
                    spot = (x + a, y + d, z + c)
                    if 1.2 <= far <= 3 and not self.solid(*spot) and not self.solid(spot[0], spot[1] + 1, spot[2]) \
                            and self.solid(spot[0], spot[1] - 1, spot[2]):
                        steps = [(x + .5 + a * t / 12, y + 1.6 + d * t / 12, z + .5 + c * t / 12) for t in range(1, 12)]
                        if not any(self.solid(*map(math.floor, step)) for step in steps):
                            found.append((abs(far - 2) + abs(d), spot))
        return min(found)[1] if found else (x + 1, y, z)

    def world(self, at):
        return self.left + at[0] + .5, at[1], self.top + at[2] + .5


def key(*names):
    for name in names:
        subprocess.run(["xdotool", "key", name], check=False)
        time.sleep(.12)
    time.sleep(.7)


def state(rcon):
    said = rcon.quiet("quetes voir Essai")
    doing = dict(re.findall(r"(\w+) (\d+)", said.partition("finies")[0].partition(":")[2]))
    return {k: int(v) for k, v in doing.items()}, [w for w in re.findall(r"\w+", said.partition("finies :")[2])]


def go(rcon, x, y, z):
    rcon.quiet(f"execute in minecraft:overworld run tp Essai {x} {y} {z}")


class Player:
    def __init__(self, rcon, isle, tales):
        self.rcon, self.isle, self.tales = rcon, isle, tales
        self.shots = set()
        self.marks = {}

    def shot(self, name):
        if name not in self.shots:
            self.shots.add(name)
            essai.picture(name)

    def face(self, who):
        """Va devant quelqu'un, et lui parle."""
        home = [one["ou"] for one in self.isle.index["gens"] if one["nom"] == who]
        if not home:
            self.visit(who)
            return
        at = home[-1]
        x, y, z = self.isle.world(self.isle.beside(at))
        X, Y, Z = self.isle.world(at)
        one = (f'@e[type=waterline:townsman,tag=waterline_ilien,name="{who}",x={X},y={Y},z={Z},distance=..14,'
               f"sort=nearest,limit=1]")
        go(self.rcon, x, y + .1, z)
        for _ in range(40):
            time.sleep(.5)
            if "passed" in self.rcon.quiet(f"execute if entity {one}"):
                break
        self.rcon.quiet(f"data merge entity {one} {{NoAI:1b}}")  # il flâne : qu'il attende, à sa place
        self.rcon.quiet(f"tp {one} {X} {Y} {Z}")
        time.sleep(1.2)
        self.rcon.quiet(f"execute as Essai at Essai anchored eyes facing entity {one} eyes run tp Essai ~ ~ ~ ~ ~")
        time.sleep(.8)
        essai.click()
        time.sleep(1)
        self.rcon.quiet(f"data merge entity {one} {{NoAI:0b}}")

    def visit(self, who):
        """Quelqu'un qui vit dans un port : on ne sait pas dans lequel, on va voir."""
        one = f'@e[type=waterline:townsman,tag=waterline_habitant,name="{who}",limit=1]'
        for name in ("Port-Braise", "Fort-Galet"):
            x, y, z = board(name)
            go(self.rcon, x + .5, y + 1, z + 1.5)
            if until(lambda: "passed" in self.rcon.quiet(
                    f"execute at Essai if entity {one[:-1]},distance=..160]"), 15, 1):
                break
        else:
            check(f"{who} est dans un des ports", False)
            return
        self.rcon.quiet(f"data merge entity {one} {{NoAI:1b}}")  # il se promène : qu'il attende
        for turn in range(0, 360, 45):  # le premier côté où rien ne gêne
            side = f"execute at {one} rotated {turn} 0"
            if all("passed" in self.rcon.quiet(f"{side} if block ^ ^{up} ^{far} air")
                   for up, far in ((0, 1.8), (1, 1.8), (0, 2.1), (1, 2.1), (1, 1))):
                break
        time.sleep(3)  # la ville arrive au client
        self.rcon.quiet(f"{side} run tp Essai ^ ^ ^1.8")
        time.sleep(1.5)
        self.rcon.quiet(f"execute as Essai at Essai anchored eyes facing entity {one} eyes run tp Essai ~ ~ ~ ~ ~")
        time.sleep(.8)
        essai.click()
        time.sleep(1)
        self.rcon.quiet(f"data merge entity {one} {{NoAI:0b}}")

    def answer(self, number):
        key(*["Tab"] * (number + 1), "Return")

    def pages(self, stage, name):
        """Lit chaque page ; à la première question, se trompe d'abord."""
        for i, page in enumerate(stage["dit"]):
            only = page.get("si", "") if isinstance(page, dict) else ""
            if only and self.marks.get(only.split("=")[0]) != only.split("=")[1]:
                continue
            choices = page.get("choix", []) if isinstance(page, dict) else []
            good = [n for n, one in enumerate(choices) if "faux" not in one] or [0]
            right = good[min(CHOICE, len(good) - 1)]
            if choices and "retient" in choices[right]:
                self.marks.update([choices[right]["retient"].split("=")])
            if only:
                self.shot(f"quete-{name}-{i}")
            if choices:
                self.shot(f"quete-{name}-{i}")
            wrong = next((n for n, one in enumerate(choices) if "faux" in one), None)
            if wrong is not None:
                before = state(self.rcon)
                self.answer(wrong)
                self.shot(f"quete-{name}-{i}-faux")
                check(f"{name} : une mauvaise réponse n'avance à rien", state(self.rcon) == before)
                self.answer(0)
            self.answer(right)

    def play(self, tale):
        name = tale["id"]
        first = tale["etapes"][0]
        begun = state(self.rcon)[0].get(name, 0)  # dans un monde gardé d'un essai arrêté en route
        if not begun:
            self.face(first["qui"])
            if not tale.get("fil"):
                self.shot(f"quete-{name}-offre")
                self.answer(0)
            self.pages(first, name)
        for number, stage in enumerate(tale["etapes"][1:], 1):
            if number < begun:
                continue
            doing, _ = state(self.rcon)
            if stage["faire"] == "fait" and doing.get(name) == number + 1:
                continue  # c'était déjà fait, pour une autre histoire : le jeu l'a vu avant nous
            if doing.get(name) != number:
                check(f"{name} : étape {number}", False, doing)
                return
            if number == 1:
                time.sleep(1.2)
                self.shot(f"quete-{name}-rappel")
            getattr(self, stage["faire"])(stage, f"{name}-{number}")
        doing, done = state(self.rcon)
        check(f"{name} : finie", name in done and name not in doing, (doing, done))

    # ------------------------------------------------------------------ chaque sorte d'étape

    def parler(self, stage, name):
        if stage.get("prix"):
            self.rcon.quiet("clear Essai waterline:doubloon")
            self.face(stage["qui"])
            self.pages(stage, name)
            self.shot(f"quete-{name}-pauvre")
            key("Escape")
            self.rcon.quiet(f"give Essai waterline:doubloon {stage['prix']}")
        self.face(stage["qui"])
        self.pages(stage, name)

    def apporter(self, stage, name):
        self.face(stage["qui"])
        self.shot(f"quete-{name}-manque")
        key("Escape")
        for item in stage["objets"]:
            self.rcon.quiet(f"give Essai {item}")
        self.face(stage["qui"])
        self.pages(stage, name)
        check("il a pris ce qu'on lui apporte", stage["objets"][0].split()[0] not in self.rcon.quiet("data get entity Essai Inventory"))

    def chasser(self, stage, name):
        for goal, prey in enumerate(stage["cibles"]):
            x, y, z = self.isle.world(prey["ou"])
            here = f"@e[type={prey['espece']},x={x},y={y},z={z},distance=..{prey['rayon'] + 14},sort=nearest,limit=1]"
            go(self.rcon, x, y + .1, z)
            time.sleep(6)
            for one in range(prey.get("combien", 1)):
                for _ in range(20):
                    if "passed" in self.rcon.quiet(f"execute if entity {here}"):
                        break
                    time.sleep(.5)
                else:
                    check(f"{name} : {prey['nom']} se montre", False)
                    return
                if one == 0:
                    self.rcon.quiet(f"execute at {here} run tp Essai ~2 ~ ~ facing entity {here} eyes")
                    time.sleep(1)
                    self.shot(f"quete-{name}-{goal}")
                if prey.get("attraper"):
                    self.rcon.quiet(f"data merge entity {here} {{NoAI:1b}}")
                    go(self.rcon, x, y + .1, z)
                    time.sleep(.6)
                    self.rcon.quiet(f"execute at Essai run tp {here} ^ ^ ^1.3")
                    time.sleep(.4)
                    self.rcon.quiet(f"execute as Essai at Essai anchored eyes facing entity {here} eyes run tp Essai ~ ~ ~ ~ ~")
                    time.sleep(.6)
                    essai.click()
                    time.sleep(.6)
                else:
                    self.rcon.quiet(f"damage {here} 200 minecraft:player_attack by Essai")
                    time.sleep(1.1)
        time.sleep(1)
        kinds = {prey["espece"] for prey in stage["cibles"]}
        drops = self.rcon.quiet("execute at Essai as @e[type=item,distance=..20] run data get entity @s Item.id")
        # Les feuillages du décor laissent tomber les leurs.
        check(f"{name} : rien à ramasser", not re.search(r'"minecraft:(?!\w*(sapling|stick|apple))', drops), drops)

    def aller(self, stage, name):
        before = state(self.rcon)
        for i, place in enumerate(stage["lieux"]):
            x, y, z = self.isle.world(place["ou"])
            go(self.rcon, x, y + .1, z)
            time.sleep(3)
            if stage.get("barque"):
                if i == 0:
                    check(f"{name} : à la nage, cela ne compte pas", state(self.rcon) == before)
                self.rcon.quiet(f'summon minecraft:boat {x} {y} {z} {{Tags:["essai"]}}')
                self.rcon.quiet("ride Essai mount @e[tag=essai,limit=1]")
                time.sleep(2.2)
                self.shot(f"quete-{name}-barque")
                self.rcon.quiet("ride Essai dismount")
                self.rcon.quiet("kill @e[tag=essai]")
            else:
                self.shot(f"quete-{name}-lieu")

    def fait(self, stage, name):
        if stage["quoi"] == "equipage":
            self.rcon.quiet("execute as Essai run equipage fonder Les Essayeurs")
        elif stage["quoi"] == "ile":
            self.conquer()
        elif stage["quoi"] == "cargaison":
            self.cargo(name)
        elif stage["quoi"] == "livraison":
            x, y, z, _ = self.isle.index["tableau"]
            go(self.rcon, self.isle.left + x + .5, y, self.isle.top + z + 1.5)
            time.sleep(3)
            self.shot(f"quete-{name}-guide")
            self.rcon.quiet("execute as Essai run contrat accepter courrier")
            x, y, z = board("Port-Braise")
            go(self.rcon, x + .5, y + 1, z + 1.5)
            time.sleep(6)
            print(self.rcon.quiet("execute as Essai run contrat livrer"), flush=True)
        else:
            self.aboard(stage["quoi"] == "canon")
        time.sleep(2.5)

    def cargo(self, name):
        """Les caisses de Port-Braise, à bord d'un navire amarré à Fort-Galet : la traversée a son propre essai."""
        x, y, z = board("Port-Braise")
        go(self.rcon, x + .5, y + 1, z + 1.5)
        time.sleep(4)
        self.rcon.quiet("execute as Essai at Essai run contrat abandonner")
        self.rcon.quiet("execute as Essai at Essai run contrat accepter cargaison")
        contract = re.search(r"Contrat: (\d+)", self.rcon.quiet("data get entity Essai Inventory"))
        check(f"{name} : la cargaison est remise", contract)
        chart = json.loads((HOME / "world/carte/iles.json").read_text())
        x, y, z = board("Fort-Galet")
        port = next(one["port"] for one in chart["iles"] if one["port"]["x"] == x and one["port"]["z"] == z)
        ux, uz = seaward(port, chart)
        go(self.rcon, x + 27.5 * ux, 64, z + 27.5 * uz)
        time.sleep(10)
        out = f"positioned {x + 38 * ux} 63 {z + 38 * uz}"
        ship = re.search(r"navire gréé (\d+)", self.rcon.quiet(f"execute as Essai {out} run naval testhull mouillage"))[1]
        time.sleep(10)
        a, b, c = essai.sump(self.rcon.quiet(f"naval debug {ship}"))
        for i in range(essai.held(self.rcon, "waterline:crate")):
            self.rcon.quiet(f"setblock {a + i % 3} {b + 3} {c + i // 3} waterline:crate{{Contrat:{contract[1]}}}")
        self.rcon.quiet("clear Essai waterline:crate")
        go(self.rcon, x + .5, y + 1, z + 1.5)
        time.sleep(4)
        said = self.rcon.quiet("execute as Essai at Essai run contrat livrer")
        check(f"{name} : la cargaison est livrée", "honoré" in said, said)
        self.rcon.quiet(f"naval scuttle {ship}")

    def conquer(self):
        chart = json.loads((HOME / "world/carte/iles.json").read_text())
        towns = [board(name) for name in ("Port-Braise", "Fort-Galet")]
        if "Les Essayeurs" not in self.rcon.quiet("execute as Essai run equipage"):
            self.rcon.quiet("execute as Essai run equipage fonder Les Essayeurs")
        time.sleep(1)
        key("Escape")  # l'écran de l'équipage s'est ouvert
        isle = next(one for one in chart["iles"] if all(math.dist((one["x"], one["z"]), (x, z)) > 400 for x, _, z in towns))
        go(self.rcon, isle["port"]["x"] + .5, 66, isle["port"]["z"] + .5)
        mast = until(lambda: re.search(re.escape(isle["nom"]) + r".*?(-?\d+), (-?\d+), (-?\d+)", masts()), 60, 1)
        if not mast:
            check("le mât de l'île se dresse", False, isle["nom"])
            return
        x, y, z = map(int, mast.groups())
        go(self.rcon, x + .5, y, z - 1.5)
        time.sleep(2)
        said = self.rcon.quiet("execute as Essai at Essai run ile hisser")
        check("le pavillon flotte", "flotte" in said, said)

    # ------------------------------------------------------------------ les monstres de l'histoire

    def affronter(self, stage, name):
        getattr(self, stage["monstre"])(stage, name)
        time.sleep(2)

    def crabe(self, stage, name):
        check(f"{name} : on a la carte du coffre", essai.held(self.rcon, "minecraft:filled_map") == 1)
        x, y, z = [int(v) for v in re.findall(r"trésor : promis sur .*? en (-?\d+), (-?\d+), (-?\d+)", essai_log())[-1]]
        go(self.rcon, x + .5, y + 4, z + 2.5)
        chest = lambda: "passed" in self.rcon.quiet(f"execute if block {x} {y} {z} minecraft:chest")
        check(f"{name} : le coffre est en terre", until(chest, 40, 1))
        self.shot(f"quete-{name}-guide")
        self.rcon.quiet(f"fill {x} {y + 1} {z} {x} {y + 4} {z} minecraft:air")
        self.rcon.quiet(f"execute anchored eyes run tp Essai {x + .5} {y + 1} {z + .5} 0 90")
        time.sleep(1)
        essai.click()
        time.sleep(1)
        key("Escape")
        comes = lambda: not none(self.rcon, "giant_crab")
        check(f"{name} : le grand crabe garde le coffre", until(comes, 8, .5))
        go(self.rcon, x + .5, y + 4, z + 6.5)
        self.rcon.quiet(f"execute as Essai at Essai anchored eyes facing entity {CRAB} eyes run tp Essai ~ ~ ~ ~ ~")
        time.sleep(1)
        self.shot(f"quete-{name}-crabe")
        before = state(self.rcon)
        self.rcon.quiet(f"tp {CRAB} {x} {y + 60} {z + 120}")  # perdu en route, sans être battu
        near = f"execute positioned {x} {y} {z} if entity @e[type=waterline:giant_crab,distance=..30]"
        check(f"{name} : il revient tant qu'on ne l'a pas battu", until(lambda: "passed" in self.rcon.quiet(near), 25, .5))
        check(f"{name} : et l'étape attend", state(self.rcon) == before)
        for _ in range(6):
            strike(self.rcon, CRAB, 2000)
            time.sleep(1)
            if none(self.rcon, "giant_crab"):
                break

    def lair(self, name, day):
        """Au-dessus de l'épave, sur un navire au mouillage."""
        x, z = map(int, re.search(r"une épave dort en (-?\d+), (-?\d+)", essai_log()).groups())
        self.rcon.quiet(f"time set {day}")
        self.rcon.quiet("gamemode spectator Essai")
        self.rcon.quiet(f"execute in minecraft:overworld run tp Essai {x + 45} 75 {z} 90 12")
        check(f"{name} : l'épave est là", until(lambda: "histoire : épave posée" in essai_log(), 40, 1))
        time.sleep(8)
        self.shot(f"quete-{name}-epave")
        ship = re.search(r"navire gréé (\d+)", self.rcon.quiet(
            f"execute as Essai positioned {x + 45} 63 {z} rotated 90 0 run naval testhull mouillage"))[1]
        time.sleep(4)
        self.deck(ship)
        return ship

    def deck(self, ship):
        x, z = [float(v) for v in re.search(r"· à (-?[\d.]+), (-?[\d.]+)", self.rcon.quiet(f"naval debug {ship}")).groups()]
        self.rcon.quiet("gamemode creative Essai")
        self.rcon.quiet(f"tp Essai {x + 1.5} 66 {z + 1.5} 90 0")

    def leave(self, ship):
        self.rcon.quiet("gamemode survival Essai")
        go(self.rcon, 0, 200, 0)
        self.rcon.quiet(f"naval scuttle {ship}")

    def kraken(self, stage, name):
        ship = self.lair(name, 2500)
        comes = lambda: not none(self.rcon, "kraken_arm")
        check(f"{name} : le kraken vient de lui-même", until(comes, 40, .5))
        before = state(self.rcon)
        self.rcon.quiet("naval evenement calme")
        check(f"{name} : il s'en va", until(lambda: none(self.rcon, "kraken_arm") and none(self.rcon, "kraken"), 15, 1))
        self.deck(ship)
        check(f"{name} : il revient après un répit", until(comes, 80, 1))
        check(f"{name} : et l'étape attend", state(self.rcon) == before)
        for _ in range(4):
            self.rcon.quiet("execute as @e[type=waterline:kraken_arm] run damage @s 100 minecraft:player_attack by Essai")
            time.sleep(3)
            if "passed" in self.rcon.quiet(f"execute if entity {HEAD}") and spot(self.rcon, HEAD)[1] > 50:
                self.shot(f"quete-{name}-tete")
            strike(self.rcon, HEAD, 2000)
            if "a vaincu le kraken" in essai_log():
                break
        time.sleep(1.5)
        self.shot(f"quete-{name}-vaincu")
        self.leave(ship)

    def noyes(self, stage, name):
        ship = self.lair(name, 2500)
        time.sleep(9)
        self.shot(f"quete-{name}-jour")
        check(f"{name} : personne en plein jour", none(self.rcon, "drowned_sailor"))
        self.rcon.quiet("time set 18000")
        self.deck(ship)
        check(f"{name} : la nuit, ils montent à bord", until(lambda: not none(self.rcon, "drowned_sailor"), 40, .5))
        self.shot(f"quete-{name}-nuit")
        strike(self.rcon, SAILORS, 100)
        until(lambda: not none(self.rcon, "drowned_captain"), 15, .5)
        time.sleep(1)
        self.rcon.quiet(f"execute as Essai at Essai anchored eyes facing entity {CAPTAIN} eyes run tp Essai ~ ~ ~ ~ ~")
        time.sleep(1)
        self.shot(f"quete-{name}-capitaine")
        for _ in range(4):
            strike(self.rcon, CAPTAIN, 2000)
            time.sleep(1.5)
        self.shot(f"quete-{name}-vaincu")
        self.leave(ship)

    # ------------------------------------------------------------------ à bord

    def aboard(self, armed):
        """Au large, loin de la rade : un navire d'essai, où l'on tient la barre ou sert une pièce."""
        x, z = OFFSHORE[armed]
        self.rcon.quiet(f"forceload add {x - 16} {z - 24} {x + 32} {z + 16}")
        self.rcon.quiet(f"setblock {x} 62 {z} minecraft:stone")
        go(self.rcon, x + .5, 63, z + .5)
        time.sleep(8)
        ship = re.search(r"navire gréé (\d+)", self.rcon.quiet(f"execute positioned {x} 63 {z} run naval testhull "
                                                               + ("canons" if armed else "rigged")))[1]
        time.sleep(15)
        state_ = self.rcon.quiet(f"naval debug {ship}")
        self.rcon.quiet("item replace entity Essai weapon.mainhand with minecraft:air")
        if armed:
            a, b, c = essai.sump(state_)
            self.rcon.quiet(f"tp Essai {x - .1} 65 {z - 7.5} -90 12")
            time.sleep(3)
            essai.cannon(self.rcon, f"{a + 6} {b + 3} {c + 8}")
            essai.click()
            time.sleep(1)
            essai.click("1")
        else:
            keel = essai.number(r"coque monde y ([\d.,]+)", state_)
            self.rcon.quiet(f"tp Essai {x}.5 {keel + 4.1:.1f} {z - 5.4} 180 45")
            time.sleep(3)
            essai.click()
            time.sleep(2)
            subprocess.run(["xdotool", "keydown", "d", "sleep", "0.4", "keyup", "d"], check=False)
        time.sleep(2)
        self.shot(f"quete-{'canon' if armed else 'barre'}-au-large")
        self.rcon.quiet("ride Essai dismount")
        self.rcon.quiet(f"naval scuttle {ship}")


def essai_log():
    return (HOME / "console.log").read_text(errors="replace")


def board(port):
    """Le tableau d'un port."""
    return [int(v) for v in re.search(port + r" fondé en (-?\d+), (-?\d+), (-?\d+)", essai_log()).groups()]


def masts():
    return "\n".join(line for line in essai_log().splitlines() if "mât" in line)


def main():
    shutil.rmtree(HOME / "world", ignore_errors=True)
    essai.install()
    settings = HOME / "server.properties"
    settings.write_text(settings.read_text().replace("level-type=minecraft\\:flat", "level-type=waterline\\:archipel\nlevel-seed=2017")
                        + "\nview-distance=8\nspawn-animals=true\n")
    shutil.copytree(ISLE, HOME / "world/datapacks/ile-de-depart", dirs_exist_ok=True)
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever, daemon=True).start()
    tales = json.loads((FOLDER / "quetes.json").read_text())["quetes"]
    client = server = None
    try:
        server = essai.start()
        rcon = essai.Rcon()
        for _ in range(110):
            built = re.search(r"L'île de départ est bâtie en (-?\d+), (-?\d+)", essai_log())
            if built:
                break
            time.sleep(1)
        index = json.loads((FOLDER / "ile.json").read_text())
        isle = Isle(int(built[1]) - index["largeur"] // 2, int(built[2]) - index["profondeur"] // 2)
        client = essai.join(rcon)
        subprocess.run("xdotool search --name Minecraft | tail -1 | xargs -I{} sh -c "
                       "'xdotool windowmove {} 0 0; xdotool windowsize {} 1280 720'", shell=True, check=False)
        for rule in ("doImmediateRespawn true", "keepInventory true", "doDaylightCycle false", "doWeatherCycle false"):
            rcon.quiet(f"gamerule {rule}")
        rcon.quiet("time set 6000")
        rcon.quiet("gamemode survival Essai")
        rcon.quiet("effect give Essai minecraft:resistance infinite 4 true")
        rcon.quiet("effect give Essai minecraft:night_vision infinite 0 true")
        player = Player(rcon, isle, tales)
        for tale in tales:
            if ONLY is None or tale["id"] in ONLY:
                print("---", tale["titre"], flush=True)
                if tale.get("besoin") == "couronne":
                    player.face(tale["etapes"][0]["qui"])
                    key("Escape")
                    check("sans couronne, cette quête ne se propose pas", tale["id"] not in state(rcon)[0])
                    rcon.quiet("naval couronner")
                    time.sleep(3)
                player.play(tale)
        check("toutes les quêtes ont été lues", f"quêtes : {len(tales)} lues" in essai_log(),
              re.findall(r"quête.*laissée.*", essai_log())[:5])
        before = state(rcon)
        rcon.quiet("save-all flush")
        rcon.quiet("reload")
        time.sleep(3)
        check("relire les paquets ne perd rien", state(rcon) == before)
        check("le client n'a pas planté", client.poll() is None)
        check("le serveur tourne toujours", server.poll() is None)
        print(rcon.quiet("forge tps"), before, flush=True)
    finally:
        if client:
            os.killpg(client.pid, signal.SIGTERM)
        if server and server.poll() is None:
            server.communicate("stop\n", timeout=90)
        print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {f}" for f in essai.failures))
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
