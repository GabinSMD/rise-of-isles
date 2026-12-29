"""Les récompenses de rang, portées et hissées par un vrai client. Lancé par essai_monde.py --pieces."""
import contextlib, math, os, re, shutil, subprocess, time

import essai_mer
import essai_rang
import essai_serveur as essai
from essai_serveur import check, number

SEA = essai_mer.SEA
KEEL = 57           # la coque du pirate s'enfonce de six blocs
MAST = 7, 22        # son grand mât, dans le plan
TOP = 37


def key(name, wait=1.):
    subprocess.run(["xdotool", "key", name], check=False)
    time.sleep(wait)


def held(name, seconds):
    subprocess.run(["xdotool", "keydown", name], check=False)
    time.sleep(seconds)
    subprocess.run(["xdotool", "keyup", name], check=False)


def look(rcon, x, y, z, at):
    aim(rcon, x, y, z, at)
    time.sleep(2)


def aim(rcon, x, y, z, at):
    rcon(f"execute anchored eyes run tp Essai {x} {y} {z} facing {at[0]} {at[1]} {at[2]}")


def widen():
    """La fenêtre sur tout l'écran : les captures sont faites pour être montrées."""
    subprocess.run("xdotool search --name Minecraft | tail -1 | xargs -I{} sh -c "
                   "'xdotool windowmove {} 0 0; xdotool windowsize {} 1280 720'", shell=True, check=False)
    time.sleep(2)


def ashore(rcon):
    """Sur une petite place de planches, au large."""
    x, z = SEA[0] + 80, SEA[1]
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x} 75 {z} 0 0")
    time.sleep(10)
    rcon(f"fill {x - 12} 69 {z - 12} {x + 12} 69 {z + 12} minecraft:spruce_planks")
    rcon(f"fill {x - 12} 70 {z + 12} {x + 12} 76 {z + 12} minecraft:stripped_dark_oak_wood")
    rcon(f"tp Essai {x} 70 {z} 0 0")
    rcon("naval experience Essai 3300")
    screen(rcon)
    widen()
    rcon(f"tp Essai {x} 70 {z} 0 0")
    check("le singe se porte", "suit" in essai.sailor(rcon, "rang porter singe"))
    check("la tenue aussi", "armure" in essai.sailor(rcon, "rang porter flibustier"))
    time.sleep(4)
    subprocess.run(["xdotool", "key", "F1"], check=False)
    essai.picture("pieces-1-singe-premiere-personne")
    # Il marche derrière lui, puis s'assoit.
    held("w", 1.2)
    essai.picture("pieces-2-singe-course")
    time.sleep(5)
    for n, (dx, dz) in enumerate(((1.6, 1.6), (-1.7, 1), (0, -2))):
        look(rcon, x + 3 + dx, 70, z + 3 + dz, (x + 3, 70.3, z + 3))
        rcon("execute as Essai at @s run tp @s ~ ~ ~ ~ 28")
        time.sleep(4)
        essai.picture(f"pieces-3-singe-{n}")
    essai.sailor(rcon, "rang ranger singe")
    rcon(f"tp Essai {x} 70 {z} 35 6")
    key("F5", 2)
    essai.picture("pieces-4-tenue-dos")
    key("F5", 2)
    essai.picture("pieces-4-tenue-face")
    for metal in ("iron", "diamond"):
        for slot, piece in (("head", "helmet"), ("chest", "chestplate"), ("legs", "leggings"), ("feet", "boots")):
            rcon(f"item replace entity Essai armor.{slot} with minecraft:{metal}_{piece}")
        time.sleep(1)
        essai.picture(f"pieces-5-tenue-{metal}")
    rcon("clear Essai")
    check("et le manteau", "épaules" in essai.sailor(rcon, "rang porter manteau"))
    time.sleep(2)
    essai.picture("pieces-6-manteau-face")
    key("F5")
    key("F5")
    time.sleep(1)
    essai.picture("pieces-6-manteau-dos")
    subprocess.run(["xdotool", "keydown", "w"], check=False)
    time.sleep(.9)
    essai.picture("pieces-6-manteau-marche")
    subprocess.run(["xdotool", "keyup", "w"], check=False)
    essai.sailor(rcon, "rang porter singe")
    rcon(f"tp Essai {x} 70 {z} 180 10")
    subprocess.run(["xdotool", "keydown", "shift"], check=False)
    time.sleep(2)
    essai.picture("pieces-7-singe-epaule")
    subprocess.run(["xdotool", "keyup", "shift"], check=False)
    key("F5")
    key("F5")
    key("F1")


