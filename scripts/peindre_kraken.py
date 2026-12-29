#!/usr/bin/env python3
"""Peint la peau du kraken, à gros pixels. Tout est fait ici : rien ne vient de Minecraft, d'un autre mod, d'un film ni
d'un jeu.

    python3 scripts/peindre_kraken.py

Les cubes sont dans `KrakenClient` : chaque planche en suit le dépliage, aux mêmes places et aux mêmes tailles.
"""
import pathlib, random

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[1] / "forge/src/main/resources/assets/waterline/textures/entity/kraken"

# Peu de teintes, franches, comme les créatures du jeu. Le dos a le bleu sombre des grands fonds.
BACK = [0x26304A, 0x32405F, 0x405175, 0x4F638A, 0x60779F]
SPOT = [0x56919B, 0x7DC0B4]
BELLY = [0x8A6A78, 0xA98391, 0xC6A0A6, 0xDDBDB8]
SHELL = [0x7D7A6C, 0xA8A491, 0xCFCBB4, 0x3B3A38]
HORN = [0x6E6257, 0x968775, 0xC2B299]
EYE = [0x7A2E0B, 0xC9600F, 0xF2A21E, 0xFFD75A]
INK = 0x0B0A12


def rgb(value):
    return (value >> 16 & 255, value >> 8 & 255, value & 255, 255)


