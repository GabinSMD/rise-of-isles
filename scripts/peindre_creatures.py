#!/usr/bin/env python3
"""Peint le serpent de mer, les crabes, les noyés et la sirène, à gros pixels. Tout est fait ici : rien ne vient de
Minecraft, d'un autre mod, d'un film ni d'un jeu.

    python3 scripts/peindre_creatures.py

Les cubes sont dans `SerpentClient` et `CreatureClient` : chaque planche en suit le dépliage, aux mêmes places.
"""
import random

from PIL import Image

from peindre_kraken import INK, OUT as KRAKEN, rgb, unfold

OUT = KRAKEN.parent / "mer"

SCALE = [0x12392F, 0x1A4F40, 0x256853, 0x358468, 0x52A37F]
CREAM = [0x9C8650, 0xBFA768, 0xDCC88A, 0xEFE1B0]
FIN = [0x7A2B1C, 0xA8432A, 0xCF6536, 0xE98F4E]
TOOTH = [0xB9AE93, 0xE3DAC2, 0xFAF5E4]
GOLD = [0x9A5F10, 0xD9962A, 0xF7C948, 0xFFF0A0]
RUST = [0x4A1A16, 0x6B251C, 0x8E3623, 0xB04B2C, 0xCC6A3C]
SAND = [0x8A3B1E, 0xB85526, 0xDB7433, 0xEF9650, 0xF9BC7C]
PALE = [0xB98A62, 0xD6AE80, 0xECD0A4, 0xF8E6C6]
WOOD = [0x3B2616, 0x553820, 0x70492A, 0x8A5D36]
IRON = [0x23282B, 0x343C40, 0x4A5458, 0x66736F]
SHELL = [0x7D7A6C, 0xA8A491, 0xCFCBB4]
DEAD = [0x3C5E5A, 0x4F7A72, 0x66968A, 0x82B0A0]
BONE = [0x8C8A70, 0xB4B196, 0xD5D2B8, 0xE9E7D2]
WEED = [0x1E3B22, 0x2D5630, 0x44763D, 0x679A4C]
RAGS = [0x2B2F36, 0x3C444C, 0x515C62, 0x6B777A]
STRIPE = [0x5D1F24, 0x7C2D30]
COAT = [0x14202B, 0x1D2E3C, 0x2A4152, 0x3B586A]
CORAL = [0x8E2F4C, 0xBF4867, 0xE07388]
SKIN = [0x6FA39A, 0x8BBDB0, 0xA8D3C3, 0xC4E5D5]
HAIR = [0x5B1F2E, 0x7F2B38, 0xA63D45, 0xC75A55]
TAIL = [0x123F55, 0x1B5C72, 0x28808F, 0x43A6A8, 0x7ACDBD]
GHOST = [0x1D8F86, 0x4FE0CC, 0xC8FFF2]


class Sheet:
    def __init__(self, name, wide, tall, seed, glow=False):
        self.name, self.dice = name, random.Random(seed)
        self.image = Image.new("RGBA", (wide, tall))
        self.glow = Image.new("RGBA", (wide, tall), (0, 0, 0, 255)) if glow else None

    def box(self, u, v, wide, tall, deep, ramp, light=.06, grain=1., dark=True):
        """Un cube d'une seule matière, plus clair dessus, plus sombre dessous."""
        faces = unfold(self.image, u, v, wide, tall, deep)
        for name, face in faces.items():
            face.fill(ramp, self.dice, light + {"top": .12, "bottom": -.2}.get(name, 0), grain)
            if dark and name not in ("top", "bottom") and tall > 3:
                face.rim(ramp[0])
        return faces

    def shine(self, face, x, y, colour):
        face.dot(x, y, colour)
        self.glow.putpixel((face.x + x, face.y + y), rgb(colour))

    def save(self):
        self.image.save(OUT / f"{self.name}.png", optimize=True)
        if self.glow:
            self.glow.save(OUT / f"{self.name}_lueur.png", optimize=True)


