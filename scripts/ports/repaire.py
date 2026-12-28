"""Port-Braise : les maisons du repaire, toutes de la famille de la Sirène Noyée, aucune pareille."""
from .corps import *
from .sirene import BARE, DAUB, GLASS, OAK, RIM, SLATE, SPRUCE, STONE


def ROCK(x, y, z):
    return ("mossy_cobblestone" if cloud(x, y, z, 2, 3) > .6 else "stone" if cloud(x, y, z, 2, 4) > .42 else "andesite")


def SHINGLE(x, y, z):
    """Des bardeaux de bois, noircis par plaques."""
    n = cloud(x, y, z, 3, 33) + .25 * grain(x, y, z, 34)
    return ("dark_oak_planks", "dark_oak") if n > .42 else ("spruce_planks", "spruce")


def DARKRIM(x, y, z):
    return ("dark_oak_planks", "dark_oak")


def MOSSY(x, y, z):
    n = cloud(x, y, z, 3, 35) + .3 * grain(x, y, z, 36) - .01 * y
    return (("mossy_cobblestone", "mossy_cobblestone") if n > .72 else ("cobbled_deepslate", "cobbled_deepslate") if n > .4
            else ("deepslate_tiles", "deepslate_tile"))


MUD = blend(("coarse_dirt", 3), ("dirt_path", 3), ("gravel", 2), ("rooted_dirt", 1))


def style(tiles=SLATE, rim=RIM, infill=DAUB, shutter="spruce", blooms="flowering_azalea"):
    return Style(STONE, infill, tiles, rim, OAK, SPRUCE, BARE, "dark_oak", GLASS, shutter, ROCK, MUD, blooms)


def BRICK(x, y, z):
    n = cloud(x, y, z, 2, 23) + .3 * grain(x, y, z, 24)
    return "bricks" if n > .45 else "granite" if n > .3 else "mud_bricks"


def LIME(x, y, z):
    n = cloud(x, y, z, 2.2, 25) + .2 * grain(x, y, z, 26)
    return "calcite" if n < .55 else "mushroom_stem" if n < .8 else "packed_mud"


def captain():
    """La maison du capitaine : deux corps en équerre, un pignon sur rue, trois étages."""
    p, s = Draft(), style()
    main = Mass(6, 14, 5, 19, 4, (4,), roof="z", dormers=(("east", 17), ("west", 9), ("west", 15)), salt=1)
    wing = Mass(11, 20, 5, 12, 4, (4, 4), roof="x", ends=(False, True), salt=2)
    build(p, [main, wing], s)
    chimney_stack(p, 5, 12, 25, s)
    door(p, "east", 20, 8, s)
    shed(p, Face(p, "east", 14), 14, 20, 4, 4, s)
    clutter(p, [(17, 19, 2), (17, 18, 1), (22, 13, 2), (22, 14, 1), (3, 18, 2)], s)
    bunk(p, 9, 16, "red", "pecheur"), glow(p, main), glow(p, wing)
    crag(p, 6, 25, 3.6, 3, 2.6, ROCK, 4), palm(p, 6, 2, 25, 12, (0, 1), 3)
    yard(p, 2, MUD, 11)
    ivy(p, Face(p, "north", 3), 12, 20, 3, 13, 1, 1), ivy(p, Face(p, "south", 21), 6, 12, 1, 8, 1, 2)
    return p.finish(MUD)


