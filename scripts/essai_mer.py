"""Les événements de mer, joués par un vrai client dans le monde Rise of Isles. Lancé par essai_monde.py --mer."""
import math, re, subprocess, time

import essai_serveur as essai
from essai_serveur import HOME, check, number

SEA = (700, 1100)  # le large, loin des deux ports de la graine 2017
SAILOR = "@e[type=waterline:sailor,limit=1,sort=nearest]"


def log():
    return (HOME / "console.log").read_text(errors="replace")


def until(test, seconds, every=2):
    """Rend le premier résultat vrai, ou le dernier au bout du temps."""
    end = time.time() + seconds
    while True:
        found = test()
        if found or time.time() > end:
            return found
        time.sleep(every)


def voyagers(rcon):
    """Les navires sans joueur, leur numéro et leur place, d'après le journal et /naval debug."""
    return [int(n) for n in re.findall(r"\(navire (\d+)\) prend la mer", log())]


def place(rcon, ship):
    """Où il est. Juste après sa mise à l'eau, le jeu ne le sait pas encore."""
    at = until(lambda: re.search(r"· à (-?[\d.]+), (-?[\d.]+)", rcon.quiet(f"naval debug {ship}")), 15, 1)
    return [float(v) for v in at.groups()]


def pose(rcon, ship):
    """Sa place et son cap, en radians."""
    at = place(rcon, ship)
    return at, math.radians(int(re.search(r"cap (\d+)°", rcon.quiet(f"naval debug {ship}")).group(1)))


def face(rcon):
    rcon.quiet(f"execute as Essai at @s run tp @s ~ ~ ~ facing entity {SAILOR}")
    time.sleep(1)


def spots(rcon):
    """Où sont les marins."""
    found = re.findall(r"\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]",
                       rcon.quiet("execute as @e[type=waterline:sailor] run data get entity @s Pos"))
    return [tuple(map(float, at)) for at in found]


def order(rcon, event):
    """Lance un événement. Dans un monde neuf, la mer alentour peut ne pas être encore là."""
    return until(lambda: "événement lancé" in rcon.quiet(f"naval evenement {event} Essai"), 60)


def aboard(rcon):
    """Le joueur sur un navire d'essai, au mouillage en pleine mer."""
    rcon("gamemode spectator Essai")  # sinon il coule pendant que la mer se charge
    rcon(f"tp Essai {SEA[0]} 75 {SEA[1]} 90 0")
    time.sleep(12)
    launched = rcon(f"execute as Essai positioned {SEA[0]} 63 {SEA[1]} rotated 90 0 run naval testhull mouillage")
    time.sleep(3)
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {SEA[0]} 66 {SEA[1]} 90 0")
    time.sleep(2)
    return int(re.search(r"navire gréé (\d+)", launched).group(1))


def pirate(rcon, hull):
    check("un pirate prend la mer", order(rcon, "pirate"))
    ship = voyagers(rcon)[-1]
    before = place(rcon, ship)
    check("/mer dit où il est", "Le pirate" in rcon("execute as Essai run mer"))
    time.sleep(15)
    after = place(rcon, ship)
    gone = ((before[0] - after[0]) ** 2 + (before[1] - after[1]) ** 2) ** .5
    check("il avance tout seul", gone > 15, f"{gone:.0f} blocs en 15 s")
    whole = essai.mass(rcon, hull)
    fired = until(lambda: re.search(rf"\(navire {ship}\) ouvre le feu", log()), 90)
    check("il ouvre le feu", fired)
    face(rcon)
    essai.picture("mer-1-pirate")
    check("ses boulets abîment le navire", until(lambda: essai.mass(rcon, hull) != whole, 90, 5))

    seize(rcon, ship)
    essai.picture("mer-3-prise")
    time.sleep(10)
    speed = essai.speed(rcon(f"naval debug {ship}"))
    check("il obéit à son nouveau maître", 1 < speed < 12, speed)
    rcon("ride Essai dismount")
    return ship


def seize(rcon, ship):
    """Le joueur tue l'équipage et prend la barre."""
    # Avant l'abordage, chacun est à son poste, tiré au sort : seul le timonier y est toujours, sans qu'on sache
    # lequel c'est. On garde donc leurs places, vues du navire, les plus hautes d'abord.
    crew = sorted(spots(rcon), key=lambda at: -at[1])
    at, cap = pose(rcon, ship)
    posts = [(y, (x - at[0]) * math.sin(cap) - (z - at[1]) * math.cos(cap)) for x, y, z in crew]

    # L'abordage : les marins meurent, le navire est à prendre.
    rcon(f"execute at {SAILOR} run tp Essai ~ ~ ~")
    time.sleep(2)
    essai.picture("mer-2-abordage")
    rcon("execute as @e[type=waterline:sailor] run damage @s 100 minecraft:player_attack by Essai")
    check("sans équipage, il est à prendre", until(lambda: "sans équipage" in rcon("execute as Essai run mer"), 10))
    check("la prime est payée", essai.held(rcon, "waterline:doubloon") >= 40, essai.held(rcon, "waterline:doubloon"))

    check("et sa réputation y gagne", "réputation : Essai +10 (Pirate vaincu)" in log())

    time.sleep(12)  # il court encore sur son erre
    for y, back in posts:
        at, cap = pose(rcon, ship)
        x, z = at[0] + back * math.sin(cap), at[1] - back * math.cos(cap)
        for aim in .7, -.4:  # selon la gîte, la roue est devant lui ou presque à ses pieds
            if "s'est emparé" not in log():
                rcon(f"execute anchored eyes run tp Essai {x} {y + .2} {z} "
                     f"facing {x + math.sin(cap)} {y + aim} {z - math.cos(cap)}")
                time.sleep(1)
                essai.click()
                time.sleep(1)
    check("un clic sur la barre, et le navire est pris", "s'est emparé" in log())


