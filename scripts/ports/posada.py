"""La posada de Fort-Galet : un portique, une galerie de bois, un patio, et un mirador qui guette la mer."""
import math

from .maitre import *


def STUCCO(x, y, z):
    """Un enduit de chaux ocre, parti par plaques jusqu'à la brique, surtout au pied."""
    n = cloud(x, y, z, 2.6, 51) + .12 * grain(x, y, z, 52)
    if n > (.72 if y < 3 else .84):
        return "mud_bricks" if grain(x, y, z, 53) > .3 else "packed_mud"
    return "sandstone" if n > (.66 if y < 3 else .78) else "smooth_sandstone"


def CORAL(x, y, z):
    """La pierre claire des angles, des arcs et du clocher."""
    n = cloud(x, y, z, 2, 61) + .2 * grain(x, y, z, 62)
    return "mossy_cobblestone" if y < 2 and n > .7 else "polished_diorite" if n > .82 else "calcite"


def TILE(x, y, z):
    n = cloud(x, y, z, 2.6, 71) + .35 * grain(x, y, z, 72)
    return (("bricks", "brick") if n > .78 else ("granite", "granite") if n > .66 else ("acacia_planks", "acacia"))


def CAP(x, y, z):
    return ("bricks", "brick")


QUARTZ = "smooth_quartz"
DARK = "dark_oak"
GLASS = "brown_stained_glass_pane"
LOW = bell(1, 4)


def arcade(p, face, a, b, y1, y2, piers, deep=1):
    """Des arcs sur piliers, en avant du mur : l'ombre est derrière."""
    for u in piers:
        face.wall(u, u, y1, y2, CORAL)
        face.put(u, y1, 1, f"diorite_stairs[facing={face.inward}]")
    left = OPPOSITE[face.right]
    for u, v in zip(piers, piers[1:]):
        for at in range(u + 1, v):
            face.put(at, y2, 0, CORAL)
        face.put(u + 1, y2 - 1, 0, f"{QUARTZ}_stairs[facing={left},half=top]")
        face.put(v - 1, y2 - 1, 0, f"{QUARTZ}_stairs[facing={face.right},half=top]")


def ashlar(p, face, a, b, y1, y2, windows, wood="warped", tall=2, grille=False, salt=0):
    """Un mur enduit : angles de pierre, corniche, fenêtres hautes à encadrement et volets de couleur."""
    face.wall(a, b, y1, y2, STUCCO)
    for u in (a, b):
        for y in range(y1, y2 + 1):
            face.put(u, y, 0, CORAL)
            if (y - y1) % 3 != 2:
                face.put(u + (1 if u == a else -1), y, 0, CORAL)
    for u in range(a, b + 1):
        face.put(u, y2 + 1, 1, f"{QUARTZ}_stairs[facing={face.inward},half=top]", True)
    for n, u in enumerate(windows):
        low = y1 + 1
        high = low + tall - 1
        for y in range(low, high + 1):
            face.put(u, y, 0, "iron_bars" if grille else GLASS)
        for off in (-1, 1):
            for y in range(low, high + 1):
                if grille:
                    face.put(u + off, y, 0, CORAL)
                else:
                    face.put(u + off, y, 1, f"{wood}_trapdoor[facing={face.side},open=true,half=bottom]")
        face.put(u, high + 1, 0, "chiseled_quartz_block"), face.put(u, high + 1, 1, f"{QUARTZ}_slab[type=bottom]")
        for off in (-1, 1):
            face.put(u + off, high + 1, 1, f"{QUARTZ}_slab[type=bottom]" if not grille else "air")
        if grain(u, y1, n, salt) > .35 and not grille:
            face.put(u, low - 1, 1, leaf("flowering_azalea"))
            face.put(u, low - 1, 2, f"{DARK}_trapdoor[facing={face.side},open=true,half=bottom]")
        else:
            face.put(u, low - 1, 1, f"{QUARTZ}_stairs[facing={face.inward},half=top]")


