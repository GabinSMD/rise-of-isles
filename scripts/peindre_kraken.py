#!/usr/bin/env python3
"""Peint la peau du kraken. Tout est fait ici : rien ne vient de Minecraft, d'un autre mod, d'un film ni d'un jeu.

    python3 scripts/peindre_kraken.py

La forme, elle, est calculée par le jeu (`KrakenClient`). Un point vaut à peu près un seizième de bloc, comme ailleurs.
"""
import math, pathlib, random

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[1] / "forge/src/main/resources/assets/waterline/textures/entity/kraken"

# Du fond de mer à la lumière. Peu de teintes, franches : c'est ce qui fait tenir la peau avec le reste du jeu.
BACK = [0x1B0D18, 0x28111F, 0x381627, 0x4A1D2E, 0x5F2835, 0x77373D, 0x934E49]
BELLY = [0x5B3A3C, 0x7B5450, 0x9C7064, 0xB98E7B, 0xD2AE97, 0xE4CBB2]


def rgb(value):
    return value >> 16 & 255, value >> 8 & 255, value & 255


def shade(ramp, k, dither=0.):
    """La teinte de la rampe pour une clarté de 0 à 1."""
    return rgb(ramp[max(0, min(len(ramp) - 1, int(k * len(ramp) + dither)))])


