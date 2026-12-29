"""Les bêtes de passage et les plantes à récolter, vues par un vrai client. Lancé par essai_monde.py --faune.
Avec MODS=<dossier> où sont Alex's Mobs et Citadel, on vérifie aussi les mouettes et les singes."""
import os, pathlib, re, subprocess, time, zlib

import essai_mer
import essai_serveur as essai
from essai_mer import log, place, until
from essai_serveur import HOME, check, number

WHALE = "@e[type=waterline:humpback_whale,limit=1]"
TORTOISE = "@e[type=waterline:giant_tortoise,limit=1,sort=nearest]"
PLANTS = ("ananas", "piment", "tabac", "indigo", "cochleaire")
ALEX = bool(essai.MODS and list(essai.MODS.glob("alexsmobs*")))
PARTS = os.environ.get("FAUNE", "port,ile,mer").split(",")


def count(rcon, kind, more=""):
    return number(r"count: (\d+)", rcon.quiet(f"execute if entity @e[type={kind}{more}]")) or 0


def spot(rcon, who):
    return [float(v) for v in re.findall(r"(-?[\d.]+)d", rcon.quiet(f"data get entity {who} Pos"))]


def hour(rcon):
    rcon("time set 3000")
    rcon("gamerule doDaylightCycle false")
    rcon("weather clear 100000")
    rcon("gamerule sendCommandFeedback false")  # sinon chaque ordre s'écrit sur les images


def look(rcon, who, name, dx, dy, dz, wait=2.5):
    """Se poste près d'une bête, et la photographie."""
    rcon.quiet("gamemode spectator Essai")
    rcon.quiet("gamemode creative Essai")  # il reste en vol ; un spectateur ne retient pas les bêtes de passage
    for pause in (wait, .7):
        rcon(f"execute at {who} anchored eyes run tp Essai ~{dx} ~{dy} ~{dz} facing entity {who}")
        time.sleep(pause)
    essai.picture(f"faune-{name}")


# ------------------------------------------------------------------ au port

def port(rcon, isles):
    x, y, z = isles[0]["port"].values()  # la première île de la carte porte toujours une ville
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x} {y + 2} {z}")
    time.sleep(8)
    check("des perroquets viennent au port", until(lambda: count(rcon, "parrot") >= 2, 45, 2), count(rcon, "parrot"))
    check("et le port est là", "passed" in rcon(f"execute if block {x} {y} {z} waterline:port_board"))
    if ALEX:
        check("des mouettes aussi", until(lambda: count(rcon, "alexsmobs:seagull") >= 4, 45, 2),
              count(rcon, "alexsmobs:seagull"))
        look(rcon, "@e[type=alexsmobs:seagull,limit=1,sort=nearest]", "port-mouettes", 5, 2, 5)
    look(rcon, "@e[type=parrot,limit=1,sort=nearest]", "port-perroquet", 3, 1, 3)
    time.sleep(30)
    check("elles ne s'accumulent pas", count(rcon, "parrot") <= 4 and count(rcon, "alexsmobs:seagull") <= 9)
    sale(rcon)


def sale(rcon):
    """Une cueillette vendue en parlant au marchand."""
    who = '@e[type=waterline:townsman,limit=1,sort=nearest,nbt={ForgeData:{waterline_metier:"MARCHAND"}}]'
    rcon("clear Essai")
    rcon("gamemode creative Essai")
    rcon("give Essai waterline:ananas 20")
    rcon("give Essai waterline:indigo 9")
    rcon(f"data merge entity {who} {{NoAI:1b}}")
    rcon(f"execute at {who} anchored eyes run tp Essai ~1.5 ~ ~1.5 facing entity {who} eyes")
    time.sleep(2)
    essai.click()
    time.sleep(1)
    essai.picture("faune-marchand-1")
    sold = lambda: re.findall(r"cueillette de Essai vendue à \S+ : (\d+) doublons", log())
    for step in (2, 3):  # « Vendre ma récolte », puis l'accord : toujours la première réponse
        subprocess.run("xdotool key Tab; sleep .3; xdotool key Return", shell=True, check=False)
        time.sleep(1.5)
        essai.picture(f"faune-marchand-{step}")
    check("il achète la récolte", bool(sold()) and essai.held(rcon, "waterline:doubloon") == int(sold()[-1]), sold())


# ------------------------------------------------------------------ sur les îles

