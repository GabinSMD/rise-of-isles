"""Ce que Port-Braise garde de son premier dessin : la grue à cage d'écureuil, et la coque en chantier."""
from .etabli import *

LOG = "dark_oak_log"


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


def slip():
    """Un brigantin en membrures sur sa cale, étayé, à moitié bordé."""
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
    for x in (0, 30):
        for z in (16,):
            pillar(p, x, 1, 3, z, "dark_oak_fence")
            p.set(x, 4, z, "lantern")
    return p
