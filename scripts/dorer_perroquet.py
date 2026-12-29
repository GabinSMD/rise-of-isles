#!/usr/bin/env python3
"""Peint le perroquet d'or, sur le plan du perroquet du jeu, en deux fois plus fin.

    python3 scripts/dorer_perroquet.py
"""
import pathlib

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[1] / "forge/src/main/resources/assets/waterline/textures/entity"


class Bird:
    """Une image de 64 sur 64, peinte boîte par boîte comme le modèle les déplie."""

    def __init__(self):
        self.image = Image.new("RGBA", (64, 64))

    def box(self, u, v, w, h, d, paint):
        """paint(face, x, y, largeur, hauteur) rend une couleur ; x et y en points fins, du haut à gauche."""
        faces = {"haut": (u + d, v, w, d), "bas": (u + d + w, v, w, d), "droite": (u, v + d, d, h),
                 "avant": (u + d, v + d, w, h), "gauche": (u + d + w, v + d, d, h), "dos": (u + 2 * d + w, v + d, w, h)}
        for face, (x0, y0, across, down) in faces.items():
            for x in range(across * 2):
                for y in range(down * 2):
                    colour = paint(face, x, y, across * 2, down * 2)
                    if colour:
                        self.image.putpixel((x0 * 2 + x, y0 * 2 + y), colour + (255,))


def shade(colour, by):
    return tuple(max(0, min(255, int(c * by))) for c in colour)


def grain(x, y):
    return 1 + ((x * 5 + y * 3) % 4 - 1.5) * .045


# corps, ventre, bout des ailes, queue
GOLD = ((234, 178, 44), (255, 226, 122), (255, 244, 196), (178, 112, 20))


def parrot():
    main, belly, tip, tail = GOLD
    bird = Bird()

    def body(face, x, y, w, h):
        front = face == "avant" or face == "bas" or face in ("droite", "gauche") and y > h * .6
        return shade(belly if front else main, grain(x, y) * (1 - .12 * y / h))

    def wing(face, x, y, w, h):
        part = y / h
        colour = main if part < .45 else belly if part < .6 else tip
        return shade(colour, grain(x, y) * (.94 if y % 3 == 2 else 1.02))

    def feathers(face, x, y, w, h):
        return shade(tail if y < h * .7 else tip, grain(x, y) * (.88 if x % 2 else 1))

    def head(face, x, y, w, h):
        side = face in ("droite", "gauche")
        if side:  # la joue claire, et l'œil vers le bec
            ahead = x if face == "gauche" else w - 1 - x
            if ahead == 1 and y in (2, 3) or ahead == 2 and y == 2:
                return (18, 16, 20)
            if ahead <= 2 and y >= 1:
                return shade((246, 240, 228), grain(x, y))
        return shade(main, grain(x, y))

    def brow(face, x, y, w, h):
        return shade(main, grain(x, y) * 1.05)

    def beak(face, x, y, w, h):
        return shade((58, 50, 52), 1.25 if y == 0 else grain(x, y))

    def leg(face, x, y, w, h):
        return shade((92, 80, 78), grain(x, y))

    bird.box(2, 8, 3, 6, 3, body)
    bird.box(22, 1, 3, 4, 1, feathers)
    bird.box(19, 8, 1, 5, 3, wing)
    bird.box(2, 2, 2, 3, 2, head)
    bird.box(10, 0, 2, 1, 4, brow)
    bird.box(11, 7, 1, 2, 1, beak)
    bird.box(16, 7, 1, 2, 1, beak)
    bird.box(14, 18, 1, 2, 1, leg)
    # La huppe est une simple feuille dressée, dont les trois dernières lignes sont dans la tête.
    # Courte : à pleine hauteur, on dirait une plume plantée sur le crâne.
    for x, height in enumerate((1, 2, 3, 4, 4, 3, 2, 1)):
        for y in range(7 - height, 10):
            colour = shade(tip if y < 5 else main, grain(x, y))
            for side in (0, 8):
                bird.image.putpixel((2 * 2 + (x if side else 7 - x) + side, (18 + 4) * 2 + y), colour + (255,))
    return bird.image


if __name__ == "__main__":
    parrot().save(OUT / "perroquet_or.png", optimize=True)