def balcony(p, face, a, b, y, deep=2, roofed=True, every=4):
    """Une galerie de bois sur corbeaux, ses poteaux, sa balustrade, son auvent de tuiles."""
    for u in range(a, b + 1):
        for d in range(1, deep + 1):
            face.put(u, y, d, f"{DARK}_planks" if d < deep else f"{DARK}_slab[type=top]")
            for up in range(1, 4):
                face.put(u, y + up, d, "air", True)
        face.put(u, y + 1, deep, f"{DARK}_fence")
        if roofed:
            face.put(u, y + 5, 1, f"{TILE(u, y, a)[1]}_slab[type=bottom]")
            face.put(u, y + 4, deep, f"{TILE(u, y, a)[1]}_slab[type=top]"), face.put(u, y + 4, deep + 1, f"{TILE(u, y, a + 1)[1]}_slab[type=bottom]")
        if (u - a) % every == 0 or u == b:
            face.put(u, y - 1, 1, f"{DARK}_stairs[facing={face.inward},half=top]")
            for up in range(1, 4 if roofed else 2):
                face.put(u, y + up, deep, f"stripped_{DARK}_log[axis=y]" if roofed else f"{DARK}_fence")
            if roofed:
                face.put(u, y + 3, 1, f"{DARK}_stairs[facing={face.inward},half=top]", True)
    for u in (a, b):
        for d in range(1, deep):
            face.put(u, y + 1, d, f"{DARK}_fence")


def rafters(p, face, a, b, y, d=1):
    for u in range(a, b + 1, 2):
        face.put(u, y, d, f"{DARK}_stairs[facing={face.inward},half=top]")


