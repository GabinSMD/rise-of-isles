#!/usr/bin/env python3
"""Coud les grands pavillons : un dessin par saison, une façon par rang. Tout est tracé ici.

    python3 scripts/coudre_pavillons.py [apercu.png]

Donne `textures/entity/recompense/pavillon_<saison>_<façon>.png`, un point pour un seizième de bloc, le mât à gauche.
Donne aussi `pavillon_sans_nom.png`, qui ne vient d'aucune saison, et ceux des bâtiments : `uni_<couleur>` pour
les équipages, `bourgogne` et `espagne` pour les ports. Avec un nom de fichier, pose aussi une planche de tous les pavillons.
"""
import math, random, sys

from PIL import Image, ImageDraw, ImageFilter

from modeler_recompenses import ASSETS, BONE, BRASS, jolly, lit, mix, noise, rgb

OUT = ASSETS / "textures/entity/recompense"
W, H = 40, 80       # le carré où l'on trace un motif, son milieu en (20, 28)
LONG, TALL = 60, 36
BIG = 16            # on trace en grand, puis on réduit


class Pen:
    """Trace un motif en blanc. « hole » efface."""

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


def rayee(p):
    """Une couronne rayée de trois coups."""
    couronne(p)
    p.line([(9, 44), (31, 44)], 3)
    for x in (9, 18, 27):
        p.line([(x - 4, 47), (x + 11, 9)], 1.7, hole=True)


ROMAN = [(10, "X"), (9, "IX"), (5, "V"), (4, "IV"), (1, "I")]
SIGNS = {"I": ("#",) * 5, "V": ("#...#", "#...#", ".#.#.", ".#.#.", "..#.."),
         "X": ("#...#", ".#.#.", "..#..", ".#.#.", "#...#")}


def number(cloth, season, colour):
    """Le numéro de la saison, en chiffres romains, dans le coin haut du guindant."""
    x = 7
    for value, signs in ROMAN:
        while season >= value:
            season -= value
            for sign in signs:
                for y, row in enumerate(SIGNS[sign]):
                    for i, dot in enumerate(row):
                        if dot == "#":
                            cloth.putpixel((x + i, 6 + y), lit(rgb(colour), .15 if y < 2 else 0))
                x += len(SIGNS[sign][0]) + 1


SEASONS = [(crane, 0x8E1B1F), (pieuvre, 0x14646B), (sablier, 0xB4581C), (ancre, 0x24417F), (barre, 0x3F6128),
           (nef, 0x5A2A78)]
INK, GOLD, PALE = 0x1B1218, 0xE0AE45, 0xFFE9A6
MAKES = "simple", "galonne", "legende", "roi"


def lay(cloth, motif, at, scale, colour, edge=None):
    """Applique un motif sur l'étoffe, son milieu en « at ». « edge » : la couleur de l'ourlet qui le détache."""
    pen = Pen()
    motif(pen)
    fine = 4
    small = pen.image.resize((round(W * scale * fine), round(H * scale * fine)), Image.BOX)
    mask = Image.new("L", (LONG * fine, TALL * fine))
    mask.paste(small, (round((at[0] - 20 * scale) * fine), round((at[1] - 28 * scale) * fine)))
    if edge is not None:
        cloth.paste(rgb(edge), mask=mask.filter(ImageFilter.MaxFilter(2 * fine + 1)).resize((LONG, TALL), Image.BOX)
                    .point(lambda v: 255 if v > 118 else 0))
    top = mask.resize((LONG, TALL), Image.BOX).point(lambda v: 255 if v > 118 else 0)
    for x in range(LONG):
        for y in range(TALL):
            if top.getpixel((x, y)):
                low = y + 1 >= TALL or not top.getpixel((x, y + 1))
                high = y == 0 or not top.getpixel((x, y - 1))
                cloth.putpixel((x, y), lit(rgb(colour), -.22 if low else .1 if high else 0))