class Face:
    """Une face d'un cube, posée sur la planche."""

    def __init__(self, sheet, x, y, wide, tall):
        self.sheet, self.x, self.y, self.wide, self.tall = sheet, x, y, wide, tall

    def dot(self, x, y, colour):
        if 0 <= x < self.wide and 0 <= y < self.tall:
            self.sheet.putpixel((self.x + x, self.y + y), rgb(colour))

    def fill(self, ramp, dice, light=0., grain=1.):
        """De petites plaques de quelques pixels, plus sombres vers le bas : pas de dégradé."""
        cells = {}
        for y in range(self.tall):
            for x in range(self.wide):
                patch = cells.setdefault((x // 3, (y + x // 3 % 2) // 2), dice.random())
                k = .46 + light + .44 * grain * (patch - .5) + .14 * grain * (dice.random() - .5) - .22 * y / self.tall
                self.dot(x, y, ramp[max(0, min(len(ramp) - 1, int(k * len(ramp))))])

    def rim(self, colour):
        for x in range(self.wide):
            self.dot(x, self.tall - 1, colour)

    def spots(self, dice, count):
        """Des taches carrées, un cœur clair dans un anneau."""
        for _ in range(count):
            size = dice.choice((2, 3, 3, 4))
            x, y = dice.randrange(1, max(2, self.wide - size)), dice.randrange(1, max(2, self.tall - size))
            for i in range(size):
                for j in range(size):
                    if size > 2 and i in (0, size - 1) and j in (0, size - 1):
                        continue
                    heart = size > 2 and 0 < i < size - 1 and 0 < j < size - 1
                    self.dot(x + i, y + j, SPOT[heart])


def unfold(sheet, u, v, wide, tall, deep):
    """Le dépliage d'un cube du jeu."""
    return {"top": Face(sheet, u + deep, v, wide, deep), "bottom": Face(sheet, u + deep + wide, v, wide, deep),
            "right": Face(sheet, u, v + deep, deep, tall), "front": Face(sheet, u + deep, v + deep, wide, tall),
            "left": Face(sheet, u + deep + wide, v + deep, deep, tall),
            "back": Face(sheet, u + 2 * deep + wide, v + deep, wide, tall)}


def hide(sheet, dice, u, v, wide, tall, deep, spots):
    faces = unfold(sheet, u, v, wide, tall, deep)
    for name, face in faces.items():
        face.fill(BACK, dice, {"top": .16, "bottom": -.2}.get(name, .06))
        if name != "bottom":
            face.spots(dice, round(spots * face.wide * face.tall / 400))
        if name not in ("top", "bottom"):
            face.rim(BACK[0])
    return faces


# Où chaque largeur de tentacule est peinte : les mêmes places que `KrakenClient.Limb.SHEET`.
LIMB = {12: (0, 0), 11: (48, 0), 9: (92, 0), 10: (0, 24), 8: (40, 24), 7: (72, 24), 6: (100, 24),
        5: (0, 46), 4: (20, 46), 3: (36, 46), 2: (48, 46)}


def tentacle():
    """Un cube par largeur. La face de devant porte les ventouses."""
    dice = random.Random(4)
    sheet = Image.new("RGBA", (128, 64))
    for wide, (u, v) in LIMB.items():
        faces = unfold(sheet, u, v, wide, 12, wide)
        for name, face in faces.items():
            if name == "front":
                face.fill(BELLY, dice, .12, .8)
                for y in range(12):  # la peau du dos mord sur les bords
                    if wide > 4:
                        face.dot(0, y, BACK[1 + y % 2])
                        face.dot(wide - 1, y, BACK[1 + (y + 1) % 2])
                    if y % 6 == 5:
                        for x in range(1, wide - 1):
                            face.dot(x, y, BELLY[0])
            else:
                face.fill(BACK, dice, .1)
                if name in ("back", "left", "right") and wide > 5:
                    face.spots(dice, 1 + (name == "back"))
                if name not in ("top", "bottom"):
                    for x in range(face.wide):  # un pli à chaque cube
                        face.dot(x, 11, BACK[0])
    for u, size in ((64, 3), (72, 2)):
        for name, face in unfold(sheet, u, 46, size, size, 1).items():
            for y in range(face.tall):
                for x in range(face.wide):
                    face.dot(x, y, BELLY[3] if name == "front" else BELLY[1])
            if name == "front":
                if size == 3:
                    face.dot(1, 1, INK)
                else:
                    face.dot(1, 1, BELLY[0])
    sheet.save(OUT / "tentacule.png", optimize=True)


def head():
    dice = random.Random(11)
    sheet = Image.new("RGBA", (256, 128))
    glow = Image.new("RGBA", (256, 128), (0, 0, 0, 255))
    face = hide(sheet, dice, 0, 0, 30, 30, 28, .8)["front"]
    for y in range(19, 30):  # la gorge, plus pâle, en marches
        for x in range(4 + max(0, 23 - y), 26 - max(0, 23 - y)):
            face.dot(x, y, BELLY[max(0, min(3, int(1.2 + 1.6 * dice.random() - (y > 27))))])
    mantle = hide(sheet, dice, 0, 58, 40, 28, 36, 1.4)
    for sx, sy, long in ((11, 5, 12), (15, 6, 10), (19, 8, 7)):  # trois vieilles balafres
        for i in range(long):
            mantle["front"].dot(sx + i // 3, sy + i, BELLY[3 if 0 < i < long - 1 else 1])
            mantle["front"].dot(sx + i // 3 + 1, sy + i, BACK[0])
    hide(sheet, dice, 116, 0, 30, 18, 28, 1.4)
    hide(sheet, dice, 152, 58, 16, 12, 16, 1.)

    for u, wide, tall in ((152, 14, 22), (220, 10, 14)):  # la nageoire : le corps, puis la palme plus claire
        for name, side in unfold(sheet, u, 86, wide, tall, 2).items():
            side.fill(BACK, dice, .22 if wide == 10 else .1)
            for y in range(side.tall if name in ("front", "back") else 0):
                for x in range(wide):
                    out = x if name == "front" else wide - 1 - x  # zéro contre le corps
                    if out % 5 == 4:
                        side.dot(x, y, BACK[0])  # les rayons
                    if wide == 10 and out > 7:
                        side.dot(x, y, SPOT[0])

    ball = unfold(sheet, 188, 86, 9, 9, 6)
    shine = unfold(glow, 188, 86, 9, 9, 6)["front"]
    for name, side in ball.items():
        for y in range(side.tall):
            for x in range(side.wide):
                side.dot(x, y, BACK[0] if name != "front" else EYE[0])
    for y in range(1, 8):
        for x in range(1, 8):
            ring = max(abs(x - 4), abs(y - 4))
            slit = abs(y - 4) <= 1 and abs(x - 4) <= 2 or y == 4 and ring <= 3  # une fente couchée, celle des poulpes
            colour = INK if slit else EYE[1] if ring == 3 else EYE[2] if y > 3 else EYE[3]
            ball["front"].dot(x, y, colour)
            if not slit:
                shine.sheet.putpixel((shine.x + x, shine.y + y), tuple(c * 6 // 10 for c in rgb(colour)[:3]) + (255,))
    ball["front"].dot(2, 2, 0xFFF6DC)

    for side in unfold(sheet, 152, 110, 12, 4, 9).values():
        side.fill(BACK, dice, -.04)
    for name, side in unfold(sheet, 194, 110, 3, 8, 3).items():
        for y in range(side.tall):
            for x in range(side.wide):
                side.dot(x, y, HORN[2 if name == "top" or y < 2 else 1 if y < 5 else 0])
    for name, side in unfold(sheet, 206, 110, 4, 4, 2).items():
        side.fill(SHELL[:3], dice, .2)
        if name == "front":
            for x, y in ((1, 1), (2, 1), (1, 2), (2, 2)):
                side.dot(x, y, SHELL[3])
    sheet.save(OUT / "tete.png", optimize=True)
    glow.save(OUT / "tete_lueur.png", optimize=True)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    tentacle()
    head()