def posada():
    p = Piece(41, 42, 41)
    # Quatre corps autour d'un patio : la façade à l'est, deux ailes inégales, le fond plus bas.
    for x in range(6, 32):
        for z in range(6, 35):
            p.set(x, 0, z, "terracotta" if (x + z) % 2 else "bricks")
    # -- la façade -----------------------------------------------------------
    east = Face(p, "east", 31)
    inner = Face(p, "east", 27)
    p.fill(23, 1, 7, 27, 6, 33, STUCCO), p.fill(24, 1, 8, 26, 5, 32, "air")
    ashlar(p, inner, 7, 33, 1, 5, (11, 16, 24, 29), grille=True)
    arcade(p, east, 7, 33, 0, 6, [7, 11, 15, 19, 21, 25, 29, 33])
    for z in (19, 20, 21):
        for y in range(1, 6):
            p.set(31, y, z, "air" if z == 20 else CORAL(31, y, z))
    # le portail, plus large que les arcs
    p.fill(31, 1, 18, 31, 5, 22, "air")
    for z in (17, 23):
        east.wall(z, z, 0, 7, CORAL), east.wall(z, z, 0, 7, CORAL, 1), east.put(z, 8, 1, f"{QUARTZ}_stairs[facing=west]")
    east.put(18, 5, 0, f"{QUARTZ}_stairs[facing=north,half=top]"), east.put(22, 5, 0, f"{QUARTZ}_stairs[facing=south,half=top]")
    p.fill(31, 6, 18, 31, 6, 22, CORAL)
    p.fill(28, 6, 7, 31, 6, 33, "dark_oak_planks")
    for z in range(9, 33, 4):
        lantern(p, 29, 5, z)
    for z in range(8, 33):
        if z % 2:
            p.set(30, 5, z, "dark_oak_stairs[facing=east,half=top]")
    # l'étage au-dessus du portique
    p.fill(23, 7, 7, 31, 12, 33, STUCCO), p.fill(24, 7, 8, 30, 12, 32, "air"), p.fill(24, 6, 8, 30, 6, 32, "dark_oak_planks")
    ashlar(p, east, 7, 33, 7, 12, (10, 14, 18, 22, 26, 30), tall=3, salt=1)
    ashlar(p, Face(p, "north", 7), 23, 31, 7, 12, (27,), tall=3), ashlar(p, Face(p, "south", 33), 23, 31, 7, 12, (27,), tall=3)
    ashlar(p, Face(p, "north", 7), 23, 31, 0, 6, (27,), grille=True), ashlar(p, Face(p, "south", 33), 23, 31, 0, 6, (27,), grille=True)
    # -- l'aile du sud, à un étage, et celle du nord, plus haute -------------
    p.fill(9, 1, 25, 23, 12, 33, STUCCO), p.fill(10, 1, 26, 24, 12, 32, "air"), p.fill(10, 6, 26, 23, 6, 32, "dark_oak_planks")
    south, court_s = Face(p, "south", 33), Face(p, "north", 25)
    ashlar(p, south, 9, 23, 7, 11, (12, 16, 20), wood="warped"), ashlar(p, south, 9, 23, 0, 6, (12, 20), grille=True)
    ashlar(p, court_s, 9, 23, 7, 11, (13, 19))
    p.fill(9, 1, 7, 23, 8, 13, STUCCO), p.fill(10, 1, 8, 24, 8, 12, "air")
    north, court_n = Face(p, "north", 7), Face(p, "south", 13)
    ashlar(p, north, 9, 23, 0, 7, (12, 20), tall=3, wood="dark_oak"), ashlar(p, court_n, 9, 23, 0, 7, (13, 19), tall=3)
    ashlar(p, Face(p, "west", 9), 25, 33, 7, 11, (29,)), ashlar(p, Face(p, "west", 9), 7, 13, 0, 7, (10,), tall=3)
    # le mur du fond et sa porte de service
    for z in range(13, 26):
        for y in range(0, 6):
            p.set(9, y, z, STUCCO(9, y, z))
        p.set(9, 6, z, TILE(9, 6, z)[1] + "_slab[type=bottom]"), p.set(8, 5, z, TILE(8, 5, z)[1] + "_slab[type=bottom]"), p.set(10, 5, z, TILE(10, 5, z)[1] + "_slab[type=bottom]")
    # -- les toits -------------------------------------------------------------
    roofs = Roofs()
    roofs.gable(20, 34, 4, 36, 13, "z", LOW, open_ends=(True, True))
    roofs.gable(6, 26, 23, 36, 12, "x", LOW, open_ends=(True, False))
    roofs.gable(6, 26, 4, 15, 9, "x", LOW, open_ends=(True, False))
    roofs.lay(p, TILE, "dark_oak_planks", CAP, STUCCO)
    for face, a, b, y in ((Face(p, "east", 31), 6, 34, 12), (Face(p, "south", 33), 8, 22, 11), (Face(p, "north", 7), 8, 22, 8)):
        rafters(p, face, a, b, y, 2)
    # les pignons, enduits
    for z, x1, x2, y0 in ((7, 21, 33, 13), (33, 21, 33, 13)):
        for x in range(x1, x2 + 1):
            h = roofs.at(x, z)
            for y in range(y0, math.ceil(h) - 1):
                soft(p, x, y, z, STUCCO)
    for x, z1, z2, y0 in ((9, 24, 35, 12), (9, 5, 14, 8)):
        for z in range(z1, z2 + 1):
            for y in range(y0, math.ceil(roofs.at(x, z)) - 1):
                soft(p, x, y, z, STUCCO)
    # le clocher-mur sur la rue : des volutes, trois cloches
    crown = {0: 26, 1: 26, 2: 25, 3: 23, 4: 19, 5: 17, 6: 16, 7: 15}
    for off in range(-7, 8):
        z, high = 20 + off, crown[abs(off)]
        for x in (31, 32):
            for y in range(12, high + 1):
                p.set(x, y, z, CORAL(x, y, z))
        for x in (31, 32):
            step = abs(off) and crown[abs(off)] < crown[abs(off) - 1]
            p.set(x, high + 1, z, f"{QUARTZ}_stairs[facing={'south' if off < 0 else 'north'}]" if step else f"{QUARTZ}_slab[type=bottom]")
        for y in (13, 18):
            if y < high:
                p.set(33, y, z, f"{QUARTZ}_stairs[facing=west,half=top]")
    for off in (-3, 0, 3):
        base, high = (15, 16) if off else (20, 23)
        for x in (31, 32):
            for y in range(base, high + 1):
                for wide in ((0,) if off else (-1, 0, 1)):
                    p.set(x, y, 20 + off + wide, "air")
            if not off:
                p.set(x, high, 19, f"{QUARTZ}_stairs[facing=north,half=top]"), p.set(x, high, 21, f"{QUARTZ}_stairs[facing=south,half=top]")
        p.set(32, high, 20 + off, "bell[attachment=ceiling,facing=north]")
        p.set(33, base - 1, 20 + off, f"{QUARTZ}_stairs[facing=west,half=top]")
    for z in (13, 16, 24, 27):
        y = crown[abs(z - 20)]
        p.set(32, y + 1, z, "chiseled_quartz_block"), p.set(32, y + 2, z, "lightning_rod[facing=up]")
    pillar(p, 32, 27, 33, 20, "dark_oak_fence")
    for row, wool in enumerate(("red_wool", "yellow_wool", "yellow_wool", "red_wool")):
        for z in range(21, 27):
            if z < 26 or row % 3 == 0:
                p.set(32, 33 - row - (z > 23), z, wool)
    # -- les galeries -----------------------------------------------------------
    balcony(p, Face(p, "east", 31), 8, 16, 7, 2), balcony(p, Face(p, "east", 31), 24, 32, 7, 2)
    p.fill(32, 7, 18, 34, 7, 22, "dark_oak_planks")
    for z in range(18, 23):
        p.set(34, 8, z, "dark_oak_fence")
    for x in (32, 33):
        p.set(x, 8, 18, "dark_oak_fence"), p.set(x, 8, 22, "dark_oak_fence")
    for z in (18, 22):
        p.set(32, 6, z, "dark_oak_stairs[facing=west,half=top]"), p.set(33, 6, z, "dark_oak_stairs[facing=west,half=top]")
    balcony(p, Face(p, "north", 25), 11, 22, 6, 2), balcony(p, Face(p, "west", 23), 15, 23, 6, 2)
    p.set(31, 8, 20, "air"), p.set(31, 9, 20, "air")
    p.door(31, 8, 20, "dark_oak", "west")
    mirador(p)
    patio(p)
    outside(p)
    common_room(p)
    return p