def convoy(rcon):
    known = len(voyagers(rcon))
    check("un convoi passe", order(rcon, "convoi"))
    ships = voyagers(rcon)[known:]
    check("ils sont deux", len(ships) == 2, ships)
    before = place(rcon, ships[0])
    time.sleep(12)
    after = place(rcon, ships[0])
    check("il fait route", ((before[0] - after[0]) ** 2 + (before[1] - after[1]) ** 2) ** .5 > 6)
    face(rcon)
    essai.picture("mer-4-convoi")
    return ships


def founder(rcon, ship):
    """Un navire marchand éventré : il coule, et sa cargaison remonte."""
    for low in re.findall(r"point bas \((-?\d+),(-?\d+),(-?\d+)\) — [\d,.]{2,} m³", rcon(f"naval debug {ship}")):
        x, y, z = map(int, low)
        rcon(f"fill {x - 1} {y - 4} {z - 1} {x + 1} {y - 1} {z + 1} air")
    check("troué, il coule", until(lambda: "coulé" in rcon.quiet("execute as Essai run mer"), 120))
    afloat = until(lambda: number(r"count: (\d+)", rcon.quiet(
        "execute if entity @e[type=item,nbt={Item:{id:\"waterline:crate\"}}]")), 30)
    check("ses caisses flottent", (afloat or 0) >= 3, int(afloat or 0))


def treasure(rcon):
    check("une bouteille flotte", order(rcon, "tresor"))
    buried = re.findall(r"trésor : promis sur (.+) en (-?\d+), (-?\d+), (-?\d+)", log())[-1]
    x, y, z = map(int, buried[1:])
    rcon("execute as @e[type=item,nbt={Item:{id:\"minecraft:filled_map\"}},limit=1] run "
         "item replace entity Essai weapon.mainhand from entity @s container.0")
    rcon("tp @e[type=item,nbt={Item:{id:\"minecraft:filled_map\"}},limit=1] Essai")
    check("la carte se ramasse", until(lambda: essai.held(rcon, "minecraft:filled_map") == 1, 15))
    essai.picture("mer-6-carte")
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x + 5} {y + 6} {z + 5}")
    check("le coffre est en terre à l'arrivée", until(
        lambda: "passed" in rcon.quiet(f"execute if block {x} {y} {z} minecraft:chest"), 60))
    rcon(f"execute as Essai at @s run tp Essai {x + 5} {y + 6} {z + 5} facing {x} {y + 2} {z}")
    time.sleep(3)
    essai.picture("mer-7-croix")
    rcon(f"fill {x} {y + 1} {z} {x + 1} {y + 3} {z + 1} air")
    rcon(f"execute anchored eyes run tp Essai {x + 1.5} {y + 1} {z + .5} facing {x + .5} {y + .6} {z + .5}")
    time.sleep(2)
    essai.click()
    time.sleep(1)
    essai.picture("mer-8-coffre")
    check("le trésor est trouvé", "a trouvé le trésor" in log())
    check("des gardiens surgissent", until(lambda: len(spots(rcon)) >= 2 or "passed" in rcon.quiet(
        "execute if entity @e[type=waterline:giant_crab]"), 10), len(spots(rcon)))
    subprocess.run(["xdotool", "key", "Escape"], check=False)


def storm(rcon):
    check("une tempête s'annonce", order(rcon, "tempete"))
    check("/mer la chronomètre", "Tempête" in rcon("execute as Essai run mer"))
    essai.picture("mer-5-tempete")
    rcon("naval evenement calme")


def trial(rcon):
    rcon("gamemode creative Essai")
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    hull = aboard(rcon)
    pirate(rcon, hull)
    rcon(f"naval scuttle {hull}")
    aboard(rcon)
    ships = convoy(rcon)
    founder(rcon, ships[0])
    # Le second a pu s'éloigner : trop loin de tout joueur, le jeu fige ses marins, même à l'agonie.
    x, z = place(rcon, ships[-1])[:2]
    rcon(f"tp Essai {x:.0f} 90 {z:.0f}")
    time.sleep(3)
    rcon("execute as @e[type=waterline:sailor] run damage @s 100 minecraft:player_attack by Essai")
    check("piller un marchand salit le nom", until(lambda: "réputation : Essai -12 (Marchand pillé)" in log(), 10))
    rcon("tp Essai 700 66 1100 90 0")
    storm(rcon)
    treasure(rcon)
