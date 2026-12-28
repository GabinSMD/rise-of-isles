"""Port-Braise : un repaire de pirates, de bois sombre, de torchis et d'épaves. Des étages qui avancent
sur la rue, des toits pentus qui ploient, et au bout de la pointe un nid fait de navires empilés."""
from .etabli import *

STONE = blend(("cobblestone", 5), ("mossy_cobblestone", 2), ("stone", 2), ("andesite", 2), ("tuff", 1))
DAUB = blend(("smooth_sandstone", 6), ("mushroom_stem", 5), ("birch_planks", 1), salt=3)
PLANKS = blend(("spruce_planks", 6), ("dark_oak_planks", 1), ("stripped_spruce_wood", 1), salt=2)
WOOD = blend(("spruce", 4), ("dark_oak", 1), salt=4)
TILES = blend(("dark_oak", 9), ("spruce", 1), salt=1)
RAFTERS = blend(("dark_oak_planks", 9), ("spruce_planks", 1), salt=1)
PANE = "brown_stained_glass_pane"
LOG = "dark_oak_log"


def shutters(p, x, y, z, side, wood="spruce"):
    """Un carreau épais et ses volets, dont un pend parfois de travers."""
    dx, dz = FACES[side]
    p.set(x, y, z, PANE)
    for off in (-1, 1):
        sx, sz = (x + dx, z + off) if dx else (x + off, z + dz)
        if not has(p, sx, y, sz) and grain(sx, y, sz, 9) > .12:
            p.set(sx, y, sz, f"{wood}_trapdoor[facing={side},half=bottom,open=true]")


def ground_floor(p, x1, x2, z1, z2, high):
    """Un rez-de-chaussée de moellons, à pied élargi, aux angles de gros bois."""
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            paint(p, x, 0, z, STONE if x in (x1, x2) or z in (z1, z2) else PLANKS)
    for x, z, side in edge(x1, x2, z1, z2):
        corner = x in (x1, x2) and z in (z1, z2)
        for y in range(1, high + 1):
            paint(p, x, y, z, f"{LOG}[axis=y]" if corner else STONE)
    # Le pied du mur s'empâte par endroits.
    for x, z, side in edge(x1 - 1, x2 + 1, z1 - 1, z2 + 1):
        if grain(x, 0, z, 7) < .45 and side != "east":
            p.set(x, 0, z, STONE(x, 0, z))
            p.set(x, 1, z, f"{'mossy_' if grain(x, 1, z) < .4 else ''}cobblestone_stairs[facing={OPPOSITE[side]}]")


def upper_floor(p, x1, x2, z1, z2, y, high=3, step=3):
    """
    Un étage en encorbellement. Le torchis est en x1..x2, z1..z2 ; la charpente avance d'une case devant lui.
    """
    a, b, c, d = x1 - 1, x2 + 1, z1 - 1, z2 + 1
    for x in range(a, b + 1):
        for z in range(c, d + 1):
            paint(p, x, y, z, PLANKS)
    for x, z, side in edge(a, b, c, d):
        along = "z" if side in ("east", "west") and z not in (c, d) else "x"
        for level in (y, y + high + 1):
            p.set(x, level, z, f"{LOG}[axis={along}]")
        corner = x in (a, b) and z in (c, d)
        span, at = (d - c, z - c) if side in ("east", "west") else (b - a, x - a)
        post = corner or (at % step == 0 and span - at >= step)
        dx, dz = FACES[side]
        if post:
            pillar(p, x, y + 1, y + high, z, f"{LOG}[axis=y]" if corner else "stripped_dark_oak_log[axis=y]")
            # La console, sous le porte-à-faux.
            if not corner:
                soft(p, x, y - 1, z, f"dark_oak_stairs[facing={OPPOSITE[side]},half=top]")
    for x, z, side in edge(a, b, c, d):
        # Des aisseliers aux angles.
        for dx, dz, face in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
            if not has(p, x, y + high, z) and a <= x - dx <= b and c <= z - dz <= d \
                    and x - dx in (a, b) and z - dz in (c, d) and has(p, x - dx, y + high, z - dz):
                p.set(x, y + high, z, f"dark_oak_stairs[facing={face},half=top]")
    for x, z, _ in edge(x1, x2, z1, z2):
        for level in range(y + 1, y + high + 1):
            paint(p, x, level, z, DAUB)
    p.fill(x1 + 1, y + 1, z1 + 1, x2 - 1, y + high, z2 - 1, "air")


