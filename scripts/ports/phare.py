"""Le phare d'une île : une tour de pierre chaulée, cerclée de toile, une galerie et son feu.

La porte est vers l'est, et la couche 0 est la première au-dessus du sol. La laine rouge prend la couleur de
l'équipage, ou le gris pour un phare public : ne pas en mettre ailleurs que sur les bandes.
"""
import math

from .etabli import Piece, blend, disc, paint, worn

CREW = "red_wool"
ROCK = blend(("stone_bricks", 4), ("cobblestone", 3), ("andesite", 2), ("mossy_cobblestone", 1))
LIME = worn(blend(("calcite", 5), ("diorite", 1)), blend(("stone_bricks", 2), ("cobblestone", 1)), .32, foot=1.2)
MIDDLE, TOP = 4, 18


def girth(y):
    return 4.2 if y < 4 else 3.7 if y < 10 else 3.2


def lighthouse():
    p = Piece(9, 30, 9, air=False)
    for y in range(TOP):
        stuff = ROCK if y < 4 else CREW if y in (8, 9, 14, 15) else LIME
        for x, z in disc(MIDDLE, MIDDLE, girth(y)):
            wall = math.hypot(x - MIDDLE, z - MIDDLE) > girth(y) - 1.15
            paint(p, x, y, z, stuff if wall else "air")
        if y in (4, 10):  # un rebord là où la tour s'affine
            for x, z in disc(MIDDLE, MIDDLE, girth(y - 1)):
                if (x, y, z) not in p.cells:
                    p.set(x, y, z, "stone_brick_slab[type=bottom,waterlogged=false]")
    for y in range(TOP + 1):  # l'échelle, et le mur qui la tient
        if y < TOP:
            paint(p, 1, y, MIDDLE, ROCK if y < 4 else CREW if y in (8, 9, 14, 15) else LIME)
        p.set(2, y, MIDDLE, "ladder[facing=east,waterlogged=false]")
    for y in (6, 12):
        for z in (1, 7):
            p.set(MIDDLE, y, z, "glass")
            p.set(MIDDLE, y + 1, z, "glass")
    p.door(8, 0, MIDDLE, "spruce", "west")
    p.set(8, 2, MIDDLE, "stripped_spruce_log[axis=z]")
    p.set(7, 2, MIDDLE, "air")
    p.set(MIDDLE, 0, 2, "barrel[facing=up]"), p.set(MIDDLE, 1, 2, "lantern[hanging=false]")
    p.set(5, 0, 6, "barrel[facing=south]"), p.set(MIDDLE, 0, 6, "crafting_table")
    # La galerie, sur ses consoles.
    for x, z in disc(MIDDLE, MIDDLE, 4.2):
        far = math.hypot(x - MIDDLE, z - MIDDLE)
        if (x, z) != (2, MIDDLE):
            p.set(x, TOP, z, "spruce_planks")
        if far > 3.2:
            p.set(x, TOP - 1, z, "spruce_slab[type=top,waterlogged=false]")
            p.set(x, TOP + 1, z, "spruce_fence")
    # Le feu, sous verre.
    for x in (3, 4, 5):
        for z in (3, 4, 5):
            corner = x != MIDDLE and z != MIDDLE
            p.fill(x, TOP + 1, z, x, TOP + 3, z, "stripped_spruce_log[axis=y]" if corner else "glass")
    p.fill(MIDDLE, TOP + 1, MIDDLE, MIDDLE, TOP + 3, MIDDLE, "glowstone")
    for up, r in ((4, 2.9), (5, 1.9), (6, .9)):
        for x, z in disc(MIDDLE, MIDDLE, r):
            edge = math.hypot(x - MIDDLE, z - MIDDLE) > r - .95
            p.set(x, TOP + up, z, "dark_oak_slab[type=bottom,waterlogged=false]" if edge and up < 6 else "dark_oak_planks")
    p.set(MIDDLE, TOP + 7, MIDDLE, "spruce_fence")
    return p
