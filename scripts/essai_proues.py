"""Les figures de proue, vues par un vrai client : sur chaque navire, posées, cassées, taillées, puis en mer.
Lancé par essai_monde.py --proues. COURT=couleurs : seulement les figures sous chaque livrée."""
import math, os, re, subprocess, time

import essai_chantier as yard
import essai_serveur as essai
from essai_mer import log, until
from essai_serveur import ROOT, check
from ports.etabli import read_nbt

DATA = ROOT / "forge/src/main/resources/data/waterline"
NAMES = [one.stem.removeprefix("proue_") for one in sorted((DATA / "recipes").glob("proue_*.json"))]
COATS = "sang", "nuit", "fantome"
# NAVIRES=yole,galion : ceux-là seulement, et les trois que mène le jeu.
SHIPS = [f"chantier/{name}" for name in yard.CHOSEN] + ["mer/pirate", "mer/marchand", "mer/marine"]


def figurehead(ship):
    """Sa figure, et où elle est sur le plan."""
    plan = read_nbt((DATA / f"structures/{ship}.nbt").read_bytes())
    return next((plan["palette"][one["state"]]["Name"], tuple(one["pos"])) for one in plan["blocks"]
                if ":proue_" in plan["palette"][one["state"]]["Name"])


def watch(rcon, eye, at, name, wait=2.5):
    rcon.quiet("tp Essai {:.2f} {:.2f} {:.2f} facing {:.2f} {:.2f} {:.2f}".format(*eye, *at))
    time.sleep(wait)
    essai.picture(name)


def holds(rcon, test):
    return "passed" in rcon.quiet(f"execute if {test}")


def timbers(rcon, port):
    """Sans livrée, la figure est du bois qui la porte."""
    x, y, z = port[0] + 600, 140, port[2]
    rcon.quiet(f"tp Essai {x + 6} {y} {z - 8}")
    time.sleep(8)
    for n, wood in enumerate(("spruce", "dark_oak", "birch", "cherry", "mangrove", "oak", "warped", "bamboo")):
        rcon.quiet(f"fill {x + 2 * n} {y} {z} {x + 2 * n} {y + 1} {z} {wood}_planks")
        rcon.quiet(f"setblock {x + 2 * n} {y} {z - 1} waterline:proue_loup[facing=north]")
    watch(rcon, (x + 11, y, z - 9), (x + 7, y + .5, z), "proue-bois", 3)


def at_sea(rcon, port, ships):
    """De vrais navires, à l'ancre, en bois puis sous chaque livrée."""
    for ship in ships:
        yard.quay(rcon, port)
        plan, labour, _, anchor, middle = yard.FLEET[ship]
        rcon.quiet("clear Essai")
        rcon.quiet(f"give Essai waterline:doubloon {plan}")
        essai.sailor(rcon, f"chantier acheter {ship}")
        rcon.quiet(f"give Essai waterline:doubloon {labour}")
        yard.draw_near(rcon, essai.sailor(rcon, f"chantier construire {ship}"))
        time.sleep(4)
        rcon.quiet("clear Essai")
        until(lambda: "marche : erre" in rcon.quiet(f"naval debug {yard.ship()}"), 30, 1)  # le galion s'assemble en plusieurs secondes
        boat = yard.Helm(rcon, yard.ship(), middle)
        check(f"{ship} : bien droit à l'ancre", re.search("gîte 0,0°", boat.debug))
        rcon.quiet("naval experience Essai 3300")  # le rang qui donne toutes les livrées
        boat.read()  # il a pu finir de se poser
        rcon.quiet("gamemode spectator Essai")
        subprocess.run(["xdotool", "key", "F1"], check=False)
        a, (_, (px, py, pz)) = math.radians(boat.cap), figurehead(f"chantier/{ship}")
        keel = float(re.search(r"coque monde y (-?[\d.]+)", boat.debug).group(1))

        def off(aside, along):
            """Un point du monde, depuis la figure : vers tribord, puis vers l'avant."""
            right, back = px + .5 - middle[0] + aside, pz + .5 - middle[1] - along
            return boat.x + right * math.cos(a) - back * math.sin(a), boat.z + right * math.sin(a) + back * math.cos(a)
        for name, aside, along, up in (("en-mer", -9, 10, 2), ("en-mer-large", -24, 20, 8)):
            (ex, ez), (fx, fz) = off(aside, along), off(0, 0)
            watch(rcon, (ex, keel + py + up - 1, ez), (fx, keel + py + 1, fz), f"proue-{ship}-{name}", 7)
        for coat in COATS:
            rcon.quiet(f"tp Essai {boat.x} {keel + py + 4} {boat.z}")
            time.sleep(1)
            check(f"{ship} : la livrée {coat} s'enfile", "allure" in essai.sailor(rcon, f"rang porter livree-{coat}"))
            (ex, ez), (fx, fz) = off(-5, 6), off(0, 0)
            watch(rcon, (ex, keel + py, ez), (fx, keel + py + 1, fz), f"proue-{ship}-{coat}", 4)
        subprocess.run(["xdotool", "key", "F1"], check=False)
        rcon.quiet(f"naval scuttle {boat.ship}")


