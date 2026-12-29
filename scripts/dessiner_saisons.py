#!/usr/bin/env python3
"""Dessine les pavillons de saison et les perroquets. Tout est tracé ici, rien ne vient de Minecraft.

    python3 scripts/dessiner_saisons.py [apercu.png]

Les motifs de bannière sont blancs : le jeu les teint. Le plan des images est celui de ses modèles (bannière,
bouclier, perroquet), en deux fois plus fin. Avec un nom de fichier, pose aussi une planche des pavillons.
"""
import math, pathlib, sys

from PIL import Image, ImageDraw

OUT = pathlib.Path(__file__).resolve().parents[1] / "forge/src/main/resources/assets/waterline/textures/entity"
FINE = 2            # points d'image par point de Minecraft
W, H = 20 * FINE, 40 * FINE
BIG = 16            # on trace en grand, puis on réduit


class Pen:
    """Trace en points d'étoffe (40 sur 80). « hole » efface."""

    def __init__(self):
        self.image = Image.new("L", (W * BIG, H * BIG))
        self.draw = ImageDraw.Draw(self.image)

    def dot(self, x, y, r, ry=None, hole=False):
        ry = ry or r
        self.draw.ellipse([(x - r) * BIG, (y - ry) * BIG, (x + r) * BIG, (y + ry) * BIG], fill=0 if hole else 255)

    def poly(self, points, hole=False):
        self.draw.polygon([(x * BIG, y * BIG) for x, y in points], fill=0 if hole else 255)

    def line(self, points, wide, hole=False):
        self.draw.line([(x * BIG, y * BIG) for x, y in points], fill=0 if hole else 255, width=round(wide * BIG),
                       joint="curve")
        for x, y in points:
            self.dot(x, y, wide / 2, hole=hole)

    def ring(self, x, y, r, wide):
        self.dot(x, y, r)
        self.dot(x, y, r - wide, hole=True)

    def mask(self):
        small = self.image.resize((W, H), Image.BOX)
        return small.point(lambda v: 255 if v > 118 else 0)  # des bords francs, comme le reste du jeu


def crane(p):
    p.dot(20, 25, 11.5, 11)
    p.poly([(12.5, 31), (27.5, 31), (26, 42), (14, 42)])
    p.dot(15.3, 27, 3.7, 4, hole=True)
    p.dot(24.7, 27, 3.7, 4, hole=True)
    p.poly([(20, 30.5), (17.8, 35), (22.2, 35)], hole=True)
    for x in (16.5, 20, 23.5):
        p.line([(x, 38), (x, 43)], 1, hole=True)


def pieuvre(p):
    p.dot(20, 21, 9.5, 10.5)
    for side in (-1, 1):
        for reach, drop, curl in ((4, 47, 2.5), (9, 44, 3.5), (13, 37, 3.5)):
            arm = [(20 + side * reach * t ** .8, 27 + (drop - 27) * t) for t in [i / 8 for i in range(9)]]
            x, y = arm[-1]
            p.line(arm + [(x + side * curl * math.sin(a), y + curl * (1 - math.cos(a)) * .7)
                          for a in (.7, 1.5, 2.4, 3.2)], 3)
    p.dot(16, 24, 2.2, 2.7, hole=True)
    p.dot(24, 24, 2.2, 2.7, hole=True)


def sablier(p):
    for y in (13, 43):
        p.line([(10, y), (30, y)], 4)
    p.poly([(11.5, 14), (28.5, 14), (21.5, 28), (28.5, 42), (11.5, 42), (18.5, 28)])
    p.poly([(14.5, 16), (25.5, 16), (24, 19.5), (16, 19.5)], hole=True)
    p.poly([(19.4, 30), (20.6, 30), (25.5, 40), (22.5, 40), (20, 36), (17.5, 40), (14.5, 40)], hole=True)