def mirador(p):
    """La tour d'angle : on y guettait les voiles."""
    x1, x2, z1, z2 = 23, 30, 5, 12
    for side, line, a, b in (("west", x1, z1, z2), ("east", x2, z1, z2), ("north", z1, x1, x2), ("south", z2, x1, x2)):
        face = Face(p, side, line)
        for y in range(7, 19):
            for u in range(a, b + 1):
                face.put(u, y, 0, CORAL if u in (a, b) or u in (a + 1, b - 1) and y % 3 else STUCCO)
        for u in range(a, b + 1):
            face.put(u, 13, 1, f"{QUARTZ}_slab[type=top]") if side != "south" else None
            face.put(u, 19, 1, f"{QUARTZ}_stairs[facing={face.inward},half=top]")
            face.put(u, 20, 1, "dark_oak_fence")
            face.put(u, 20, 0, "air")
        face.put(a - 1, 19, 1, f"{QUARTZ}_slab[type=top]"), face.put(b + 1, 19, 1, f"{QUARTZ}_slab[type=top]")
        face.put(a - 1, 20, 1, "dark_oak_fence"), face.put(b + 1, 20, 1, "dark_oak_fence")
        middle = (a + b) // 2
        for u in (middle, middle + 1):
            for y in (15, 16):
                face.put(u, y, 0, GLASS)
            face.put(u, 14, 1, leaf("flowering_azalea")), face.put(u, 14, 2, f"dark_oak_trapdoor[facing={side},open=true,half=bottom]")
            face.put(u, 17, 1, f"{QUARTZ}_stairs[facing={face.inward}]")
        for u in (middle - 1, middle + 2):
            for y in (15, 16):
                face.put(u, y, 1, f"warped_trapdoor[facing={side},open=true,half=bottom]")
        # la loggia ouverte
        for u in (a, middle - 1, middle + 2, b):
            for y in range(20, 24):
                face.put(u, y, 0, CORAL)
        for u in range(a, b + 1):
            face.put(u, 24, 0, CORAL)
            face.put(u, 24, 1, f"dark_oak_stairs[facing={face.inward},half=top]")
        left = OPPOSITE[face.right]
        for u, v in ((a, middle - 1), (middle - 1, middle + 2), (middle + 2, b)):
            if v - u > 2:
                face.put(u + 1, 23, 0, f"{QUARTZ}_stairs[facing={left},half=top]"), face.put(v - 1, 23, 0, f"{QUARTZ}_stairs[facing={face.right},half=top]")
            else:
                face.put(u + 1, 23, 0, CORAL)
    p.fill(x1, 19, z1, x2, 19, z2, "terracotta")
    roofs = Roofs()
    roofs.spire(x1 - 2, x2 + 2, z1 - 2, z2 + 2, 24.5, lambda d: (0, .5, 1.5, 2.5, 4, 5.5)[int(d)])
    roofs.lay(p, TILE, "dark_oak_planks", CAP)
    top = int(roofs.at(26, 8))
    p.set(26, top + 1, 8, "brick_wall")
    p.set(26, top + 2, 8, "dark_oak_fence"), p.set(26, top + 3, 8, "lightning_rod[facing=up]")
    p.fill(26, 23, 8, 26, 23, 8, "chain[axis=y]"), p.set(26, 22, 8, "lantern[hanging=true]")


def patio(p):
    """Un puits, un arbre en fleurs, un escalier vers la galerie."""
    for x, z in disc(16, 19, 2.3):
        p.set(x, 0, z, "polished_diorite"), p.set(x, 1, z, "polished_diorite" if (x - 16) ** 2 + (z - 19) ** 2 > 2 else "water_cauldron[level=3]")
    for x, z in ((16, 19),):
        p.set(x, 1, z, "chiseled_quartz_block"), p.set(x, 2, z, "diorite_wall"), p.set(x, 3, z, "diorite_wall"), p.set(x, 4, z, "lantern")
    for i in range(6):
        p.set(11 + i, 1 + i, 24, "brick_stairs[facing=east]")
        for y in range(1, 1 + i):
            p.set(11 + i, y, 24, STUCCO(11 + i, y, 24))
    for x, z in ((11, 15), (20, 15), (12, 21), (20, 22)):
        p.set(x, 1, z, "terracotta")
        p.set(x, 2, z, leaf("flowering_azalea"))
        if x > 15:
            p.set(x, 3, z, leaf("azalea"))
    p.door(9, 1, 19, "dark_oak", "east")
    p.door(23, 1, 19, "dark_oak", "east"), p.door(27, 1, 20, "dark_oak", "west")
    for x, z in ((12, 16), (12, 22)):
        soft(p, x, 1, z, "barrel[facing=up]")
    for z in range(9, 33, 6):
        lantern(p, 25, 5, z), lantern(p, 27, 12, z)
    for x in (12, 18):
        lantern(p, x, 5, 29), lantern(p, x, 11, 29), lantern(p, x, 7, 10)