def isle(rcon, isles):
    warm = [one for one in isles if one["climat"] == "chaud"]
    first = next((one for one in warm if one["visage"] == "jungle"), warm[0])
    print("île visitée :", first)
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {first['x']} 130 {first['z']} 0 90")
    time.sleep(25)
    essai.picture("faune-ile")
    rcon(f"spreadplayers {first['x']} {first['z']} 0 {first['rayon'] // 3} under 110 false Essai")
    rcon("gamemode creative Essai")
    if ALEX:
        check("des singes viennent dans la jungle", until(lambda: count(rcon, "alexsmobs:capuchin_monkey") >= 1, 120, 3))
        look(rcon, "@e[type=alexsmobs:capuchin_monkey,limit=1,sort=nearest]", "ile-singe", 3, 1, 3)
        rcon("gamemode creative Essai")
    check("une tortue géante vient", until(lambda: count(rcon, "waterline:giant_tortoise") >= 1, 150, 3))
    if count(rcon, "waterline:giant_tortoise"):
        look(rcon, TORTOISE, "ile-tortue", 3.5, .8, 2.5)
    garden(rcon, first)
    rcon(f"tp Essai {first['x'] + 1500} 200 {first['z'] + 1500}")
    time.sleep(4)
    rcon.quiet("save-all flush")


def garden(rcon, isle):
    """Un carré de terre dans le ciel : les plantes, la tortue et les plats, sans dépendre du terrain."""
    x, y, z = isle["x"], 150, isle["z"]
    rcon("gamemode creative Essai")
    rcon(f"fill {x - 12} {y - 1} {z - 12} {x + 12} {y - 1} {z + 12} minecraft:grass_block")
    rcon(f"tp Essai {x} {y} {z + 5} 180 25")
    for i, name in enumerate(PLANTS):
        for age in range(4):
            rcon.quiet(f"setblock {x - 4 + 2 * i} {y} {z - 4 + 2 * age} waterline:{name}[age={age}]")
    rcon.quiet(f"tp Essai {x + .5} {y + 1.2} {z + 6.5} 180 35")
    rcon("clear Essai")
    time.sleep(3)
    essai.picture("faune-plantes")
    rcon("clear Essai")
    rcon("gamemode survival Essai")
    rcon(f"execute anchored eyes run tp Essai {x - 3.5} {y} {z + 4.3} facing {x - 3.5} {y + .5} {z + 2.5}")
    time.sleep(1.5)
    essai.click()
    time.sleep(1.5)
    check("un clic cueille l'ananas mûr", "Test passed" in rcon(f"execute if block {x - 4} {y} {z + 2} waterline:ananas[age=1]"))
    check("et le fruit tombe", essai.held(rcon, "waterline:ananas") + count(rcon, "item") >= 1)
    rcon("gamemode creative Essai")
    rcon(f"summon waterline:giant_tortoise {x + 7} {y} {z} {{Mousse:1b,Rotation:[60f,0f]}}")
    rcon(f"summon waterline:giant_tortoise {x + 5} {y} {z + 5} {{Rotation:[120f,0f]}}")
    rcon(f"summon waterline:giant_tortoise {x + 7} {y} {z + 3} {{Age:-24000}}")
    time.sleep(2)
    look(rcon, f"@e[type=waterline:giant_tortoise,limit=1,x={x + 7},y={y},z={z},sort=nearest]", "tortue-mousse", 3.4, 1, 3.4)
    rcon("gamemode creative Essai")
    whole = number(r"data: ([\d.]+)f", rcon(f"data get entity {TORTOISE} Health"))
    rcon(f"damage {TORTOISE} 5 minecraft:player_attack by Essai")
    time.sleep(1)
    rcon(f"damage {TORTOISE} 5 minecraft:player_attack by Essai")
    left = number(r"data: ([\d.]+)f", rcon(f"data get entity {TORTOISE} Health"))
    check("rentrée, elle ne sent presque rien", whole - left < 7, f"{whole} puis {left}")
    look(rcon, TORTOISE, "tortue-rentree", 3, 1, 3, .8)
    for name in ("ragout_du_boucanier", "salade_du_gabier", "punch_des_iles"):
        check(f"recette {name}", "Unknown recipe" not in rcon(f"recipe give Essai waterline:{name}"))


# ------------------------------------------------------------------ en mer

