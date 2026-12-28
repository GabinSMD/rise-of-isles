"""Fort-Galet : la même main que Port-Braise, dans d'autres couleurs. Pierre blanche, enduits vifs, tuiles rouges."""
from .corps import *
from .posada import CORAL, STUCCO, TILE
from .sirene import BARE, GLASS, OAK, SPRUCE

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
    turret(p, 6, 7, 3.6, 19, s, 12, (3, 8, 14))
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