def hoisted(rcon):
    """Le grand pavillon posé à la main en haut du grand mât, puis le navire prend la mer avec."""
    x, z = SEA
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 90 {z}")
    time.sleep(15)
    rcon(f"fill {x - 3} 49 {z - 3} {x + 17} 62 {z + 39} water")  # une algue suffit à l'amarrer au fond
    rcon(f"place template waterline:mer/pirate {x} {KEEL} {z}")
    rcon(f"fill {x + 7} {KEEL + 34} {z + 25} {x + 7} {KEEL + 41} {z + 36} air")
    rcon(f"setblock {x + MAST[0]} {KEEL + 38} {z + MAST[1]} air")  # le pavillon de son plan
    for low in range(KEEL, KEEL + 41, 20):
        rcon(f"fill {x} {low} {z} {x + 14} {low + 19} {z + 36} air replace minecraft:structure_block")
    check("le pavillon se prend", "hisser" in essai.sailor(rcon, "rang prendre pavillon"))
    mx, my, mz = x + MAST[0], KEEL + TOP, z + MAST[1]
    while "passed" not in rcon.quiet(f"execute if block {mx} {my} {mz} air") and my < KEEL + 42:
        my += 1
    rcon("gamemode creative Essai")
    aim(rcon, mx + 1.8, my - .2, mz + .5, (mx + .5, my, mz + .5))
    time.sleep(6)
    essai.click()
    essai.picture("pieces-8-pose")
    check("il se pose en haut du mât", "passed" in rcon(f"execute if block {mx} {my} {mz} waterline:great_flag"))
    subprocess.run(["xdotool", "key", "F1"], check=False)
    rcon("gamemode spectator Essai")
    for n, spot in enumerate(((mx + 9, my + 2, mz + 9), (mx + 34, my - 14, mz + 26), (mx - 5, my + 3, mz + 6))):
        look(rcon, *spot, (mx + .5, my + (1 if n != 1 else -12), mz + .5))
        essai.picture(f"pieces-9-pavillon-{n}")
    key("F1")


def underway(rcon):
    """Le même, sur un pirate qui fait route : l'étoffe doit filer vers l'arrière et suivre la gîte."""
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {SEA[0]} 90 {SEA[1] + 260}")
    time.sleep(12)
    check("un pirate prend la mer", essai_mer.order(rcon, "pirate"))
    ship = essai_mer.voyagers(rcon)[-1]
    found = essai_mer.until(lambda: re.search(r"point bas \((-?\d+),(-?\d+),(-?\d+)\)",
                                              rcon.quiet(f"naval debug {ship}")), 30)
    x, y, z = map(int, found.groups())

    def mast(px, py, pz):
        return "passed" in rcon.quiet(f"execute if block {px} {py} {pz} waterline:mast")
    # Son grand mât dépasse tous les autres : lui seul est encore là trente-trois blocs plus haut.
    spots = [(x + a, z + b) for far in range(-26, 27) for side in range(-4, 5) for a, b in ((far, side), (side, far))]
    top = next(((px, pz) for px, pz in spots if mast(px, y + 33, pz)), None)
    check("on trouve son grand mât", top, top)
    px, pz = top
    py = y + 33
    while py < y + 45 and "passed" not in rcon.quiet(f"execute if block {px} {py} {pz} waterline:great_flag"):
        py += 1
    check("son pavillon y flotte", py < y + 45)
    key("F1")
    for n, (dx, dy, dz) in enumerate(((12, 40, 10), (-14, 43, -9), (34, 22, 30), (24, 6, -26))):
        (at, along), cap = essai_mer.pose(rcon, ship)
        look(rcon, at + dx, 63 + dy, along + dz, (at, 63 + (38 if n < 2 else 18), along))
        print("cap", round(cap, 2))
        essai.picture(f"pieces-11-en-mer-{n}")
    print("allure", essai.speed(rcon(f"naval debug {ship}")))
    # Toute sa toile s'affale puis se hisse, en route.
    (at, along), cap = essai_mer.pose(rcon, ship)
    ahead = math.sin(cap), -math.cos(cap)
    look(rcon, at + 34 * ahead[0] - 34 * ahead[1], 82, along + 34 * ahead[1] + 34 * ahead[0],
         (at + 14 * ahead[0], 82, along + 14 * ahead[1]))
    with film("voiles-film-mer"):
        for hoisted in ("false", "true"):
            for low in range(y, y + 41, 14):
                rcon(f"fill {px - 24} {low} {pz - 24} {px + 24} {low + 12} {pz + 24} "
                     f"waterline:sail[black=true,hoisted={hoisted}] replace waterline:sail")
            time.sleep(4)
    key("F1")


