"""Les familiers, vus par deux vrais clients. Lancé par essai_monde.py --familiers.
FAMILIERS=singe,vol,perroquet,ermite,navire,sauvage,voile,poses choisit les parties."""
import math, os, re, subprocess, time

import essai_mer
import essai_serveur as essai
from essai_mer import log, place, until
from essai_serveur import HOME, check, held, number

PARTS = os.environ.get("FAMILIERS", "singe,vol,perroquet,ermite,navire,sauvage,voile,poses").split(",")
PET = "@e[type=waterline:familiar,limit=1,sort=nearest]"
# Sans attente ni hasard : les délais sont vérifiés par LarcenyTest.
SETTINGS = ("[familiers]\nchancesDApprivoiser = 100\nsauvages = {wild}\nsecondesDeBouderie = 8\n"
            "[singe]\nminutesEntreDeuxVols = 0\nminutesDeRepitDuVole = 0\nsecondesEntreDeuxMonstres = 0\n"
            "[ermite]\nsecondesEntreDeuxFouilles = 5\n")
FLOOR = 150


def settings():
    folder = HOME / "world/serverconfig"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "waterline-familiers.toml").write_text(SETTINGS.replace("{wild}", "2" if "sauvage" in PARTS else "0"))


def count(rcon, what):
    return int(number(r"count: (\d+)", rcon.quiet(f"execute if entity {what}")) or 0)


def has(rcon, who, item):
    return int(number(r"(\d+) matching", rcon.quiet(f"clear {who} {item} 0")) or 0)


def spot(rcon, who):
    return [float(v) for v in re.findall(r"(-?[\d.]+)d", rcon.quiet(f"data get entity {who} Pos"))]


def face(rcon, x, y, z, target):
    rcon.quiet(f"execute positioned {x} {y} {z} facing entity {target} eyes run tp Essai ~ ~ ~ ~ ~")
    rcon.quiet(f"execute as Essai at @s anchored eyes facing entity {target} eyes run tp @s ~ ~ ~ ~ ~")
    time.sleep(.6)


def hold(rcon, item):
    rcon.quiet(f"item replace entity Essai hotbar.0 with {item}")
    subprocess.run(["xdotool", "key", "1"], check=False)
    time.sleep(.3)


def click():
    subprocess.run(["xdotool", "click", "3"], check=False)


def ready(rcon):
    """Ni course en cours ni prise en main : ce qui traîne l'occuperait."""
    rcon.quiet("kill @e[type=item]")
    until(lambda: "NONE" in rcon.quiet(f"data get entity {PET} Course")
          and "Found no" in rcon.quiet(f"data get entity {PET} Porte"), 8, .2)


def meadow(rcon, isles):
    """Un pré dans le ciel, loin des ports."""
    isle = [one for one in isles if one["climat"] == "chaud"][-1]
    x, y, z = isle["x"], FLOOR, isle["z"]
    rcon("gamemode spectator Essai")
    rcon.quiet("gamemode spectator Rival")
    rcon(f"tp @a {x} {y + 1} {z}")
    time.sleep(8)
    rcon(f"fill {x - 24} {y - 1} {z - 24} {x + 24} {y - 1} {z + 24} minecraft:grass_block")
    rcon(f"fill {x - 24} {y} {z - 24} {x + 24} {y + 6} {z + 24} minecraft:air")
    rcon("kill @e[type=item]")
    rcon("effect give @a minecraft:resistance 9999 9 true")
    rcon("effect give @a minecraft:saturation 9999 1 true")
    rcon("gamemode survival Essai")
    rcon.quiet("gamemode survival Rival")
    return x, y, z


def adopt(rcon, species, at):
    x, y, z = at
    rcon(f"tp Essai {x + .5} {y} {z + .5} 0 0")
    return rcon(f"naval familier donner Essai {species}")


# ------------------------------------------------------------------ le singe