def ancre(p):
    p.ring(20, 14, 4.6, 2.6)
    p.line([(20, 18), (20, 43)], 3.6)
    p.line([(12, 22), (28, 22)], 3.4)
    p.line([(20 + 12 * math.sin(a), 32 + 12 * math.cos(a)) for a in [i * .15 - 1.35 for i in range(19)]], 3.6)
    for side in (-1, 1):
        p.poly([(20 + side * 14.8, 28), (20 + side * 7.5, 34), (20 + side * 14.5, 37)])


def barre(p):
    for i in range(8):
        a = i * math.pi / 4
        p.line([(20, 28), (20 + 15.5 * math.sin(a), 28 - 15.5 * math.cos(a))], 2.6)
    p.dot(20, 28, 10.5)
    p.dot(20, 28, 7.4, hole=True)
    for i in range(8):
        a = i * math.pi / 4
        p.line([(20, 28), (20 + 9 * math.sin(a), 28 - 9 * math.cos(a))], 2.2)
    p.dot(20, 28, 3.6)
    p.dot(20, 28, 1.3, hole=True)


def nef(p):
    p.poly([(5, 35), (35, 35), (30, 43), (10, 43)])
    p.poly([(29, 35), (37, 30), (34, 37)])
    p.line([(20, 11), (20, 35)], 2)
    p.line([(28, 17), (28, 35)], 1.8)
    p.poly([(11, 14), (24, 14), (26, 23), (24, 32), (10, 32), (13, 23)])
    p.poly([(27, 19), (33, 19), (34.5, 25), (33, 31), (27, 31), (28.5, 25)])
    p.line([(11, 23), (26, 23)], 1.2, hole=True)
    p.poly([(20, 8), (28, 9.5), (20, 12)])


def couronne(p):
    p.poly([(7, 18), (13.5, 27), (20, 13), (26.5, 27), (33, 18), (30, 38), (10, 38)])
    for x, y in ((7, 17), (20, 12), (33, 17)):
        p.dot(x, y, 2.6)
    p.line([(11, 34), (29, 34)], 1.4, hole=True)
    for x in (14.5, 20, 25.5):
        p.dot(x, 29.8, 1.6, hole=True)


def sabres(p):
    for side in (-1, 1):
        at = lambda x, y: (20 + side * x, y)
        blade = [(-13 + 24 * t, 45 - 38 * t - 5 * math.sin(math.pi * t)) for t in [i / 10 for i in range(11)]]
        p.line([at(x, y) for x, y in blade], 3.4)
        p.line([at(-15.5, 40), at(-7, 46)], 2.6)
        p.line([at(-13, 45), at(-16, 50)], 3.4)
        p.dot(*at(-16.2, 50.5), 2.4)


def lauriers(p):
    for side in (-1, 1):
        stem = [(20 + side * 13.5 * math.sin(a), 31 + 19 * math.cos(a)) for a in [i * .17 for i in range(15)]]
        p.line(stem, 1.3)
        for i in range(1, 15, 2):
            x, y = stem[i]
            a = i * .17
            for turn in (-.75, .75):
                dx, dy = side * math.cos(a + turn), -math.sin(a + turn)
                p.poly([(x, y), (x + 3 * dx - 1.6 * dy, y + 3 * dy + 1.6 * dx), (x + 6 * dx, y + 6 * dy),
                        (x + 3 * dx + 1.6 * dy, y + 3 * dy - 1.6 * dx)])


def galon(p):
    for inset, wide in ((1, 2),):
        p.poly([(inset, inset), (W - inset, inset), (W - inset, H - inset), (inset, H - inset)])
        inset += wide
        p.poly([(inset, inset), (W - inset, inset), (W - inset, H - inset), (inset, H - inset)], hole=True)
    for x, y in ((3, 3), (W - 3, 3), (3, H - 3), (W - 3, H - 3)):
        p.poly([(x - 4, y), (x, y - 4), (x + 4, y), (x, y + 4)])


ROMAN = [(10, "X"), (9, "IX"), (5, "V"), (4, "IV"), (1, "I")]