def scales(face, ramp, every=3):
    """Des écailles en quinconce : un liseré sombre, un point clair."""
    for y in range(face.tall):
        for x in range(face.wide):
            if y % every == every - 1 and (x + y // every * 2) % 4 != 1:
                face.dot(x, y, ramp[1 if x % 2 else 0])
            elif y % every == 0 and (x + y // every * 2) % 4 == 3:
                face.dot(x, y, ramp[-1])


def rays(face, ramp, along, tip):
    """Une nageoire : des rayons sombres, et un bord clair déchiqueté."""
    for y in range(face.tall):
        for x in range(face.wide):
            ray = (x if along == "y" else y) % 3 == 0
            face.dot(x, y, ramp[0] if ray else ramp[2 if (x + y) % 5 else 1])
            if tip(x, y):
                face.dot(x, y, ramp[3])


def clear(sheet, face, x, y):
    sheet.image.putpixel((face.x + x, face.y + y), (0, 0, 0, 0))


def serpent():
    s = Sheet("serpent", 128, 80, 21, glow=True)
    skull = s.box(0, 0, 14, 8, 16, SCALE)
    for name in ("top", "left", "right", "back"):
        scales(skull[name], SCALE)
    for y in range(16):  # une raie claire du front à la nuque
        for x in (6, 7):
            skull["top"].dot(x, y, FIN[1 + (y // 2 + x) % 2])
    snout = s.box(60, 0, 10, 6, 9, SCALE, .12)
    for x in (2, 7):  # les naseaux
        snout["front"].dot(x, 1, INK)
        snout["top"].dot(x, 7, INK)
    for name in ("left", "right", "front"):  # la lèvre
        for x in range(snout[name].wide):
            snout[name].dot(x, 5, CREAM[1 + x % 2])
    for face, tone in ((skull["bottom"], 0), (snout["bottom"], 1)):  # le palais
        for y in range(face.tall):
            for x in range(face.wide):
                face.dot(x, y, (0x6E1F2B, 0x8C2C38)[(x + y + tone) % 3 == 0])
    jaw = s.box(0, 24, 12, 3, 22, CREAM, .1, .7, dark=False)
    for y in range(22):
        for x in range(12):
            edge = x in (0, 11)
            jaw["top"].dot(x, y, CREAM[1] if edge else (0xB5525C if 3 < x < 8 and y > 3 else 0x7A2430))
    for name in ("left", "right", "front"):
        for x in range(jaw[name].wide):
            jaw[name].dot(x, 0, SCALE[1 + x % 2])
    for name, face in unfold(s.image, 98, 0, 9, 16, 1).items():
        if face.tall == 16 and face.wide == 9:
            out = (lambda x: x) if name == "front" else (lambda x: 8 - x)
            rays(face, FIN, "x", lambda x, y: out(x) == 8)
            for y in range(16):
                for x in range(9):
                    if out(x) > 6 and y % 3 == 1 or out(x) > 7 - abs(y - 7) // 3 + 1:
                        clear(s, face, x, y)
        # La tranche reste vide : le bord est déchiqueté.
    for face in unfold(s.image, 60, 15, 2, 4, 4).values():
        for y in range(face.tall):
            for x in range(face.wide):
                face.dot(x, y, SCALE[0])
        if face.wide == 4 and face.tall == 4:
            for y in range(1, 4):
                for x in range(4):
                    if x in (1, 2) and y < 4 and (x == 1 or y == 2):
                        face.dot(x, y, INK)
                    else:
                        s.shine(face, x, y, GOLD[2] if y < 3 else GOLD[1])
    s.box(72, 15, 3, 3, 9, TOOTH, -.1)
    for face in unfold(s.image, 96, 15, 1, 4, 1).values():
        face.fill(TOOTH, s.dice, .3, .4)
    link = s.box(0, 49, 10, 10, 9, SCALE)
    for name, face in link.items():
        if name == "bottom":
            for y in range(9):
                for x in range(10):
                    face.dot(x, y, CREAM[0 if y % 3 == 2 else 2 + (x + y) % 2])
        else:
            scales(face, SCALE)
            if name in ("left", "right"):  # le ventre remonte, puis une ligne d'ocelles
                for x in range(9):
                    for y in (7, 8, 9):
                        face.dot(x, y, CREAM[0 if x % 3 == 2 else 1 + (y < 9)])
                    face.dot(x, 6, SCALE[0])
                for x, y in ((3, 2), (4, 2), (3, 3), (4, 3)):
                    face.dot(x, y, FIN[2])
                face.dot(3, 2, GOLD[2])
    for name, face in unfold(s.image, 38, 49, 2, 6, 7).items():
        if name in ("left", "right"):
            rays(face, FIN, "y", lambda x, y: y == 0)
            back = (lambda x: x) if name == "left" else (lambda x: 6 - x)
            for x in range(7):  # la pointe vers l'arrière
                for y in range(6):
                    if y < 5 - back(x):
                        clear(s, face, x, y)
        else:
            face.fill(FIN, s.dice)
            for y in range(face.tall):
                for x in range(face.wide):
                    if name in ("top", "front") and not (name == "front" and y > 4):
                        clear(s, face, x, y)
    for name, face in unfold(s.image, 60, 49, 1, 8, 17).items():
        if name in ("left", "right"):
            rays(face, FIN, "x", lambda x, y: False)
            for x in (range(13, 17) if name == "left" else range(0, 4)):
                for y in range(8):
                    face.dot(x, y, FIN[3])
        else:
            face.fill(FIN, s.dice)
    s.save()


def crab(name, ramp, belly, giant, seed):
    s = Sheet(name, 128, 64, seed)
    body = s.box(0, 0, 20, 8, 14, ramp)
    for side in ("front", "left", "right", "back"):
        face = body[side]
        for x in range(face.wide):
            for y in (5, 6, 7):
                face.dot(x, y, belly[max(0, 2 - (y - 5) + (x * 7 + y) % 3 // 2 - (x % 4 == 0))])
    body["bottom"].fill(belly, s.dice, -.1)
    shell = s.box(0, 22, 16, 3, 11, ramp, .12)["top"]
    for x, y in ((4, 3), (11, 3), (7, 6), (8, 6), (3, 7), (12, 7)):  # des bosses claires
        shell.dot(x, y, ramp[4])
        shell.dot(x, y + 1, ramp[0])
    s.box(0, 36, 8, 3, 3, ramp, .04)
    shin = s.box(22, 36, 2, 13, 2, ramp, .1)
    for face in (shin["front"], shin["back"], shin["left"], shin["right"]):
        for x in range(2):
            for y in (10, 11, 12):
                face.dot(x, y, INK if y > 10 else ramp[0])
    s.box(32, 36, 4, 4, 8, ramp, .04)
    palm = s.box(56, 36, 7, 8, 9, ramp, .14)
    for side in ("left", "right", "top"):
        for _ in range(4):
            palm[side].dot(s.dice.randrange(1, 6), s.dice.randrange(1, 6), ramp[4])
    for v, low in ((36, False), (47, True)):
        finger = s.box(88, v, 5, 3, 7, ramp, .14, dark=False)
        for side in ("left", "right"):
            for x in range(7):
                finger[side].dot(x, 0 if low else 2, belly[3] if x % 2 else belly[1])  # les dents de la pince
    s.box(108, 0, 3, 2, 4, [INK, INK, 0x24201F, 0x3A3230], .1, dark=False)  # le bout noir des pinces
    s.box(0, 47, 2, 5, 2, ramp, .1)
    for face in unfold(s.image, 8, 47, 3, 3, 3).values():
        for y in range(3):
            for x in range(3):
                face.dot(x, y, INK)
        if giant:  # de l'or autour d'une fente
            for x, y in ((0, 0), (0, 1), (0, 2), (2, 0), (2, 1), (2, 2)):
                face.dot(x, y, GOLD[2 - y // 2])
        else:
            face.dot(0, 0, 0xFFFFFF)
    for face in unfold(s.image, 20, 50, 4, 4, 2).values():
        face.fill(SHELL, s.dice, .2)
        for x, y in ((1, 1), (2, 1), (1, 2), (2, 2)):
            if face.wide == 4 and face.tall == 4:
                face.dot(x, y, 0x3B3A38)
    mouth = s.box(36, 53, 6, 3, 1, belly, -.1, dark=False)["front"]
    for x in range(0, 6, 2):
        mouth.dot(x, 1, ramp[0])
        mouth.dot(x, 2, ramp[0])
    s.box(0, 56, 2, 2, 2, belly, .1)
    if giant:
        for v, tall in ((0, 5), (12, 3)):
            chest = s.box(68, v, 10, tall, 7, WOOD, .1)
            for side, face in chest.items():
                for y in range(face.tall):
                    for x in range(face.wide):
                        if x in (0, face.wide - 1) or side in ("front", "back") and y == (0 if tall == 5 else tall - 1):
                            face.dot(x, y, IRON[2 if y % 2 else 1])
                        elif side in ("left", "right", "front") and y % 3 == 2:
                            face.dot(x, y, WOOD[0])
            for _ in range(5):
                chest["top"].dot(s.dice.randrange(10), s.dice.randrange(7), WEED[2])
        for face in unfold(s.image, 102, 0, 2, 3, 1).values():
            face.fill(GOLD, s.dice, 0)
        for face in unfold(s.image, 68, 22, 8, 2, 6).values():
            for y in range(face.tall):
                for x in range(face.wide):
                    face.dot(x, y, s.dice.choice(GOLD[1:] + GOLD[1:3]))
            if face.tall == 6:
                face.dot(2, 2, 0xD03A4A)
                face.dot(6, 4, 0x3AA0D0)
    s.save()


def drowned(captain):
    s = Sheet("capitaine_noye" if captain else "matelot_noye", 128, 64, 33 + captain, glow=True)
    head = s.box(0, 0, 8, 8, 8, DEAD, .1, dark=False)
    face = head["front"]
    if captain:  # la moitié du visage n'est plus que de l'os
        for y in range(8):
            for x in range(4, 8):
                face.dot(x, y, BONE[2 if (x + y) % 3 else 1])
        for y in range(8):
            for x in range(5):
                head["left"].dot(x, y, BONE[2 if (x * 3 + y) % 4 else 1])
        for x in range(1, 7):
            face.dot(x, 6, INK if x % 2 else BONE[3])
        face.dot(5, 5, INK)
    else:
        for x in range(2, 6):
            face.dot(x, 6, INK if x != 3 else BONE[2])
        for x in range(8):  # un foulard
            for y in range(2):
                for side in ("front", "left", "right", "back"):
                    head[side].dot(x, y, STRIPE[(x + y) % 2])
                head["top"].dot(x, y, STRIPE[0])
        for y in range(8):
            for x in range(8):
                head["top"].dot(x, y, STRIPE[(x + y // 2) % 2])
    for x in (1, 2, 5, 6):  # les yeux, deux creux où luit quelque chose
        face.dot(x, 3, INK)
        face.dot(x, 4, INK)
    for x in (2, 5):
        s.shine(face, x, 4, GHOST[1])
    s.shine(face, 1 if captain else 2, 3 if not captain else 4, GHOST[0])
    if captain:
        s.shine(face, 5, 4, GHOST[2])
    for side in ("left", "right", "back"):  # des cheveux d'algue
        for x in range(8):
            for y in range(0 if captain else 2, 4 + s.dice.randrange(4)):
                if side == "back" or (x > 3 if side == "left" else x < 4):
                    head[side].dot(x, y, WEED[s.dice.randrange(3)])
    body = s.box(16, 16, 8, 12, 4, COAT if captain else RAGS, .1)
    arm = s.box(40, 16, 4, 12, 4, COAT if captain else RAGS, .1)
    leg = s.box(0, 16, 4, 12, 4, RAGS if captain else WOOD, .1)
    front = body["front"]
    if captain:
        for y in range(12):  # le gilet, puis les boutons
            for x in (3, 4):
                front.dot(x, y, STRIPE[y % 2])
            if y % 3 == 1:
                front.dot(2, y, GOLD[1])
                front.dot(5, y, GOLD[1])
        for side in ("front", "back", "left", "right"):
            for x in range(body[side].wide):
                body[side].dot(x, 9, WOOD[1])
        front.dot(3, 9, GOLD[2])
        front.dot(4, 9, GOLD[1])
    else:
        for side in ("front", "back", "left", "right"):  # une marinière en loques
            for x in range(body[side].wide):
                for y in range(0, 12, 3):
                    body[side].dot(x, y, 0xA9A996 if (x + y) % 5 else 0x8A8B7B)
        for x, y in ((4, 5), (5, 5), (4, 7), (5, 7), (6, 7), (5, 9)):  # les côtes, sous un trou
            front.dot(x, y, BONE[2])
        for x, y in ((4, 6), (5, 6), (6, 6), (4, 8), (5, 8), (6, 5)):
            front.dot(x, y, INK)
    for side in ("front", "back", "left", "right"):
        for x in range(4):
            for y in range(12):
                if y > (9 if captain else 5 + x % 2):
                    arm[side].dot(x, y, DEAD[1 + (x + y) % 3])
                if y == 8 and captain:
                    arm[side].dot(x, y, GOLD[1])
                if y > 8:
                    leg[side].dot(x, y, INK if captain and y > 7 else DEAD[1 + (x * y) % 3])
    if not captain:
        for x in range(4):
            arm["bottom"].dot(x, 1, DEAD[1])
            arm["bottom"].dot(x, 2, DEAD[0])
    barnacle = unfold(s.image, 64, 29, 3, 3, 2)
    for one in barnacle.values():
        one.fill(SHELL, s.dice, .2)
    barnacle["front"].dot(1, 1, INK)
    for one in unfold(s.image, 64, 51, 3, 8, 1).values():
        one.fill(WEED, s.dice, .1)
        for x in range(one.wide):
            if one.tall == 8 and (x + 1) % 3:
                clear(s, one, x, 7)
    if captain:
        s.box(64, 16, 9, 5, 9, COAT, -.05)
        for face in s.box(88, 0, 14, 4, 1, COAT, .02).values():
            for x in range(face.wide):
                face.dot(x, 0, GOLD[1 if x % 3 else 0])
        for face in unfold(s.image, 64, 0, 10, 4, 1).values():
            face.fill(COAT, s.dice, .1)
            for x in range(face.wide):
                face.dot(x, 0, GOLD[1 if x % 4 else 2])
        # Le bord du chapeau ne garde que son dessus et son dessous.
        brim = unfold(s.image, 64, 6, 12, 1, 9)
        for name in ("top", "bottom"):
            for y in range(9):
                for x in range(12):
                    if x + 88 - 73 >= 0:
                        brim[name].dot(x, y, COAT[0])
        coat = s.box(100, 16, 9, 8, 5, COAT, .04)
        for side, one in coat.items():
            for x in range(one.wide):
                if side not in ("top", "bottom"):
                    for y in range(6 + (x * 5) % 3, 8):  # le bas en lambeaux
                        clear(s, one, x, y)
                else:
                    for y in range(one.tall):
                        clear(s, one, x, y)
        for y in range(8):  # ouvert devant
            for x in (3, 4, 5):
                clear(s, coat["front"], x, y)
        for u, v, wide, tall, deep in ((80, 31, 2, 20, 2), (98, 38, 10, 2, 2), (88, 31, 14, 3, 2), (88, 36, 3, 5, 2)):
            for one in s.box(u, v, wide, tall, deep, IRON, .1, dark=False).values():
                for _ in range(one.wide * one.tall // 9):
                    one.dot(s.dice.randrange(one.wide), s.dice.randrange(one.tall), RUST[3])
        for name, one in unfold(s.image, 64, 34, 4, 5, 4).items():
            for y in range(one.tall):
                for x in range(one.wide):
                    frame = name in ("top", "bottom") or x in (0, 3) or y in (0, 4)
                    if frame:
                        one.dot(x, y, IRON[1])
                    else:
                        s.shine(one, x, y, GHOST[2 if y == 2 else 1])
        for one in unfold(s.image, 64, 43, 5, 7, 1).values():
            for y in range(one.tall):
                for x in range(one.wide):
                    one.dot(x, y, CORAL[(x + y) % 3])
                    if one.wide == 5 and one.tall == 7 and (x % 2 and y < 4 or y > 4 and x in (0, 4)):
                        clear(s, one, x, y)
        for one in unfold(s.image, 64, 58, 6, 1, 5).values():
            one.fill(GOLD[:3], s.dice, -.1)
    s.save()


def siren():
    s = Sheet("sirene", 64, 64, 52)
    head = s.box(0, 0, 8, 8, 8, SKIN, .16, .6, dark=False)
    face = head["front"]
    for x in (1, 2, 5, 6):
        face.dot(x, 4, 0xF2FFFA)
        face.dot(x, 3, HAIR[0])
    for x in (2, 5):
        face.dot(x, 4, 0x1B5C72)
    face.dot(3, 6, 0xB5525C)
    face.dot(4, 6, 0xB5525C)
    for x, y in ((0, 5), (7, 5), (0, 6), (7, 6)):  # des écailles sur les joues
        face.dot(x, y, TAIL[3])
    for y in range(8):
        for side in ("left", "right", "back"):
            for x in range(8):
                if side == "back" or (x > 2 if side == "left" else x < 5):
                    head[side].dot(x, y, HAIR[(x + y // 3) % 3])
    s.box(0, 17, 9, 3, 9, HAIR, .12, dark=False)
    for name, one in unfold(s.image, 0, 17, 9, 3, 9).items():
        if name == "bottom":
            for y in range(9):
                for x in range(9):
                    clear(s, one, x, y)
        elif name == "front":  # le front reste dégagé
            for x in range(2, 7):
                clear(s, one, x, 2)
    for u, v, wide, tall, deep in ((32, 0, 10, 14, 3), (46, 48, 2, 11, 3)):
        for one in s.box(u, v, wide, tall, deep, HAIR, .08, .6, dark=False).values():
            for x in range(1, one.wide, 3):
                for y in range(one.tall):
                    one.dot(x, y, HAIR[0 if y % 5 else 1])
            if one.tall == tall:
                for x in range(one.wide):
                    if x % 3 == 0:
                        clear(s, one, x, tall - 1)
    for one in s.box(36, 17, 7, 9, 4, TAIL, .06).values():  # tout le torse est en écailles
        scales(one, TAIL)
    bust = unfold(s.image, 36, 17, 7, 9, 4)["front"]
    for x in range(7):
        bust.dot(x, 0, GOLD[1 + x % 2])
        bust.dot(x, 8, GOLD[1])
    bust.dot(3, 1, 0xF8F4E8)
    arm = s.box(0, 29, 3, 10, 3, SKIN, .12, .6, dark=False)
    for side in ("front", "back", "left", "right"):
        for x in range(3):
            arm[side].dot(x, 6, GOLD[1])
            for y in (7, 8):
                arm[side].dot(x, y, TAIL[2 + (x + y) % 2])
    for u, v, wide, tall, deep in ((12, 30, 7, 7, 5), (36, 30, 5, 8, 4), (0, 43, 3, 7, 3)):
        for one in s.box(u, v, wide, tall, deep, TAIL, .06).values():
            scales(one, TAIL)
    for name, one in unfold(s.image, 12, 43, 12, 7, 1).items():
        rays(one, TAIL[1:], "y", lambda x, y: y == 6)
        if one.wide == 12 and one.tall == 7:
            for x in range(12):
                for y in range(7):
                    off = abs(x - 5.5)
                    if off > 1.5 + y or y > 3 + off * .8:
                        clear(s, one, x, y)
    for one in unfold(s.image, 38, 43, 8, 4, 1).values():  # un peigne de corail et de perles
        for y in range(one.tall):
            for x in range(one.wide):
                one.dot(x, y, CORAL[(x + y) % 3])
                if one.wide == 8 and one.tall == 4 and y < abs(x - 3.5) - .5 or one.wide == 1 and y < 3 or one.tall == 1:
                    clear(s, one, x, y)
    for one in unfold(s.image, 38, 48, 1, 5, 3).values():
        rays(one, TAIL[1:], "x", lambda x, y: False)
    s.save()


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    serpent()
    crab("grand_crabe", RUST, PALE, True, 7)
    crab("crabe", SAND, PALE, False, 8)
    drowned(False)
    drowned(True)
    siren()