def deck(rcon, ship):
    x, z = place(rcon, ship)
    rcon.quiet("gamemode survival Essai")  # sinon il reste en vol, et n'est plus à bord
    rcon.quiet("effect give Essai minecraft:resistance 999 9 true")
    rcon.quiet(f"tp Essai {x + 1.5} 66 {z + 1.5}")


def sea(rcon, isles):
    x, z = essai_mer.SEA
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 75 {z} 90 0")
    time.sleep(12)
    ship = int(re.search(r"navire gréé (\d+)", rcon(
        f"execute as Essai positioned {x} 63 {z} rotated 90 0 run naval testhull mouillage")).group(1))
    time.sleep(3)
    deck(rcon, ship)
    time.sleep(2)
    check("à l'arrêt, personne ne le suit", "pas ici" in rcon("naval escorte baleine Essai"))
    essai.hoist(rcon, rcon(f"naval debug {ship}"))
    rcon(f"naval debug {ship}")
    check("il fait route", until(lambda: (essai.speed(rcon.quiet(f"naval debug {ship}")) or 0) > 2, 30, 1),
          essai.speed(rcon.quiet(f"naval debug {ship}")))
    call = lambda who: until(lambda: "appelée" in rcon.quiet(f"naval escorte {who} Essai"), 40, 2)
    check("les dauphins viennent", call("dauphins"))
    time.sleep(14)
    apart = follow(rcon, ship, "@e[type=dolphin,limit=1,sort=nearest]", 5)
    check("ils suivent le navire", max(apart) < 45, apart)
    for shot in range(5):
        beyond(rcon, ship, "@e[type=dolphin,limit=1,sort=nearest]", 5, 66)
        time.sleep(1.1)
        essai.picture(f"faune-mer-dauphins-{shot}")
    deck(rcon, ship)
    time.sleep(1)
    check("la baleine vient", call("baleine"))
    check("une seule", "pas ici" in rcon("naval escorte baleine Essai"))
    apart = follow(rcon, ship, WHALE, 14)
    check("elle suit sans jamais toucher la coque", 10 < min(apart) and max(apart) < 60, apart)
    seen, shots = set(), 0
    end = time.time() + 100
    while time.time() < end and shots < 9 and count(rcon, "waterline:humpback_whale"):
        at = beyond(rcon, ship, WHALE, 13, 68)
        state = "saut" if at and at[1] > 63 else "souffle" if at and at[1] > 60 else None
        if state == "saut" or state and state not in seen:
            seen.add(state)
            shots += 1
            essai.picture(f"faune-mer-baleine-{state}-{shots}")
        time.sleep(.15)
    check("on la voit souffler, puis sauter", {"saut", "souffle"} <= seen, seen)
    print("MESURE", *re.findall(r"baleine[^\n]*", log())[-5:], sep="\n")


def beyond(rcon, ship, who, back, y):
    """Regarde une bête depuis le large, le navire derrière elle. Rend sa place."""
    rcon.quiet("gamemode spectator Essai")
    rcon.quiet("gamemode creative Essai")
    at = spot(rcon, who)
    if at:
        x, z = place(rcon, ship)
        far = max(1, ((at[0] - x) ** 2 + (at[2] - z) ** 2) ** .5)
        rcon.quiet(f"execute anchored eyes run tp Essai {at[0] + back * (at[0] - x) / far} {y} "
                   f"{at[2] + back * (at[2] - z) / far} facing {at[0]} {max(63, at[1] + 1)} {at[2]}")
    return at


def follow(rcon, ship, who, rounds):
    apart = []
    for _ in range(rounds):
        (x, z), at = place(rcon, ship), spot(rcon, who)
        apart.append(round(((x - at[0]) ** 2 + (z - at[2]) ** 2) ** .5) if at else 999)
        time.sleep(2)
    return apart


# ------------------------------------------------------------------ dans le monde créé

def sown():
    """Les tronçons où chaque plante a poussé toute seule, lus dans la sauvegarde."""
    found, chunks = dict.fromkeys(PLANTS, 0), 0
    for region in (HOME / "world/region").glob("*.mca"):
        data = region.read_bytes()
        for i in range(1024):
            at = int.from_bytes(data[4 * i:4 * i + 3], "big") * 4096
            if at and at + 5 < len(data):
                size = int.from_bytes(data[at:at + 4], "big")
                body = zlib.decompress(data[at + 5:at + 4 + size])
                chunks += 1
                for name in PLANTS:
                    found[name] += f"waterline:{name}".encode() in body
    return found, chunks