def display(rcon, port):
    # Chaque navire posé en l'air, loin de tout : sa figure se voit de près et de trois quarts.
    x, y, z = port[0] + 600, 140, port[2]
    rcon.quiet(f"tp Essai {x} {y} {z}")
    time.sleep(8)
    for ship in SHIPS:
        kind, at = figurehead(ship)
        placed = rcon.quiet(f"place template waterline:{ship} {x} {y} {z}")
        spot = tuple(a + b for a, b in zip((x, y, z), at))
        check(f"{ship} : porte sa figure", holds(rcon, "block {} {} {} {}[facing=north]".format(*spot, kind)), placed)
        middle = [c + .5 for c in spot]
        middle[1] += .6
        name = ship.split("/")[1]
        watch(rcon, (middle[0] + 4, middle[1] - .8, middle[2] - 5), middle, f"proue-{name}", 3.5)
        watch(rcon, (middle[0] + 11, middle[1] + 2, middle[2] - 10), middle, f"proue-{name}-large", 1)
        for low in range(0, 60, 10):  # le jeu ne vide que 32 768 blocs à la fois
            rcon.quiet(f"fill {x} {y + low} {z} {x + 24} {y + low + 9} {z + 75} air")
        rcon.quiet("kill @e[type=item]")
    subprocess.run(["xdotool", "key", "F1"], check=False)

    # À la main : contre un mur, puis sur le sol.
    rcon.quiet(f"fill {x - 6} {y - 1} {z - 6} {x + 6} {y - 1} {z + 6} oak_planks")
    rcon.quiet(f"fill {x - 6} {y} {z + 3} {x + 6} {y + 2} {z + 3} spruce_planks")
    rcon.quiet("gamemode creative Essai")
    rcon.quiet("item replace entity Essai weapon.mainhand with waterline:proue_lion")
    look = "execute anchored eyes run tp Essai {} {} {} facing {} {} {}".format
    rcon.quiet(look(x + .5, y, z + .5, x + .5, y + 1.5, z + 3))
    time.sleep(2)
    essai.click()
    check("posée contre l'étrave, elle lui tourne le dos",
          holds(rcon, f"block {x} {y + 1} {z + 2} waterline:proue_lion[facing=north]"))
    rcon.quiet(look(x + .5, y, z + .5, x + .5, y, z - 1))
    time.sleep(1)
    essai.click()
    check("posée sur le pont, elle regarde devant",
          holds(rcon, f"block {x} {y} {z - 2} waterline:proue_lion[facing=north]")
          or holds(rcon, f"block {x} {y} {z - 1} waterline:proue_lion[facing=north]"))
    essai.picture("proue-posee")
    for n, name in enumerate(NAMES):
        rcon.quiet(f"item replace entity Essai container.{n} with waterline:proue_{name}" if n < 9
                   else f"item replace entity Essai weapon.offhand with waterline:proue_{name}")
    rcon.quiet("gamemode survival Essai")
    subprocess.run(["xdotool", "key", "e"], check=False)
    time.sleep(1.5)
    essai.picture("proue-inventaire")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    rcon.quiet("gamemode creative Essai")

    for name in NAMES:
        rcon.quiet("clear Essai")
        rcon.quiet(f"setblock {x} {y + 4} {z} waterline:proue_{name}")
        rcon.quiet(f"loot give Essai mine {x} {y + 4} {z} iron_axe")
        check(f"{name} : se reprend entière", essai.held(rcon, f"waterline:proue_{name}") == 1)
        check(f"{name} : sa recette est connue", "nlocked" in rcon.quiet(f"recipe give Essai waterline:proue_{name}"))


def trial(rcon):
    rcon("time set 3000")
    rcon("gamerule doDaylightCycle false")
    rcon("gamerule doMobSpawning false")
    port = until(lambda: re.search(r"Port-Braise fondé en (-?\d+), (-?\d+), (-?\d+)", log()), 60)
    port = tuple(map(int, port.groups()))
    rcon.quiet("gamemode spectator Essai")
    subprocess.run(["xdotool", "key", "F1"], check=False)
    subprocess.run("xdotool search --name Minecraft windowsize %@ 1280 720 windowmove %@ 0 0", shell=True, check=False)
    if os.environ.get("COURT") == "couleurs":
        timbers(rcon, port)
        at_sea(rcon, port, ("brick", "trois_mats"))
    else:
        display(rcon, port)
        at_sea(rcon, port, ("galion", "trois_mats"))
    bad = [line for line in (essai.HOME / "client-Essai.log").read_text(errors="replace").splitlines()
           if "proue" in line and re.search("WARN|ERROR|Missing|Unable", line)]
    check("le client lit tous les modèles", not bad, bad[:3] or "")