def saison(number):
    def draw(p):
        text = ""
        left = number
        for value, sign in ROMAN:
            while left >= value:
                text += sign
                left -= value
        wide = {"I": 2, "V": 7, "X": 7}
        x = 20 - (sum(wide[c] for c in text) + 2 * (len(text) - 1)) / 2
        top, low = 59, 69
        for c in text:
            if c == "I":
                p.poly([(x, top), (x + 2, top), (x + 2, low), (x, low)])
            else:
                middle = x + 3.5
                ends = [(x + 1, top + .5), (x + 6, top + .5)]
                if c == "V":
                    p.line([ends[0], (middle, low - 1), ends[1]], 1.9)
                else:
                    p.line([ends[0], (x + 6, low - .5)], 1.9)
                    p.line([ends[1], (x + 1, low - .5)], 1.9)
            x += wide[c] + 2
        p.line([(9, 55), (31, 55)], 1)
        p.line([(9, 73), (31, 73)], 1)
    return draw


PATTERNS = {f.__name__: f for f in (crane, pieuvre, sablier, ancre, barre, nef, couronne, sabres, lauriers, galon)}
PATTERNS |= {f"saison_{n}": saison(n) for n in range(1, 13)}


def cloth(name):
    """Le motif avec son relief : le bas des formes est un peu plus sombre."""
    pen = Pen()
    PATTERNS[name](pen)
    mask = pen.mask()
    image = Image.new("RGBA", (W, H))
    for x in range(W):
        for y in range(H):
            if mask.getpixel((x, y)):
                edge = y + 1 >= H or not mask.getpixel((x, y + 1))
                light = 214 if edge else 255 if (x * 7 + y * 3) % 5 else 244
                image.putpixel((x, y), (light, light, light, 255))
    return image


def patterns():
    for folder in ("banner", "shield"):
        (OUT / folder).mkdir(parents=True, exist_ok=True)
    for name in PATTERNS:
        drawn = cloth(name)
        sheet = Image.new("RGBA", (64 * FINE, 64 * FINE))
        sheet.paste(drawn, (1 * FINE, 1 * FINE))                       # l'endroit
        sheet.paste(drawn, (22 * FINE, 1 * FINE))                      # l'envers, qu'on lit aussi
        sheet.save(OUT / "banner" / f"{name}.png", optimize=True)
        # Un bouclier est presque carré : l'étoffe s'y tasse, à l'intérieur de son cerclage.
        plate = Image.new("RGBA", (64 * FINE, 64 * FINE))
        plate.paste(drawn.resize((10 * FINE, 20 * FINE), Image.NEAREST), (2 * FINE, 2 * FINE))
        plate.save(OUT / "shield" / f"{name}.png", optimize=True)


# ------------------------------------------------------------------ les perroquets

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


# corps, ventre, bout des ailes, queue : la couleur du pavillon de la saison domine
PLUMAGES = [((196, 44, 38), (232, 92, 52), (240, 196, 64), (38, 82, 168)),
            ((24, 146, 152), (96, 206, 186), (28, 40, 58), (16, 92, 110)),
            ((232, 122, 30), (250, 190, 84), (62, 40, 32), (178, 62, 24)),
            ((44, 84, 186), (112, 170, 236), (240, 242, 246), (26, 46, 120)),
            ((58, 136, 50), (150, 202, 76), (232, 202, 70), (190, 52, 40)),
            ((126, 56, 168), (192, 132, 220), (240, 232, 246), (66, 32, 108))]
GOLD = ((234, 178, 44), (255, 226, 122), (255, 244, 196), (178, 112, 20))


