"""Fort-Galet : une place espagnole des Caraïbes. Un fort à bastions comme El Morro et San Felipe, une église
à clocher comme à Trinidad, des maisons d'enduit chaud, à arcades, balcons de bois et tuiles rondes."""
import math

from . import braise
from .etabli import *

CORAL = blend(("sandstone", 5), ("smooth_sandstone", 3), ("cut_sandstone", 2), salt=10)
EARTH = blend(("mud_bricks", 4), ("packed_mud", 3), ("dripstone_block", 2), ("sandstone", 1), salt=11)
OLD = worn(CORAL, EARTH, .42, 3, 11, .35)
PAVING = worn(blend(("cobblestone", 3), ("andesite", 2), ("gravel", 1), salt=12), "smooth_sandstone", .3, 2, 12)
TILES = worn("red_sandstone", worn("brick", "granite", .3, 2, 14), .52, 2.2, 13)
UNDER = "terracotta"
WOOD = "dark_oak"
OCHRE = worn(blend(("smooth_sandstone", 6), ("birch_planks", 1), salt=14), "mud_bricks", .24, 3, 14, .2)
WHITE = worn(blend(("calcite", 5), ("white_concrete", 2), salt=15), "sandstone", .26, 3, 15, .2)
ROSE = worn("white_terracotta", "mud_bricks", .26, 3, 16, .2)
RUST = worn("terracotta", "packed_mud", .3, 3, 17, .2)
SEA = worn(blend(("calcite", 3), ("diorite", 1), salt=18), "sandstone", .28, 3, 18, .2)

# La muraille : brunie et rongée au pied, plus blonde en haut.
fort_stone = worn(CORAL, blend(("mud_bricks", 3), ("packed_mud", 2), ("cut_sandstone", 2), ("sandstone", 3), salt=20), .4, 4, 19, .3)


def tall_window(p, x, y, z, side, shutter="spruce", grille=False, high=2):
    """Une haute fenêtre à volets, ou à grille sur la rue."""
    dx, dz = FACES[side]
    for up in range(high):
        p.set(x, y + up, z, "iron_bars" if grille else "glass_pane")
        for off in (-1, 1):
            sx, sz = (x + dx, z + off) if dx else (x + off, z + dz)
            if not grille:
                soft(p, sx, y + up, sz, f"{shutter}_trapdoor[facing={side},half=bottom,open=true]")


def arcade(p, x, z1, z2, high, stone, count):
    """Une rangée d'arches en plein cintre, le long de z."""
    piers = [round(z1 + i * (z2 - z1) / count) for i in range(count + 1)]
    for z in range(z1, z2 + 1):
        paint(p, x, high + 1, z, stone)
        if z in piers:
            pillar(p, x, 1, high, z, stone)
    for a, b in zip(piers, piers[1:]):
        p.set(x, high, a + 1, "smooth_sandstone_stairs[facing=north,half=top]")
        p.set(x, high, b - 1, "smooth_sandstone_stairs[facing=south,half=top]")
    return piers


def quoins(p, x1, x2, z1, z2, y1, y2):
    for x in (x1, x2):
        for z in (z1, z2):
            for y in range(y1, y2 + 1):
                p.set(x, y, z, "cut_sandstone" if y % 2 else "smooth_sandstone")


def cornice(p, x1, x2, z1, z2, y):
    for x, z, side in edge(x1, x2, z1, z2):
        p.set(x, y, z, f"smooth_sandstone_stairs[facing={OPPOSITE[side]},half=top]")


