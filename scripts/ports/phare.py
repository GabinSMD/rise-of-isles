"""Le phare d'une île, à la façon du XVIIe siècle : une grosse tour de pierre nue, et un feu de bois à son sommet.

Pas de bandes peintes ni de lentille de verre : elles viennent des siècles suivants (Chassiron, bâti sans elles, n'a
reçu les siennes que vers 1930). On le reconnaît à sa fumée le jour, à ses flammes la nuit, et à sa toile.

La porte est vers l'est, et la couche 0 est la première au-dessus du sol. La laine rouge prend la couleur de
l'équipage, ou le gris pour un phare public : ne pas en mettre ailleurs que sur la toile.
"""
import math

from .etabli import Piece, blend, cloud, disc, grain, paint, soft

CREW = "red_wool"
M, TOP = 5, 17  # le milieu, et le plancher de la galerie


def rubble(x, y, z):
    """Un moellon plus sombre et moussu au pied, plus clair en haut, par plaques."""
    damp = cloud(x, y, z, 3, 7) + .5 / (y + 1)
    if damp > .72:
        return "mossy_cobblestone" if grain(x, y, z, 3) < .6 else "mossy_stone_bricks"
    return blend(("stone_bricks", 4), ("cobblestone", 3), ("andesite", 2), ("stone", 2), ("cracked_stone_bricks", 1))(x, y, z)


def girth(y):
    return 4.5 if y < 2 else 4.2 if y < 5 else 3.7 if y < 12 else 3.2


def lighthouse():
    p = Piece(11, 30, 11, air=False)
    for y in range(TOP):
        r = girth(y)
        for x, z in disc(M, M, r):
            paint(p, x, y, z, rubble if math.hypot(x - M, z - M) > r - 1.15 else "air")
    for y in (5, 12):  # un cordon de pierre là où la tour s'affine
        for x, z in disc(M, M, girth(y - 1)):
            soft(p, x, y, z, "stone_brick_slab[type=bottom,waterlogged=false]")
    # Trois contreforts ; la porte tient lieu du quatrième.
    for dx, dz, face in ((-1, 0, "east"), (0, -1, "south"), (0, 1, "north")):
        for out, high in ((4, 8), (5, 4)):
            x, z = M + out * dx, M + out * dz
            for y in range(high):
                p.set(x, y, z, rubble(x, y, z))
            p.set(x, high, z, f"stone_brick_stairs[facing={face},half=bottom,shape=straight,waterlogged=false]")
    # L'échelle, et le mur qui la tient.
    for y in range(TOP + 1):
        if y < TOP:
            paint(p, 2, y, M, rubble)
        p.set(3, y, M, "ladder[facing=east,waterlogged=false]")
    # Des meurtrières, sous un linteau de bois.
    for y, out in ((9, 3), (14, 3)):
        for z in (M - out, M + out):
            for up in (0, 1):
                p.set(M, y + up, z, "iron_bars[east=true,west=true,north=false,south=false,waterlogged=false]")
            p.set(M, y + 2, z, "stripped_spruce_log[axis=x]")
    # La porte, son porche et la réserve de bois.
    for z in (M - 1, M + 1):
        for y in (0, 1):
            p.set(9, y, z, rubble(9, y, z))
        p.set(9, 2, z, "stripped_dark_oak_log[axis=x]")
    p.door(9, 0, M, "spruce", "west")
    for z in (M - 1, M, M + 1):
        p.set(9, 3, z, "dark_oak_stairs[facing=west,half=bottom,shape=straight,waterlogged=false]")
        p.set(8, 4, z, "dark_oak_stairs[facing=west,half=bottom,shape=straight,waterlogged=false]")
        p.set(8, 3, z, "dark_oak_planks")
    p.set(9, 2, M, "stripped_dark_oak_log[axis=z]")
    for y in (0, 1, 2):
        p.set(8, y, M, "air"), p.set(7, y, M, "air")
    for z in (8, 9):
        p.set(8, 0, z, "spruce_log[axis=x]")
    p.set(9, 0, 8, "spruce_log[axis=x]"), p.set(8, 1, 8, "spruce_log[axis=x]")
    p.set(9, 0, 2, "barrel[facing=up]"), p.set(8, 0, 1, "barrel[facing=east]")
    # Dedans : de quoi veiller, et du bois pour la nuit.
    p.set(M, 0, 3, "barrel[facing=up]"), p.set(M, 1, 3, "lantern[hanging=false]")
    p.set(M, 0, 7, "spruce_log[axis=x]"), p.set(6, 0, 7, "spruce_log[axis=x]"), p.set(M, 1, 7, "spruce_log[axis=x]")
    # La galerie, en encorbellement derrière son parapet.
    for x, z in disc(M, M, 4.3):
        far = math.hypot(x - M, z - M)
        side = ("west" if x > M else "east") if abs(x - M) >= abs(z - M) else "north" if z > M else "south"
        if far > 3.2:
            soft(p, x, TOP - 1, z, f"stone_brick_stairs[facing={side},half=top,shape=straight,waterlogged=false]")
            p.set(x, TOP, z, rubble(x, TOP, z))
            if (x + z) % 2:  # des créneaux usés
                p.set(x, TOP + 1, z, "stone_bricks" if grain(x, 1, z) < .7 else "cobblestone")
            else:
                p.set(x, TOP + 1, z, "stone_brick_slab[type=bottom,waterlogged=false]")
        elif (x, z) != (3, M):
            p.set(x, TOP, z, "spruce_planks")
    # Le feu, à l'air libre dans sa cage de fer, sur un socle. Le foin dessous fait monter la fumée très haut.
    for x in (4, 5, 6):
        for z in (4, 5, 6):
            p.set(x, TOP + 1, z, "stone_bricks" if (x, z) != (M, M) else "hay_block[axis=y]")
            p.set(x, TOP + 2, z, "campfire[facing=south,lit=true,signal_fire=%s,waterlogged=false]"
                  % ("true" if (x, z) == (M, M) else "false"))
    # Quatre piles et un toit d'ardoise percé, par où sort la fumée.
    for x in (3, 7):
        for z in (3, 7):
            for y in range(TOP + 1, TOP + 5):
                p.set(x, y, z, "stone_bricks" if y < TOP + 2 else "stone_brick_wall[up=true]")
    for up, r in ((5, 3.7), (6, 2.9), (7, 1.5)):
        for x, z in disc(M, M, r):
            far = math.hypot(x - M, z - M)
            if far >= 1 and (up < 7 or far < 1.5):
                side = ("west" if x > M else "east") if abs(x - M) >= abs(z - M) else "north" if z > M else "south"
                if far > r - 1:
                    p.set(x, TOP + up, z, f"deepslate_tile_stairs[facing={side},half=bottom,shape=straight,waterlogged=false]")
                elif up == 5 and far > 1.5:
                    p.set(x, TOP + up, z, "deepslate_tiles")
    # Le pavillon, à sa hampe, et deux toiles pendues sous la galerie.
    for y in range(TOP + 1, TOP + 10):
        p.set(9, y, M, "stripped_spruce_log[axis=y]" if y == TOP + 1 else "spruce_fence")
    for y in (TOP + 7, TOP + 8, TOP + 9):
        for z in range(M + 1, M + 5):
            if z < M + 4 or y != TOP + 8:  # fendu, comme une flamme
                p.set(9, y, z, CREW)
    for z in (M - 2, M + 2):
        for y in range(TOP - 5, TOP - 1):
            p.set(8, y, z, CREW)
    return p