@contextlib.contextmanager
def film(name):
    """Une courte vidéo de l'écran, si ffmpeg est là."""
    if not shutil.which("ffmpeg"):
        yield
        return
    camera = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "x11grab", "-framerate", "20", "-video_size",
                               "1280x720", "-i", os.environ["DISPLAY"], "-c:v", "libx264", "-pix_fmt", "yuv420p",
                               "-crf", "22", "-movflags", "+faststart", str(essai.HOME / f"{name}.mp4")],
                              stdin=subprocess.PIPE)
    time.sleep(1)
    yield
    camera.communicate(b"q")


def working(rcon):
    """Une voile montée bloc par bloc sous sa vergue, puis hissée et affalée d'un clic, par le joueur."""
    x, y, z = SEA[0] + 80, 70, SEA[1] - 40
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x} 75 {z} 0 0")
    time.sleep(10)
    rcon(f"fill {x - 9} {y - 1} {z - 4} {x + 9} {y - 1} {z + 14} minecraft:spruce_planks")
    rcon(f"fill {x} {y} {z + 8} {x} {y + 12} {z + 8} waterline:mast")
    rcon(f"fill {x - 5} {y + 9} {z + 7} {x + 5} {y + 9} {z + 7} waterline:yard[axis=x]")
    rcon("item replace entity Essai weapon.mainhand with waterline:sail 64")
    eye = (x + .5, y + 1, z - 2.5)
    with film("voiles-film-chantier"):
        aim(rcon, *eye, (x + .5, y + 5, z + 7))
        for down in range(1, 8):
            rcon(f"fill {x - 5} {y + 9 - down} {z + 7} {x + 5} {y + 9 - down} {z + 7} waterline:sail")
            time.sleep(.3)
        essai.picture("voiles-chantier")
        rcon("item replace entity Essai weapon.mainhand with air")
        rcon(f"setblock {x + 3} {y + 7} {z + 3} minecraft:barrier")  # une vergue se manœuvre de près
        for n, name in enumerate(("hissee", "affalee")):
            rcon("gamemode creative Essai")
            aim(rcon, x + 3.5, y + 8, z + 3.5, (x + 3.5, y + 9.5, z + 7.2))
            time.sleep(1.5)
            essai.click()
            rcon("gamemode spectator Essai")
            aim(rcon, *eye, (x + .5, y + 5, z + 7))
            essai.picture(f"voiles-{name}-0")
            time.sleep(3)
            essai.picture(f"voiles-{name}-1")
            state = "true" if n == 0 else "false"
            check(f"un clic : toute la voile est {name}", all("passed" in rcon.quiet(
                f"execute if block {x + side} {y + 9 - down} {z + 7} waterline:sail[hoisted={state}]")
                for side in (-5, 0, 5) for down in (1, 7)))