def house(depth, width, plaster, role, bed, shutter="spruce", floors=2, arches=3, tower=False):
    """Une maison de Carthagène : arcade sur la rue, balcon de bois au-dessus, toit de tuiles qui déborde."""
    p = Piece(depth, 40, width)
    x1, x2, z1, z2 = 1, depth - 5, 1, width - 2
    mid, top = (z1 + z2) // 2, 1 + 5 * floors
    for x in range(x1, x2 + 3):
        for z in range(z1, z2 + 1):
            paint(p, x, 0, z, OLD if x in (x1, x2) or z in (z1, z2) else "spruce_planks" if x < x2 else PAVING)
    for k in range(floors):
        base = 1 + 5 * k
        for x, z, _ in edge(x1, x2, z1, z2):
            for y in range(base, base + 5):
                paint(p, x, y, z, OLD if k == 0 and y < 2 + (grain(x, 0, z, 20) < .4) else plaster)
        p.fill(x1 + 1, base + 4, z1 + 1, x2 - 1, base + 4, z2 - 1, "spruce_planks")
    quoins(p, x1, x2, z1, z2, 1, top - 1)
    # La rue : arcade, puis balcon.
    front = x2 + 2
    if floors > 1:
        arcade(p, front, z1, z2, 4, plaster, arches)
        for z in range(z1, z2 + 1):
            p.set(x2 + 1, 5, z, f"{WOOD}_planks")
            p.set(front, 5, z, plaster(front, 5, z))
            p.set(front + 1, 5, z, f"{WOOD}_slab[type=top]")
            p.set(front + 1, 6, z, f"{WOOD}_fence")
            if z % 2:
                p.set(front + 1, 4, z, f"{WOOD}_stairs[facing=west,half=top]")
            p.set(front, 5, z, f"{WOOD}_planks")
        for x in (x2 + 1, front):
            p.set(x, 6, z1, f"{WOOD}_fence"), p.set(x, 6, z2, f"{WOOD}_fence")
        for z in sorted({z1, z2, mid - 2, mid + 2}):
            pillar(p, front + 1, 6, 8, z, f"{WOOD}_fence")
        for z in range(z1 - 1, z2 + 2):
            for i, x in enumerate((front + 1, front, x2 + 1)):
                p.set(x, 9 + (i > 1), z, f"{TILES(x, 9, z)}_{'stairs[facing=west]' if i != 1 else 'slab[type=top]'}")
        for z in (mid - 3, mid, mid + 3):
            if z1 < z < z2:
                p.door(x2, 6, z, shutter, "west") if z == mid else tall_window(p, x2, 6, z, "east", shutter)
        for z in (z1 + 2, z2 - 2):
            soft(p, front, 6, z, "potted_azalea_bush" if z < mid else "potted_fern")
        lantern(p, x2 + 1, 4, mid - 2), lantern(p, x2 + 1, 4, mid + 2)
    else:
        p.set(x2 + 1, 4, mid, f"{WOOD}_slab[type=top]"), lantern(p, x2 + 1, 3, mid)
        p.fill(x2 + 1, 1, z1, x2 + 1, 1, z1 + 1, "barrel[facing=up]")
    p.door(x2, 1, mid, shutter, "west")
    p.set(x2, 3, mid, "cut_sandstone")
    for z in (mid - 3, mid + 3):
        if z1 < z < z2:
            tall_window(p, x2, 2, z, "east", grille=True)
    for k in range(floors):
        for x in range(x1 + 2, x2 - 1, 4):
            for z, side in ((z1, "north"), (z2, "south")):
                tall_window(p, x, 2 + 5 * k, z, side, shutter)
        for z in range(z1 + 3, z2 - 1, 4):
            tall_window(p, x1, 2 + 5 * k, z, "west", shutter)
    cornice(p, x1 - 1, x2 + 1 if floors == 1 else x2 + 1, z1 - 1, z2 + 1, top)
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            paint(p, x, top, z, plaster)
    hip(p, x1 - 1, x2 + 1, z1 - 1, z2 + 1, top + 1, TILES, UNDER, True)
    if tower:
        # Un mirador, d'où les marchands guettaient leurs navires.
        cx, cz = x1 + 3, mid
        for x, z, _ in edge(cx - 2, cx + 2, cz - 2, cz + 2):
            pillar(p, x, top + 1, top + 8, z, plaster)
        p.fill(cx - 1, top + 1, cz - 1, cx + 1, top + 8, cz + 1, "air")
        for off in (-1, 1):
            for y in (top + 6, top + 7):
                for x, z in ((cx - 2, cz + off), (cx + 2, cz + off), (cx + off, cz - 2), (cx + off, cz + 2)):
                    p.set(x, y, z, "air" if y == top + 7 else f"{WOOD}_fence")
        for x in range(cx - 1, cx + 2):
            for z in range(cz - 1, cz + 2):
                p.set(x, top + 5, z, "spruce_planks")
        hip(p, cx - 3, cx + 3, cz - 3, cz + 3, top + 9, TILES, UNDER, True)
        lantern(p, cx, top + 9, cz)
    # Dedans.
    p.bed(x1 + 2, 1, z2 - 1, bed, "west")
    p.set(x2 - 1, 1, z1 + 1, "crafting_table"), p.set(x2 - 2, 1, z1 + 1, "barrel[facing=up]")
    p.set(x2 - 2, 2, z1 + 1, "white_candle[candles=3,lit=true]")
    lantern(p, (x1 + x2) // 2, 4, mid)
    if floors > 1:
        for y in range(1, 6):
            p.set(x1 + 1, y, z1 + 1, "ladder[facing=south]")
        p.set(x2 - 1, 6, z1 + 1, "chest[facing=south]"), p.set(x1 + 1, 6, z2 - 1, "bookshelf")
        lantern(p, (x1 + x2) // 2, 9, mid)
    p.dweller(x2 - 1, 1, mid, role)
    return p


def tavern():
    """La posada : deux ailes autour d'une cour à galerie, une fontaine, et la salle sous les arcades."""
    p = Piece(23, 40, 25)
    p.fill(1, 0, 1, 21, 0, 23, PAVING)
    # Trois ailes ; la rue ferme le quatrième côté d'un portail.
    wings = ((1, 7, 1, 23), (8, 20, 1, 6), (8, 20, 18, 23))
    for a, b, c, d in wings:
        p.fill(a, 0, c, b, 0, d, "spruce_planks")
        for x, z, _ in edge(a, b, c, d):
            for y in range(1, 11):
                paint(p, x, y, z, OLD if y < 2 else RUST if y < 6 else OCHRE)
        p.fill(a + 1, 5, c + 1, b - 1, 5, d - 1, "spruce_planks")
        quoins(p, a, b, c, d, 1, 10)
    p.fill(6, 1, 2, 8, 4, 5, "air"), p.fill(6, 1, 19, 8, 4, 22, "air")
    p.fill(7, 6, 3, 8, 8, 4, "air"), p.fill(7, 6, 20, 8, 8, 21, "air")
    for a, b, c, d in wings:
        cornice(p, a - 1, b + 1, c - 1, d + 1, 11)
    for a, b, c, d in wings:
        for x in range(a, b + 1):
            for z in range(c, d + 1):
                paint(p, x, 11, z, OCHRE)
    hip(p, 0, 8, 0, 24, 12, TILES, UNDER, True)
    hip(p, 5, 21, 0, 7, 12, TILES, UNDER, True)
    hip(p, 5, 21, 17, 24, 12, TILES, UNDER, True)
    # Le portail sur la rue et son fronton.
    for z in range(7, 18):
        top = 7 if abs(z - 12) > 4 else 8 if abs(z - 12) > 2 else 10 if z != 12 else 11
        pillar(p, 20, 1, top, z, RUST)
        p.set(20, top + 1, z, "smooth_sandstone_slab[type=bottom]")
    p.fill(20, 1, 10, 20, 4, 14, "air"), p.fill(20, 5, 11, 20, 5, 13, "air")
    for z, face in ((10, "north"), (14, "south")):
        p.set(20, 5, z, f"smooth_sandstone_stairs[facing={face},half=top]")
    p.set(20, 8, 12, "chiseled_sandstone")
    for z in (9, 15):
        pillar(p, 21, 1, 5, z, "cut_sandstone")
        p.set(21, 6, z, "lantern")
    for z in (8, 16):
        p.set(21, 4, z, "blue_wall_banner[facing=east]")
    # La galerie autour de la cour, en bois, à l'étage.
    for z in range(7, 18):
        p.set(8, 5, z, f"{WOOD}_slab[type=top]"), p.set(8, 6, z, f"{WOOD}_fence")
        p.set(9, 5, z, f"{WOOD}_slab[type=top]") if 8 < z < 16 else None
        if 8 < z < 16:
            p.set(9, 6, z, f"{WOOD}_fence"), p.set(8, 6, z, "air")
    for z in (8, 16):
        pillar(p, 8, 1, 4, z, "stripped_dark_oak_log[axis=y]")
    p.door(7, 6, 12, "dark_oak", "west")
    p.door(7, 1, 12, "dark_oak", "west", "left"), p.door(7, 1, 11, "dark_oak", "west", "right")
    for z in (9, 15):
        tall_window(p, 7, 2, z, "east"), tall_window(p, 7, 7, z, "east")
    for x in (11, 15, 18):
        for y in (2, 7):
            tall_window(p, x, y, 6, "south"), tall_window(p, x, y, 18, "north")
            tall_window(p, x - 1, y, 1, "north"), tall_window(p, x - 1, y, 23, "south")
    for z in (3, 21):
        for y in (2, 7):
            tall_window(p, 20, y, z, "east", grille=y == 2)
    for z in (4, 8, 12, 16, 20):
        tall_window(p, 1, 7, z, "west")
    p.door(13, 1, 6, "dark_oak", "north"), p.door(13, 1, 18, "dark_oak", "south")
    # La cour : une fontaine, un palmier, des tables.
    for x, z in disc(14, 12, 2.3):
        p.set(x, 1, z, "smooth_sandstone")
    for x, z in disc(14, 12, 1.5):
        p.set(x, 1, z, "water")
    pillar(p, 14, 1, 2, 12, "cut_sandstone"), p.set(14, 3, 12, "smooth_sandstone_slab[type=bottom]")
    for x, z in ((11, 9), (17, 9), (11, 15), (17, 15)):
        p.set(x, 1, z, "spruce_fence"), p.set(x, 2, z, "spruce_pressure_plate")
        p.set(x - 1, 1, z, "spruce_stairs[facing=west]"), p.set(x + 1, 1, z, "spruce_stairs[facing=east]")
    # La grande salle.
    for z in range(6, 19):
        p.set(4, 1, z, "dark_oak_stairs[facing=west,half=top]" if z != 18 else "dark_oak_fence_gate[facing=west]")
        p.set(2, 1, z, "barrel[facing=east]"), p.set(2, 3, z, "barrel[facing=east]" if z % 2 else "spruce_slab[type=top]")
    p.set(2, 1, 12, "smoker[facing=east]"), p.set(4, 2, 9, "white_candle[candles=3,lit=true]")
    for z in (8, 12, 16):
        lantern(p, 5, 4, z), lantern(p, 5, 10, z)
    for x in (11, 16):
        for z in (4, 21):
            lantern(p, x, 4, z), lantern(p, x, 10, z)
            p.set(x, 1, z, "spruce_fence"), p.set(x, 2, z, "spruce_pressure_plate")
    for i in range(5):
        p.set(2 + i, 1 + i, 2, "spruce_stairs[facing=east]")
        p.fill(2 + i, 2 + i, 2, 2 + i, min(6 + i, 9), 2, "air")
    for z in (8, 10, 14, 16):
        p.bed(3, 6, z, "blue", "west")
    chimney(p, 3, 22, 1, 18)
    p.dweller(3, 1, 11, "tavernier"), p.dweller(10, 1, 12, "vieux-marin")
    return p


def warehouse():
    """La douane : un rez-de-chaussée d'arches ouvertes, plein de ballots, et les bureaux au-dessus."""
    p = Piece(23, 40, 19)
    x1, x2, z1, z2 = 1, 18, 1, 17
    p.fill(x1, 0, z1, x2 + 3, 0, z2, PAVING)
    for x, z, _ in edge(x1, x2, z1, z2):
        for y in range(1, 13):
            paint(p, x, y, z, OLD if y < 3 else CORAL if y < 7 else WHITE)
    p.fill(x1 + 1, 6, z1 + 1, x2 - 1, 6, z2 - 1, "spruce_planks")
    quoins(p, x1, x2, z1, z2, 1, 12)
    piers = (1, 5, 9, 13, 17)
    for x in (x2, x2 + 3):
        p.fill(x, 1, z1, x, 5, z2, "air")
        arcade(p, x, z1, z2, 5, CORAL, 4)
    p.fill(x2 + 1, 6, z1, x2 + 2, 6, z2, "smooth_sandstone")
    for z in range(z1, z2 + 1):
        p.set(x2 + 3, 7, z, "sandstone_wall" if z not in piers else "cut_sandstone")
        p.set(x2 + 3, 8, z, "smooth_sandstone_slab[type=bottom]" if z in piers else "air")
        p.set(x2 + 4, 6, z, "smooth_sandstone_slab[type=top]")
    for x in (x2 + 1, x2 + 2):
        p.set(x, 7, z1, "sandstone_wall"), p.set(x, 7, z2, "sandstone_wall")
    for z in (4, 9, 14):
        p.door(x2, 7, z, "dark_oak", "west") if z == 9 else tall_window(p, x2, 8, z, "east", high=3)
    for x in range(4, 17, 4):
        for z, side in ((z1, "north"), (z2, "south")):
            tall_window(p, x, 8, z, side, high=3), tall_window(p, x, 3, z, side, grille=True)
    cornice(p, x1 - 1, x2 + 1, z1 - 1, z2 + 1, 13)
    p.fill(x1, 13, z1, x2, 13, z2, WHITE)
    hip(p, x1 - 1, x2 + 1, z1 - 1, z2 + 1, 14, TILES, UNDER, True)
    # Le fronton et l'horloge solaire.
    for z in range(5, 14):
        pillar(p, x2, 13, 18 - abs(z - 9), z, WHITE)
        p.set(x2, 19 - abs(z - 9), z, "smooth_sandstone_slab[type=bottom]")
    p.set(x2, 15, 9, "chiseled_sandstone"), p.set(x2, 16, 9, "cut_sandstone")
    p.fill(x2 + 1, 13, 5, x2 + 1, 13, 13, "smooth_sandstone_slab[type=top]")
    p.fill(x2 + 1, 14, 5, x2 + 1, 20, 13, "air")
    for z in (3, 7, 11, 15):
        lantern(p, x2 + 1, 5, z), lantern(p, 9, 5, z)
    crates(p, [(x, y, z) for x in range(3, 15) for z in (3, 4, 5, 13, 14, 15) for y in (1, 2, 3)
               if grain(x, 1, z, 32) > .4 + .18 * y])
    p.fill(3, 1, 8, 6, 4, 11, "air")
    p.set(12, 1, 6, "cartography_table"), p.set(12, 1, 12, "composter[level=4]")
    p.bed(4, 1, 9, "blue", "west")
    for y in range(1, 7):
        p.set(2, y, 7, "ladder[facing=east]")
    lantern(p, 8, 12, 9)
    p.dweller(14, 1, 9, "maitre-du-port"), p.dweller(12, 1, 9, "marchand")
    return p


def smithy():
    """L'armurerie : une voûte de pierre ouverte sur la rue, une cheminée massive."""
    p = Piece(15, 40, 13)
    p.fill(1, 0, 1, 13, 0, 11, PAVING)
    for x, z, _ in edge(1, 8, 1, 11):
        pillar(p, x, 1, 6, z, OLD if x < 8 else CORAL)
    quoins(p, 1, 8, 1, 11, 1, 6)
    p.fill(8, 1, 2, 8, 5, 10, "air")
    arcade(p, 8, 1, 11, 5, CORAL, 2)
    p.fill(1, 7, 1, 8, 7, 11, OLD)
    cornice(p, 0, 9, 0, 12, 7)
    hip(p, 0, 9, 0, 12, 8, TILES, UNDER, True)
    for z in (1, 6, 11):
        pillar(p, 13, 1, 3, z, "stripped_dark_oak_log[axis=y]")
    for x, y in ((13, 4), (12, 5), (11, 5), (10, 6)):
        for z in range(0, 13):
            p.set(x, y, z, f"{TILES(x, y, z)}_slab[type={'top' if x in (13, 11) else 'bottom'}]")
    p.fill(2, 1, 5, 4, 5, 7, blend(("bricks", 4), ("granite", 1)))
    p.set(4, 1, 6, "campfire[lit=true,facing=east]"), p.set(4, 2, 6, "air"), p.set(3, 1, 6, "bricks")
    p.fill(2, 6, 5, 4, 16, 7, blend(("bricks", 4), ("granite", 1), ("mud_bricks", 1)))
    p.set(3, 17, 6, "campfire[lit=true,facing=south]")
    p.set(5, 1, 4, "blast_furnace[facing=east,lit=true]"), p.set(5, 1, 8, "lava_cauldron")
    p.set(10, 1, 6, "anvil[facing=north]"), p.set(10, 1, 3, "grindstone[face=floor,facing=east]")
    p.set(7, 1, 2, "smithing_table"), p.set(6, 1, 2, "water_cauldron[level=3]")
    p.bed(3, 1, 10, "gray", "west")
    crates(p, [(12, 1, 10), (12, 1, 9), (12, 2, 10)])
    lantern(p, 6, 6, 4), lantern(p, 6, 6, 9)
    p.dweller(9, 1, 5, "forgeron")
    return p


def well():
    """La fontaine de la place, sa cloche sous un petit portique."""
    p = Piece(9, 14, 9)
    for x, z in disc(4, 4, 4.4):
        paint(p, x, 0, z, PAVING)
    for x, z in disc(4, 4, 3.3):
        p.set(x, 1, z, "smooth_sandstone")
    for x, z in disc(4, 4, 2.3):
        p.set(x, 1, z, "water")
    for x, z in ((2, 2), (2, 6), (6, 2), (6, 6)):
        p.set(x, 1, z, "cut_sandstone")
        pillar(p, x, 2, 4, z, "sandstone_wall")
    p.fill(2, 5, 2, 6, 5, 6, "smooth_sandstone")
    p.set(4, 4, 4, "bell[attachment=ceiling,facing=east]")
    hip(p, 1, 7, 1, 7, 6, TILES, UNDER)
    p.set(4, 1, 4, "chiseled_sandstone")
    return p


def church():
    """L'église : une nef blanche, une façade à volutes, et un clocher qu'on voit du large."""
    p = Piece(29, 60, 17)
    x1, x2, z1, z2 = 1, 23, 5, 15
    mid = 10
    p.fill(x1, 0, z1 - 1, 27, 0, z2, PAVING)
    for x, z, _ in edge(x1, x2, z1, z2):
        pillar(p, x, 1, 10, z, lambda x, y, z: OLD(x, y, z) if y < 2 + (grain(x, 0, z, 23) < .5) else OCHRE(x, y, z))
    for x in range(4, 22, 5):
        for z, side in ((z1, "north"), (z2, "south")):
            out = z + FACES[side][1]
            pillar(p, x, 0, 7, out, CORAL)
            p.set(x, 8, out, f"smooth_sandstone_stairs[facing={OPPOSITE[side]}]")
    for x in range(6, 22, 5):
        for z in (z1, z2):
            p.fill(x, 4, z, x, 7, z, "orange_stained_glass_pane")
    cornice(p, x1 - 1, x2, z1 - 1, z2 + 1, 11)
    p.fill(x1, 11, z1, x2, 11, z2, "smooth_sandstone")
    roof(p, x1 - 1, x2 - 1, z1 - 1, z2 + 1, 12, TILES, UNDER, "x", 1, 0, OCHRE)
    p.fill(x1 + 1, 11, z1 + 1, x2 - 1, 11, z2 - 1, "dark_oak_planks")
    # La façade.
    for z in range(z1 - 1, z2 + 2):
        off = abs(z - mid)
        top = 12 if off > 5 else 13 if off == 5 else 15 if off == 4 else 17 if off == 3 else 18 if off > 0 else 19
        pillar(p, x2 + 1, 1, top, z, lambda x, y, z: OLD(x, y, z) if y < 2 else WHITE(x, y, z))
        p.set(x2 + 1, top + 1, z, "smooth_sandstone_slab[type=bottom]")
    for z in (mid - 5, mid - 3, mid + 3, mid + 5):
        pillar(p, x2 + 2, 1, 9, z, "cut_sandstone")
        p.set(x2 + 2, 10, z, "chiseled_sandstone")
    p.fill(x2 + 2, 11, z1 - 1, x2 + 2, 11, z2 + 1, "smooth_sandstone_slab[type=top]")
    p.fill(x2, 1, mid - 1, x2 + 1, 4, mid + 1, "air")
    for z, face in ((mid - 1, "north"), (mid + 1, "south")):
        p.set(x2 + 1, 4, z, f"smooth_sandstone_stairs[facing={face},half=top]")
    p.door(x2 + 1, 1, mid, "dark_oak", "west")
    p.fill(x2 + 1, 1, mid - 1, x2 + 1, 3, mid - 1, "dark_oak_planks"), p.fill(x2 + 1, 1, mid + 1, x2 + 1, 3, mid + 1, "dark_oak_planks")
    p.set(x2 + 1, 3, mid, "dark_oak_planks")
    for y, z in ((7, mid), (8, mid - 1), (8, mid), (8, mid + 1), (9, mid)):
        p.set(x2 + 1, y, z, "orange_stained_glass_pane"), p.set(x2, y, z, "air")
    p.set(x2 + 1, 15, mid, "air"), p.set(x2 + 1, 16, mid, "air")
    p.set(x2 + 1, 16, mid, "bell[attachment=ceiling,facing=east]")
    p.fill(x2 + 1, 21, mid, x2 + 1, 23, mid, "dark_oak_fence")
    # Le clocher, au nord de la façade.
    a, b, c, d = 18, 24, 0, 6
    for y in range(0, 25):
        for x, z, _ in edge(a, b, c, d):
            paint(p, x, y, z, OLD if y < 3 else WHITE if x not in (a, b) or z not in (c, d) else CORAL)
        p.fill(a + 1, y, c + 1, b - 1, y, d - 1, "air" if y else "smooth_sandstone")
    for y in (12, 18):
        cornice(p, a - 1, b + 1, c, d + 1, y) if c > 0 else [p.set(x, y, z, "smooth_sandstone") for x, z, _ in edge(a, b, c, d)]
    for y in range(20, 24):
        for x in range(a + 2, b - 1):
            p.set(x, y, c, "air"), p.set(x, y, d, "air")
        for z in range(c + 2, d - 1):
            p.set(a, y, z, "air"), p.set(b, y, z, "air")
    for x, z, side in edge(a, b, c, d):
        if (x in (a + 2, b - 2) and z in (c, d)) or (z in (c + 2, d - 2) and x in (a, b)):
            face = ("west" if x == a + 2 else "east") if side in ("north", "south") else ("north" if z == c + 2 else "south")
            p.set(x, 23, z, f"smooth_sandstone_stairs[facing={face},half=top]")
        p.set(x, 20, z, "sandstone_wall") if not has(p, x, 20, z) else None
        p.set(x, 25, z, "smooth_sandstone")
    p.fill(a + 1, 25, c + 1, b - 1, 25, d - 1, "dark_oak_planks")
    p.set(21, 24, 3, "bell[attachment=ceiling,facing=east]")
    p.fill(a + 1, 19, c + 1, b - 1, 19, d - 1, "spruce_planks")
    # Une coupole de brique, sa lanterne et sa croix.
    for i, r in enumerate((3.4, 3.2, 2.5, 1.5)):
        for x, z in disc(21, 3, r):
            p.set(x, 26 + i, z, "bricks" if grain(x, i, z) > .25 else "granite")
    p.set(21, 30, 3, "cut_sandstone")
    p.fill(21, 31, 3, 21, 34, 3, "dark_oak_fence")
    for z in (2, 4):
        p.set(21, 33, z, "dark_oak_fence")
    for y in range(1, 20):
        p.set(20, y, 1, "ladder[facing=south]")
    p.fill(20, 1, 5, 20, 2, 6, "air")
    # La nef.
    p.fill(x1 + 1, 0, z1 + 1, x2 - 1, 0, z2 - 1, blend(("smooth_sandstone", 1), ("terracotta", 1)))
    for x in range(8, 20, 2):
        for z in (7, 8, 12, 13):
            p.set(x, 1, z, "dark_oak_stairs[facing=east]")
    p.fill(2, 1, 7, 4, 1, 13, "smooth_sandstone")
    p.fill(2, 2, 9, 2, 2, 11, "smooth_sandstone")
    for z in (9, 11):
        p.set(2, 3, z, "white_candle[candles=4,lit=true]")
    p.fill(1, 4, 9, 1, 8, 11, "yellow_stained_glass_pane")
    for x in (6, 11, 16):
        lantern(p, x, 10, mid, 3)
    for z in (mid - 2, mid + 2):
        p.set(27, 1, z, "sandstone_wall"), p.set(27, 2, z, "lantern")
    return p


# ---------------------------------------------------------------------- le fort

N, H = 57, 11          # côté de la pièce, hauteur du rempart


def star():
    """Le contour du fort : un carré, et à chaque angle un bastion en fer de lance."""
    c, points = (N - 1) / 2, []
    for x, z in ((9, -17), (10, -22), (27, -27), (22, -10), (17, -9)):
        for turn in range(4):
            points.append((c + x, c + z))
            x, z = -z, x
    return sorted(points, key=lambda q: math.atan2(q[1] - c, q[0] - c))


def depths():
    """Pour chaque case du sol, sa distance au bord du fort ; négative dehors."""
    pts = star()
    found = {}
    for x in range(N):
        for z in range(N):
            near, inside = 1e9, False
            for (ax, az), (bx, bz) in zip(pts, pts[1:] + pts[:1]):
                t = max(0, min(1, ((x - ax) * (bx - ax) + (z - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2)))
                near = min(near, ((x - ax - t * (bx - ax)) ** 2 + (z - az - t * (bz - az)) ** 2) ** .5)
                if (az > z) != (bz > z) and x < (bx - ax) * (z - az) / (bz - az) + ax:
                    inside = not inside
            found[x, z] = near if inside else -near
    return found


def fort():
    """
    Le fort San Galeto : murailles en talus, quatre bastions, guérites, cour, casernes, chapelle et donjon.
    On le dessine porte en x = 0, puis on le retourne : comme partout, la porte finit du côté x.
    """
    p = Piece(N, 60, N, air=False)
    far = depths()
    c = N // 2
    batter = .28
    for (x, z), d in far.items():
        if d < -1.5:
            continue
        for y in range(1, 40):
            p.set(x, y, z, "air")
        if d < 0:
            continue
        court = abs(x - c) <= 9 and abs(z - c) <= 9
        paint(p, x, 0, z, PAVING if court else fort_stone)
        if court:
            continue
        for y in range(1, H + 1):
            if d >= y * batter:
                paint(p, x, y, z, PAVING if y == H else fort_stone)
        rim = d - H * batter
        if 0 <= rim < 1.05:                            # le parapet, percé d'embrasures
            slot = (x + z) % 5 == 0 if abs(x - c) > 13 and abs(z - c) > 13 else (z if abs(x - c) > abs(z - c) else x) % 5 == 0
            paint(p, x, H, z, "smooth_sandstone")
            p.set(x, H + 1, z, CORAL(x, 1, z))
            p.set(x, H + 2, z, "smooth_sandstone_slab[type=bottom]" if slot else CORAL(x, 2, z))
        elif -1.05 <= rim < 0:                         # le cordon, qui souligne le haut du talus
            p.set(x, H - 1, z, "smooth_sandstone")
    # Le tour de la cour : un mur d'arches, et le chemin de ronde au-dessus.
    for x, z, side in edge(c - 10, c + 10, c - 10, c + 10):
        dx, dz = FACES[side]
        at = (z if side in ("east", "west") else x) - c
        if at % 4 != 2 and abs(at) < 9:
            for deep in range(3):
                for y in range(1, 6 if at % 4 == 0 else 5):
                    p.set(x + dx * deep, y, z + dz * deep, "air")
                p.set(x + dx * deep, 0, z + dz * deep, PAVING(x + deep, 0, z))
            if at % 4 != 0:
                face = ("north" if at % 4 == 3 else "south") if side in ("east", "west") else ("west" if at % 4 == 3 else "east")
                p.set(x, 5, z, f"smooth_sandstone_stairs[facing={face},half=top]")
        if abs(at) > 2:
            p.set(x, H + 1, z, "sandstone_wall")
    for at in (-8, 0, 8):
        for x, z in ((c + at, c - 11), (c + at, c + 11), (c + 11, c + at)):
            lantern(p, x, 5, z)
    # La porte, son passage voûté, ses piliers et son pont.
    for x in range(0, c - 9):
        for z in range(c - 2, c + 3):
            for y in range(1, 6 if abs(z - c) < 2 else 5):
                p.set(x, y, z, "air")
            if far[x, z] >= -1.5 or x > 5:
                p.set(x, 0, z, PAVING(x, 0, z))
    gate = min(x for x in range(N) if far[x, c] >= 1)
    for x in range(0, gate + 1):
        for z in range(c - 2, c + 3):
            p.set(x, 0, z, "dark_oak_planks")
        p.set(x, 1, c - 3, "dark_oak_fence"), p.set(x, 1, c + 3, "dark_oak_fence")
        p.set(x, 0, c - 3, "dark_oak_log[axis=x]"), p.set(x, 0, c + 3, "dark_oak_log[axis=x]")
    for z in range(c - 5, c + 6):
        off = abs(z - c)
        high = H + 5 if off < 2 else H + 4 if off < 4 else H + 2
        for y in range(1, high + 1):
            if off > 2 or y > 5 or (y == 5 and off == 2):
                paint(p, gate + 1, y, z, CORAL if off != 3 else "cut_sandstone")
                paint(p, gate + 2, y, z, CORAL)
        p.set(gate + 1, high + 1, z, "smooth_sandstone_slab[type=bottom]")
        p.set(gate, 7, z, "smooth_sandstone_slab[type=top]")
    for z, face in ((c - 2, "north"), (c + 2, "south")):
        p.set(gate + 1, 4, z, f"smooth_sandstone_stairs[facing={face},half=top]")
    p.set(gate, 9, c, "chiseled_sandstone"), p.set(gate, 10, c, "cut_sandstone")
    p.set(gate, 9, c - 1, "red_wall_banner[facing=west]"), p.set(gate, 9, c + 1, "yellow_wall_banner[facing=west]")
    for z in (c - 4, c + 4):
        p.set(gate, 4, z, "smooth_sandstone_slab[type=top]"), p.set(gate, 5, z, "lantern")
    for z in (c - 1, c, c + 1):
        p.set(gate + 4, 5, z, "iron_bars")
        p.set(gate + 4, 4, z, "iron_bars")
    # Les guérites, à la pointe de chaque bastion.
    for sx in (-1, 1):
        for sz in (-1, 1):
            tip = max((q for q, d in far.items() if d >= H * batter and (q[0] - c) * sx > 0 and (q[1] - c) * sz > 0),
                      key=lambda q: (q[0] - c) * sx + (q[1] - c) * sz)
            sentry(p, tip[0] - sx, tip[1] - sz, H)
    # L'artillerie, et ses boulets.
    for z in range(2, N - 2):
        for x in range(N - 1, c, -1):
            d = far[x, z] - H * batter
            if 1.05 <= d < 2.05 and x > c + 8 and has(p, x + 1, H + 2, z) and z % 5 == 0:
                p.set(x + 1, H + 2, z, "air"), p.set(x + 1, H + 1, z, "smooth_sandstone_slab[type=bottom]")
                p.set(x, H + 1, z, "waterline:cannon[facing=east]")
                soft(p, x - 2, H + 1, z + 1, "barrel[facing=up]")
                break
    barracks(p, c - 9, c - 2, c - 9, c - 5)
    barracks(p, c - 9, c - 2, c + 5, c + 9)
    keep(p, c + 4, c)
    # Une rampe monte au rempart.
    for i in range(H):
        for z in (c + 10, c + 11):
            x = c - 6 + i
            for y in range(1, i + 1):
                paint(p, x, y, z, fort_stone)
            p.set(x, i + 1, z, "sandstone_stairs[facing=east]")
            for y in range(i + 2, max(H, i + 4) + 1):
                p.set(x, y, z, "air")
    p.dweller(c - 1, 1, c, "canonnier")
    p.dweller(c - 2, 1, c + 3, "matelot")
    return p.about()


def sentry(p, x, z, y):
    """Une guérite ronde, en encorbellement, coiffée d'une calotte."""
    for a, b in disc(x, z, 1.5):
        for up in range(1, 6):
            shell = (a, b) != (x, z)
            p.set(a, y + up, b, ("smooth_sandstone" if up in (1, 5) else CORAL(a, y + up, b)) if shell else "air")
        p.set(a, y + 6, b, "bricks" if (a, b) == (x, z) or abs(a - x) + abs(b - z) == 1 else "brick_slab[type=bottom]")
        for down in range(0, 3):
            soft(p, a, y - down, b, "smooth_sandstone")
    for a, b in ((x - 1, z), (x + 1, z), (x, z - 1), (x, z + 1)):
        p.set(a, y + 3, b, "air")
    p.set(x, y + 7, z, "brick_wall"), p.set(x, y + 8, z, "lightning_rod[facing=up]")
    c = N // 2
    if abs(x - c) >= abs(z - c):
        p.set(x + (1 if x < c else -1), y + 2, z, "air")
    else:
        p.set(x, y + 2, z + (1 if z < c else -1), "air")
    soft(p, x + (1 if x < c else -1), y + 1, z, "smooth_sandstone")


def barracks(p, x1, x2, z1, z2):
    """Un corps de logis bas, contre le rempart."""
    for x, z, _ in edge(x1, x2, z1, z2):
        pillar(p, x, 1, 4, z, WHITE)
    p.fill(x1 + 1, 0, z1 + 1, x2 - 1, 0, z2 - 1, "spruce_planks")
    quoins(p, x1, x2, z1, z2, 1, 4)
    p.fill(x1, 5, z1, x2, 5, z2, "dark_oak_planks")
    hip(p, x1 - 1, x2 + 1, z1 - 1, z2 + 1, 5, TILES, UNDER, True)
    south = z1 < N // 2
    wall, side = (z2, "south") if south else (z1, "north")
    p.door((x1 + x2) // 2, 1, wall, "dark_oak", OPPOSITE[side])
    for x in (x1 + 1, x2 - 1):
        p.set(x, 2, wall, "iron_bars")
    p.bed(x1 + 2, 1, z1 + 1 if south else z2 - 1, "red", "west")
    p.bed(x2 - 2, 1, z1 + 1 if south else z2 - 1, "red", "east")
    lantern(p, (x1 + x2) // 2, 4, (z1 + z2) // 2)


def keep(p, x, z):
    """Le donjon : une tour carrée, sa plateforme, son pavillon."""
    r, top = 4, 19
    for a, b, _ in edge(x - r, x + r, z - r, z + r):
        pillar(p, a, 1, top, b, CORAL if a not in (x - r, x + r) or b not in (z - r, z + r) else "cut_sandstone")
    for y in (6, 12, top - 1):
        p.fill(x - r + 1, y, z - r + 1, x + r - 1, y, z + r - 1, "spruce_planks")
    for y in (6, 12):
        for a, b, _ in edge(x - r, x + r, z - r, z + r):
            p.set(a, y, b, "smooth_sandstone")
    for a, b, side in edge(x - r - 1, x + r + 1, z - r - 1, z + r + 1):
        p.set(a, top - 1, b, f"smooth_sandstone_stairs[facing={OPPOSITE[side]},half=top]")
        p.set(a, top, b, CORAL(a, top, b))
        p.set(a, top + 1, b, CORAL(a, top, b) if (a + b) % 2 == 0 else "smooth_sandstone_slab[type=bottom]")
    p.fill(x - r, top, z - r, x + r, top, z + r, "air"), p.fill(x - r, top - 1, z - r, x + r, top - 1, z + r, "smooth_sandstone")
    p.door(x - r, 1, z, "dark_oak", "east")
    for y in (8, 14):
        for off in (-2, 2):
            for a, b in ((x - r, z + off), (x + r, z + off), (x + off, z - r), (x + off, z + r)):
                p.set(a, y, b, "iron_bars"), p.set(a, y + 1, b, "iron_bars")
    for y in range(1, top):
        p.set(x + r - 1, y, z + r - 1, "ladder[facing=north]")
    for y in (5, 11, 17):
        lantern(p, x, y, z)
    p.set(x - 1, 1, z + 3, "smithing_table"), p.set(x + 1, 1, z - 3, "barrel[facing=up]")
    p.bed(x + 1, 1, z - 2, "blue", "east")
    # Une tourelle de guet dans un angle, et le grand pavillon à la croix de Bourgogne.
    for a, b in disc(x + 2, z - 2, 1.5):
        pillar(p, a, top, top + 4, b, CORAL if (a, b) != (x + 2, z - 2) else "air")
        p.set(a, top + 5, b, "bricks")
    p.set(x + 2, top + 6, z - 2, "brick_slab[type=bottom]")
    p.set(x + 1, top, z - 2, "air"), p.set(x + 1, top + 1, z - 2, "air")
    pole = x - 1
    pillar(p, pole, top, top + 14, z, "stripped_spruce_log[axis=y]")
    for row in range(7):
        for col in range(1, 11):
            cross = abs(row - (col - 1) * 6 / 9) < .8 or abs(row - (6 - (col - 1) * 6 / 9)) < .8
            if z + col < N:
                p.set(pole, top + 14 - row, z + col, "red_wool" if cross else "white_wool")


def lighthouse():
    return braise.lighthouse(WHITE, TILES, "bricks", WOOD, OLD)