def monkey(rcon, at):
    x, y, z = at
    rcon("clear Essai")
    rcon(f"tp Rival {x - 20} {y} {z - 20}")
    rcon(f"summon waterline:familiar {x + 2.5} {y} {z + .5} {{Espece:\"singe\",Robe:0}}")
    hold(rcon, "waterline:ananas 4")
    face(rcon, x + .5, y, z + .5, PET)
    essai.picture("familiers-1-sauvage")
    click()
    time.sleep(1.5)
    check("un ananas l'apprivoise", "adopte" in log() and has(rcon, "Essai", "waterline:ananas") == 3)
    check("et le sifflet vient avec", has(rcon, "Essai", "waterline:sifflet") == 1)
    rcon(f"tp Essai {x + .5} {y} {z + .5} 0 0")
    time.sleep(3)
    check("il descend de l'épaule", "0b" in rcon(f"data get entity {PET} Perche"))
    time.sleep(1)
    started = time.time()
    rcon(f"summon item {x + .5} {y} {z + 8.5} {{Item:{{id:\"minecraft:emerald\",Count:3b}},PickupDelay:0}}")
    until(lambda: "Porte" in rcon.quiet(f"data get entity {PET}"), 6, .1)
    essai.picture("familiers-2-rapporte")
    check("il rapporte ce qui traîne", until(lambda: has(rcon, "Essai", "minecraft:emerald") == 3, 10, .2))
    print(f"MESURE ramassage à 8 blocs : {time.time() - started:.1f} s")
    mine = re.search(r"\[I;[^\]]+\]", rcon.quiet("data get entity Essai UUID")).group(0)
    rcon(f"summon item {x + .5} {y} {z + 8.5} {{Item:{{id:\"minecraft:apple\",Count:1b}},PickupDelay:0,Thrower:{mine}}}")
    time.sleep(5)
    check("mais laisse ce qu'on a jeté exprès", has(rcon, "Essai", "minecraft:apple") == 0)
    rcon("kill @e[type=item]")
    hold(rcon, "waterline:sifflet")
    rcon(f"tp Essai {x + .5} {y} {z + .5} 180 -30")
    time.sleep(1)
    click()
    time.sleep(2.5)
    essai.picture("familiers-3-ordres")
    subprocess.run("xdotool key Tab; sleep .3; xdotool key Return", shell=True, check=False)
    time.sleep(2)
    essai.picture("familiers-3-ordres-apres")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    time.sleep(1)
    rcon(f"summon item {x + .5} {y} {z + 8.5} {{Item:{{id:\"minecraft:apple\",Count:1b}},PickupDelay:0}}")
    time.sleep(5)
    check("l'ordre « ne ramasse plus rien » compte", has(rcon, "Essai", "minecraft:apple") == 0)
    rcon("kill @e[type=item]")
    click()
    time.sleep(1.5)
    subprocess.run("xdotool key Tab; sleep .3; xdotool key Return; sleep 1; xdotool key Escape", shell=True, check=False)
    time.sleep(1)