def openings(p, x1, x2, z1, z2, y, sides="east west north south", step=3):
    """Les fenêtres d'un étage, entre ses poteaux, et une jardinière de temps en temps."""
    for side in sides.split():
        dx, dz = FACES[side]
        for at in range(z1 + 1, z2, step) if dx else range(x1 + 1, x2, step):
            x, z = ((x2 if dx > 0 else x1), at) if dx else (at, (z2 if dz > 0 else z1))
            if has(p, x + dx, y + 1, z + dz) or grain(x, y, z, 11) < .15:
                continue
            shutters(p, x, y + 1, z, side)
            if grain(x, y, z, 12) < .4:
                p.set(x + dx, y, z + dz, f"spruce_trapdoor[facing={side},half=top,open=false]")
                soft(p, x + dx, y + 1, z + dz, "potted_fern" if grain(x, y, z, 13) < .5 else "potted_dead_bush")


def house(depth, width, floors, role, bed, along="x", stack=True, balcony=False, net=False):
    """Une maison de Port-Braise : chaque étage déborde un peu plus que celui du dessous."""
    p = Piece(depth, 48, width)
    x1, x2, z1, z2 = 3, depth - 4, 3, width - 4
    mid = (z1 + z2) // 2
    ground_floor(p, x1, x2, z1, z2, 3)
    top = 4
    for k in range(1, floors):
        out = k - 1
        upper_floor(p, x1 - out, x2 + out, z1 - out, z2 + out, top)
        openings(p, x1 - out, x2 + out, z1 - out, z2 + out, top + 1)
        top += 4
    if floors == 1:
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                paint(p, x, 4, z, PLANKS)
        for x, z, side in edge(x1, x2, z1, z2):
            p.set(x, 4, z, f"{LOG}[axis={'z' if side in ('east', 'west') else 'x'}]")
    out = floors
    ridge = roof(p, x1 - out, x2 + out, z1 - out, z2 + out, top + 1, TILES, RAFTERS, along, 1.5, 1, DAUB)
    # Une lucarne ronde et un madrier de levage dans le pignon.
    if along == "x" and floors > 1:
        front = x2 + out - 1
        p.set(front, top + 3, mid, PANE)
        p.fill(front, top + 6, mid, front + 1, top + 6, mid, "stripped_spruce_log[axis=x]")
        lantern(p, front + 1, top + 5, mid, 1)
    # La porte, sous sa lanterne.
    p.door(x2, 1, mid, "spruce", "west")
    p.set(x2 + 1, 0, mid, "spruce_planks")
    for off in (-1, 1):
        p.set(x2, 1, mid + off, f"stripped_{LOG}[axis=y]")
        p.set(x2, 2, mid + off, f"stripped_{LOG}[axis=y]")
    p.set(x2, 3, mid, f"stripped_{LOG}[axis=z]")
    if floors > 1:
        lantern(p, x2 + 1, 3, mid + 1)
    else:
        p.set(x2 + 1, 3, mid + 1, "spruce_fence")
        lantern(p, x2 + 1, 2, mid + 1)
    for z, side in ((z1, "north"), (z2, "south")):
        shutters(p, (x1 + x2) // 2, 2, z, side)
    if balcony:
        # Une galerie de planches sur la rue, à l'étage.
        x = x2 + 2
        for z in range(z1 - 1, z2 + 2):
            p.set(x, 4, z, f"{WOOD(x, 4, z)}_slab[type=top]")
            p.set(x, 5, z, "dark_oak_fence")
        for z in (z1 - 1, z2 + 1):
            pillar(p, x, 1, 3, z, "dark_oak_fence")
        p.door(x2, 5, mid, "spruce", "west")
        p.set(x2 + 1, 6, mid, "air")
        p.set(x2 + 1, 5, mid, "air")
    if net:
        for z in range(z1, z2):
            if grain(0, 0, z, 21) < .8:
                p.set(x1 - 1, 3, z, "cobweb")
    if stack:
        chimney(p, x1 + 1, z1 + 1, 1, ridge + 1)
        p.set(x1 + 2, 1, z1 + 1, "furnace[facing=south]")
    # Dedans : le lit en bas pour que l'habitant l'atteigne.
    p.bed(x1 + 2, 1, z2 - 1, bed, "west")
    p.set(x2 - 1, 1, z1 + 1, "barrel[facing=up]")
    p.set(x2 - 1, 2, z1 + 1, "brown_candle[candles=3,lit=true]")
    p.set(x2 - 1, 1, z2 - 1, "crafting_table")
    lantern(p, (x1 + x2) // 2, 3, mid)
    if floors > 1:
        for y in range(1, 5):
            p.set(x1 + 1, y, mid, "ladder[facing=east]")
        p.set(x2 - 2, 5, z2 - 1, "chest[facing=north]")
        lantern(p, (x1 + x2) // 2, 7, mid)
    crates(p, [(x2 + 1, 1, z1), (x2 + 1, 1, z1 + 1), (x2 + 1, 2, z1), (x1, 1, z2 + 1)])
    p.dweller(x2 - 1, 1, mid, role)
    return p


def tavern():
    """« La Sirène Noyée » : trois étages bâtis autour d'un grand mât, avec hune, pavillon et galeries."""
    p = Piece(23, 60, 25)
    x1, x2, z1, z2 = 3, 15, 4, 20
    ground_floor(p, x1, x2, z1, z2, 4)
    upper_floor(p, x1, x2, z1, z2, 5)
    openings(p, x1, x2, z1, z2, 6)
    upper_floor(p, x1 - 1, x2 + 1, z1 - 1, z2 + 1, 9)
    openings(p, x1 - 1, x2 + 1, z1 - 1, z2 + 1, 10)
    roof(p, 0, 18, 1, 23, 14, TILES, RAFTERS, "z", 1, 1, DAUB)
    # Un grand pignon sur la rue.
    roof(p, 9, 19, 6, 18, 14, TILES, RAFTERS, "x", 1.5, 0, DAUB)
    p.fill(17, 14, 9, 17, 16, 15, lambda x, y, z: DAUB(x, y, z))
    for z in (10, 12, 14):
        p.fill(18, 14, z, 18, 16, z, PANE)
    p.set(18, 19, 12, PANE)
    p.set(18, 20, 12, PANE)
    # Le mât traverse la salle, les étages et le toit.
    mast = 38
    pillar(p, 8, 1, mast, 12, "stripped_spruce_log[axis=y]")
    for x, z in disc(8, 12, 2.3):
        if (x, z) != (8, 12):
            p.set(x, mast - 8, z, "dark_oak_slab[type=top]")
    for x, z in ring(8, 12, 2.3):
        p.set(x, mast - 7, z, "dark_oak_fence")
    for z in range(5, 20):
        if z != 12:
            p.set(8, mast - 12, z, "stripped_dark_oak_log[axis=z]")
            if abs(z - 12) < 6:
                p.set(8, mast - 13, z, "white_wool" if grain(1, 2, z) > .3 else "light_gray_wool")
    for y in range(mast + 1, mast + 4):
        p.set(8, y, 12, "dark_oak_fence")
    jolly(p, 8, mast + 3, 13)
    # La galerie, couverte par une vieille voile et des bardeaux.
    p.fill(16, 0, 2, 19, 0, 22, PLANKS)
    for z in (2, 7, 17, 22):
        pillar(p, 19, 1, 4, z, f"{LOG}[axis=y]")
    for z in range(2, 23):
        p.set(19, 5, z, f"{WOOD(19, 5, z)}_slab[type=top]")
        p.set(18, 5, z, f"{WOOD(18, 5, z)}_slab[type=top]")
        p.set(17, 5, z, f"{WOOD(17, 5, z)}_slab[type=top]")
        p.set(19, 6, z, "dark_oak_fence")
    for x in (17, 18):
        for z in (2, 22):
            p.set(x, 6, z, "dark_oak_fence")
    for z in (4, 9, 15, 20):
        lantern(p, 18, 4, z, 1)
    # L'enseigne : une sirène de bois, une lanterne rouge de chaque côté.
    p.door(x2, 1, 12, "dark_oak", "west", "left")
    p.door(x2, 1, 11, "dark_oak", "west", "right")
    p.fill(x2, 3, 11, x2, 3, 12, f"stripped_{LOG}[axis=z]")
    for z in (10, 13):
        pillar(p, x2, 1, 4, z, f"{LOG}[axis=y]")
        p.set(16, 3, z, "red_wall_banner[facing=east]")
    p.door(x2, 6, 12, "dark_oak", "west")
    p.set(16, 6, 12, "air"), p.set(16, 7, 12, "air")
    for z in (6, 7, 16, 17):
        p.set(x2, 2, z, PANE), p.set(x2, 3, z, PANE)
    for x in (6, 11):
        shutters(p, x, 2, z1, "north")
        shutters(p, x, 2, z2, "south")
    crates(p, [(17, 1, 3), (16, 1, 3), (16, 2, 3), (16, 1, 21), (17, 1, 21), (16, 1, 20)])
    # Le comptoir : la poupe d'une chaloupe, ses fûts derrière.
    for z in range(7, 17):
        p.set(6, 1, z, "dark_oak_stairs[facing=west,half=top]" if z != 16 else "spruce_fence_gate[facing=west]")
        p.set(4, 1, z, "barrel[facing=east]")
        p.set(4, 3, z, "barrel[facing=east]" if z % 2 else "spruce_slab[type=top]")
    p.set(4, 2, 8, "brown_candle[candles=3,lit=true]")
    p.set(6, 2, 9, "brown_candle[candles=2,lit=true]")
    p.set(4, 1, 13, "smoker[facing=east]")
    # Le foyer, contre le mur nord.
    p.fill(10, 1, 5, 12, 3, 5, blend(("bricks", 3), ("cobblestone", 1)))
    p.set(11, 1, 5, "campfire[lit=true,facing=south]")
    p.set(11, 2, 5, "air")
    chimney(p, 11, 4, 1, 30)
    for x, z in ((10, 8), (12, 15), (11, 18), (13, 8)):
        p.set(x, 1, z, "spruce_fence")
        p.set(x, 2, z, "spruce_pressure_plate")
        soft(p, x, 1, z - 1, "spruce_stairs[facing=north]")
        soft(p, x, 1, z + 1, "spruce_stairs[facing=south]")
    for x, z in ((6, 7), (12, 12), (6, 16), (12, 17), (12, 8)):
        lantern(p, x, 4, z)
    # L'escalier et les chambres.
    for i in range(5):
        p.set(5 + i, 1 + i, 19, "spruce_stairs[facing=east]")
        for y in range(2 + i, 7):
            p.set(5 + i, y, 19, "air") if y != 5 or i < 4 else None
    for z in (6, 9, 13, 16):
        p.bed(5, 6, z, "red", "west")
    p.set(4, 6, 7, "chest[facing=east]")
    p.set(4, 6, 14, "chest[facing=east]")
    for x, z in ((6, 8), (11, 8), (11, 16)):
        lantern(p, x, 8, z)
    for y in range(6, 10):
        p.set(4, y, 18, "ladder[facing=east]")
    for x, z in ((6, 12), (12, 12)):
        lantern(p, x, 12, z)
        p.set(x, 13, z, "dark_oak_planks")
    p.dweller(5, 1, 11, "tavernier")
    p.dweller(12, 1, 10, "vieux-marin")
    return p


def jolly(p, x, y, z, along="z"):
    """Un pavillon noir, avec sa tête de mort en laine."""
    for row, line in enumerate(("#########", "###...###", "##.#.#.##", "###...###", "#.##.##.#", "##..#..##", "#..###..#", "#########")):
        for col, c in enumerate(line):
            at = (x, y - row, z + col) if along == "z" else (x + col, y - row, z)
            if 0 <= at[1] and all(0 <= v < s for v, s in zip(at, p.size)):
                p.set(*at, "black_wool" if c == "#" else "white_wool")


def hull(length, beam, height, x, y, z, stern=.55):
    """Vrai à l'intérieur d'une coque retournée : l'étrave en x = 0, la quille en haut."""
    t = min(1, max(0, (x + .5) / (length * .55)))
    half = beam * (stern + (1 - stern) * t) * (1 - (1 - t) ** 2.4)
    if half <= 0 or abs(z) > half:
        return False
    return y <= height * (.55 + .45 * min(1, t * 1.6)) * (1 - (abs(z) / half) ** 2.6) ** .62


def warehouse():
    """La halle : la coque retournée d'un galion, posée sur des murs de moellons, l'étrave vers les terres."""
    p = Piece(23, 40, 19)
    mid, base, front = 9, 4, 20

    def inside(x, y, z):
        return x <= front and hull(24, 8.6, 12.5, x, y - base, z - mid)

    strakes = ("dark_oak_planks", "spruce_planks", "dark_oak_planks", "stripped_dark_oak_wood")
    for x in range(front + 1):
        for z in range(19):
            for y in range(1, 20):
                if not inside(x, max(y, base), z):
                    continue
                around = [(x + 1, max(y, base), z), (x - 1, max(y, base), z), (x, max(y, base), z + 1),
                          (x, max(y, base), z - 1), (x, max(y, base) + 1, z)]
                wall = any(not inside(*at) for at in (around[1:] if x == front else around))
                if y == 1:
                    paint(p, x, 0, z, STONE)
                if wall and x < front:
                    paint(p, x, y, z, STONE if y < base else strakes[y % 4] if grain(x, y, z) > .06
                          else "stripped_spruce_wood")
                elif wall:
                    p.set(x, y, z, "stripped_dark_oak_wood")
                elif x in (5, 10, 15) and any(not inside(a + 2 * (a - x), b + 2 * (b - max(y, base)), c + 2 * (c - z))
                                              for a, b, c in around):
                    soft(p, x, y, z, "spruce_planks" if y >= base else "stripped_spruce_log[axis=y]")
    # La quille et l'étrave.
    for x in range(1, front + 2):
        top = max((y for y in range(1, 25) if has(p, min(x, front), y, mid)), default=0)
        p.set(x, top + 1, mid, "dark_oak_log[axis=x]")
    # Le pignon ouvert : la baie du bas, des planches et un œil-de-bœuf en haut.
    for z in range(1, 18):
        for y in range(1, 18):
            if inside(front, max(y, base), z) and not has(p, front, y, z):
                if y > 7:
                    paint(p, front - 1, y, z, PLANKS)
                elif abs(z - mid) > 3:
                    paint(p, front - 1, y, z, STONE if y < base else PLANKS)
    for y, half in ((11, 1), (12, 1), (13, 1)):
        for z in range(mid - half, mid + half + 1):
            p.set(front - 1, y, z, PANE)
    for z in (mid - 4, mid + 4):
        pillar(p, front, 1, 7, z, f"{LOG}[axis=y]")
    p.fill(front, 8, mid - 4, front, 8, mid + 4, f"{LOG}[axis=z]")
    for z, face in ((mid - 3, "north"), (mid + 3, "south")):
        p.set(front, 7, z, f"dark_oak_stairs[facing={face},half=top]")
    p.fill(front, 15, mid, 22, 15, mid, "stripped_spruce_log[axis=x]")
    for y in (14, 13, 12, 11):
        p.set(22, y, mid, "chain[axis=y]")
    p.set(22, 10, mid, "barrel[facing=up]")
    for z in (mid - 5, mid + 5):
        p.set(front + 1, 6, z, "dark_oak_fence")
        p.set(front, 6, z, "dark_oak_planks")
        lantern(p, front + 1, 5, z)
    crates(p, [(x, y, z) for x in range(4, 18) for z in (3, 4, 5, 13, 14, 15) for y in (1, 2, 3)
               if grain(x, 1, z, 31) > .35 + .2 * y])
    crates(p, [(21, 1, 2), (21, 1, 3), (21, 2, 3), (21, 1, 15), (22, 1, 16)])
    for x in (5, 10, 15):
        lantern(p, x, 8, mid, 2)
        p.set(x, 9, mid, "dark_oak_log[axis=z]")
        for z in range(2, 17):
            soft(p, x, 9, z, "dark_oak_log[axis=z]") if inside(x, 9, z) else None
    p.set(12, 1, 7, "cartography_table"), p.set(12, 1, 11, "composter[level=4]")
    for z in (6, 12):
        for y in (1, 2, 3):
            p.set(8, y, z, "air")
    p.bed(8, 1, mid, "red", "west")
    p.dweller(14, 1, mid, "maitre-du-port")
    p.dweller(11, 1, mid, "marchand")
    return p


def smithy():
    """La forge : un foyer ouvert sous un appentis, une hotte de brique grosse comme une tour."""
    p = Piece(15, 40, 13)
    p.fill(1, 0, 1, 13, 0, 11, STONE)
    ground_floor(p, 2, 6, 2, 10, 4)
    p.fill(1, 5, 1, 7, 5, 11, PLANKS)
    roof(p, 0, 14, 0, 12, 6, TILES, RAFTERS, "x", 1, 1, DAUB)
    for z in (1, 11):
        for x in (8, 12):
            pillar(p, x, 1, 5, z, f"{LOG}[axis=y]")
        p.fill(8, 5, z, 13, 5, z, f"{LOG}[axis=x]")
        p.set(11, 4, z, "dark_oak_stairs[facing=east,half=top]")
        p.set(9, 4, z, "dark_oak_stairs[facing=west,half=top]")
    p.fill(12, 5, 1, 12, 5, 11, f"{LOG}[axis=z]")
    brick = blend(("bricks", 4), ("cobblestone", 1), ("granite", 1))
    for y in range(1, 20):
        half = 2 if y < 5 else 1 if y < 13 else 0.9
        for x in range(8 - (half > 1), 10):
            for z in range(int(8 - half), int(8 + half) + 1):
                paint(p, x, y, z, brick)
    p.fill(8, 13, 8, 8, 19, 8, "air")
    p.set(8, 18, 8, "campfire[lit=true,facing=south]")
    p.set(9, 1, 8, "campfire[lit=true,facing=east]"), p.set(9, 2, 8, "air"), p.set(9, 3, 8, "air")
    p.set(9, 1, 7, "blast_furnace[facing=east,lit=true]"), p.set(9, 1, 9, "furnace[facing=east,lit=true]")
    p.door(6, 1, 4, "spruce", "west")
    shutters(p, 4, 2, 2, "north")
    p.set(11, 1, 6, "anvil[facing=north]"), p.set(11, 1, 3, "grindstone[face=floor,facing=east]")
    p.set(10, 1, 10, "water_cauldron[level=3]"), p.set(12, 1, 9, "lava_cauldron")
    p.set(8, 1, 2, "smithing_table")
    crates(p, [(7, 1, 2), (8, 1, 3), (12, 1, 10)])
    lantern(p, 11, 5, 4, 1)
    p.bed(4, 1, 8, "gray", "west")
    lantern(p, 4, 4, 6)
    p.dweller(11, 1, 4, "forgeron")
    return p


def stall(colour, goods, role):
    """Un étal : quatre perches, une vieille voile rapiécée, la pêche du jour."""
    p = Piece(6, 8, 8)
    p.fill(1, 0, 1, 4, 0, 6, PLANKS)
    for x, high in ((1, 4), (4, 3)):
        for z in (1, 6):
            pillar(p, x, 1, high, z, "dark_oak_fence")
    cloth = blend(("white_wool", 5), ("light_gray_wool", 2), (colour + "_wool", 3), salt=8)
    for z in range(8):
        for x, y in ((0, 5), (1, 5), (2, 5), (3, 4), (4, 4)):
            paint(p, x, y, z, cloth)
    for z in range(2, 6):
        p.set(4, 1, z, goods[z - 2])
    lantern(p, 2, 3, 3)
    crates(p, [(1, 1, 5), (1, 2, 5), (1, 1, 4)])
    p.dweller(2, 1, 2, role) if role else None
    return p


def well():
    """Le puits et sa cloche, sous un chapeau de bardeaux."""
    p = Piece(9, 14, 9)
    for x, z in disc(4, 4, 4.3):
        paint(p, x, 0, z, STONE)
    for x, z in ring(4, 4, 2.3):
        paint(p, x, 1, z, STONE)
    for x, z in disc(4, 4, 1.2):
        p.set(x, 1, z, "water")
    for x, z in ((2, 2), (2, 6), (6, 2), (6, 6)):
        paint(p, x, 0, z, STONE), paint(p, x, 1, z, STONE)
        pillar(p, x, 2, 4, z, "stripped_dark_oak_log[axis=y]")
    p.fill(2, 5, 2, 6, 5, 6, "dark_oak_planks")
    p.set(4, 4, 4, "bell[attachment=ceiling,facing=east]")
    hip(p, 1, 7, 1, 7, 6, TILES, RAFTERS)
    lantern(p, 2, 4, 4), lantern(p, 6, 4, 4)
    return p


def crane():
    """La grue à cage d'écureuil : deux hommes marchent dans la roue, et la charge monte."""
    p = Piece(9, 20, 7, air=False)
    for z in (0, 6):
        pillar(p, 0, 1, 9, z, "stripped_dark_oak_log[axis=y]")
        pillar(p, 2, 1, 9, z, "stripped_dark_oak_log[axis=y]")
        p.set(1, 5, z, f"{LOG}[axis=x]")
    # La roue.
    for y in range(9):
        for z in range(7):
            far = ((y - 5) ** 2 + (z - 3) ** 2) ** .5
            if 2.6 <= far < 3.5 and y > 1:
                p.set(1, y, z, "spruce_planks")
            elif far < 2.6 and (y == 5 or z == 3):
                p.set(1, y, z, "stripped_spruce_log[axis=y]" if z == 3 else "stripped_spruce_log[axis=z]")
    p.fill(0, 5, 3, 2, 5, 3, f"{LOG}[axis=x]")
    for z in range(7):
        p.set(0, 10, z, f"{LOG}[axis=z]"), p.set(2, 10, z, f"{LOG}[axis=z]")
    for x in range(4):
        p.set(x - (x == 3), 11, 3, f"{LOG}[axis=x]")
    # La flèche, au-dessus de l'eau, et son palan.
    for i in range(7):
        p.set(2 + i, 11 + (i + 1) // 2, 3, f"{LOG}[axis=x]")
        if i % 2:
            p.set(2 + i, 10 + (i + 1) // 2, 3, "dark_oak_stairs[facing=west,half=top]")
    for y in range(5, 14):
        p.set(8, y, 3, "chain[axis=y]")
    p.set(8, 4, 3, "barrel[facing=up]")
    p.set(0, 1, 2, "barrel[facing=up]"), p.set(0, 1, 4, "barrel[facing=east]")
    p.set(0, 9, 3, "chain[axis=y]"), p.set(0, 8, 3, "lantern[hanging=true]")
    return p


def lighthouse(wall=STONE, tiles=TILES, body=RAFTERS, wood="spruce", foot=STONE):
    """Une tour à feu, comme avant les phares : une rampe de pierre fruste, et un brasier sous un chapeau."""
    p = Piece(15, 60, 15)
    c, top = 7, 27
    for y in range(top):
        r = 6.4 - 2.6 * min(1, y / 20) ** .8
        for x, z in (disc(c, c, r) if y == 0 else ring(c, c, r)):
            paint(p, x, y, z, foot if y < 5 else wall)
        if y in (9, 18):
            for x, z in ring(c, c, r + 1):
                side = ("east" if x > c else "west") if abs(x - c) >= abs(z - c) else "south" if z > c else "north"
                soft(p, x, y, z, f"cobblestone_stairs[facing={OPPOSITE[side]},half=top]"
                     if foot is STONE else f"brick_stairs[facing={OPPOSITE[side]},half=top]")
    pillar(p, c, 1, top + 1, c, foot)
    for y in range(1, top + 1):
        p.set(c + 1, y, c, "ladder[facing=east]")
    for x, z in disc(c, c, 5.6):
        if (x, z) not in ((c, c), (c + 1, c)):
            paint(p, x, top, z, f"{wood}_planks")
    for x, z in ring(c, c, 4.7):
        side = ("east" if x > c else "west") if abs(x - c) >= abs(z - c) else "south" if z > c else "north"
        soft(p, x, top - 1, z, f"{wood}_stairs[facing={OPPOSITE[side]},half=top]")
    for x, z in ring(c, c, 5.6):
        p.set(x, top + 1, z, f"{wood}_fence")
    # Le brasier, dans sa corbeille de fer.
    for x, z in disc(c, c, 1.5):
        if (x, z) != (c + 1, c):
            paint(p, x, top + 1, z, foot)
            p.set(x, top + 2, z, "campfire[lit=true,facing=north]")
    p.set(c, top + 1, c, "shroomlight")
    for x, z in ((c - 3, c - 2), (c - 3, c + 2), (c + 3, c - 2), (c + 3, c + 2), (c - 2, c - 3), (c + 2, c - 3),
                 (c - 2, c + 3), (c + 2, c + 3)):
        pillar(p, x, top + 1, top + 5, z, "stripped_dark_oak_log[axis=y]")
    for i, r in enumerate((4.6, 3.7, 2.9, 2.1, 1.2)):
        for x, z in disc(c, c, r):
            outer = (x, z) in set(ring(c, c, r))
            side = ("east" if x > c else "west") if abs(x - c) >= abs(z - c) else "south" if z > c else "north"
            if outer:
                p.set(x, top + 6 + i, z, f"{tiles(x, i, z)}_stairs[facing={OPPOSITE[side]}]")
    p.set(c, top + 11, c, tiles(0, 0, 0) + "_slab[type=bottom]")
    p.set(c, top + 10, c, body if isinstance(body, str) else body(c, top, c))
    p.door(c + 6, 1, c, wood, "west")
    p.fill(c + 5, 1, c, c + 5, 2, c, "air")
    for y in (7, 13, 21):
        for z in (1, 2, 3, 4):
            if has(p, c, y, z):
                p.set(c, y, z, "iron_bars")
                break
    p.set(c - 2, 1, c - 2, "barrel[facing=up]"), p.set(c - 2, 2, c - 2, "lantern")
    return p


def shipyard():
    """Le chantier : un brigantin en membrures sur sa cale, étayé, à moitié bordé."""
    p = Piece(31, 24, 17)
    p.fill(0, 0, 0, 30, 0, 16, blend(("coarse_dirt", 6), ("dirt_path", 3), ("rooted_dirt", 3), ("gravel", 1)))
    mid = 8
    for x in range(3, 26, 4):
        p.fill(x, 1, mid - 3, x, 1, mid + 3, "stripped_dark_oak_log[axis=z]")
    p.fill(2, 2, mid, 26, 2, mid, f"{LOG}[axis=x]")

    def half(x, y):
        t = (x - 2) / 24
        full = 5.2 * (1 - max(0, (t - .62) / .38) ** 2.2) * (1 - .35 * max(0, (.25 - t) / .25) ** 2)
        return full * min(1, .2 + .8 * ((y - 2) / 6) ** .6) if y > 2 else .5

    for x in range(3, 27):
        frame = x % 3 == 0
        sheer = 9 + (2 if x < 7 else 1 if x < 11 or x > 22 else 0)
        for y in range(3, sheer + 1):
            w = round(half(x, y))
            under = round(half(x, y - 1))
            for side in (-1, 1):
                planked = (side < 0 and y < 8 and x < 24) or (side > 0 and y < 6)
                for off in range(min(under + 1, w), w + 1):
                    if frame:
                        p.set(x, y, mid + side * off, "stripped_spruce_log[axis=y]" if y > 4 else "stripped_spruce_wood")
                    elif planked:
                        p.set(x, y, mid + side * off, "spruce_planks" if y % 2 else "oak_planks")
            if y == sheer and frame:
                break
    for i in range(9):
        p.set(27 + (i > 3) + (i > 6), 3 + i, mid, f"{LOG}[axis=y]")
    for y in range(3, 12):
        p.set(2, y, mid, f"{LOG}[axis=y]")
    for x in range(3, 18):
        for z in range(mid - 4, mid + 5):
            if has(p, x, 6, z) is False and abs(z - mid) < half(x, 6) - .5 and x % 3 == 0:
                p.set(x, 6, z, "stripped_spruce_log[axis=z]")
    pillar(p, 12, 3, 17, mid, "stripped_spruce_log[axis=y]")
    # Les étais, l'échafaudage et la rampe.
    for x in (6, 12, 18):
        for side in (-1, 1):
            for i in range(4):
                soft(p, x + 1, 1 + i, mid + side * (7 - i // 2), "spruce_fence")
    for x in range(8, 20):
        p.set(x, 4, 1, "spruce_slab[type=bottom]")
        if x % 4 == 0:
            for y in (1, 2, 3):
                p.set(x, y, 1, "scaffolding[distance=0,bottom=false]")
        p.set(x, 5, 0, "spruce_fence")
    for x, z in ((22, 15), (23, 15), (24, 15), (23, 14), (22, 14)):
        p.set(x, 1, z, "stripped_oak_log[axis=x]")
    p.set(23, 2, 15, "stripped_oak_log[axis=x]"), p.set(22, 2, 15, "stripped_oak_log[axis=x]")
    # Le hangar du charpentier.
    for x in (0, 5):
        for z in (0, 4):
            pillar(p, x, 1, 4, z, f"{LOG}[axis=y]")
    for x in range(7):
        for z in range(6):
            p.set(x, 5 + (x < 3), z, f"{TILES(x, 5, z)}_slab[type=bottom]")
    p.set(1, 1, 1, "stonecutter[facing=south]"), p.set(3, 1, 0, "crafting_table")
    p.set(4, 1, 0, "barrel[facing=up]"), lantern(p, 3, 4, 3)
    for x in (0, 30):
        for z in (16,):
            pillar(p, x, 1, 3, z, "dark_oak_fence")
            p.set(x, 4, z, "lantern")
    p.dweller(3, 1, 2, "charpentier")
    return p


def gallows(stone=STONE):
    """Le gibet, à l'entrée du port : « Pirates, vous êtes prévenus. »"""
    p = Piece(9, 14, 11)
    p.fill(1, 0, 1, 7, 0, 9, stone)
    for x, z, _ in edge(2, 6, 1, 9):
        pillar(p, x, 1, 2, z, "dark_oak_fence")
    p.fill(2, 3, 1, 6, 3, 9, "dark_oak_planks")
    for i in range(3):
        p.set(7, 1, 4 + i - 1, "dark_oak_stairs[facing=west]")
        p.set(6, 1, 4 + i - 1, "dark_oak_planks"), p.set(6, 2, 4 + i - 1, "dark_oak_stairs[facing=west]")
        p.set(6, 3, 4 + i - 1, "air"), p.set(5, 3, 4 + i - 1, "dark_oak_stairs[facing=west]")
    for z in (1, 9):
        pillar(p, 3, 4, 10, z, "stripped_dark_oak_log[axis=y]")
    p.fill(3, 11, 0, 3, 11, 10, "stripped_dark_oak_log[axis=z]")
    for z, face in ((2, "north"), (8, "south")):
        p.set(3, 10, z, f"dark_oak_stairs[facing={face},half=top]")
    # Une corde, une cage, et ce qu'il en reste.
    for y in (10, 9, 8):
        p.set(3, y, 4, "chain[axis=y]")
    for y in (10, 9):
        p.set(3, y, 6, "chain[axis=y]")
    p.set(3, 8, 6, "dark_oak_slab[type=bottom]")
    for y in (6, 7):
        for x, z in ((2, 6), (4, 6), (3, 5), (3, 7)):
            p.set(x, y, z, "iron_bars")
    p.set(3, 6, 6, "skeleton_skull[rotation=4]")
    p.set(3, 5, 6, "dark_oak_slab[type=top]")
    p.set(3, 4, 8, "skeleton_skull[rotation=6]")
    lantern(p, 3, 10, 0)
    return p