def cut(make, dice):
    """Où finit l'étoffe, ligne par ligne : effilochée, droite, ou fendue en deux pointes."""
    if make == "simple":
        torn = [2]
        while len(torn) < TALL:
            torn.append(max(0, min(5, torn[-1] + dice.choice((-2, -1, 1, 2)))))
        return [LONG - t for t in torn]
    if make == "galonne":
        return [LONG] * TALL
    return [LONG - round(max(0, 11 - abs(y - 17.5) * .8)) for y in range(TALL)]


def flag(season, make):
    """Le pavillon d'une saison, ou sans saison, celui qui n'a pas de nom."""
    motif, field = SEASONS[(season - 1) % len(SEASONS)] if season else (rayee, 0x1D2B36)
    cloth = Image.new("RGB", (LONG, TALL), rgb(field))
    trim = GOLD if make != "simple" else BRASS
    if make == "legende":
        for x in range(LONG):
            for y in range(TALL):
                cloth.putpixel((x, y), mix(rgb(INK), rgb(field), max(0, min(1, (x - 22) / 34 + noise("teint", x, y) * .08))))
    if make == "roi":
        for x in range(LONG):
            for y in range(TALL):
                if (x + y) % 12 in (0, 1) or (x - y) % 12 in (0, 1):  # un losange cousu
                    cloth.putpixel((x, y), lit(rgb(field), .1))
    middle = (30 if make in ("simple", "galonne") else 27), 17.5
    if make in ("legende", "roi"):
        lay(cloth, lauriers, (middle[0] + 1, middle[1] + 1.5), .84, 0xB98A2F, INK)
        lay(cloth, motif if make == "legende" else couronne, (middle[0] + 1, middle[1]), .52, GOLD if make == "legende" else PALE, INK)
    elif motif is crane:
        cloth = jolly()
    else:
        lay(cloth, motif, middle, .7, BONE, lit_hex(field, -.55))
    if season:
        number(cloth, season, trim)

    ends = cut(make, random.Random(f"{season or 'sans nom'}{make}"))
    out = Image.new("RGBA", (LONG, TALL))
    hem = {"simple": 0, "galonne": 2, "legende": 1, "roi": 2}[make]
    inside = lambda x, y: 0 <= y < TALL and 3 <= x < ends[y]
    for y in range(TALL):
        for x in range(ends[y]):
            weave = noise("trame", x, y) * .04 + .03 * ((x + y) % 2)
            shade = weave - .1 * y / TALL - .08 * x / LONG
            near = min((max(abs(a), abs(b)) for a in range(-4, 5) for b in range(-4, 5) if not inside(x + a, y + b)),
                       default=9)  # à combien de points du bord
            if x < 3:  # la gaine de toile, et ses points
                colour = lit(rgb(0xB59A6C), weave - .35 * (x == 1 and y % 6 == 3))
            elif near <= hem:
                colour = lit(rgb(trim), shade + (.16 if (x + y) % 4 == 0 else -.16 if near == hem else 0))  # un galon tressé
            elif near == hem + 1:
                colour = lit(rgb(field), shade - .35)
            elif make == "simple" and y in (2, TALL - 3) and 4 < x < ends[y] - 3:
                colour = lit(rgb(trim), shade - .05)
            else:
                colour = lit(cloth.getpixel((x, y)), shade)
            out.putpixel((x, y), colour + (255,))
    if make == "galonne":  # une frange au bord libre, un brin sur deux
        for y in range(1, TALL, 2):
            for x in range(LONG - 2, LONG):
                out.putpixel((x, y), (0, 0, 0, 0))
    return out


# Les couleurs des équipages (FlagMastBlock.Flag), puis les gris d'un phare public et d'une île libre.
CREWS = {"red": 0xC0392B, "blue": 0x4A86D0, "green": 0x4E9A4E, "orange": 0xD9953A, "purple": 0x8E57B5,
         "cyan": 0x2FA6A6, "yellow": 0xE8CF4A, "black": 0x2B2B33, "white": 0xF2F2F2, "magenta": 0xC45BB8,
         "lime": 0x9AD04A, "brown": 0x8A5A35, "gray": 0x6E747A, "light_gray": 0xA3A39B}


