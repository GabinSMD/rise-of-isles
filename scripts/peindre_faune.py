#!/usr/bin/env python3
"""Peint la baleine à bosse et la tortue géante, à gros pixels. Tout est fait ici : rien ne vient de Minecraft, d'un
autre mod, d'un film ni d'un jeu.

    python3 scripts/peindre_faune.py

Les cubes sont dans `NatureClient` : chaque planche en suit le dépliage, aux mêmes places.
"""
import random

from PIL import Image

from peindre_creatures import INK, Sheet, clear
from peindre_kraken import OUT as KRAKEN, unfold

OUT = KRAKEN.parent / "nature"

SLATE = [0x1D2733, 0x283544, 0x344557, 0x42566A, 0x5A7086]
FOAM = [0x8FA0A8, 0xB4C2C6, 0xD3DDDD, 0xEEF3EF]
BARNACLE = [0x8E8872, 0xB9B296, 0xDDD7BC]
HORN = [0x3A2C1C, 0x54402A, 0x6E5637, 0x8A6E47, 0xA98B5C]
HIDE = [0x4A4A38, 0x5F5E47, 0x767457, 0x8F8C6B, 0xA9A581]
PLASTRON = [0x8E7440, 0xAF9254, 0xCDB372, 0xE2CE95]
MOSS = [0x2C4A1E, 0x3E6629, 0x558537, 0x74A54A]


class Animal(Sheet):
    def save(self):
        self.image.save(OUT / f"{self.name}.png", optimize=True)


def white_below(face, dice, first, rough=2):
    """Le ventre blanc, au bord irrégulier."""
    for x in range(face.wide):
        edge = first + dice.randrange(rough + 1)
        for y in range(edge, face.tall):
            face.dot(x, y, FOAM[1 if y == edge else 2 + (x + y) % 2])


def grooves(face, first, along_x):
    """Les longs plis de sa gorge."""
    for y in range(face.tall):
        for x in range(face.wide):
            if y >= first and (y - first if along_x else x) % 3 == 1:
                face.dot(x, y, FOAM[0])


def barnacles(face, dice, count):
    for _ in range(count):
        x, y = dice.randrange(max(1, face.wide - 1)), dice.randrange(max(1, face.tall - 1))
        face.dot(x, y, BARNACLE[2])
        face.dot(x + 1, y, BARNACLE[1])
        face.dot(x, y + 1, BARNACLE[0])