def common_room(p):
    """La salle commune, derrière le portique : le comptoir et ses fûts au nord, des tables au sud."""
    p.fill(25, 1, 9, 25, 1, 13, "dark_oak_planks"), p.fill(25, 2, 9, 25, 2, 13, "dark_oak_slab[type=bottom]")
    for z in range(8, 14):
        p.set(24, 1, z, "air"), p.set(24, 2, z, "air")
    for x in (24, 25, 26):
        for y in (1, 2):
            p.set(x, y, 8, "barrel[facing=south]")
    for z in (24, 28):
        p.set(25, 1, z, "dark_oak_fence"), p.set(25, 2, z, "dark_oak_pressure_plate")
        p.set(25, 1, z - 1, "dark_oak_stairs[facing=north]"), p.set(25, 1, z + 1, "dark_oak_stairs[facing=south]")
    for z in (12, 20, 28):
        lantern(p, 25, 5, z)
    p.dweller(24, 1, 11, "tavernier"), p.dweller(26, 1, 26, "vieux-marin")


def outside(p):
    """Le perron, la treille, les bougainvillées, les palmiers."""
    for z in range(17, 24):
        p.set(32, 0, z, CORAL(32, 0, z)), p.set(33, 0, z, "diorite_stairs[facing=west]")
    for z in range(7, 34):
        soft(p, 32, 0, z, "polished_diorite" if z % 3 else "bricks")
    # la treille du sud, sur ses poteaux, chargée de fleurs
    for x in range(12, 21):
        for z in (36, 38):
            p.set(x, 5, z, "stripped_dark_oak_log[axis=x]")
        if x % 2 == 0:
            for z in range(34, 40):
                p.set(x, 6, z, "dark_oak_slab[type=bottom]")
    for x in (12, 20):
        for z in (36, 38):
            pillar(p, x, 0, 4, z, "stripped_dark_oak_log[axis=y]")
    for x in range(12, 21):
        for z in range(34, 40):
            if cloud(x, 6, z, 2, 9) > .45:
                soft(p, x, 6, z, leaf("flowering_azalea" if grain(x, 1, z) > .4 else "azalea"))
                if grain(x, 5, z) > .6:
                    soft(p, x, 5, z, leaf("flowering_azalea"))
    for x, z in ((14, 37), (18, 37)):
        p.set(x, 1, z, "dark_oak_fence"), p.set(x, 2, z, "dark_oak_pressure_plate"), p.set(x - 1, 1, z, "dark_oak_stairs[facing=west]"), p.set(x + 1, 1, z, "dark_oak_stairs[facing=east]")
    for face, a, b, y1, y2, d, salt in ((Face(p, "east", 31), 31, 33, 1, 13, 1, 1), (Face(p, "east", 31), 7, 9, 0, 10, 3, 2),
                                        (Face(p, "north", 7), 9, 15, 1, 8, 1, 3), (Face(p, "west", 9), 27, 33, 2, 11, 1, 4),
                                        (Face(p, "north", 5), 24, 26, 6, 18, 1, 5), (Face(p, "south", 33), 21, 24, 1, 11, 1, 6)):
        ivy(p, face, a, b, y1, y2, d, salt, "flowering_azalea" if salt % 2 else "oak", .3)
    for x, y, z in ((33, 1, 9), (33, 1, 10), (34, 1, 9), (33, 2, 9), (33, 1, 31), (34, 1, 32)):
        p.set(x, y, z, "barrel[facing=up]" if x == 33 else "barrel[facing=east]")
    yard(p, 3, blend(("cobblestone", 3), ("gravel", 2), ("coarse_dirt", 2), ("dirt_path", 2)), 6)
    palm(p, 35, 1, 36, 10, (1, 1), 1), palm(p, 36, 1, 6, 11, (2, 0), 2), palm(p, 4, 1, 20, 15, (-1, 1), 3)
