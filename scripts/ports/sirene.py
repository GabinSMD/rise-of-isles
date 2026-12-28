"""La Sirène Noyée, taverne de Port-Braise : une salle, une aile en encorbellement sur la rue, une tour de guet,
et le mât du navire dont elle est faite."""
import math

from .maitre import *


def STONE(x, y, z):
    """Sombre et moussue au pied, plus claire en montant."""
    n = cloud(x, y, z, 2.5, 11) + .25 * grain(x, y, z, 12) - y * .035
    return ("cobbled_deepslate" if n > .78 else "mossy_cobblestone" if n > .62 else "cobblestone" if n > .4
            else "andesite" if n > .22 else "stone_bricks")


def DAUB(x, y, z):
    n = cloud(x, y, z, 2.2, 21) + .2 * grain(x, y, z, 22)
    return "smooth_sandstone" if n < .62 else "mushroom_stem" if n < .84 else "packed_mud"


def SLATE(x, y, z):
    n = cloud(x, y, z, 3, 31) + .3 * grain(x, y, z, 32) - .012 * y
    return (("blackstone", "blackstone") if n > .8 else ("cobbled_deepslate", "cobbled_deepslate") if n > .55
            else ("deepslate_tiles", "deepslate_tile"))


def RIM(x, y, z):
    return ("spruce_planks", "spruce") if grain(x, y, z, 41) > .2 else ("stripped_spruce_wood", "spruce")


OAK, SPRUCE, BARE = "dark_oak_log", "spruce_log", "stripped_spruce_log"
GLASS = "brown_stained_glass_pane"


def rubble(p, face, a, b, y1, y2, every=4):
    """Un soubassement de pierre à contreforts : le mur a de l'épaisseur et de l'ombre."""
    face.wall(a, b, y1, y2, STONE)
    n = 0
    for u in range(a, b + 1):
        if (u - a) % every == 0 or u == b:
            face.wall(u, u, y1, y2 - 2, STONE, 1)
            face.put(u, y2 - 1, 1, f"cobblestone_stairs[facing={face.inward},half=bottom]")
            face.put(u, y1, 2, f"cobblestone_stairs[facing={face.inward},half=bottom]")
            n += 1
        else:
            face.put(u, y1, 1, f"mossy_cobblestone_stairs[facing={face.inward},half=bottom]", True)


def timber(p, face, a, b, y1, y2, every=4, blooms=True, salt=0, posts=None):
    """Un pan de bois : l'enduit en retrait, la charpente devant, une fenêtre dans chaque travée."""
    face.wall(a, b, y1, y2, DAUB)
    posts = posts or list(range(a - 1, b + 1, every)) + [b + 1]
    if len(posts) > 2 and posts[-1] - posts[-2] < 3:
        posts.pop(-2)
    for u in posts:
        face.post(u, y1, y2, f"{OAK}[axis=y]")
    face.beam(a - 1, b + 1, y1 - 1, SPRUCE)
    face.beam(a - 1, b + 1, y2 + 1, SPRUCE)
    for n, (left, right) in enumerate(zip(posts, posts[1:])):
        gap = right - left - 1
        if gap < 2:
            continue
        face.braces(left + 1, right - 1, y2, "dark_oak")
        middle = (left + right) // 2
        wide = gap >= 5
        first, last = (middle - 1, middle + 1) if wide else (middle, middle + (gap % 2 == 0))
        if (n + salt) % 4 == 3 and not wide:
            for i in range(y2 - y1 + 1):          # une travée pleine, en croix
                face.put(left + 1 + i % gap, y1 + i, 1, f"{BARE}[axis={face.axis}]", True)
            continue
        face.window(first, last, y1 + 1, y2 - 1 if y2 - y1 > 2 else y2, GLASS, shutter="spruce" if gap >= 3 else None,
                    sill="spruce", bloom=(leaf("flowering_azalea") if grain(n, y1, salt) > .45 else None) if blooms else None)