def canvas(rcon):
    """Les voiles des deux navires, à l'ancre dans un ciel vide : neuves, trouées, usées, repliées, puis une flotte."""
    x, z = SEA[0] + 140, SEA[1]
    y = 80
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 100 {z}")
    time.sleep(12)
    for n, kind in enumerate(("pirate", "marchand")):
        at = x + 40 * n
        rcon(f"place template waterline:mer/{kind} {at} {y} {z}")
        for low in range(y, y + 41, 20):
            rcon(f"fill {at} {low} {z} {at + 14} {low + 19} {z + 44} air replace minecraft:structure_block")
    key("F1")

    def shots(name, at, spots):
        for n, (dx, dy, dz) in enumerate(spots):
            look(rcon, at + 7 + dx, y + dy, z + 20 + dz, (at + 7, y + 21, z + 20))
            essai.picture(f"voiles-{name}-{n}")
    around = (24, 24, -34), (-26, 18, 32), (0, 20, -48), (42, 22, 0)
    shots("pirate", x, around)
    shots("marchand", x + 40, around)
    # Un boulet arrache trois blocs de la grand-voile, un grain use le reste d'un bord.
    rcon(f"fill {x + 4} {y + 19} {z + 7} {x + 5} {y + 20} {z + 12} air replace waterline:sail")
    for wear, low in ((3, 8), (1, 11)):
        rcon(f"fill {x + low} {y + 16} {z + 7} {x + low + 2} {y + 23} {z + 12} "
             f"waterline:sail[hoisted=true,black=true,integrity={wear}] replace waterline:sail")
    shots("trouees", x, ((8, 22, -30), (-10, 20, 24)))
    for low in (y, y + 20):
        rcon(f"fill {x} {low} {z} {x + 14} {low + 19} {z + 40} waterline:sail[hoisted=false,black=true] "
             "replace waterline:sail")
    shots("repliees", x, around[:1])
    # Un toit de toile, ce n'est pas une voile : ses blocs doivent rester visibles, hissés ou repliés.
    rcon(f"fill {x + 4} {y + 45} {z - 20} {x + 12} {y + 45} {z - 12} waterline:sail[hoisted=true]")
    rcon(f"fill {x + 16} {y + 45} {z - 20} {x + 24} {y + 45} {z - 12} waterline:sail[hoisted=false,black=true]")
    look(rcon, x + 14, y + 53, z - 32, (x + 14, y + 45, z - 16))
    essai.picture("voiles-toits")
    for n in range(8):
        rcon(f"place template waterline:mer/pirate {x - 60 + 25 * n} {y} {z + 60}")
    look(rcon, x + 20, y + 40, z - 30, (x + 20, y + 15, z + 60))
    time.sleep(8)
    essai.picture("voiles-flotte")
    key("F1")


def screen(rcon):
    rcon("gamemode creative Essai")
    essai.sailor(rcon, "rang")
    time.sleep(2)
    for row, name in enumerate(essai_rang.ROWS):
        essai.screen_click(155, 81 + 12 * row)
        essai.picture(f"pieces-12-ecran-{name}")
    key("Escape")
    key("e", 2)
    essai.picture("pieces-13-inventaire")
    key("Escape")


PLANS = {"pirate": (7, 15, 28), "marchand": (7, 10, 35)}  # leur barre


def launched(rcon, kind, x, z):
    """Un navire de nos plans, à flot, dont Essai prend la barre."""
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x + 7} 90 {z + 20}")
    time.sleep(12)
    rcon(f"fill {x - 3} 49 {z - 3} {x + 17} 62 {z + 46} water")  # une algue suffit à l'amarrer au fond
    rcon(f"place template waterline:mer/{kind} {x} {KEEL} {z}")
    for low in range(KEEL, KEEL + 43, 20):
        rcon(f"fill {x} {low} {z} {x + 14} {low + 19} {z + 45} air replace minecraft:structure_block")
    dx, dy, dz = PLANS[kind]
    rcon(f"fill {x + dx} {KEEL + dy - 3} {z + dz} {x + dx} {KEEL + dy - 1} {z + dz} dark_oak_planks replace air")
    rcon("gamemode creative Essai")
    aim(rcon, x + dx + .5, KEEL + dy, z + dz + 2, (x + dx + .5, KEEL + dy + .5, z + dz + .5))
    time.sleep(2)
    essai.click()
    essai.picture(f"livrees-0-barre-{kind}")
    time.sleep(3)
    rcon("gamemode spectator Essai")
    check(f"un {kind} est à flot, et à Essai", "passed" in rcon.quiet(
        f"execute unless block {x + dx} {KEEL + dy} {z + dz} waterline:helm"))