def theft(rcon, at):
    x, y, z = at
    if not count(rcon, "@e[type=waterline:familiar]"):
        adopt(rcon, "singe", at)
    rcon("clear Essai")
    rcon("clear Rival")
    hold(rcon, "waterline:sifflet")
    # un monstre
    rcon(f"summon skeleton {x + .5} {y} {z + 9.5} {{NoAI:1b,Silent:1b,Tags:[cible],ArmorItems:[{{}},{{}},{{}},{{id:\"stone_button\",Count:1b}}]}}")
    face(rcon, x + .5, y, z + .5, "@e[tag=cible,limit=1]")
    click()
    check("pointé sur un squelette, il lui fait les poches", until(
        lambda: "waterline_vole: 1b" in rcon.quiet("data get entity @e[tag=cible,limit=1]"), 8, .3))
    time.sleep(4)
    rcon("kill @e[tag=cible]")
    rcon("kill @e[type=item]")
    # un joueur
    rcon("item replace entity Rival inventory.3 with minecraft:bread 20")
    rcon("item replace entity Rival hotbar.2 with minecraft:cooked_beef 20")
    rcon("item replace entity Rival inventory.5 with minecraft:diamond_sword")
    rcon(f"tp Rival {x + .5} {y} {z + 11.5} 180 0")
    ready(rcon)
    face(rcon, x + .5, y, z + .5, "Rival")
    started = time.time()
    click()
    check("il vole quatre pains à un joueur", until(lambda: has(rcon, "Rival", "minecraft:bread") == 16, 8, .1),
          has(rcon, "Rival", "minecraft:bread"))
    grabbed = time.time()
    run = []
    while time.time() - grabbed < 1.6:
        run.append((time.time(), spot(rcon, PET)))
        time.sleep(.05)
    essai.picture("familiers-4-vol")
    pace = max(math.dist(a[1], b[1]) / (b[0] - a[0]) for a, b in zip(run, run[8:]))
    print("MESURE course", f"aller {grabbed - started:.1f} s, chargé {pace:.1f} blocs/s au plus")
    check("chargé, il court moins vite qu'un joueur (5,6)", pace < 5.4, f"{pace:.1f}")
    check("et les rapporte", until(lambda: has(rcon, "Essai", "minecraft:bread") == 4, 10, .1))
    print(f"MESURE vol à 11 blocs : {time.time() - grabbed:.1f} s pour le rattraper")
    check("la barre d'objets et l'épée restent", has(rcon, "Rival", "minecraft:cooked_beef") == 20
          and has(rcon, "Rival", "minecraft:diamond_sword") == 1)
    check("le vol est au journal", "prend 4 ×" in log())
    # repris en route
    ready(rcon)
    face(rcon, x + .5, y, z + .5, "Rival")
    click()
    check("il recommence", until(lambda: has(rcon, "Rival", "minecraft:bread") == 12, 8, .05))
    time.sleep(.3)
    rcon(f"damage {PET} 1 minecraft:player_attack by Rival")
    time.sleep(.3)
    check("frappé, il lâche sa prise", count(rcon, "@e[type=item,nbt={Item:{id:'minecraft:bread'}}]") == 1 or has(rcon, "Rival", "minecraft:bread") == 16)
    time.sleep(2)
    essai.picture("familiers-5-boude")
    check("et le volé garde son bien", has(rcon, "Essai", "minecraft:bread") == 4)
    click()
    time.sleep(2)
    check("il boude : pas de nouvelle course", has(rcon, "Rival", "minecraft:bread") in (12, 16)
          and "NONE" in rcon(f"data get entity {PET} Course"))
    time.sleep(7)
    rcon("kill @e[type=item]")
    # mort du maître : le familier revient avec lui
    rcon("effect clear Essai minecraft:resistance")
    rcon("gamerule keepInventory true")
    rcon("gamerule doImmediateRespawn true")
    rcon("kill Essai")
    time.sleep(4)
    rcon(f"tp Essai {x + .5} {y} {z + .5} 0 0")
    time.sleep(3)
    check("il retrouve son maître après sa mort", count(rcon, "@e[type=waterline:familiar]") == 1)
    rcon("effect give Essai minecraft:resistance 9999 9 true")


def harbour(rcon, isles):
    """Au port, on ne vole personne."""
    x, y, z = isles[0]["port"].values()
    rcon(f"tp Essai {x} {y + 1} {z + 2}")
    rcon(f"tp Rival {x} {y + 1} {z - 4}")
    time.sleep(8)
    rcon("item replace entity Rival inventory.3 with minecraft:bread 20")
    hold(rcon, "waterline:sifflet")
    before = has(rcon, "Rival", "minecraft:bread")
    rcon("execute as Essai at @s anchored eyes facing entity Rival eyes run tp @s ~ ~ ~ ~ ~")
    time.sleep(1)
    click()
    time.sleep(.7)
    essai.picture("familiers-6-port")
    time.sleep(3)
    check("au port, il se tient bien", has(rcon, "Rival", "minecraft:bread") == before)


# ------------------------------------------------------------------ le perroquet et le bernard-l'ermite

def parrot(rcon, at):
    x, y, z = at
    rcon("clear Essai")
    adopt(rcon, "perroquet", at)
    rcon(f"tp Rival {x + 15} {y} {z + 15}")
    for shot in range(4):
        time.sleep(1.2)
        essai.picture(f"familiers-7-garde-{shot}")
    rcon(f"tp Rival {x - 22} {y} {z - 22}")
    rcon(f"summon husk {x - 8} {y} {z + 9} {{NoAI:1b,Silent:1b,Tags:[cible]}}")
    for shot in range(3):
        time.sleep(1.2)
        essai.picture(f"familiers-8-garde-{shot}")
    rcon("kill @e[tag=cible]")