def trial(rcon, isles):
    hour(rcon)
    if "port" in PARTS:
        port(rcon, isles)
    if "ile" in PARTS:
        isle(rcon, isles)
        found, chunks = sown()
        print(f"MESURE plantes : {found} sur {chunks} tronçons")
        check("l'ananas pousse tout seul", found["ananas"] > 1, found)
    if "mer" in PARTS:
        sea(rcon, isles)
    if "poses" in PARTS:
        poses(rcon, isles)


# ------------------------------------------------------------------ des images à montrer

ON_GROUND = "positioned over motion_blocking_no_leaves"


def pose(rcon, x, z, cast, name, turns=(0, 90, 180, 270)):
    """Des bêtes mises en place sur le terrain, prises de plusieurs côtés : (qui, à droite, devant, nbt)."""
    ways = {0: (0, 1), 90: (-1, 0), 180: (0, -1), 270: (1, 0)}
    rcon.quiet("gamemode spectator Essai")
    for turn in turns:
        ax, az = ways[turn]
        rcon.quiet(f"execute positioned {x} 0 {z} {ON_GROUND} run tp Essai ~ ~0.6 ~ {turn} 12")
        for who, right, ahead, nbt in cast:
            px, pz = x + ahead * ax - right * az, z + ahead * az + right * ax
            face = (turn + 150 + 25 * right) % 360
            rcon.quiet(f"execute positioned {px} 0 {pz} {ON_GROUND} run summon {who} ~ ~ ~ "
                       f"{{Tags:[pose],Rotation:[{face}f,0f]{nbt}}}")
        time.sleep(3.5)
        essai.picture(f"faune-pose-{name}-{turn}")
        rcon.quiet("tp @e[tag=pose] ~ -200 ~")
        rcon.quiet("kill @e[tag=pose]")


def poses(rcon, isles):
    warm = next(one for one in isles if one["climat"] == "chaud" and one["visage"] == "jungle")
    x, z = warm["x"] - 30, warm["z"] - 50
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 120 {z}")
    time.sleep(20)
    turtles = [("waterline:giant_tortoise", -1.2, 4, ",Mousse:1b"), ("waterline:giant_tortoise", 2.2, 5.5, ""),
               ("waterline:giant_tortoise", .8, 2.8, ",Age:-24000")]
    pose(rcon, x, z, turtles, "tortues")
    for i, (east, south) in enumerate(((-25, 35), (10, 45), (-45, 20))):  # la jungle claire, plus dégagée
        cx, cz = warm["x"] + east, warm["z"] + south
        rcon.quiet(f"tp Essai {cx} 120 {cz}")
        time.sleep(4)
        for dz in (5, 9):
            rcon.quiet(f"execute positioned {cx} 0 {cz + dz} {ON_GROUND} run place feature waterline:ananas")
        pose(rcon, cx, cz, turtles, f"clairiere{i}", (0, 180))
    if ALEX:
        pose(rcon, x, z, [("alexsmobs:capuchin_monkey", side, 2 + abs(side), ",Variant:%d" % i)
                          for i, side in enumerate((-1.3, 0, 1.2))], "singes")
    rcon.quiet(f"execute positioned {x} 0 {z + 6} {ON_GROUND} run place feature waterline:ananas")
    rcon.quiet(f"execute positioned {x} 0 {z + 9} {ON_GROUND} run place feature waterline:ananas")
    pose(rcon, x, z, [], "ananas", (0,))
    x, y, z = isles[0]["port"].values()
    rcon(f"tp Essai {x} {y + 3} {z}")
    time.sleep(12)
    for turn in (90, 135, 45):
        rcon.quiet(f"tp Essai {x} {y + 3} {z} {turn} 5")
        for i, (right, up, ahead) in enumerate(((-2, .2, 5), (1.6, 1, 6), (3, -.4, 4), (-.4, 1.7, 8), (-4, 1.5, 9))):
            kind = "alexsmobs:seagull" if ALEX and i != 2 else "parrot"
            rcon.quiet(f"execute at Essai positioned ~ ~1.6 ~ positioned ^{-right} ^{up} ^{ahead} "
                       f"run summon {kind} ~ ~ ~ {{Tags:[pose],NoGravity:1b}}")
        time.sleep(1.2)
        essai.picture(f"faune-pose-port-{turn}")
        rcon.quiet("kill @e[tag=pose]")
