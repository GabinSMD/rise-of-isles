"""Fort-Galet : la même main que Port-Braise, dans d'autres couleurs. Pierre blanche, enduits vifs, tuiles rouges."""
from .corps import *
from .posada import CORAL, TILE
from .sirene import BARE, GLASS, OAK

PAVING = blend(("andesite", 3), ("cobblestone", 3), ("gravel", 2), ("granite", 1), ("dirt_path", 1))


def DARKRIM(x, y, z):
    return ("dark_oak_planks", "dark_oak")


def CREAM(x, y, z):
    return ("smooth_quartz", "smooth_quartz") if grain(x, y, z, 81) > .3 else ("calcite", "diorite")


def EMBER(x, y, z):
    """Des tuiles plus sombres, cuites et moussues."""
    n = cloud(x, y, z, 2.6, 73) + .3 * grain(x, y, z, 74)
    return (("mossy_cobblestone", "mossy_cobblestone") if n > 1.0 else ("mangrove_planks", "mangrove") if n > .6
            else ("bricks", "brick"))


def ROCK(x, y, z):
    n = cloud(x, y, z, 2, 82)
    return "mossy_cobblestone" if n > .72 else "calcite" if n > .5 else "diorite" if n > .35 else "andesite"


def wash(plain, faded, salt):
    """Un lait de chaux de couleur : passé par plaques, parti jusqu'à la brique par endroits."""
    def pick(x, y, z):
        n = cloud(x, y, z, 2.3, salt) + .15 * grain(x, y, z, salt + 1)
        return "mud_bricks" if n > .9 else faded if n > .66 else plain
    return pick


ROSE = wash("pink_terracotta", "white_terracotta", 83)
SEA = wash("cyan_terracotta", "light_gray_terracotta", 84)
OCHRE = wash("yellow_terracotta", "smooth_sandstone", 85)
RUST = wash("orange_terracotta", "terracotta", 86)
WHITE = wash("calcite", "white_terracotta", 87)


def style(infill, tiles=TILE, rim=DARKRIM, shutter="warped", timber=True, blooms="flowering_azalea"):
    return Style(CORAL, infill, tiles, rim, OAK, "dark_oak_log", BARE, "dark_oak", GLASS, shutter, ROCK, PAVING, blooms, timber,
                 "diorite", ("oak", "azalea"), "dark_oak_planks")