def tavern():
    p = Piece(39, 54, 41)
    # -- le rez-de-chaussée ------------------------------------------------
    hall, wing = (9, 21, 7, 31), (18, 27, 9, 19)
    for x1, x2, z1, z2 in (hall, wing):
        p.fill(x1, 0, z1, x2, 0, z2, lambda x, y, z: "spruce_planks" if (x + z // 3) % 5 else "dark_oak_planks")
    for x1, x2, z1, z2 in (hall, wing):
        rubble(p, Face(p, "north", z1), x1, x2, 0, 5)
        rubble(p, Face(p, "south", z2), x1, x2, 0, 5)
        rubble(p, Face(p, "west", x1), z1, z2, 0, 5)
        rubble(p, Face(p, "east", x2), z1, z2, 0, 5)
    p.fill(19, 1, 10, 26, 5, 18, "air"), p.fill(10, 1, 8, 20, 5, 30, "air")
    # -- les étages, chacun une case plus large ----------------------------
    p.fill(8, 6, 6, 22, 6, 32, "spruce_planks"), p.fill(18, 6, 8, 29, 6, 20, "spruce_planks")
    timber(p, Face(p, "west", 8), 6, 32, 7, 10, salt=1)
    timber(p, Face(p, "north", 6), 8, 22, 7, 10, salt=2)
    timber(p, Face(p, "south", 32), 8, 22, 7, 10, salt=3)
    timber(p, Face(p, "east", 22), 6, 32, 7, 10)
    p.fill(9, 7, 7, 21, 10, 31, "air")
    timber(p, Face(p, "north", 8), 21, 28, 7, 10)
    timber(p, Face(p, "south", 20), 21, 28, 7, 10)
    timber(p, Face(p, "east", 28), 8, 20, 7, 10, posts=[7, 11, 17, 21])
    p.fill(12, 7, 9, 27, 10, 19, "air")
    p.fill(8, 11, 6, 22, 11, 32, "spruce_planks"), p.fill(12, 11, 7, 30, 11, 21, "spruce_planks")
    timber(p, Face(p, "north", 7), 12, 29, 12, 15, salt=1)
    timber(p, Face(p, "south", 21), 12, 29, 12, 15, salt=1)
    timber(p, Face(p, "east", 29), 7, 21, 12, 15, posts=[6, 10, 18, 22])
    timber(p, Face(p, "west", 12), 7, 21, 12, 15, blooms=False)
    p.fill(13, 12, 8, 28, 15, 20, "air")
    # -- les consoles sous chaque avancée ----------------------------------
    for side, line, spots, y in (("east", 27, (9, 12, 16, 19), 5), ("north", 9, (22, 25, 27), 5), ("south", 19, (22, 25, 27), 5),
                                 ("west", 9, range(7, 32, 4), 5), ("north", 7, range(9, 22, 4), 5), ("east", 21, range(22, 32, 3), 5),
                                 ("south", 31, range(9, 22, 4), 5), ("east", 28, (8, 11, 17, 20), 10)):
        face = Face(p, side, line)
        for u in spots:
            face.bracket(u, y, "dark_oak", 1), face.bracket(u, y, "dark_oak", 2)
            face.put(u, y - 1, 1, f"dark_oak_stairs[facing={face.inward},half=top]")
    # -- les combles --------------------------------------------------------
    roofs = Roofs()
    roofs.gable(4, 26, 2, 36, 12, "z", bell(2, 4), sag=1.5, kick=1.5)
    roofs.gable(10, 33, 4, 24, 16, "x", bell(2, 3), sag=1, kick=1.5)
    # deux lucarnes sur la rue, une sur la cour
    for z in (25, 31):
        roofs.gable(14, 25, z - 2, z + 2, 17.5, "x", bell(1.5, 1), open_ends=(False, True))
    roofs.gable(5, 14, 16, 20, 17.5, "x", bell(1.5, 1), open_ends=(True, False))
    roofs.lay(p, SLATE, "spruce_planks", RIM, DAUB)
    # les pignons
    for z in range(5, 24):
        h = roofs.at(29, z)
        for y in range(16, math.ceil(h) - 1):
            timbered = (z - 14) % 4 == 0 or y == 21
            soft(p, 29, y, z, DAUB)
            if timbered and y < h - 1:
                p.set(30, y, z, f"{BARE}[axis={'z' if y == 21 else 'y'}]")
    for z, face_z in ((6, "north"), (32, "south")):
        for x in range(6, 25):
            h = roofs.at(x, z)
            for y in range(12, math.ceil(h) - 1):
                soft(p, x, y, z, DAUB)
                if (x - 15) % 4 == 0 or y == 17:
                    Face(p, face_z, z).put(x, y, 1, f"{BARE}[axis={'x' if y == 17 else 'y'}]", True)
        Face(p, face_z, z).window(14, 16, 14, 15, GLASS, "spruce", "spruce")
    for z in (11, 14, 17):
        for y in range(20, math.ceil(roofs.at(10, z)) - 2):
            soft(p, 9, y, z, f"{BARE}[axis=y]")
    Face(p, "west", 10).beam(9, 19, 22, BARE), Face(p, "west", 10).window(12, 13, 23, 24, GLASS), Face(p, "west", 10).window(15, 16, 23, 24, GLASS)
    # la grande baie du pignon, comme la poupe d'un galion
    Face(p, "east", 29).bay(11, 17, 17, 20, "yellow_stained_glass_pane", "dark_oak")
    Face(p, "east", 28).bay(12, 16, 8, 9, GLASS, "dark_oak")
    for z in (25, 31):
        for dz in (-1, 0, 1):
            for y in (17, 18):
                p.set(24, y, z + dz, DAUB(24, y, z) if dz else GLASS)
        p.set(24, 19, z, DAUB(24, 19, z))
        p.set(25, 16, z, "spruce_stairs[facing=west,half=top]")
    for dz in (-1, 0, 1):
        for y in (17, 18):
            p.set(6, y, 18 + dz, DAUB(6, y, 18) if dz else GLASS)
    p.set(6, 19, 18, DAUB(6, 19, 18))
    # les épis de faîtage
    for x, z in ((33, 14), (15, 2), (15, 36)):
        h = int(roofs.at(x, z))
        p.set(x, h + 1, z, "dark_oak_fence"), p.set(x, h + 2, z, "lightning_rod[facing=up]")
    tower(p)
    stack(p)
    mast(p)
    street(p)
    inside(p)
    return p


def tower(p):
    """La tour de guet, à l'angle : pierre en bas, bois en haut, une flèche d'ardoise de travers."""
    x1, x2, z1, z2 = 20, 26, 29, 35
    p.fill(x1 - 1, 7, z1 - 1, x2 + 1, 40, z2 + 1, "air")
    for side, line, a, b in (("west", x1, z1, z2), ("east", x2, z1, z2), ("north", z1, x1, x2), ("south", z2, x1, x2)):
        face = Face(p, side, line)
        face.wall(a, b, 0, 17, STONE)
        for u in (a, b):
            face.wall(u, u, 0, 9, STONE, 1), face.put(u, 10, 1, f"cobblestone_stairs[facing={face.inward}]")
        for u in range(a, b + 1):
            face.put(u, 0, 1, STONE), face.put(u, 1, 1, f"mossy_cobblestone_stairs[facing={face.inward}]", True)
        middle = (a + b) // 2
        for y in (5, 12):
            face.put(middle, y, 0, GLASS), face.put(middle, y + 1, 0, GLASS)
            face.put(middle, y - 1, 1, f"stone_brick_stairs[facing={face.inward},half=top]")
            face.put(middle, y + 2, 1, f"stone_brick_stairs[facing={face.inward}]")
        for u in range(a, b + 1, 2):
            face.bracket(u, 17, "dark_oak"), face.put(u, 16, 1, f"stone_brick_stairs[facing={face.inward},half=top]")
        out = Face(p, side, line + (1 if side in ("east", "south") else -1))
        p_floor = 18
        out.beam(a - 1, b + 1, p_floor, OAK, 0)
        out.wall(a - 1, b + 1, 19, 22, DAUB)
        for u in (a - 2, middle - 2, middle + 2, b + 2):
            out.post(u, 18, 23, f"{OAK}[axis=y]")
        out.beam(a - 2, b + 2, 18, SPRUCE), out.beam(a - 2, b + 2, 23, SPRUCE)
        out.window(middle - 1, middle + 1, 20, 22, GLASS, None, "spruce", leaf("flowering_azalea"))
    p.fill(x1, 18, z1, x2, 18, z2, "spruce_planks")
    roofs = Roofs()
    roofs.spire(x1 - 4, x2 + 4, z1 - 4, z2 + 4, 23, lambda d: (0, .5, 1.5, 3.5, 6, 9, 12.5, 17)[int(d)])
    roofs.lay(p, SLATE, "spruce_planks", RIM)
    cx, cz = (x1 + x2) // 2, (z1 + z2) // 2
    pillar(p, cx, 40, 41, cz, "dark_oak_fence"), p.set(cx, 42, cz, "lightning_rod[facing=up]")
    for x, z in ((x1 - 3, z2 + 3), (x2 + 3, z2 + 3), (x2 + 3, z1 - 3)):
        lantern(p, x, 22, z, 1)


def stack(p):
    """La grande cheminée, au flanc nord, plus large au pied."""
    for y in range(0, 33):
        r = 3 if y < 5 else 2 if y < 13 else 1
        for x in range(13 - r, 13 + r + 1):
            for z in range(3 if y < 13 else 4, 6 if y < 13 else 7):
                paint(p, x, y, z, STONE)
        if y in (5, 13):
            for x in range(13 - r - 1, 13 + r + 2):
                p.set(x, y, 3, "cobblestone_stairs[facing=south]")
    for x in range(11, 16):
        for z in range(3, 8):
            if x in (11, 15) or z in (3, 7):
                face = "east" if x == 11 else "west" if x == 15 else "south" if z == 3 else "north"
                p.set(x, 31, z, f"stone_brick_stairs[facing={face},half=top]")
    p.set(13, 33, 5, "campfire[lit=true,facing=south]")
    for x, z in ((12, 4), (14, 4), (12, 6), (14, 6)):
        p.set(x, 33, z, "cobblestone_wall")
    for x, z in ((12, 5), (14, 5), (13, 4), (13, 6)):
        p.set(x, 33, z, "cobblestone_slab[type=bottom]")


def mast(p):
    """Le mât du navire traverse le toit : hune, vergue, voile en lambeaux et pavillon noir."""
    x, z = 15, 24
    pillar(p, x, 6, 47, z, f"{BARE}[axis=y]")
    for a, b in disc(0, 0, 2.3):
        p.set(x + a, 38, z + b, "spruce_planks" if abs(a) + abs(b) < 3 else "spruce_slab[type=top]")
    for a, b in ring(0, 0, 2.9):
        if abs(a) + abs(b) > 1:
            soft(p, x + a, 39, z + b, "spruce_fence")
    for dx, dz in FACES.values():
        p.set(x + dx, 37, z + dz, f"spruce_stairs[facing={ {(1, 0): 'west', (-1, 0): 'east', (0, 1): 'north', (0, -1): 'south'}[dx, dz]},half=top]")
    for off in range(-8, 9):
        p.set(x + 1, 43 + round(off * .12), z + off, f"{BARE}[axis=z]")
        hang = 1 + int(5 * cloud(off + 20, 1, 1, 2.4, 5) * (1 - abs(off) / 12))
        for i in range(1, hang + 1):
            if grain(off, i, 0, 6) > .12:
                p.set(x + 1, 43 + round(off * .12) - i, z + off, "white_wool" if cloud(off + 9, i, 0, 2, 8) > .42 else "light_gray_wool")
    # les haubans, jusqu'au bord du toit
    for sign in (-1, 1):
        for i in range(0, 12):
            y, at = 37 - i, z + sign * (3 + i * 2 // 3)
            soft(p, x, y, at, "spruce_fence")
    for row, line in enumerate(("bbbbbbb", "bbwwwbb", "bwbwbwb", "bbwwwbb", "bwbbbwb", "bbwwwbb", "bbbbb.b")):
        for col, dot in enumerate(line):
            if dot != ".":
                p.set(x, 53 - row, z + 1 + col, "black_wool" if dot == "b" else "white_wool")
    pillar(p, x, 47, 53, z, "dark_oak_fence")


def street(p):
    """L'entrée, l'appentis de la terrasse, les rochers, le lierre et les palmiers."""
    front = Face(p, "east", 27)
    # Le porche : un arc de pierre, la porte au fond.
    for z in range(12, 17):
        for y in range(1, 5):
            for d in (0, 1, 2):
                front.put(z, y, d, "air")
    for z in (12, 16):
        front.wall(z, z, 0, 4, STONE, 1), front.wall(z, z, 0, 4, STONE, 0)
        front.put(z, 1, 2, "stone_brick_stairs[facing=west]"), front.put(z, 4, 2, "stone_brick_stairs[facing=west,half=top]")
    front.put(13, 4, 1, "stone_brick_stairs[facing=north,half=top]"), front.put(15, 4, 1, "stone_brick_stairs[facing=south,half=top]")
    for z in range(13, 16):
        front.put(z, 5, 1, "chiseled_stone_bricks" if z == 14 else "stone_bricks")
        front.wall(z, z, 1, 4, "dark_oak_planks", 0)
        p.set(28, 0, z, "stone_bricks"), p.set(29, 0, z, "cobblestone"), p.set(30, 0, z, "stone_brick_stairs[facing=west]")
    p.door(27, 1, 14, "dark_oak", "west")
    front.put(13, 2, 0, GLASS), front.put(15, 2, 0, GLASS), front.put(13, 3, 0, GLASS), front.put(15, 3, 0, GLASS)
    lantern(p, 30, 5, 11), lantern(p, 30, 5, 17)
    for z in (9, 10, 18, 19):
        front.put(z, 2, 0, GLASS), front.put(z, 3, 0, GLASS)
    # L'enseigne au bout de sa potence.
    p.set(31, 9, 20, "dark_oak_fence"), p.set(32, 9, 20, "dark_oak_fence"), p.set(33, 9, 20, "dark_oak_fence")
    for x in (32, 33):
        p.set(x, 7, 20, "spruce_planks"), p.set(x, 6, 20, "dark_oak_slab[type=top]")
        p.set(x, 8, 20, "chain[axis=y]")
    # L'appentis, ses poteaux, ses tables.
    for z in range(21, 29):
        for x in range(22, 31):
            p.set(x, 0, z, "spruce_planks" if grain(x, 0, z, 3) > .25 else "stripped_spruce_wood")
        for i, x in enumerate(range(23, 32)):
            h = 7.5 - i * .5
            y = int(h)
            tone = "spruce" if cloud(x, 1, z, 2, 3) > .4 else "dark_oak"
            if x < 23 or p.cells.get((x, y, z), ("minecraft:air",))[0] == "minecraft:air":
                p.set(x, y, z, f"{tone}_slab[type={'top' if h % 1 else 'bottom'}]")
    for z in (21, 24, 28):
        pillar(p, 30, 0, 3, z, f"{OAK}[axis=y]")
        p.set(29, 3, z, "dark_oak_stairs[facing=east,half=top]")
    for z in range(21, 29):
        soft(p, 30, 1, z, "spruce_fence" if z not in (22, 23) else "air")
    lantern(p, 27, 4, 24, 0), lantern(p, 27, 4, 27, 0)
    for z in (26, 22):
        p.set(26, 1, z, "spruce_fence"), p.set(26, 2, z, "spruce_pressure_plate")
        p.set(25, 1, z, "spruce_stairs[facing=west]"), p.set(27, 1, z, "spruce_stairs[facing=east]")
    p.set(29, 1, 27, "barrel[facing=up]"), p.set(29, 1, 26, "barrel[facing=west]"), p.set(29, 2, 27, "barrel[facing=north]")
    p.set(28, 1, 27, "barrel[facing=up]")
    # Des futs contre le mur du nord.
    for x, y, z in ((23, 1, 6), (24, 1, 6), (25, 1, 6), (24, 2, 6), (26, 1, 7), (29, 1, 9), (29, 1, 19), (30, 1, 19)):
        soft(p, x, y, z, "barrel[facing=north]" if y == 1 and x < 26 else "barrel[facing=up]")
    rock = lambda x, y, z: ("mossy_cobblestone" if cloud(x, y, z, 2, 3) > .6 else "stone" if cloud(x, y, z, 2, 4) > .42 else "andesite")
    crag(p, 28.5, 36.5, 6, 4.4, 5.5, rock, 2), crag(p, 5, 34, 5, 6, 5, rock, 5), crag(p, 5, 4, 4.6, 4, 3.5, rock, 8)
    crag(p, 34, 5, 3.6, 3.4, 2.6, rock, 9)
    palm(p, 34, 2, 5, 13, (0, -2)), palm(p, 5, 4, 34, 16, (-2, 1), 1), palm(p, 31, 4, 37, 9, (3, 0), 2)
    yard(p, 3, blend(("coarse_dirt", 3), ("dirt_path", 3), ("gravel", 2), ("rooted_dirt", 1)), 4)
    # Le lierre.
    ivy(p, Face(p, "south", 20), 23, 29, 6, 16, 2, 1), ivy(p, Face(p, "north", 8), 23, 29, 3, 11, 2, 2)
    ivy(p, Face(p, "south", 35), 20, 27, 6, 15, 1, 3, "azalea", .25), ivy(p, Face(p, "east", 26), 32, 36, 2, 12, 1, 4)
    ivy(p, Face(p, "west", 8), 8, 14, 1, 11, 2, 5), ivy(p, Face(p, "west", 8), 26, 32, 3, 11, 2, 6)
    ivy(p, Face(p, "north", 3), 10, 14, 1, 12, 1, 7)


def inside(p):
    """Une grande salle, un comptoir, l'âtre et les chambres."""
    for z in range(10, 30, 5):
        p.fill(10, 5, z, 20, 5, z, "stripped_dark_oak_log[axis=x]")
        lantern(p, 15, 4, z)
        p.set(15, 9, z, "spruce_fence"), p.set(15, 10, z, "spruce_fence"), p.set(15, 8, z, "lantern[hanging=true]")
    for x in (21, 25):
        lantern(p, x, 5, 14), lantern(p, x, 10, 14), lantern(p, x, 15, 14)
    p.fill(17, 1, 23, 17, 1, 29, "dark_oak_planks"), p.fill(17, 2, 23, 17, 2, 29, "spruce_slab[type=bottom]")
    for z in range(23, 30):
        p.set(20, 1, z, "barrel[facing=west]"), p.set(20, 2, z, "barrel[facing=west]" if z % 2 else "bookshelf")
    p.fill(12, 1, 7, 14, 3, 7, "air"), p.set(13, 1, 6, "campfire[lit=true,facing=south]"), p.set(13, 2, 6, "air")
    for x, z in ((12, 13), (12, 18), (12, 23), (18, 16), (12, 28)):
        p.set(x, 1, z, "spruce_fence"), p.set(x, 2, z, "spruce_pressure_plate")
        p.set(x - 1, 1, z, "spruce_stairs[facing=west]"), p.set(x + 1, 1, z, "spruce_stairs[facing=east]")
    p.dweller(19, 1, 26, "tavernier"), p.dweller(14, 1, 15, "matelot")


if __name__ == "__main__":
    tavern().save("taverne_braise")