def lookout():
    """La maison-tour : quatre étages de guingois, chacun plus large, et un appentis à ses pieds."""
    p, s = Draft(), style(MOSSY, RIM, BRICK, "dark_oak")
    keep = Mass(8, 15, 7, 14, 5, (4, 4, 3), roof="spire", over=1, salt=3, stone=1)
    side = Mass(4, 11, 11, 17, 4, (3,), roof="x", ends=(True, False), salt=1, dormers=(("south", 7),))
    build(p, [keep, side], s)
    door(p, "east", 15, 10, s)
    face = Face(p, "east", 17)
    # un balcon de guet au troisième
    for z in range(7, 15):
        for d in (1, 2):
            face.put(z, 15, d, "spruce_planks" if d == 1 else "spruce_slab[type=top]")
        face.put(z, 16, 2, "spruce_fence")
    for d in (1, 2):
        face.put(6, 15, d, "spruce_slab[type=top]"), face.put(15, 15, d, "spruce_slab[type=top]")
        face.put(6, 16, d, "spruce_fence"), face.put(15, 16, d, "spruce_fence")
    for z in (7, 10, 14):
        face.put(z, 14, 1, "dark_oak_stairs[facing=west,half=top]")
    shed(p, Face(p, "north", 7), 9, 15, 4, 4, s)
    clutter(p, [(10, 4, 1), (11, 4, 2), (12, 5, 1), (17, 13, 1), (17, 14, 2)], s, 3)
    chimney_stack(p, 4, 14, 19, s, 0, 7)
    bunk(p, 8, 14, "gray", "pecheur"), glow(p, keep, 5), glow(p, side, 5)
    crag(p, 19, 17, 3, 3.4, 3.4, ROCK, 6), crag(p, 4, 5, 3.4, 3, 2.4, ROCK, 7)
    yard(p, 2, MUD, 12)
    ivy(p, Face(p, "south", 14), 9, 16, 2, 14, 1, 3), ivy(p, Face(p, "west", 8), 7, 10, 2, 11, 1, 4)
    return p.finish(MUD)


def stilts():
    """La cabane sur pilotis : on y monte par un escalier, les filets sèchent dessous."""
    p, s = Draft(), style(SHINGLE, DARKRIM, LIME, "spruce")
    hut = Mass(6, 14, 6, 14, 5, (4,), jetty=0, roof="x", sag=1.5, salt=1, ground=False, dormers=(("south", 10),))
    build(p, [hut], s)
    p.fill(6, 0, 6, 14, 0, 14, None)
    p.fill(4, 6, 4, 18, 6, 16, "spruce_planks")
    for x in (5, 9, 13, 17):
        for z in (5, 10, 15):
            pillar(p, x, 0, 5, z, f"{OAK}[axis=y]")
            for dx, side in ((-1, "east"), (1, "west")):
                soft(p, x + dx, 5, z, f"dark_oak_stairs[facing={side},half=top]")
    for z in (5, 15):
        p.fill(4, 5, z, 18, 5, z, "spruce_log[axis=x]")
    for x in (5, 13):
        for i in range(5):                                   # des écharpes entre les pieux
            soft(p, x, 1 + i, 6 + i, f"{BARE}[axis=z]"), soft(p, x, 1 + i, 14 - i, f"{BARE}[axis=z]")
    for x, z, _ in edge(4, 18, 4, 16):
        if not (x == 18 and 12 <= z <= 14):
            soft(p, x, 7, z, "spruce_fence")
    for x, z in ((4, 4), (18, 4), (4, 16), (18, 16)):
        p.set(x, 7, z, "stripped_spruce_log[axis=y]"), p.set(x, 8, z, "lantern")
    for i in range(6):                                       # l'escalier, le long du ponton
        for x in (19, 20):
            p.set(x, 6 - i, 13 - i, f"spruce_stairs[facing=south]")
            for y in range(0, 6 - i):
                if y == 5 - i or x == 20 and i % 2:
                    p.set(x, y, 13 - i, "spruce_planks")
        soft(p, 21, 7 - i, 13 - i, "spruce_fence")
    p.fill(19, 6, 14, 20, 6, 15, "spruce_planks"), p.fill(19, 7, 14, 19, 8, 14, "air"), p.fill(18, 7, 13, 18, 8, 15, "air")
    p.door(14, 7, 10, "dark_oak", "west")
    p.gate = 20, 7
    lantern(p, 16, 9, 10) if has(p, 16, 10, 10) else None
    for z in range(6, 15):
        for y in (2, 3, 4):
            if grain(9, y, z) > .25:
                soft(p, 9, y, z, "cobweb" if grain(3, y, z) > .7 else "iron_bars")
    clutter(p, [(7, 8, 2), (7, 9, 1), (11, 12, 2), (12, 12, 1), (16, 7, 1)], s, 5)
    p.set(13, 1, 8, "campfire[lit=true,facing=east]")
    p.bed(9, 7, 8, "brown", "west"), p.set(8, 7, 12, "crafting_table"), p.dweller(11, 7, 10, "matelot")
    lantern(p, 10, 10, 10)
    yard(p, 2, MUD, 13)
    palm(p, 3, 0, 18, 13, (0, 0), 1)
    return p.finish(MUD)