def house(name, field, draw):
    """Le pavillon d'un bâtiment : une étoffe simple, effilochée au vent. « draw » y pose son dessin."""
    cloth = Image.new("RGB", (LONG, TALL), rgb(field))
    draw(cloth)
    ends = cut("simple", random.Random(name))
    out = Image.new("RGBA", (LONG, TALL))
    for y in range(TALL):
        for x in range(ends[y]):
            weave = noise("trame", x, y) * .04 + .03 * ((x + y) % 2)
            if x < 3:
                colour = lit(rgb(0xB59A6C), weave - .35 * (x == 1 and y % 6 == 3))
            else:
                hem = .14 * (y in (0, TALL - 1) or x >= ends[y] - 1)
                colour = lit(cloth.getpixel((x, y)), weave - hem - .1 * y / TALL - .08 * x / LONG)
            out.putpixel((x, y), colour + (255,))
    return out


def houses():
    for name, field in CREWS.items():
        pale = name in ("white", "yellow", "lime")
        motif, size = (barre, .8) if name.endswith("gray") else (ancre, .74)
        yield f"uni_{name}", house(name, field, lambda cloth: lay(
            cloth, motif, (31, 17.5), size, INK if pale else BONE, None if pale else lit_hex(field, -.55)))
    yield "bourgogne", house("bourgogne", 0xEDE6D3, saltire)
    yield "espagne", house("espagne", 0xB3262B, lambda cloth: cloth.paste(rgb(0xE3B23C), (0, 9, LONG, 27)))


def saltire(cloth):
    """La croix de Bourgogne : deux troncs rouges écotés."""
    for x in range(LONG):
        for y in range(TALL):
            for along in (y / TALL, 1 - y / TALL):
                off = abs((x - 3) / (LONG - 3) - along) * TALL * .86
                if off < 2.6 or off < 4.6 and (x + y) % 8 < 3:
                    cloth.putpixel((x, y), rgb(0xA8242A))


def royal():
    """Le pavillon de la Marine royale : bleu de France, une ancre d'or sous sa couronne, un galon tout autour."""
    cloth = Image.new("RGB", (LONG, TALL), rgb(0x1F3A78))
    lay(cloth, ancre, (30, 22), .46, GOLD, INK)
    for y, row in enumerate(("#....#....#", "##..###..##", "###########", ".#########.")):
        for x, dot in enumerate(row):
            if dot == "#":
                cloth.putpixel((25 + x, 5 + y), rgb(PALE if y < 3 else GOLD))
    out = Image.new("RGBA", (LONG, TALL))
    for y in range(TALL):
        for x in range(LONG):
            weave = noise("trame", x, y) * .04 + .03 * ((x + y) % 2)
            if x < 3:
                colour = lit(rgb(0xB59A6C), weave - .35 * (x == 1 and y % 6 == 3))
            elif y in (0, 1, TALL - 2, TALL - 1) or x >= LONG - 2:
                colour = lit(rgb(GOLD), weave + (.16 if (x + y) % 4 == 0 else 0))
            else:
                colour = lit(cloth.getpixel((x, y)), weave - .1 * y / TALL - .08 * x / LONG)
            out.putpixel((x, y), colour + (255,))
    return out


def lit_hex(value, k):
    r, g, b = lit(rgb(value), k)
    return r << 16 | g << 8 | b


if __name__ == "__main__":
    board = Image.new("RGB", (12 * (LONG + 4) + 4, 4 * (TALL + 4) + 4), (120, 160, 210))
    for season in range(1, 13):
        for row, make in enumerate(MAKES):
            one = flag(season, make)
            one.save(OUT / f"pavillon_{season}_{make}.png", optimize=True)
            board.paste(one, (4 + (season - 1) * (LONG + 4), 4 + row * (TALL + 4)), one)
    royal().save(OUT / "pavillon_marine.png", optimize=True)
    for name, one in houses():
        one.save(OUT / f"pavillon_{name}.png", optimize=True)
    flag(None, "simple").save(OUT / "pavillon_sans_nom.png", optimize=True)
    if len(sys.argv) > 1:
        board.resize((board.width * 3, board.height * 3), Image.NEAREST).save(sys.argv[1])