def whale():
    s = Animal("baleine", 128, 128, 71)
    dice = s.dice
    trunk = s.box(0, 0, 16, 14, 20, SLATE, .05)
    for side in ("left", "right"):
        white_below(trunk[side], dice, 9)
        grooves(trunk[side], 10, True)
    head = s.box(0, 34, 14, 8, 18, SLATE, .05)
    snout = s.box(72, 0, 10, 6, 3, SLATE, .08)
    jaw = s.box(0, 60, 15, 5, 18, SLATE, -.02)
    for side in ("left", "right", "front"):
        white_below(jaw[side], dice, 2, 1)
        grooves(jaw[side], 2, side != "front")
        for x in range(jaw[side].wide):  # la lèvre
            jaw[side].dot(x, 0, INK if side != "front" else SLATE[0])
    for face in (trunk["bottom"], jaw["bottom"]):
        for y in range(face.tall):
            for x in range(face.wide):
                face.dot(x, y, FOAM[0] if x % 3 == 1 else FOAM[2 + (x + y) % 2])
    for side, eye in (("right", 14), ("left", 2)):  # un petit œil, au coin de la bouche
        face = head[side]
        for x in range(eye - 1, eye + 3):
            face.dot(x, 5, SLATE[4])
        face.dot(eye, 6, INK)
        face.dot(eye + 1, 6, INK)
        face.dot(eye if side == "left" else eye + 1, 6, 0xFFFFFF)
    for x in (6, 7):  # l'évent
        for y in (11, 12):
            head["top"].dot(x, y, INK)
        head["top"].dot(x, 13, SLATE[4])
    barnacles(head["top"], dice, 5)
    barnacles(snout["front"], dice, 3)
    barnacles(snout["top"], dice, 1)
    barnacles(jaw["front"], dice, 2)
    s.box(92, 34, 2, 1, 2, SLATE[2:], .3, dark=False)
    rear = s.box(0, 83, 13, 11, 14, SLATE, .05)
    for side in ("left", "right"):
        white_below(rear[side], dice, 8)
    for y in range(14):
        for x in range(13):
            rear["bottom"].dot(x, y, FOAM[2 if (x + y) % 3 else 1])
    for x, y, long in ((3, 5, 9), (9, 8, 7), (5, 12, 6)):  # de vieilles balafres
        for i in range(long):
            trunk["top"].dot(x + i // 3, y + i, SLATE[4])
    s.box(100, 0, 2, 3, 5, SLATE, 0)
    s.box(72, 10, 8, 8, 12, SLATE, .05)
    s.box(66, 34, 4, 5, 8, SLATE, 0)
    fluke = s.box(66, 48, 13, 2, 8, SLATE, .02, dark=False)
    fin = s.box(66, 60, 20, 2, 6, SLATE, .02, dark=False)
    for part, last in ((fluke, 13), (fin, 20)):  # blanc dessous, et le bord en dents de scie
        under, over = part["bottom"], part["top"]
        for y in range(under.tall):
            for x in range(under.wide):
                rim = y in (0, under.tall - 1) or x == last - 1
                under.dot(x, y, SLATE[2] if rim and (x + y) % 3 else FOAM[2 + (x * 3 + y) % 2])
        for x in range(over.wide):
            over.dot(x, 0 if part is fluke else over.tall - 1, SLATE[4 if x % 3 else 1])
    for x in range(14, 20):  # le bout de ses nageoires est blanc
        for y in range(6):
            if (x + y) % 4 or x > 17:
                fin["top"].dot(x, y, FOAM[2 if (x + y) % 3 else 1])
    s.save()


def plates(face, dice, wide, tall, shift=0):
    """Les plaques de la carapace : des anneaux, plus clairs vers le milieu, un joint sombre."""
    for y in range(face.tall):
        for x in range(face.wide):
            u, v = (x + shift) % wide, y % tall
            edge = min(u, v, wide - 1 - u, tall - 1 - v) if tall > 1 else 1
            face.dot(x, y, HORN[0] if u == 0 or v == 0 else HORN[min(4, 1 + edge + (dice.random() < .18))])


def tortoise(mossy):
    s = Animal("tortue_mousse" if mossy else "tortue", 128, 96, 90 + mossy)
    dice = s.dice
    rim = s.box(0, 0, 16, 3, 20, HORN[1:], .05)
    for name in ("front", "back", "left", "right"):
        for x in range(rim[name].wide):
            for y in range(3):
                rim[name].dot(x, y, HORN[0] if x % 4 == 0 else HORN[3 - y + (x % 4 == 2)])
    plates(rim["top"], dice, 4, 4)
    dome = s.box(0, 23, 14, 5, 17, HORN, .1)
    for name in ("left", "right"):
        plates(dome[name], dice, 6, 5, 3)
    for name in ("front", "back"):
        plates(dome[name], dice, 5, 5, 3)
    plates(dome["top"], dice, 7, 6)
    crown = s.box(0, 45, 10, 2, 12, HORN[1:], .2)
    plates(crown["top"], dice, 5, 6, 3)
    for name in ("front", "back", "left", "right"):
        for x in range(crown[name].wide):
            crown[name].dot(x, 1, HORN[1 if x % 5 else 0])
            crown[name].dot(x, 0, HORN[3 if x % 5 else 1])
    s.box(0, 59, 12, 2, 16, PLASTRON, 0)
    s.box(64, 23, 4, 4, 8, HIDE, .05, dark=False)
    head = s.box(64, 35, 6, 6, 7, HIDE, .12, dark=False)
    for side, eye in (("right", 4), ("left", 1)):
        face = head[side]
        face.dot(eye, 1, HIDE[0])
        face.dot(eye + 1, 1, HIDE[0])
        face.dot(eye, 2, INK)
        face.dot(eye + 1, 2, INK)
        face.dot(eye + (side == "left"), 2, 0xF4E8B8)
        for x in range(7):  # un bec, et un sourire
            near = x if side == "left" else 6 - x
            if near < 5:
                face.dot(x, 4 if near < 4 else 3, HIDE[0])
    front = head["front"]
    for x in range(6):
        front.dot(x, 4, HIDE[0])
        if x in (0, 5):
            front.dot(x, 2, INK)
    front.dot(2, 2, HIDE[0])
    front.dot(3, 2, HIDE[0])
    leg = s.box(64, 48, 5, 7, 5, HIDE, 0)
    for name in ("front", "back", "left", "right"):  # de grosses écailles, puis les ongles
        for x in range(5):
            for y in range(1, 6, 2):
                if (x + y // 2) % 2:
                    leg[name].dot(x, y, HIDE[4])
        for x in range(0, 5, 2):
            leg[name].dot(x, 6, PLASTRON[3])
    s.box(72, 0, 2, 2, 4, HIDE, 0, dark=False)
    for name in ("front", "back"):  # la fougère, à claire-voie
        leaf = unfold(s.image, 88, 0, 8, 7, 0)[name]
        for y in range(7):
            for x in range(8):
                stem = abs(x - 3.5) < 1 and y > 2
                frond = (x + 2 * y) % 3 != 0 and abs(x - 3.5) < 4.5 - abs(y - 2) * .8
                if stem or frond:
                    leaf.dot(x, y, MOSS[0] if stem else MOSS[1 + (x * 5 + y * 3) % 3])
                else:
                    clear(s, leaf, x, y)
    if mossy:
        for face, share in ((crown["top"], .75), (dome["top"], .6), (rim["top"], .4)):
            for y in range(face.tall):
                for x in range(face.wide):
                    if dice.random() < share:
                        face.dot(x, y, MOSS[dice.randrange(1, 4)])
        for part, low in ((dome, 3), (crown, 2), (rim, 1)):
            for name in ("front", "back", "left", "right"):  # elle pend sur les bords
                for x in range(part[name].wide):
                    for y in range(dice.randrange(low + 1)):
                        part[name].dot(x, y, MOSS[dice.randrange(3)])
    s.save()


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    whale()
    tortoise(False)
    tortoise(True)