def twins():
    """Les deux sœurs : deux pignons jumeaux, une galerie entre eux, une cour couverte."""
    p, s = Draft(), style(SLATE, RIM, LIME, "dark_oak")
    left = Mass(6, 17, 5, 10, 4, (4, 3), roof="x", salt=2)
    right = Mass(8, 17, 18, 23, 4, (4,), roof="x", salt=5, dormers=(("south", 12),))
    bridge = Mass(8, 14, 10, 18, 4, (3,), roof="z", jetty=0, ends=(False, False), salt=1)
    build(p, [left, right, bridge], s)
    door(p, "east", 17, 7, s), door(p, "east", 17, 21, s)
    shed(p, Face(p, "east", 14), 12, 16, 5, 5, s, rail=False)
    clutter(p, [(16, 13, 2), (15, 13, 3), (16, 15, 1), (21, 11, 1), (21, 17, 2), (22, 17, 1)], s, 2)
    chimney_stack(p, 5, 14, 19, s, 0, 8), chimney_stack(p, 11, 2, 25, s, 0, 9)
    bunk(p, 10, 8, "white", "pecheur"), glow(p, left, 5), glow(p, right, 5), glow(p, bridge, 5)
    crag(p, 4, 25, 3.4, 3.2, 3, ROCK, 3), palm(p, 4, 3, 25, 11, (0, 0), 2)
    yard(p, 2, MUD, 14)
    ivy(p, Face(p, "south", 23), 12, 18, 2, 8, 2, 5), ivy(p, Face(p, "north", 5), 13, 18, 2, 12, 2, 6)
    return p.finish(MUD)


def rigger():
    """La maison du gréeur : petite, haute, une barque pendue au pignon."""
    p, s = Draft(), style(SHINGLE, DARKRIM, BRICK, "spruce")
    body = Mass(5, 14, 5, 13, 4, (4, 3), roof="x", salt=4, sag=2, dormers=(("north", 9), ("south", 9)))
    build(p, [body], s)
    door(p, "east", 14, 9, s)
    # la potence et sa barque
    p.fill(17, 14, 9, 21, 14, 9, "stripped_spruce_log[axis=x]"), p.set(18, 13, 9, "dark_oak_stairs[facing=west,half=top]")
    for z in range(5, 14):
        for x in (19, 20, 21):
            edgewise = x != 20 or z in (5, 13)
            if abs(z - 9) == 4 and x != 20:
                continue
            p.set(x, 7 if edgewise else 6, z, "spruce_planks" if edgewise else "spruce_slab[type=top]")
    for z in (7, 11):
        for y in range(8, 14):
            p.set(20, y, z, "chain[axis=y]")
    p.fill(20, 14, 7, 20, 14, 11, "stripped_spruce_log[axis=z]")
    shed(p, Face(p, "south", 13), 6, 13, 3, 3, s)
    chimney_stack(p, 4, 9, 25, s, 0, 8)
    clutter(p, [(7, 15, 1), (8, 15, 2), (17, 5, 2), (16, 5, 1), (12, 15, 1)], s, 6)
    bunk(p, 9, 7, "red", "matelot"), glow(p, body, 5)
    yard(p, 2, MUD, 15)
    ivy(p, Face(p, "north", 5), 5, 10, 1, 12, 2, 7)
    return p.finish(MUD)


def passage():
    """La maison au passage : une arche où passe la ruelle, une tour ronde d'escalier, un long toit qui ploie."""
    p, s = Draft(), style(MOSSY, RIM, DAUB, "spruce")
    body = Mass(7, 15, 5, 25, 4, (4,), roof="z", salt=1, sag=2.5, dormers=(("east", 9), ("east", 21), ("west", 15)))
    bay = Mass(11, 18, 12, 18, 4, (4, 3), roof="x", ends=(False, True), salt=3)
    build(p, [body, bay], s)
    # l'arche, de part en part sous le pignon
    for x in range(5, 22):
        for z in range(13, 18):
            for y in range(1, 5):
                if not (y == 4 and z in (13, 17)):
                    p.set(x, y, z, "air")
            p.set(x, 0, z, MUD(x, 0, z))
        for z in (12, 18):
            for y in range(0, 5):
                p.set(x, y, z, STONE(x, y, z)) if 7 <= x <= 18 else None
        if 7 <= x <= 18:
            p.set(x, 4, 13, "cobblestone_stairs[facing=north,half=top]"), p.set(x, 4, 17, "cobblestone_stairs[facing=south,half=top]")
    lantern(p, 11, 4, 15), lantern(p, 16, 4, 15)
    door(p, "east", 15, 22, s)
    shed(p, Face(p, "east", 15), 5, 10, 4, 4, s)
    turret(p, 6, 26, 2.9, 20, s, 10, (6, 13))
    chimney_stack(p, 11, 3, 23, s, 0, 7)
    clutter(p, [(18, 5, 2), (17, 6, 1), (18, 24, 2), (18, 25, 1)], s, 7)
    bunk(p, 11, 21, "white", "pecheur"), glow(p, body, 5), glow(p, bay, 5)
    yard(p, 2, MUD, 16)
    ivy(p, Face(p, "west", 6), 6, 12, 1, 8, 1, 8), ivy(p, Face(p, "south", 28), 4, 9, 4, 19, 1, 9)
    return p.finish(MUD)