def shore(rcon, isles):
    """Une vraie plage, aplanie : le biome compte."""
    for isle in isles:
        found = re.search(r"at \[(-?\d+), (-?\d+|~), (-?\d+)\]", rcon(
            f"execute positioned {isle['x']} 64 {isle['z']} run locate biome #minecraft:is_beach"))
        if found:
            break
    x, z = int(found.group(1)), int(found.group(3))
    rcon("gamemode spectator Essai")
    rcon.quiet("gamemode spectator Rival")
    rcon(f"tp @a {x} 90 {z}")
    time.sleep(8)
    top = f"execute positioned {x} 0 {z} positioned over motion_blocking run"
    rcon(f"{top} summon marker ~ ~ ~ {{Tags:[plage]}}")
    y = round(spot(rcon, "@e[tag=plage,limit=1]")[1])
    rcon("kill @e[tag=plage]")
    rcon(f"fill {x - 9} {y - 1} {z - 9} {x + 9} {y - 1} {z + 9} minecraft:sand")
    rcon(f"fill {x - 9} {y} {z - 9} {x + 9} {y + 5} {z + 9} minecraft:air")
    return x, y, z


def hermit(rcon, isles):
    x, y, z = shore(rcon, isles)
    rcon("clear Essai")
    rcon("gamemode survival Essai")
    rcon(f"tp Essai {x + .5} {y} {z + .5} 0 25")
    rcon("naval familier donner Essai ermite")
    check("il se met à creuser", until(lambda: "DIG" in rcon.quiet(f"data get entity {PET} Course"), 12, .2))
    time.sleep(1.5)
    rcon.quiet(f"execute as Essai at @s anchored eyes facing entity {PET} eyes run tp @s ~ ~ ~ ~ ~")
    time.sleep(.5)
    essai.picture("familiers-9-fouille")
    check("et rapporte une trouvaille", until(lambda: "Inventory: [{" in rcon.quiet("data get entity Essai")
          .replace("Inventory: [{Slot: 0b, id: \"waterline:sifflet\"", ""), 12, .3))
    print(rcon.quiet("data get entity Essai Inventory"))


# ------------------------------------------------------------------ à bord

def ship(rcon):
    x, z = essai_mer.SEA
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 75 {z} 90 0")
    time.sleep(12)
    hull = int(re.search(r"navire gréé (\d+)", rcon(
        f"execute as Essai positioned {x} 63 {z} rotated 90 0 run naval testhull mouillage")).group(1))
    time.sleep(3)
    px, pz = place(rcon, hull)
    rcon("gamemode survival Essai")
    rcon("clear Essai")
    rcon(f"tp Essai {px} 66 {pz} 90 20")
    time.sleep(3)
    rcon("naval familier donner Essai singe")
    if "singe" in PARTS or "vol" in PARTS:
        hold(rcon, "waterline:sifflet")
        rcon("execute as Essai run familier renvoyer")
        rcon("execute as Essai run familier")
    time.sleep(3)
    check("à bord, il reste sur l'épaule", "1b" in rcon(f"data get entity {PET} Perche"))
    sx, sy, sz = spot(rcon, "Essai")
    for dx, dz in ((3, 0), (-3, 0), (4.5, 1), (-4.5, -1)):
        rcon(f"summon item {sx + dx} {sy + .4} {sz + dz} {{Item:{{id:\"minecraft:emerald\",Count:1b}},PickupDelay:0}}")
    time.sleep(1)
    essai.picture("familiers-10-a-bord")
    until(lambda: has(rcon, "Essai", "minecraft:emerald") >= 3, 15, .5)
    got = has(rcon, "Essai", "minecraft:emerald")
    check("et ramasse ce qui traîne sur le pont", got >= 1, got)
    check("sans tomber à l'eau", count(rcon, "@e[type=waterline:familiar]") == 1)
    rcon(f"tp Essai {px + 200} 120 {pz}")


def wild(rcon, isles):
    """Sans commande : ils viennent d'eux-mêmes dans une jungle et sur une plage."""
    found = re.search(r"at \[(-?\d+), (?:-?\d+|~), (-?\d+)\]", rcon(
        "execute positioned 2000 70 0 run locate biome minecraft:jungle"))
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {found.group(1)} 130 {found.group(2)}")
    found = until(lambda: count(rcon, "@e[type=waterline:familiar,nbt={Espece:'singe'}]"), 150, 2)
    check("un singe sauvage paraît dans une jungle", found)
    print("perroquets :", count(rcon, "@e[type=waterline:familiar,nbt={Espece:'perroquet'}]"))
    shore(rcon, isles)
    rcon("gamemode creative Essai")
    found = until(lambda: count(rcon, "@e[type=waterline:familiar,nbt={Espece:'ermite'}]"), 100, 2)
    check("un bernard-l'ermite sauvage paraît sur une plage", found)