class Clouds:
    """Des taches douces, qui se raccordent d'un bord à l'autre."""

    def __init__(self, seed, wide, tall, cell):
        dice = random.Random(seed)
        self.cell, self.columns = cell, max(1, wide // cell)
        self.grid = [[dice.random() for _ in range(self.columns)] for _ in range(tall // cell + 2)]

    def at(self, x, y):
        gx, gy = x / self.cell, y / self.cell
        i, j = int(gx), int(gy)
        fx, fy = (f * f * (3 - 2 * f) for f in (gx - i, gy - j))
        pick = lambda a, b: self.grid[min(b, len(self.grid) - 1)][a % self.columns]
        top = pick(i, j) * (1 - fx) + pick(i + 1, j) * fx
        low = pick(i, j + 1) * (1 - fx) + pick(i + 1, j + 1) * fx
        return top * (1 - fy) + low * fy


def spots(seed, wide, tall, count, least, most):
    """Des ocelles : un cœur sombre dans un anneau clair."""
    dice = random.Random(seed)
    return [(dice.randrange(wide), dice.randrange(tall), dice.uniform(least, most)) for _ in range(count)]


def ringed(marks, wide, x, y):
    for sx, sy, size in marks:
        gap = abs(x - sx)
        far = math.hypot(min(gap, wide - gap), y - sy)
        if far < size:
            return -.22 if far < size * .55 else .24
    return 0


def tentacle():
    """128 de tour, 448 de long, la racine en haut. Le dessous est au milieu. En bas, une ventouse."""
    wide, tall = 128, 448
    image = Image.new("RGBA", (128, 512))
    broad, fine = Clouds(1, wide, tall, 32), Clouds(2, wide, tall, 8)
    marks = spots(3, wide, tall, 60, 3, 6)
    dice = random.Random(4)
    for y in range(tall):
        for x in range(wide):
            under = abs(x - 64) / 64  # 0 dessous, 1 sur le dos
            grain = dice.random() - .5
            edge = .36 + .06 * math.sin(y * .21) + .05 * (fine.at(x, y) - .5)
            if under < edge:
                k = .35 + .5 * (1 - under / edge) + .3 * (broad.at(x, y) - .5) + .08 * math.sin(y * .8)
                colour = shade(BELLY, k, grain * .8)
            else:
                # Des plis en travers, comme une trompe.
                fold = .1 * math.sin(y * .55 + 3 * fine.at(x, y))
                k = .25 + .38 * broad.at(x, y) + .22 * fine.at(x, y) + fold - .16 * (under - edge)
                k += ringed(marks, wide, x, y) if under > edge + .1 else 0
                colour = shade(BACK, k, grain * .7)
            image.putpixel((x, y), colour + (255,))
    for y in range(64):
        for x in range(64):
            far = math.hypot(x - 31.5, y - 31.5) / 32
            way = math.atan2(y - 31.5, x - 31.5)
            k = .95 if far > .8 else .7 if far > .62 else .12 + .3 * far + .06 * math.cos(way * 12)
            image.putpixel((x, 448 + y), shade(BELLY, k, (dice.random() - .5) * .5) + (255,))
    image.save(OUT / "tentacule.png", optimize=True)


def mantle():
    """512 de tour, 384 de haut, la gorge en haut de l'image. Le milieu regarde le navire."""
    wide, tall = 512, 384
    image = Image.new("RGBA", (wide, tall))
    broad, mid, fine = Clouds(5, wide, tall, 64), Clouds(6, wide, tall, 16), Clouds(7, wide, tall, 4)
    marks = spots(8, wide, tall, 130, 4, 11)
    dice = random.Random(9)
    # De vieilles balafres, celles de navires qui se sont défendus.
    scars = [(dice.randrange(150, 360), dice.randrange(90, 300), dice.uniform(-.6, .6), dice.randrange(30, 70))
             for _ in range(7)]
    for y in range(tall):
        for x in range(wide):
            front = max(0., 1 - abs(x - 256) / 150)
            grain = dice.random() - .5
            k = .2 + .42 * broad.at(x, y) + .2 * mid.at(x, y) + .14 * fine.at(x, y)
            k += .07 * math.cos((x - 256) * 2 * math.pi / 64)      # les plis du manteau
            k += ringed(marks, wide, x, y)
            throat = max(0., 1 - y / 120) * front                  # la gorge est plus pâle
            if throat > .45 + .25 * (mid.at(x, y) - .5):
                colour = shade(BELLY, .1 + .55 * throat + .3 * (mid.at(x, y) - .5), grain * .7)
            else:
                colour = shade(BACK, k, grain * .6)
            for sx, sy, lean, long in scars:
                if 0 <= y - sy < long:
                    off = abs(x - sx - lean * (y - sy) - 2 * math.sin((y - sy) * .3))
                    if off < 1.5:
                        colour = rgb(0xC79A86)
                    elif off < 3:
                        colour = rgb(0x24101C)
            image.putpixel((x, y), colour + (255,))
    image.save(OUT / "manteau.png", optimize=True)


def eye():
    """L'œil, et à part ce qui luit la nuit."""
    size = 64
    plain, glow = Image.new("RGBA", (size, size)), Image.new("RGBA", (size, size), (0, 0, 0, 255))
    dice = random.Random(10)
    for y in range(size):
        for x in range(size):
            dx, dy = (x - 31.5) / 32, (y - 31.5) / 32
            far, way = math.hypot(dx, dy), math.atan2(dy, dx)
            slit = abs(dy) / .16 + abs(dx) / .62  # une fente couchée, comme chez les pieuvres
            iris = far < .74
            if slit < 1:
                colour = rgb(0x0A0508)
            elif iris:
                k = 1 - far / .74 + .22 * math.sin(way * 17) * far + .2 * (dice.random() - .5)
                ramp = [0x6E2A0E, 0xA84A10, 0xD97B16, 0xF2AE2E, 0xFFE07A]
                colour = shade(ramp, .15 + .75 * k)
                if far > .68:
                    colour = rgb(0x3A140A)
            else:
                colour = shade(BACK, .25 + .2 * dice.random())
            plain.putpixel((x, y), colour + (255,))
            if iris and slit >= 1 and far < .68:
                glow.putpixel((x, y), tuple(round(c * .5) for c in colour) + (255,))
            if math.hypot(dx + .3, dy + .34) < .1:
                plain.putpixel((x, y), (255, 246, 220, 255))
    plain.save(OUT / "oeil.png", optimize=True)
    glow.save(OUT / "oeil_lueur.png", optimize=True)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    tentacle()
    mantle()
    eye()