def liveries(rcon):
    """Les livrées : l'écran et sa maquette, un pirate pris et rhabillé en route, puis une flotte."""
    x, z = SEA
    names = "sang", "nuit", "fantome"
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 90 {z}")
    time.sleep(12)
    check("à terre, rien à habiller", "à bord" in essai.sailor(rcon, "rang porter livree-sang"))
    check("un pirate prend la mer", essai_mer.order(rcon, "pirate"))
    ship = essai_mer.voyagers(rcon)[-1]
    time.sleep(8)
    (at, along), _ = essai_mer.pose(rcon, ship)
    rcon(f"tp Essai {at} 74 {along}")
    check("pas celui d'un autre", "pas à vous" in essai.sailor(rcon, "rang porter livree-sang"))
    rcon("gamemode creative Essai")
    essai_mer.seize(rcon, ship)
    rcon("ride Essai dismount")
    rcon("gamemode spectator Essai")

    def beside():
        (at, along), _ = essai_mer.pose(rcon, ship)
        rcon(f"tp Essai {at} 74 {along} 0 0")

    def wear(order, word):
        beside()
        return word in essai.sailor(rcon, f"rang {order}")

    beside()
    time.sleep(3)
    essai.sailor(rcon, "rang")
    time.sleep(2)
    for name in names:
        essai.screen_click(155, 81 + 12 * essai_rang.ROWS.index(name))
        time.sleep(1)
        essai.picture(f"livrees-1-ecran-{name}")
    beside()
    time.sleep(1)
    essai.screen_click(323, 229)
    time.sleep(1)
    essai.picture("livrees-1-habille")
    check("le bouton habille le navire", "livrée : Livrée fantôme" in rcon.quiet(f"naval debug {ship}"))
    essai.screen_click(323, 199)
    widen()
    essai.picture("livrees-2-grand")
    key("Escape")
    key("Escape")
    key("F1")

    def shots(name):
        time.sleep(3)
        for n, (ahead, side, up) in enumerate(((34, 26, 12), (-30, -26, 16), (10, 9, 10))):
            (at, along), cap = essai_mer.pose(rcon, ship)
            fx, fz = math.sin(cap), -math.cos(cap)
            look(rcon, at + ahead * fx - side * fz, 66 + up, along + ahead * fz + side * fx, (at, 76 if n < 2 else 70, along))
            essai.picture(f"livrees-3-{name}-{n}")
    for name in names:
        check(f"la livrée {name} s'enfile", wear(f"porter livree-{name}", "allure"))
        shots(name)
    check("elle se retire", wear("ranger livree-nuit", "bois"))
    shots("bois")
    wear("porter livree-nuit", "allure")
    for n in range(6):  # bâtis à la va-vite, ils coulent : assez longtemps pour être vus ensemble
        launched(rcon, "marchand" if n == 2 else "pirate", x - 25 * n, z)
        rcon(f"tp Essai {x + 7 - 25 * n} 74 {z + 20} 0 0")
        time.sleep(1)
        check(f"navire {n + 2} habillé", "allure" in essai.sailor(rcon, f"rang porter livree-{names[n % 3]}"))
    look(rcon, x - 10, 96, z - 50, (x - 55, 70, z + 20))
    time.sleep(6)
    essai.picture("livrees-5-flotte")
    key("F1")
    key("F3", 3)
    essai.picture("livrees-5-flotte-mesure")
    key("F3")


def trial(rcon):
    rcon("time set 2500")
    rcon("gamerule doDaylightCycle false")
    rcon("weather clear")
    if os.environ.get("COURT"):
        rcon("naval experience Essai 3300")
        if os.environ["COURT"] == "livrees":
            liveries(rcon)
            return
        widen()
    else:
        ashore(rcon)
    working(rcon)
    if os.environ.get("COURT") == "manoeuvre":
        underway(rcon)
        return
    canvas(rcon)
    if os.environ.get("COURT") != "voiles":
        hoisted(rcon)
    underway(rcon)
