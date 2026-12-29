#!/usr/bin/env python3
"""Joue les quêtes d'une île de départ, du début à la fin, avec un vrai serveur et un vrai client.

    xvfb-run -a -s "-screen 0 1280x720x24" python3 scripts/essai_quetes.py forge/build/libs/waterline-forge-X.jar [dossier] --ile DOSSIER --joueur [--seulement a,b]

« --ile » est le paquet de données de l'île, avec son quetes.json : l'essai lit les quêtes et fait ce qu'elles demandent.
Il parle à chacun en cliquant, essaie d'abord les mauvaises réponses, apporte, chasse, attrape, rame, barre et tire.
"""
import http.server, json, math, os, pathlib, re, shutil, signal, subprocess, sys, threading, time

AT = sys.argv.index("--ile")
ISLE = pathlib.Path(sys.argv[AT + 1]).resolve()
del sys.argv[AT:AT + 2]
ONLY = None
if "--seulement" in sys.argv:
    AT = sys.argv.index("--seulement")
    ONLY = sys.argv[AT + 1].split(",")
    del sys.argv[AT:AT + 2]

import essai_serveur as essai
from essai_serveur import HOME, check
from essai_import import reread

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

    def shot(self, name):
        if name not in self.shots:
            self.shots.add(name)
            essai.picture(name)

    def face(self, who):
        """Va devant quelqu'un, et lui parle."""
        at = [one["ou"] for one in self.isle.index["gens"] if one["nom"] == who][-1]
        x, y, z = self.isle.world(self.isle.beside(at))
        X, Y, Z = self.isle.world(at)
        one = f"@e[type=waterline:townsman,tag=waterline_ilien,x={X},y={Y},z={Z},distance=..2,sort=nearest,limit=1]"
        go(self.rcon, x, y + .1, z)
        for _ in range(40):
            time.sleep(.5)
            if "passed" in self.rcon.quiet(f"execute if entity {one}"):
                break
        time.sleep(1.2)
        self.rcon.quiet(f"execute as Essai at Essai anchored eyes facing entity {one} eyes run tp Essai ~ ~ ~ ~ ~")
        time.sleep(.8)
        essai.click()
        time.sleep(1)

    def answer(self, number):
        key(*["Tab"] * (number + 1), "Return")

    def pages(self, stage, name):
        """Lit chaque page ; à la première question, se trompe d'abord."""
        for i, page in enumerate(stage["dit"]):
            choices = page.get("choix", []) if isinstance(page, dict) else []
            right = next((n for n, one in enumerate(choices) if "faux" not in one), 0)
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
        self.face(first["qui"])
        if not tale.get("fil"):
            self.shot(f"quete-{name}-offre")
            self.answer(0)
        self.pages(first, name)
        for number, stage in enumerate(tale["etapes"][1:], 1):
            doing, _ = state(self.rcon)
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
        elif stage["quoi"] == "livraison":
            x, y, z, _ = self.isle.index["tableau"]
            go(self.rcon, self.isle.left + x + .5, y, self.isle.top + z + 1.5)
            time.sleep(3)
            self.shot(f"quete-{name}-guide")
            self.rcon.quiet("execute as Essai run contrat accepter courrier")
            board = [int(v) for v in re.search(r"Port-Braise fondé en (-?\d+), (-?\d+), (-?\d+)", essai_log()).groups()]
            go(self.rcon, board[0] + .5, board[1] + 1, board[2] + 1.5)
            time.sleep(6)
            print(self.rcon.quiet("execute as Essai run contrat livrer"), flush=True)
        else:
            self.aboard(stage["quoi"] == "canon")
        time.sleep(2.5)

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