HOUSES = {"a": captain, "b": lookout, "c": stilts, "d": twins, "e": rigger, "f": passage}


# ---------------------------------------------------------------------- les ouvrages

def forge():
    """La forge : une halle ouverte sur la rue, un foyer sous sa hotte, et une cheminée grosse comme une tour."""
    p, s = Draft(), style(SLATE, RIM, BRICK, "dark_oak")
    house = Mass(-8, 1, -4, 8, 4, (4,), roof="z", salt=2, dormers=(("west", 2),))
    build(p, [house], s)
    # la halle, son plancher de pierre, ses piliers, son toit
    roofs = Roofs()
    shape = bell(1.5, 3)
    roofs.gable(0, 15, -10, 3, 7, "x", shape, 1, 1, (False, True))
    roofs.lay(p, s.tiles, s.rafter, s.rim, s.infill)
    p.fill(2, 0, -8, 13, 0, 1, blend(("cobbled_deepslate", 4), ("cobblestone", 3), ("gravel", 1), ("blackstone", 1)))
    for x in (3, 8, 13):
        for z in (-8, 1):
            p.fill(x, 0, z, x, 2, z, STONE), p.fill(x, 3, z, x, 6, z, f"{OAK}[axis=y]")
            for dx, side in ((-1, "east"), (1, "west")):
                soft(p, x + dx, 5, z, f"dark_oak_stairs[facing={side},half=top]")
        p.fill(x, 7, -8, x, 7, 1, "stripped_spruce_log[axis=z]")
    for z in (-8, 1):
        p.fill(2, 6, z, 13, 6, z, "spruce_log[axis=x]")
    for z in range(-8, 2):                                    # le pignon de la halle
        for y in range(8, math.ceil(roofs.at(13, z))):
            soft(p, 13, y, z, s.infill if (z + 4) % 3 else f"{BARE}[axis=y]")
    # le foyer, sa hotte, sa souche
    p.fill(3, 1, -9, 9, 1, -6, "blackstone"), p.fill(4, 1, -8, 8, 1, -7, "magma_block")
    p.fill(5, 2, -8, 7, 2, -7, "campfire[lit=true,facing=south]")
    for z in (-9, -8):
        for x in (3, 9):
            p.fill(x, 1, z, x, 5, z, STONE)
    p.fill(3, 1, -10, 9, 5, -10, STONE)
    for i in range(4):
        p.fill(3 + i // 2, 5 + i, -10, 9 - i // 2, 5 + i, -7 - (i > 1), STONE)
    for y in range(8, 25):
        r = 2 if y < 15 else 1
        for x in range(6 - r, 7 + r):
            for z in range(-9 - r, -8 + r):
                if abs(x - 6) == r or abs(z + 9) == r:
                    paint(p, x, y, z, lambda a, b, c: "bricks" if b > 15 and grain(a, b, c) > .4 else STONE(a, b, c))
    for x, z, side in edge(4, 8, -11, -7):
        p.set(x, 23, z, f"cobblestone_stairs[facing={OPPOSITE[side]},half=top]")
    p.set(6, 24, -9, "campfire[lit=true,facing=south]")
    # l'ouvrage du forgeron
    p.set(6, 1, -4, "anvil[facing=east]"), p.set(10, 1, -5, "smithing_table"), p.set(11, 1, -5, "grindstone[face=floor,facing=east]")
    p.set(4, 1, -4, "water_cauldron[level=3]"), p.set(3, 1, 0, "blast_furnace[facing=north,lit=true]")
    p.set(12, 1, -7, "iron_block"), p.set(12, 2, -7, "chain[axis=y]"), p.set(11, 1, -7, "raw_iron_block"), p.set(12, 1, -6, "coal_block")
    for x, z in ((5, -4), (10, -4)):
        lantern(p, x, 6, z)
        p.fill(x, 7, -8, x, 7, 1, f"{BARE}[axis=z]")
    p.dweller(8, 1, -3, "forgeron")
    # l'ancre qu'on répare, dressée dans la cour
    for y in range(1, 8):
        p.set(15, y, 6, "polished_blackstone_wall") if y in (1, 7) else p.set(15, y, 6, "polished_blackstone")
    for off, y in ((1, 1), (2, 1), (3, 2), (3, 3)):
        for sign in (-1, 1):
            p.set(15, y, 6 + off * sign, "polished_blackstone")
    for off in (-2, -1, 1, 2):
        p.set(15, 6, 6 + off, "stripped_dark_oak_log[axis=z]")
    door(p, "east", 1, 6, s)
    clutter(p, [(14, -7, 2), (14, -6, 1), (4, 3, 2), (5, 3, 1)], s, 4)
    bunk(p, -4, 5, "gray"), glow(p, house, 5)
    p.gate = 12, 3
    yard(p, 2, MUD, 21)
    ivy(p, Face(p, "north", -5), -8, -2, 2, 9, 1, 5)
    return p.finish(MUD)


def warehouse():
    """L'entrepôt : deux nefs de bois sur un socle de pierre, une tour de levage, une barque entière au plafond."""
    p, s = Draft(), style(MOSSY, RIM, LIME, "spruce")
    nave = Mass(-8, 9, -9, 1, 6, (4,), roof="x", over=1, salt=1, dormers=(("north", -4), ("north", 4)), sag=2)
    aisle = Mass(-6, 7, 3, 11, 5, (3,), roof="x", over=1, salt=3)
    lift = Mass(-10, -3, -3, 4, 6, (4, 4, 3), roof="spire", over=1, salt=2, stone=0)
    build(p, [nave, aisle, lift], s)
    # le grand portail, sous son auvent
    face = Face(p, "east", 9)
    for z in range(-6, -1):
        for y in range(1, 6):
            for d in (0, 1):
                if not (y == 5 and z in (-6, -2)):
                    face.put(z, y, d, "air")
        face.put(z, 0, 1, "spruce_planks"), face.put(z, 6, 1, f"{SPRUCE}[axis=z]"), face.put(z, 6, 0, STONE)
    for z in (-7, -1):
        face.wall(z, z, 0, 6, STONE, 1), face.put(z, 4, 2, "lantern")
        face.put(z, 3, 2, "cobblestone_stairs[facing=west,half=top]")
    for z, side in ((-7, "south"), (-1, "north")):            # les vantaux ouverts
        for d in (2, 3):
            for y in range(1, 4):
                face.put(z, y, d, f"spruce_trapdoor[facing={side},open=true,half=bottom]")
    # le bras de levage au-dessus du portail
    p.fill(8, 14, -4, 15, 14, -4, f"{BARE}[axis=x]"), p.set(12, 13, -4, "dark_oak_stairs[facing=west,half=top]")
    for y in range(8, 14):
        p.set(14, y, -4, "chain[axis=y]")
    p.fill(13, 6, -5, 15, 7, -3, "barrel[facing=up]"), p.set(14, 7, -4, "hay_block[axis=y]")
    shed(p, Face(p, "east", 7), 4, 10, 4, 4, s)
    clutter(p, [(9, 5, 2), (9, 6, 3), (9, 9, 1), (14, 1, 2), (14, 2, 1), (13, 1, 1), (15, -8, 2), (14, -8, 1), (8, 13, 2), (6, 13, 1)], s, 8)
    clutter(p, [(x, z, 1 + int(3 * grain(x, 1, z))) for x in range(-6, 8, 3) for z in (-8, -7, 0)], s, 9)
    # le travail en cours
    p.dweller(5, 1, -4, "marchand"), p.dweller(12, 1, 8, "matelot")
    for m in (nave, aisle, lift):
        glow(p, m, 5)
    p.gate = 14, -4
    crag(p, -9, 9, 3.6, 3.4, 3.4, ROCK, 8), palm(p, -10, 3, 9, 13, (-1, 1), 4)
    yard(p, 2, MUD, 22)
    ivy(p, Face(p, "south", 12), -6, 2, 2, 8, 1, 6), ivy(p, Face(p, "north", -10), 2, 8, 3, 10, 1, 7)
    return p.finish(MUD)


def beacon():
    """Le phare : un fût de pierre et de coques planté sur son rocher, une galerie, un feu vert, une cabane qui s'y accroche."""
    p, s = Draft(), style(SHINGLE, DARKRIM, LIME, "spruce")
    crag(p, 0, 0, 10, 9, 5, ROCK, 12)
    lean = lambda y: (1.6 * math.sin(y / 11), 0)              # le fût se tord un peu
    girth = lambda y: 4.9 - min(y, 26) * .075
    for y in range(0, 34):
        cx, cz = lean(y)
        band = 14 <= y <= 17 or 25 <= y <= 27
        for x, z in disc(round(cx), cz, girth(y) + (.5 if band else 0)):
            inner = math.hypot(x - round(cx), z - cz) < girth(y) - 1.2
            paint(p, x, y, z, "air" if inner and y > 5 else ("dark_oak_planks" if grain(1, y, 1) > .4 else "spruce_planks") if band else STONE)
        if y > 5 and y % 6 == 0:
            for x, z in disc(round(cx), cz, girth(y) - 1.2):
                p.set(x, y, z, "spruce_planks")
    for y in range(6, 34):                                    # l'échelle, tout droit
        x = round(lean(y)[0]) - int(girth(y) - 1.2)
        p.set(x, y, 0, "ladder[facing=east]")
        if not has(p, x - 1, y, 0):
            p.set(x - 1, y, 0, "cobblestone")
    for y, side in ((9, 1), (15, -1), (21, 1), (28, -1)):
        x = round(lean(y)[0])
        for up in (0, 1):
            for z in range(1, 7):
                if has(p, x, y + up, z * side) and (z + .5 > girth(y) - 1.2):
                    p.set(x, y + up, z * side, GLASS)
    # la galerie et la lanterne
    top = round(lean(33)[0])
    for x, z in disc(top, 0, 5.6):
        p.set(x, 33, z, "spruce_planks")
    for x, z in ring(top, 0, 5.6):
        p.set(x, 34, z, "spruce_fence")
    for x, z in ring(top, 0, 4.4):
        soft(p, x, 32, z, "dark_oak_slab[type=top]")
    for x, z in disc(top, 0, 2.6):
        p.set(x, 34, z, "polished_blackstone")
    for y in range(35, 39):
        for x, z in ring(top, 0, 2.6):
            p.set(x, y, z, f"{OAK}[axis=y]" if abs(x - top) == abs(z) else "green_stained_glass")
    p.set(top, 35, 0, "soul_campfire[lit=true,facing=south]"), p.fill(top, 36, 0, top, 37, 0, "sea_lantern")
    for y, r in ((39, 4.2), (40, 3.4), (41, 2.6), (42, 2.0), (43, 1.4), (44, 1), (45, 0), (46, 0)):
        for x, z in disc(top, 0, r):
            paint(p, x, y, z, lambda a, b, c: SLATE(a, b, c)[0])
    p.set(top, 47, 0, "lightning_rod[facing=up]")
    # la cabane du gardien, accrochée à mi-hauteur
    hut = Mass(4, 10, -4, 3, 0, (4,), jetty=0, roof="x", ends=(False, True), salt=2, ground=False)
    hut.levels = [((4, 10, -4, 3), 0, 0), ((4, 10, -4, 3), 12, 15)]
    hut.top = 16
    keep = dict(p.cells)
    raise_mass(p, hut, s), cover(p, [hut], s)
    for at, cell in keep.items():
        if cell[0] != "minecraft:air" and (at[1] < 5 or math.hypot(at[0] - round(lean(at[1])[0]), at[2]) < girth(at[1]) + .5):
            p.cells[at] = cell
    p.fill(4, 11, -5, 12, 11, 4, "spruce_planks")
    for z in range(-5, 5):
        p.set(12, 12, z, "spruce_fence")
    for z in (-4, 3):                                         # ses béquilles, jusqu'au rocher
        for i in range(9):
            soft(p, 11 - i * 2 // 3, 10 - i, z, f"{BARE}[axis=y]")
        p.fill(4, 10, z, 11, 10, z, f"{SPRUCE}[axis=x]")
    face = Face(p, "east", 10)
    p.door(10, 12, 0, "dark_oak", "west")
    p.dweller(7, 12, -1, "vieux-marin"), lantern(p, 7, 15, 1)
    for x in range(3, 6):                                     # le passage vers le fût
        p.fill(x, 12, 0, x, 13, 0, "air")
    # le pied : un perron, une porte, des épaves
    for i in range(8):
        for z in (-1, 0, 1):
            p.set(5 + i, max(0, 5 - i) if i < 6 else 0, z, "cobblestone_stairs[facing=west]" if i < 6 else MUD(i, 0, z))
            for y in range(0, max(0, 5 - i)):
                p.set(5 + i, y, z, STONE(i, y, z))
            for y in range(max(1, 6 - i), 10 - i // 2):
                p.set(5 + i, y, z, "air")
    for x in range(2, 5):
        p.fill(x, 6, 0, x, 7, 0, "air")
    p.door(4, 6, 0, "dark_oak", "west")
    for z in (-2, 2):
        p.fill(6, 1, z, 6, 7, z, STONE), p.set(6, 8, z, "lantern")
    p.gate = 12, 0
    palm(p, -7, 1, 7, 11, (-1, 2), 5)
    yard(p, 2, MUD, 23)
    return p.finish(MUD)


GOODS = ("melon", "pumpkin", "hay_block[axis=y]", "barrel[facing=up]", "dried_kelp_block")
CLOTH = ("dried_kelp_block", "loom[facing=east]", "white_wool", "red_wool", "barrel[facing=up]")


def shipyard():
    """Le chantier : un brigantin en membrures sur sa cale, son échafaudage, et l'atelier du charpentier au-dessus."""
    from .braise import shipyard as slip
    p, s = Draft(), style(SHINGLE, DARKRIM, DAUB, "spruce")
    old = slip()
    for at in [at for at in old.cells if at[0] <= 7 and at[2] <= 5 and at[1] > 0]:
        old.cells.pop(at), old.data.pop(at, None)
    stamp(p, old, -15, 0, -8)
    loft = Mass(-16, -5, -20, -11, 5, (4,), jetty=1, roof="x", salt=3, sag=2, dormers=(("north", -11),))
    build(p, [loft], s)
    # la halle ouverte sous l'atelier, face à la coque
    for x in range(-15, -5):
        for y in range(1, 5):
            if x not in (-12, -8) and not (y == 4 and (x + 1) % 4 == 0):
                for z in (-11, -10):
                    p.set(x, y, z, "air")
    shed(p, Face(p, "east", -5), -19, -12, 5, 5, s)
    p.set(-14, 1, -18, "stonecutter[facing=south]"), p.set(-12, 1, -18, "crafting_table"), p.set(-11, 1, -18, "barrel[facing=up]")
    p.fill(-9, 1, -18, -7, 1, -18, "stripped_oak_log[axis=x]"), p.fill(-9, 2, -18, -8, 2, -18, "stripped_oak_log[axis=x]")
    p.dweller(-10, 1, -14, "charpentier"), glow(p, loft, 5), lantern(p, -10, 5, -14) if has(p, -10, 6, -14) else None
    # une chèvre au-dessus de la coque
    for z in (-9, 9):
        for i in range(17):
            soft(p, 6, i, z - (i // 3) * (1 if z > 0 else -1), f"{BARE}[axis=y]")
    p.fill(6, 17, -4, 6, 17, 4, f"{OAK}[axis=z]"), p.set(6, 18, 0, f"{OAK}[axis=y]")
    for y in range(11, 17):
        p.set(6, y, 0, "chain[axis=y]")
    p.fill(5, 10, 0, 8, 10, 0, "stripped_oak_log[axis=x]")
    # l'échafaudage, au flanc bâbord
    for x in range(-8, 8):
        for y, z in ((5, 7), (8, 7)):
            soft(p, x, y, z, "spruce_slab[type=top]"), soft(p, x, y, z + 1, "spruce_slab[type=top]")
            if x % 3 == 0:
                soft(p, x, y + 1, z + 1, "spruce_fence")
        if x % 5 == 0:
            for y in range(1, 9):
                soft(p, x, y, 8, "spruce_fence")
    clutter(p, [(9, -8, 2), (10, -8, 1), (9, -7, 1), (-2, -14, 2), (13, 7, 2), (12, 7, 3), (12, 6, 1)], s, 12)
    p.gate = 16, 0
    yard(p, 1, MUD, 33)
    return p.finish(MUD)