def arches(p, face, a, b, high, s, deep=3):
    """Un portique : des arcs clairs en avant du mur, un dallage rouge dessous."""
    piers = spread(a, b, 4)
    left = OPPOSITE[face.right]
    for u in range(a, b + 1):
        for d in range(1, deep + 1):
            face.put(u, 0, d, "bricks" if (u + d) % 5 else "granite")
            for y in range(1, high):
                face.put(u, y, d, "air")
            face.put(u, high, d, s.stone if d == deep else "dark_oak_planks")
    for u in piers:
        face.wall(u, u, 0, high, s.stone, deep)
        face.put(u, 0, deep + 1, s.stone), face.put(u, 1, deep + 1, f"{s.steps}_stairs[facing={face.inward}]")
        face.put(u, high, deep + 1, "smooth_quartz_slab[type=top]")
    for u, v in zip(piers, piers[1:]):
        face.put(u + 1, high - 1, deep, f"smooth_quartz_stairs[facing={left},half=top]")
        face.put(v - 1, high - 1, deep, f"smooth_quartz_stairs[facing={face.right},half=top]")
        x, z = face.spot((u + v) // 2, deep - 1)
        lantern(p, x, high - 1, z)


def merchant():
    """L'hôtel de l'armateur : un portique sur la rue, deux étages de bois au-dessus, une tour d'angle."""
    p, s = Draft(), style(OCHRE)
    main = Mass(-6, 5, -8, 6, 5, (4,), roof="z", salt=1, dormers=(("east", -4), ("east", 2), ("west", -1)))
    tower = Mass(0, 7, 4, 11, 5, (4, 4), roof="spire", salt=3)
    build(p, [main, tower], s)
    arches(p, Face(p, "east", 5), -8, 2, 5, s)
    face = Face(p, "east", 5)
    for z in range(-8, 3):                                    # une terrasse sur le portique
        for d in (1, 2, 3):
            face.put(z, 6, d, "dark_oak_slab[type=bottom]" if d < 3 else "dark_oak_planks", True)
        face.put(z, 7, 3, "dark_oak_fence", True)
    door(p, "east", 7, 7, s)
    chimney_stack(p, -7, -4, 21, s, 0, 7)
    palm(p, 11, 1, -10, 12, (1, 1), 1)
    clutter(p, [(9, -6, 1), (9, 2, 2), (7, -9, 2), (6, -9, 1), (-8, 3, 2)], s, 1)
    bunk(p, -2, -5, "white", "pecheur"), glow(p, main, 5), glow(p, tower, 5)
    yard(p, 2, PAVING, 41)
    ivy(p, Face(p, "north", -9), -5, 5, 3, 10, 1, 2), ivy(p, Face(p, "south", 12), 1, 6, 5, 14, 1, 3)
    return p.finish(PAVING)


def gablet():
    """La maison haute : trois étages étroits, un pignon qui surplombe la rue, un oriel, une potence de levage."""
    p, s = Draft(), style(ROSE, EMBER)
    body = Mass(-6, 4, -4, 4, 5, (4, 4), roof="x", salt=1, dormers=(("south", -2),))
    lean = Mass(-5, 2, 3, 10, 4, (3,), roof="z", salt=2, ends=(False, True))
    build(p, [body, lean], s)
    door(p, "east", 4, 0, s)
    balcony(p, Face(p, "east", 5), -2, 2, 11, s, 2, False)
    chimney_stack(p, -2, -7, 24, s, 0, 9)
    crag(p, 6, 8, 3.2, 3.4, 2.6, ROCK, 15), palm(p, 6, 2, 8, 9, (1, 1), 2)
    clutter(p, [(6, -4, 2), (6, -5, 1), (-7, 6, 2), (-7, 7, 1)], s, 2)
    bunk(p, -3, -2, "blue", "pecheur"), glow(p, body, 5), glow(p, lean, 5)
    yard(p, 2, PAVING, 42)
    ivy(p, Face(p, "north", -6), -6, 4, 4, 13, 1, 4)
    return p.finish(PAVING)


def fisher():
    """La maison du pêcheur : basse, un long toit qui descend sur sa véranda, une barque retournée, des filets."""
    p, s = Draft(), style(SEA, TILE, shutter="spruce")
    body = Mass(-7, 3, -7, 6, 5, (), roof="z", over=2, steep=1.5, flare=4, sag=2, salt=1, dormers=(("east", -3), ("east", 3)))
    cross = Mass(-9, -1, -3, 4, 5, (4,), roof="x", salt=2, ends=(True, False))
    build(p, [body, cross], s)
    door(p, "east", 3, 0, s)
    for a, b in ((-7, -3), (3, 6)):
        shed(p, Face(p, "east", 3), a, b, 4, 4, s, wood=("acacia", "acacia"))
    for x in range(5, 12):                                    # la barque
        for z, y in ((7, 1), (8, 2), (9, 2), (10, 1)):
            if 5 < x < 11 or z in (8, 9):
                p.set(x, y, z, "spruce_planks" if z in (8, 9) else f"spruce_stairs[facing={'south' if z == 7 else 'north'}]")
    for z in range(-9, -3):
        for y in range(1, 4):
            if grain(10, y, z) > .3:
                p.set(10, y, z, "iron_bars" if y < 3 else "cobweb")
    for z in (-10, -3):
        pillar(p, 10, 0, 4, z, "spruce_log[axis=y]")
    chimney_stack(p, -4, 8, 16, s, 0, 6)
    clutter(p, [(5, 3, 1), (5, -6, 2), (5, -5, 1), (9, -2, 1)], s, 3)
    bunk(p, -3, -5, "brown", "matelot"), glow(p, body, 5), glow(p, cross, 5)
    yard(p, 2, PAVING, 43)
    return p.finish(PAVING)


def court():
    """La maison à cour : deux ailes, un mur percé d'une porte cochère, un escalier dehors, un palmier au milieu."""
    p, s = Draft(), style(WHITE, EMBER, shutter="dark_oak")
    back = Mass(-9, -2, -9, 9, 5, (4,), roof="z", salt=1, dormers=(("east", 3), ("west", -4), ("west", 4)))
    wing = Mass(-4, 8, -10, -3, 5, (4,), roof="x", salt=3, ends=(False, True))
    build(p, [back, wing], s)
    stairs_up(p, Face(p, "east", -2), 5, 6, s, 1)
    for z in range(-2, 11):                                   # le mur de la cour
        top = 4 + (1 if 1 <= z <= 7 else 0) + (1 if 3 <= z <= 5 else 0)
        for y in range(0, top + 1):
            if not (3 <= z <= 5 and 1 <= y <= 3 or z == 4 and y == 4):
                paint(p, 8, y, z, s.stone if z in (2, 6, 10) or y > 3 else s.infill)
        name = s.tiles(8, top, z)[1]
        p.set(8, top + 1, z, f"{name}_slab[type=bottom]")
    for x in range(-1, 8):
        for y in range(0, 5):
            paint(p, x, y, 10, s.stone if x % 4 == 3 else s.infill)
        p.set(x, 5, 10, f"{s.tiles(x, 5, 10)[1]}_slab[type=bottom]")
        for z in range(-1, 10):
            if not has(p, x, 0, z):
                p.set(x, 0, z, "bricks" if (x + z) % 4 else "granite")
    for z in (2, 6):
        p.set(9, 0, z, s.stone(9, 0, z)), p.fill(9, 1, z, 9, 3, z, CORAL), p.set(9, 4, z, "lantern")
    p.set(8, 4, 3, "diorite_stairs[facing=north,half=top]"), p.set(8, 4, 5, "diorite_stairs[facing=south,half=top]")
    palm(p, 4, 0, 5, 14, (1, 1), 3)
    for x, z in ((3, 5), (5, 5), (4, 4), (4, 6)):
        p.set(x, 1, z, "diorite_slab[type=bottom]")
    p.gate = 9, 4
    chimney_stack(p, -11, 0, 21, s, 0, 7)
    clutter(p, [(6, 8, 2), (5, 8, 1), (6, -1, 1), (10, -8, 2), (10, -7, 1)], s, 4)
    bunk(p, -5, 0, "yellow", "pecheur"), glow(p, back, 5), glow(p, wing, 5)
    yard(p, 2, PAVING, 44)
    ivy(p, Face(p, "east", 8), 7, 10, 1, 4, 1, 5), ivy(p, Face(p, "north", -11), -2, 8, 3, 10, 1, 6)
    return p.finish(PAVING)


def corner():
    """La maison d'angle : une tour ronde coiffée d'un cône, un balcon couvert qui tourne, un étage en surplomb."""
    p, s = Draft(), style(RUST, TILE)
    body = Mass(-6, 5, -6, 5, 5, (4, 3), roof="x", salt=2, dormers=(("north", -1),))
    build(p, [body], s)
    turret(p, 7, 8, 3.6, 19, s, 12, (3, 8, 14))
    door(p, "east", 5, -2, s)
    balcony(p, Face(p, "south", 6), -6, 1, 6, s, 3, True)
    chimney_stack(p, -8, -2, 24, s, 0, 8)
    clutter(p, [(-5, 8, 2), (-4, 8, 1), (7, -6, 2), (7, -7, 1)], s, 5)
    bunk(p, -2, -4, "red", "matelot"), glow(p, body, 5)
    yard(p, 2, PAVING, 45)
    ivy(p, Face(p, "west", -8), -5, 5, 4, 13, 1, 7)
    return p.finish(PAVING)


def bridge():
    """Les maisons au pont : une haute et une basse, une galerie de bois jetée entre elles par-dessus la ruelle."""
    p, s = Draft(), style(OCHRE, EMBER, shutter="spruce")
    t = style(SEA, EMBER, shutter="spruce")
    tall = Mass(-5, 4, -13, -5, 5, (4, 4), roof="z", salt=1, dormers=(("west", -9),))
    small = Mass(-5, 4, 5, 13, 5, (3,), roof="x", salt=4, dormers=(("south", 0),))
    span = Mass(-3, 2, -5, 5, 5, (3,), jetty=0, roof="z", salt=2, ends=(False, False), over=1)
    build(p, [span], s), build(p, [tall], s), build(p, [small], t)
    for x in range(-6, 7):                                    # la ruelle passe dessous
        for z in range(-3, 4):
            for y in range(1, 6):
                if not (y == 5 and abs(z) == 3):
                    p.set(x, y, z, "air")
            p.set(x, 0, z, PAVING(x, 0, z))
    for x in (-3, 2):
        for z, side in ((-3, "north"), (3, "south")):
            p.set(x, 5, z, f"diorite_stairs[facing={side},half=top]")
        for z in range(-2, 3):
            p.set(x, 6, z, CORAL(x, 6, z))
    lantern(p, 0, 5, 0)
    door(p, "east", 4, -9, s), door(p, "east", 4, 9, t)
    chimney_stack(p, -6, 9, 20, s, 0, 7), chimney_stack(p, 0, -16, 25, s, 0, 9)
    palm(p, -6, 0, 0, 12, (-2, 0), 5)
    clutter(p, [(6, -13, 2), (6, 5, 1), (6, 13, 2), (6, 12, 1)], s, 6)
    bunk(p, -2, -9, "blue", "pecheur"), glow(p, tall, 5), glow(p, small, 5), glow(p, span, 5)
    p.gate = 7, 0
    yard(p, 2, PAVING, 46)
    return p.finish(PAVING)


HOUSES = {"a": merchant, "b": gablet, "c": fisher, "d": court, "e": corner, "f": bridge}


# ---------------------------------------------------------------------- les ouvrages

GOODS = ("melon", "pumpkin", "hay_block[axis=y]", "barrel[facing=up]", "dried_kelp_block")
CLOTH = ("dried_kelp_block", "loom[facing=east]", "white_wool", "blue_wool", "barrel[facing=up]")


def smithy():
    """La forge : un four en bouteille, haut comme un clocher, et une halle à piliers blancs devant."""
    p, s = Draft(), style(RUST, EMBER, shutter="dark_oak")
    house = Mass(-8, 1, -3, 8, 4, (4,), roof="z", salt=2, dormers=(("east", 5), ("west", 2)))
    build(p, [house], s)
    kiln = lambda y: 5.2 - .5 * (y == 0) if y < 6 else max(1.7, 5.2 - (y - 5) * .34)
    for y in range(0, 24):
        for x, z in disc(-2, -10, kiln(y) + (.5 if y in (6, 13, 22) else 0)):
            hollow_here = math.hypot(x + 2, z + 10) < kiln(y) - 1.3 and 0 < y < 22
            paint(p, x, y, z, "air" if hollow_here else CORAL if y < 3 or y in (6, 13, 22) else
                  "mud_bricks" if cloud(x, y, z, 2, 90) > .62 else "bricks")
    for x, z in disc(-2, -10, 3):
        p.set(x, 0, z, "blackstone")
    p.set(-2, 1, -10, "campfire[lit=true,facing=east]"), p.set(-2, 23, -10, "campfire[lit=true,facing=east]")
    for z in (-11, -10, -9):
        for x in range(1, 5):
            for y in range(1, 4 if z == -10 else 3):
                p.set(x, y, z, "air")
        p.set(-1, 1, z, "magma_block"), p.set(-3, 1, z, "magma_block")
    # la halle
    roofs = Roofs()
    roofs.gable(1, 14, -14, -2, 7, "x", bell(1.5, 3), 1, 1, (False, True))
    keep = {at: c for at, c in p.cells.items() if at[0] < 4 and c[0] != "minecraft:air"}
    roofs.lay(p, s.tiles, s.rafter, s.rim, s.infill)
    p.cells.update(keep)
    p.fill(3, 0, -13, 12, 0, -3, lambda x, y, z: "bricks" if (x + z) % 4 else "granite")
    for x in (4, 8, 12):
        for z in (-13, -3):
            p.fill(x, 0, z, x, 5, z, CORAL), p.set(x, 6, z, "chiseled_quartz_block")
            soft(p, x + 1, 1, z, "diorite_stairs[facing=west]"), soft(p, x - 1, 1, z, "diorite_stairs[facing=east]")
            soft(p, x - 1, 5, z, "dark_oak_stairs[facing=east,half=top]"), soft(p, x + 1, 5, z, "dark_oak_stairs[facing=west,half=top]")
        p.fill(x, 7, -12, x, 7, -4, f"{BARE}[axis=z]")
        lantern(p, x, 6, -8)
    for z in (-13, -3):
        p.fill(3, 6, z, 12, 6, z, f"{OAK}[axis=x]")
    for z in range(-13, -2):
        for y in range(8, math.ceil(roofs.at(12, z))):
            soft(p, 12, y, z, s.infill if (z + 2) % 3 else f"{BARE}[axis=y]")
    p.set(6, 1, -8, "anvil[facing=east]"), p.set(9, 1, -11, "smithing_table"), p.set(10, 1, -11, "grindstone[face=floor,facing=east]")
    p.set(5, 1, -6, "water_cauldron[level=3]"), p.set(4, 1, -12, "blast_furnace[facing=south,lit=true]"), p.set(5, 1, -12, "coal_block")
    p.dweller(8, 1, -7, "forgeron")
    door(p, "east", 1, 4, s)
    clutter(p, [(11, -4, 2), (10, -4, 1), (4, 1, 1), (4, 0, 2)], s, 21)
    for x in range(8, 13):                                    # des canons coulés du jour, sur leurs cales
        p.set(x, 1, 3, "polished_blackstone" if x < 12 else "polished_blackstone_wall"), p.set(x, 1, 5, "polished_blackstone" if x < 12 else "polished_blackstone_wall")
    p.set(10, 2, 4, "polished_blackstone_slab[type=bottom]")
    bunk(p, -5, 5, "gray"), glow(p, house, 5)
    p.gate = 12, 1
    yard(p, 2, PAVING, 51)
    ivy(p, Face(p, "west", -10), -2, 6, 3, 10, 1, 8)
    return p.finish(PAVING)


def customs():
    """La douane : un long portique, un pavillon à chaque bout, et la tour de l'horloge au milieu."""
    p, s = Draft(), style(OCHRE, TILE, timber=False)
    w = style(OCHRE, TILE)
    main = Mass(-8, 2, -13, 13, 5, (4,), jetty=0, roof="z", over=2, salt=1, dormers=(("west", -4), ("west", 0), ("west", 4)))
    north = Mass(-7, 6, -17, -10, 5, (4, 3), roof="x", over=1, salt=2, ends=(True, True))
    clock = Mass(-1, 7, -4, 4, 5, (5, 4, 4), jetty=0, stone=0, roof="spire", over=2, salt=3)
    south = Mass(-6, 5, 10, 17, 5, (4,), roof="x", over=1, salt=4)
    build(p, [main], s), build(p, [south, north], w), build(p, [clock], s)
    for a, b in ((-9, -5), (5, 9)):
        arches(p, Face(p, "east", 2), a, b, 5, s, 4)
    # l'horloge, sous son fronton
    face = Face(p, "east", 7)
    for z in range(-3, 4):
        for y in range(12, 19):
            r = math.hypot(z, y - 15)
            if r < 3.4:
                face.put(z, y, 1, CORAL if r > 2.3 else "smooth_quartz")
    for z, y in ((0, 15), (0, 16), (1, 15), (0, 17)):
        face.put(z, y, 2, "polished_blackstone_button[face=wall,facing=east]")
    for z, y in ((0, 17), (0, 13), (-2, 15), (2, 15)):
        face.put(z, y, 1, "gold_block")
    # la porte cochère, sous la tour
    for z in range(-2, 3):
        for y in range(1, 6):
            if not (y == 5 and abs(z) == 2):
                face.put(z, y, 0, "air"), face.put(z, y, 1, "air")
        face.put(z, 0, 1, "bricks"), face.put(z, 6, 1, "smooth_quartz_slab[type=top]")
    for z in (-3, 3):
        face.wall(z, z, 0, 6, CORAL, 1), face.wall(z, z, 0, 2, CORAL, 2), face.put(z, 3, 2, "lantern")
    # la potence du pavillon nord, et sa charge
    p.fill(8, 14, -14, 13, 14, -14, f"{BARE}[axis=x]"), p.set(10, 13, -14, "dark_oak_stairs[facing=west,half=top]")
    for y in range(6, 14):
        p.set(12, y, -14, "chain[axis=y]")
    p.fill(11, 4, -15, 13, 5, -13, "barrel[facing=up]")
    for x, z, role in ((2, 0, "maitre-du-port"), (4, 7, "marchand"), (4, -7, "matelot")):
        p.dweller(x, 1, z, role)
    for m in (main, north, clock, south):
        glow(p, m, 5)
    clutter(p, [(8, 9, 2), (8, 8, 1), (9, 12, 3), (9, 13, 1), (10, -11, 2), (10, -18, 1), (9, -17, 2)], s, 22)
    clutter(p, [(-5, z, 1 + int(3 * grain(3, 1, z))) for z in range(-9, 10, 2)], s, 23)
    palm(p, 9, 1, 18, 12, (1, 1), 1)
    p.gate = 9, 0
    yard(p, 2, PAVING, 52)
    ivy(p, Face(p, "west", -8), -8, 9, 3, 10, 1, 9), ivy(p, Face(p, "south", 18), -4, 4, 3, 10, 1, 10)
    return p.finish(PAVING)


def church():
    """L'église : une nef haute entre ses arcs-boutants, un transept, une abside, et un clocher-porche à flèche."""
    p, s = Draft(), style(WHITE, TILE, CREAM, timber=False)
    nave = Mass(-15, 5, -5, 5, 12, (), roof="x", over=1, steep=2, ends=(True, False), windows=False, spike=False)
    cross = Mass(-9, -3, -11, 11, 9, (), roof="z", over=1, steep=2, windows=False)
    tower = Mass(3, 12, -5, 5, 9, (7, 6), jetty=0, stone=2, roof="spire", over=1, windows=False)
    build(p, [cross, nave], s)
    # l'abside
    for y in range(0, 12):
        for x, z in (disc if y == 0 else ring)(-15, 0, 5.4):
            if x < -15:
                paint(p, x, y, z, CORAL if y in (0, 10, 11) or (x + z) % 4 == 0 else WHITE)
    for i in range(8):
        for x, z in disc(-15, 0, 6.6 - i * .85):
            if x < -14:
                paint(p, x, 12 + i, z, lambda a, b, c: TILE(a, b, c)[0])
    for x, z in disc(-15, 0, 4.4):
        for y in range(1, 11):
            if x <= -14:
                p.set(x, y, z, "air")
    # hautes verrières, contreforts et arcs-boutants
    for side in (-1, 1):
        wall = Face(p, "south" if side > 0 else "north", 5 * side)
        for x in (-12, 0):
            for y in range(3, 11):
                for off in (0, 1):
                    wall.put(x + off, y, 0, "blue_stained_glass_pane" if (y + off) % 3 else "yellow_stained_glass_pane")
                    wall.put(x + off, y, 1, "air")
            for off in (-1, 2):
                wall.wall(x + off, x + off, 2, 10, CORAL, 1)
            for off in range(-1, 3):
                wall.put(x + off, 11, 1, "smooth_quartz_slab[type=top]"), wall.put(x + off, 2, 1, f"smooth_quartz_stairs[facing={wall.inward},half=top]")
        for x in (-14, 2):
            for y in range(0, 9):
                wall.put(x, y, 5, CORAL), wall.put(x, y, 4, CORAL)
            wall.put(x, 9, 5, "chiseled_quartz_block"), wall.put(x, 10, 5, "diorite_wall"), wall.put(x, 11, 5, "lightning_rod[facing=up]")
            for d, y in ((4, 9), (3, 9), (3, 10), (2, 10), (2, 11), (1, 11)):
                wall.put(x, y, d, f"diorite_stairs[facing={wall.inward}]" if (d, y) in ((4, 9), (3, 10), (2, 11)) else "smooth_quartz")
        end = Face(p, "south" if side > 0 else "north", 11 * side)
        for off in range(-3, 4):                              # la rosace du transept
            for y in range(4, 11):
                r = math.hypot(off, y - 7)
                if r < 3.5:
                    end.put(-6 + off, y, 0, CORAL if r > 2.5 else ("red", "yellow", "blue")[int(r + (off * y) % 2) % 3] + "_stained_glass")
                    end.put(-6 + off, y, 1, "air" if r <= 2.5 else "smooth_quartz")
    build(p, [tower], s)
    # le clocher : portail en ébrasement, rosace, cadran, abat-sons
    face = Face(p, "east", 12)
    for d in (0, 1, 2):
        w, h = 1 + d, 5 + d
        for z in range(-w - 1, w + 2):
            for y in range(0, h + 2):
                shell = abs(z) == w + 1 or y == h + 1 or (abs(z) == w and y == h)
                face.put(z, y, d, CORAL if shell else "air" if y else "bricks")
        face.put(0, h + 2, d, "smooth_quartz")
    face.wall(-1, 1, 1, 5, "dark_oak_planks", 0), face.wall(0, 0, 4, 4, "yellow_stained_glass_pane", 0)
    x, z = face.spot(0, 0)
    p.door(x, 1, z, "dark_oak", "west")
    for z in range(-3, 4):
        for y in range(11, 18):
            r = math.hypot(z, y - 14)
            if r < 3.5:
                face.put(z, y, 0, CORAL if r > 2.6 else ("yellow", "blue", "red")[int(r + abs(z * (y - 14)) % 2) % 3] + "_stained_glass")
                face.put(z, y, 1, "smooth_quartz" if r > 2.6 else "air")
    for f, a, b in faces(p, (3, 12, -5, 5)):                  # les baies du beffroi, et les pilastres d'angle
        for u in (a, b):
            f.wall(u, u, 0, 24, CORAL, 1)
            f.put(u, 25, 1, "smooth_quartz")
        middle = (a + b) // 2
        for u in (middle - 2, middle + 2):
            for off in (0, 1) if a == 3 else (0,):
                for y in range(19, 23):
                    f.put(u + off - (u > middle), y, 0, "air")
                f.put(u + off - (u > middle), 18, 1, "smooth_quartz_slab[type=top]")
        for u in range(a, b + 1):
            f.put(u, 17, 1, f"smooth_quartz_stairs[facing={f.inward},half=top]", True)
    for x, z in ((6, -2), (9, 2), (6, 2), (9, -2)):
        soft(p, x, 22, z, "bell[attachment=ceiling,facing=east]")
    for x, z in ((3, -5), (3, 5), (12, -5), (12, 5)):         # quatre clochetons
        a, b = x + (1 if x > 5 else -1), z + (1 if z > 0 else -1)
        for y in range(25, 29):
            p.set(a, y, b, CORAL(a, y, b))
        p.set(a, 29, b, "brick_wall"), p.set(a, 30, b, "lightning_rod[facing=up]")
    # dedans
    for x in range(-11, 2, 2):
        for z in (-3, -2, 2, 3):
            soft(p, x, 1, z, "dark_oak_stairs[facing=east]")
    for x in range(-14, 3):
        for z in (-1, 0, 1):
            soft(p, x, 1, z, "red_carpet")
    for z in (-1, 0, 1):
        p.set(-16, 1, z, "smooth_quartz"), p.set(-16, 2, z, "candle[candles=3,lit=true]")
    for x in range(-12, 3, 4):
        lantern(p, x, 11, 0, 3)
    for y in range(1, 12):                                    # la nef s'ouvre sur le clocher et le transept
        for z in range(-3, 4):
            if y < 9:
                for x in (3, 4, 5):
                    p.set(x, y, z, "air") if not (x == 5 and y > 6) else None
        for x in range(-8, -3):
            for z in (-5, 5):
                p.set(x, y, z, "air") if y < 8 else None
    p.fill(3, 0, -3, 5, 0, 3, "bricks")
    p.dweller(-4, 1, 0, "vieux-marin")
    for z in (-7, 7):
        crag(p, 14, z, 1.6, 1.6, 1.4, ROCK, 5)
    palm(p, 9, 0, 10, 13, (1, 2), 2), palm(p, -12, 0, -10, 11, (0, -2), 4)
    p.gate = 15, 0
    yard(p, 2, PAVING, 53)
    ivy(p, Face(p, "north", -11), -9, -7, 2, 9, 1, 11), ivy(p, Face(p, "south", 5), -10, -9, 1, 9, 1, 12)
    return p.finish(PAVING)


def beacon():
    """Le phare : une tour blanche cerclée de rouge sur son rocher, la maison du gardien à ses pieds, un escalier dehors."""
    p, s = Draft(), style(WHITE, TILE, shutter="warped")
    crag(p, 0, 0, 9, 9, 4, ROCK, 16)
    home = Mass(-3, 6, 3, 10, 5, (4,), roof="z", salt=2, ends=(False, True), dormers=(("east", 6),))
    build(p, [home], s)
    cz, girth = -2, lambda y: 5.6 - y * .075
    for y in range(0, 36):
        band = y in (9, 10, 11, 20, 21, 22, 31, 32)
        ledge = y in (8, 19, 30)
        for x, z in disc(0, cz, girth(y) + (.7 if ledge or y < 2 else 0)):
            inner = math.hypot(x, z - cz) < girth(y) - 1.2 and y > 0
            paint(p, x, y, z, "air" if inner else "smooth_quartz" if ledge else
                  (lambda a, b, c: "red_terracotta" if grain(a, b, c) > .25 else "bricks") if band else WHITE if y > 4 else CORAL)
        if y and y % 7 == 0:
            for x, z in disc(0, cz, girth(y) - 1.2):
                p.set(x, y, z, "dark_oak_planks")
    for y in range(1, 36):
        x = -int(girth(y) - 1.2)
        p.set(x, y, cz, "ladder[facing=east]")
        soft(p, x - 1, y, cz, "calcite")
    for y in (4, 13, 24):
        out = round(girth(y))
        for dx, dz in ((out, 0), (0, -out), (0, out)):
            for step in (0, -1):
                for up in (0, 1):
                    a, b = dx + step * (dx > 0), cz + dz + step * ((dz > 0) - (dz < 0))
                    if has(p, a, y + up, b):
                        p.set(a, y + up, b, GLASS)
    for x, z in disc(0, cz, 6):
        p.set(x, 36, z, "smooth_quartz")
    for x, z in ring(0, cz, 6):
        p.set(x, 37, z, "diorite_wall")
    for x, z in ring(0, cz, 4.4):
        soft(p, x, 35, z, "smooth_quartz_slab[type=top]")
    for y in range(37, 42):
        for x, z in ring(0, cz, 3.3):
            p.set(x, y, z, "dark_oak_log[axis=y]" if x == 0 or z == cz else "yellow_stained_glass")
    p.fill(0, 37, cz, 0, 37, cz, "polished_blackstone"), p.set(0, 38, cz, "campfire[lit=true,facing=south]")
    for at in ((1, 38), (-1, 38), (0, 40)):
        p.set(at[0], at[1], cz, "ochre_froglight[axis=y]")
    for y, r in ((42, 4.6), (43, 4), (44, 3.4), (45, 2.6), (46, 1.9), (47, 1), (48, 0)):
        for x, z in disc(0, cz, r):
            paint(p, x, y, z, lambda a, b, c: TILE(a, b, c)[0])
    p.set(0, 49, cz, "brick_wall"), p.set(0, 50, cz, "lightning_rod[facing=up]")
    # l'escalier taillé dans le rocher, jusqu'à la porte de la tour
    for i in range(5):
        for z in (cz - 1, cz, cz + 1):
            for y in range(0, 5 - i):
                p.set(6 + i, y, z, CORAL(i, y, z))
            p.set(6 + i, 4 - i, z, "diorite_stairs[facing=west]")
            for y in range(5 - i, 9 - i):
                p.set(6 + i, y, z, "air")
    for x in (3, 4, 5):
        p.fill(x, 5, cz, x, 6, cz, "air"), p.set(x, 4, cz, "smooth_quartz")
    p.door(5, 5, cz, "dark_oak", "west"), p.fill(0, 4, cz, 3, 4, cz, "dark_oak_planks")
    door(p, "east", 6, 6, s)
    p.dweller(1, 1, 6, "vieux-marin"), glow(p, home, 5)
    palm(p, -8, 0, 6, 12, (-2, 1), 3)
    clutter(p, [(9, 9, 2), (9, 10, 1), (8, 2, 1)], s, 24)
    p.gate = 11, cz
    yard(p, 2, PAVING, 54)
    return p.finish(PAVING)
