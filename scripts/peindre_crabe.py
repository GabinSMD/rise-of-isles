#!/usr/bin/env python3
"""Peint les crabes, pixel par pixel, sur le patron de CrabClient (64 × 48).

    python3 scripts/peindre_crabe.py
"""
import pathlib, random

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parent.parent / "forge/src/main/resources/assets/waterline/textures/entity"


def box(image, u, v, w, h, d, top, side, under, seed, spots=None):
    """Les six faces d'un cube, au patron de Minecraft, avec un grain et une arête sombre."""
    rng = random.Random(seed)

    def face(x0, y0, x1, y1, colour, edge):
        for y in range(y0, y1):
            for x in range(x0, x1):
                shade = rng.choice((-10, -4, 0, 0, 5)) - (22 if edge and y == y1 - 1 and y1 - y0 > 1 else 0)
                image.putpixel((x, y), tuple(max(0, min(255, c + shade)) for c in colour) + (255,))
    face(u + d, v, u + d + w, v + d, top, False)
    face(u + d + w, v, u + d + 2 * w, v + d, under, False)
    face(u, v + d, u + 2 * (d + w), v + d + h, side, True)
    for x, y in spots or ():
        image.putpixel((u + d + x, v + y), tuple(min(255, c + 45) for c in top) + (255,))


def crab(shell, belly, leg, claw, eggs):
    image = Image.new("RGBA", (64, 48))
    dark = tuple(int(c * .78) for c in shell)
    box(image, 0, 0, 12, 4, 8, shell, dark, belly, 1, [(1, 2), (10, 2), (2, 6), (9, 6)])
    box(image, 0, 12, 10, 1, 6, tuple(min(255, c + 14) for c in shell), shell, shell, 2, [(2, 1), (7, 1), (4, 3), (5, 3), (3, 5), (7, 4)])
    for x in range(9, 19):  # la bouche, sur le devant
        if x % 2:
            image.putpixel((x + 1, 10), tuple(int(c * .45) for c in shell) + (255,))
    box(image, 0, 20, 5, 1, 1, leg, leg, leg, 3)
    box(image, 12, 20, 1, 4, 1, leg, leg, leg, 4)
    for x in range(12, 16):  # le bout des pattes
        image.putpixel((x, 24), tuple(int(c * .55) for c in leg) + (255,))
    box(image, 32, 12, 4, 2, 2, leg, leg, leg, 5)
    box(image, 32, 16, 4, 3, 5, claw, tuple(int(c * .85) for c in claw), belly, 6)
    box(image, 50, 16, 3, 1, 3, claw, claw, belly, 7)
    box(image, 40, 0, 1, 3, 1, leg, leg, leg, 8)
    box(image, 44, 0, 2, 2, 2, (28, 24, 30), (28, 24, 30), (28, 24, 30), 9)
    for x, y in ((46, 2), (48, 2), (46, 0)):
        image.putpixel((x, y), (240, 236, 220, 255))
    box(image, 0, 28, 8, 3, 5, eggs, tuple(int(c * .8) for c in eggs), eggs, 10,
        [(x, y) for x in range(0, 8, 2) for y in range(0, 5, 2)])
    return image


crab((186, 72, 44), (222, 176, 128), (160, 58, 40), (206, 92, 52), (226, 150, 60)).save(OUT / "crabe.png")
crab((92, 52, 92), (190, 150, 150), (74, 42, 78), (134, 66, 98), (232, 158, 66)).save(OUT / "crabe_geant.png")