def parrot(plumage, scarf):
    main, belly, tip, tail = plumage
    red, dark, spot = (178, 28, 34), (118, 14, 22), (246, 232, 214)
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
        if scarf and (face == "haut" or face in ("droite", "gauche", "dos") and y < 3 or face == "avant" and y < 2):
            return spot if (x * 3 + y * 5) % 11 == 0 else dark if y == 2 else shade(red, grain(x, y))
        if side:  # la joue claire, et l'œil vers le bec
            ahead = x if face == "gauche" else w - 1 - x
            if ahead == 1 and y in (2, 3) or ahead == 2 and y == 2:
                return (18, 16, 20)
            if ahead <= 2 and y >= 1:
                return shade((246, 240, 228), grain(x, y))
        return shade(main, grain(x, y))

    def brow(face, x, y, w, h):
        if scarf:
            return spot if (x * 3 + y * 5) % 11 == 0 else shade(red, grain(x, y))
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
    # Courte : à pleine hauteur, on dirait une plume plantée sur le crâne. Sous un bandana, c'est le nœud.
    for x, height in enumerate((0, 1, 2, 1, 1, 2, 1, 0) if scarf else (1, 2, 3, 4, 4, 3, 2, 1)):
        for y in range(7 - height, 10):
            colour = shade(red, .95 if x % 3 else .75) if scarf else shade(tip if y < 5 else main, grain(x, y))
            for side in (0, 8):
                bird.image.putpixel((2 * 2 + (x if side else 7 - x) + side, (18 + 4) * 2 + y), colour + (255,))
    return bird.image


def parrots():
    for n, plumage in enumerate(PLUMAGES, 1):
        parrot(plumage, False).save(OUT / f"perroquet_{n}.png", optimize=True)
        parrot(plumage, True).save(OUT / f"perroquet_{n}_bandeau.png", optimize=True)
    parrot(GOLD, False).save(OUT / "perroquet_or.png", optimize=True)


# ------------------------------------------------------------------ la planche

DYES = dict(blanc=0xF9FFFE, rouge=0xB02E26, cyan=0x169C9C, orange=0xF9801D, bleu=0x3C44AA, vert=0x5E7C16,
            violet=0x8932B8, noir=0x1D1D21, jaune=0xFED83D, gris=0x9D9D97)
THEMES = [("crane", "rouge", "blanc"), ("pieuvre", "cyan", "noir"), ("sablier", "orange", "noir"),
          ("ancre", "bleu", "blanc"), ("barre", "vert", "blanc"), ("nef", "violet", "blanc")]


def preview(path):
    """À peu près ce que le jeu compose. SeasonFlags fait foi."""
    def dye(name):
        return tuple(DYES[name] >> s & 255 for s in (16, 8, 0))

    def flag(field, *layers):
        image = Image.new("RGBA", (W, H), dye(field) + (255,))
        for name, colour in layers:
            if name == "bas":
                over = Image.new("RGBA", (W, H), dye(colour) + (0,))
                over.putalpha(Image.linear_gradient("L").resize((W, H)))
            else:
                over = cloth(name)
                tint = dye(colour)
                over = Image.merge("RGBA", [c.point(lambda v, t=t: v * t // 255) for c, t in zip(over.split(), tint)]
                                   + [over.getchannel("A")])
            image = Image.alpha_composite(image, over)
        return image

    board = Image.new("RGBA", (6 * (W + 8) + 8, 5 * (H + 8) + 8), (24, 30, 28, 255))
    for i, (emblem, field, ink) in enumerate(THEMES):
        number = f"saison_{i + 1}"
        for row, one in enumerate((
                flag(field, (emblem, ink), (number, ink)),
                flag(field, ("galon", ink), (emblem, ink), (number, ink)),
                flag(field, ("bas", "noir"), ("sabres", "gris"), ("galon", "blanc"), (emblem, "blanc"), (number, "blanc")),
                flag("noir", ("bas", field), ("lauriers", "orange"), ("galon", "jaune"), (emblem, "jaune"), (number, "jaune")),
                flag("jaune", ("bas", "orange"), ("lauriers", "rouge"), ("galon", "noir"), ("couronne", "noir"), (number, "noir")))):
            board.paste(one, (8 + i * (W + 8), 8 + row * (H + 8)))
    board.resize((board.width * 3, board.height * 3), Image.NEAREST).save(path)


if __name__ == "__main__":
    patterns()
    parrots()
    if len(sys.argv) > 1:
        preview(sys.argv[1])