def sails(rcon):
    x, z = essai_mer.SEA
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 75 {z} 90 0")
    time.sleep(10)
    hull = int(re.search(r"navire gréé (\d+)", rcon(
        f"execute as Essai positioned {x} 63 {z} rotated 90 0 run naval testhull mouillage")).group(1))
    time.sleep(3)
    px, pz = place(rcon, hull)
    rcon("gamemode survival Essai")
    rcon(f"tp Essai {px} 66 {pz} 90 5")
    time.sleep(3)
    rcon("naval familier donner Essai perroquet")
    rcon("execute as Essai at Essai run naval trafic marchand")
    for shot in range(12):
        time.sleep(2)
        essai.picture(f"familiers-voile-{shot}")


# ------------------------------------------------------------------ des images à montrer

def poses(rcon, isles):
    x, y, z = shore(rcon, isles)
    rcon("clear Essai")
    rcon.quiet("effect clear @a")
    subprocess.run(["xdotool", "key", "F1"], check=False)
    for turn, (ax, az) in {0: (0, 1), 90: (-1, 0), 180: (0, -1), 270: (1, 0)}.items():
        rcon.quiet(f"tp Essai {x + .5} {y - .5} {z + .5} {turn} 14")
        for kind, row in (("singe", 4.2), ("perroquet", 3.2), ("ermite", 2.3)):
            for coat, side in enumerate((-1.3, 0, 1.3)):
                px, pz = x + .5 + row * ax - side * az, z + .5 + row * az + side * ax
                rcon.quiet(f"summon waterline:familiar {px} {y} {pz} {{Tags:[pose],NoAI:1b,Espece:\"{kind}\","
                           f"Robe:{coat},Rotation:[{(turn + 155 + 25 * side) % 360}f,0f]}}")
        time.sleep(2.5)
        essai.picture(f"familiers-pose-{turn}")
        rcon.quiet("kill @e[tag=pose]")
    rcon.quiet(f"tp Rival {x + .5} {y} {z + .5}")
    # sur l'épaule gauche de Rival, vu par Essai
    rcon.quiet("gamemode creative Rival")
    for kind in ("singe", "perroquet", "ermite"):
        rcon(f"naval familier donner Rival {kind}")
        rcon.quiet("clear Rival")
        time.sleep(1.5)
        for turn, (ax, az) in {0: (0, 1), 90: (-1, 0), 180: (0, -1)}.items():
            rcon.quiet(f"tp Rival {x + .5 + 2 * ax} {y} {z + .5 + 2 * az} {(turn + 215) % 360} 0")
            rcon.quiet(f"tp Essai {x + .5} {y} {z + .5} {turn} 3")
            time.sleep(1.2)
            essai.picture(f"familiers-epaule-{kind}-{turn}")


def trial(rcon, isles):
    subprocess.run("xdotool search --name Minecraft | tail -1 | xargs -I{} sh -c "
                   "'xdotool windowmove {} 0 0; xdotool windowsize {} 1280 720'", shell=True, check=False)
    rcon("time set 3000")
    rcon("gamerule doDaylightCycle false")
    rcon("weather clear 100000")
    rcon("gamerule sendCommandFeedback false")
    steps = [part for part in PARTS if part in ("singe", "vol", "perroquet")]
    at = meadow(rcon, isles) if steps else None
    if "singe" in PARTS:
        monkey(rcon, at)
    if "vol" in PARTS:
        theft(rcon, at)
        harbour(rcon, isles)
    if "perroquet" in PARTS:
        parrot(rcon, at)
    if "ermite" in PARTS:
        hermit(rcon, isles)
    if "navire" in PARTS:
        ship(rcon)
    if "sauvage" in PARTS:
        wild(rcon, isles)
    if "voile" in PARTS:
        sails(rcon)
    if "poses" in PARTS:
        poses(rcon, isles)
