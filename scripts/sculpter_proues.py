#!/usr/bin/env python3
"""Sculpte et peint les figures de proue. Tout est fait ici : rien ne vient de Minecraft ni d'un autre mod.

    python3 scripts/sculpter_proues.py

Chaque figure donne un maillage `models/block/proue/<nom>.obj`, que Forge lit comme n'importe quel bloc, sa texture,
et tout ce que le jeu attend d'un bloc : modèles, recette, butin, poids. Le dessin déborde du bloc ; le bloc, lui,
n'en occupe qu'un.
Repère, en seizièmes : x = 0 au milieu, y = 0 au bas du bloc, l'avant vers -z, l'étrave derrière z = 8.
"""
import colorsys, json, math

from PIL import Image

import modeler_recompenses as shop
from modeler_recompenses import ASSETS, FACE, mix, noise
from peindre_livrees import LIVERIES

GOLD, CREAM, BONE, INK = 0xDDA63A, 0xE9DCBC, 0xE0D4B4, 0x1C1418
RED, TEAL, NAVY, WOOD, SKIN = 0xA32C24, 0x2F8C86, 0x2C4A78, 0x6E4628, 0xE0AE86


# ------------------------------------------------------------------ peindre

def lit(colour, k):
    """Sous une livrée, la peinture du jeu ; en bois nu, l'ombre garde la chaleur du bois."""
    if livery not in WOODS:
        return shop.lit(colour, k)
    return tuple(max(0, min(255, round(c * (1 + k * warm)))) for c, warm in zip(colour[:3], (.95, 1.02, 1.12)))


# La peau, les yeux, la flamme : ce qu'aucune peinture ne recouvre.
BARE = {INK, SKIN, 0xF6F0E0, 0xF3E9C8, 0x2F6F66, 0x3A5C8C, 0xB5503E, 0xF2C23C, 0xF6D24A, 0xE0442A, 0xF2A83A, 0xFFE89A, 0xF0A83A}

# Ce que devient chaque famille de couleurs sous une livrée. L'or est celui de la livrée.
COATS = {
    "sang": dict(froid=0x8E2420, chaud=0x2A3C5C, clair=0xE9DCB8, gris=0x9A4630, brun=0x5A3522),
    "nuit": dict(froid=0x2B5296, chaud=0x6E2A5A, clair=0xA9AFCB, gris=0x4A3B62, brun=0x3B2C4A),
    "fantome": dict(froid=0x5E9484, chaud=0x3A5A60, clair=0xC8D2BE, gris=0x7F9488, brun=0x5B6A5C),
}
# Sans livrée, la figure est taillée dans le bois du navire : le jeu prend le plus proche de ces quatre tons.
WOODS = {"sapin": 0x89653F, "chene_noir": 0x644629, "chene": 0xA38656, "bouleau": 0xBFAC78}
FLAME = {0xF2C23C, 0xF6D24A, 0xF2A83A, 0xFFE89A, 0xF0A83A}
AGED = 0xB58A3A  # la dorure que la mer a mangée
livery = "sapin"  # la livrée ou le bois qu'on peint


def brass(hue, rich, bright):
    return 34 <= hue <= 50 and rich > .38 and bright > .5


def stain(value):
    """Sans livrée, pas de peinture : rien que du bois, plus clair ou plus sombre, et de la dorure."""
    if value in FLAME:
        return value
    hue, rich, bright = colorsys.rgb_to_hsv(*(c / 255 for c in shop.rgb(value)))
    if value not in BARE and brass(hue * 360, rich, bright):
        value = 0xC8C8C8  # une grande surface dorée coûterait une fortune : du bois clair
    light = sum(k * c for k, c in zip((.3, .59, .11), shop.rgb(value))) / 255
    red, green, blue = lit(shop.rgb(WOODS[livery]), max(-.62, min(.28, (light - .5) * (1.1 if light < .25 else .8))))
    return red << 16 | green << 8 | blue


def weather(colour, face, x, y, w, h, seed):
    """Le fil du bois, les gerces et le creux des arêtes, par-dessus la sculpture."""
    along, across = (x, y) if w > h and face not in ("top", "bottom") else (y, x)
    k = .07 * noise(seed, face, across, along // 5) + .03 * noise(seed, face, x, y)
    if noise(seed, face, across, along // 4, 7) > .8 and min(w, h) > 2:
        k -= .15
    return lit(tuple(colour[:3]), k)


def worn(value):
    """La couleur d'une matière, sous la livrée qu'on peint."""
    if livery in WOODS:
        return stain(value)
    if value in BARE:
        return value if livery != "fantome" or value != SKIN else 0xA9BCA6
    hue, rich, bright = colorsys.rgb_to_hsv(*(c / 255 for c in shop.rgb(value)))
    hue *= 360
    if bright < .28:
        return value
    if brass(hue, rich, bright):
        role, usual = LIVERIES[livery]["or_"], .88
    else:
        family, usual = (("clair", .9) if rich < .32 and bright > .68 else ("gris", .5) if rich < .25 else
                         ("brun", .5) if 10 <= hue <= 45 and bright < .66 else
                         ("froid", .55) if 60 < hue < 300 else ("chaud", .65))
        role = COATS[livery][family]
    red, green, blue = lit(shop.rgb(role), max(-.3, min(.3, (bright - usual) * .7)))
    return red << 16 | green << 8 | blue


def rgb(value):
    return shop.rgb(worn(value))


def cloth(colour, hem=None, **how):
    return shop.cloth(worn(colour), hem and worn(hem), **how)


def fur(colour, belly=None):
    return shop.fur(worn(colour), None if belly is None else worn(belly))


def drawn(rows, palette, over, face="front"):
    return shop.drawn(rows, {key: worn(colour) for key, colour in palette.items()}, over, face)


def hull(*_):
    """Le bois du navire lui-même : le jeu le met à la place, selon la coque et sa livrée."""
    raise AssertionError("se peint en jeu")


def carved(colour, grain=.05, gold_edge=False):
    """Du bois sculpté et peint : arête claire en haut, creux sombre en bas, le fil du bois dessous."""
    colour, gilt = rgb(colour), shop.rgb(AGED) if livery in WOODS else rgb(GOLD)

    def paint(face, x, y, w, h, seed):
        k = FACE[face] + noise(seed, face, x, y // 3) * grain + noise(seed, face, x, y) * .025
        if min(w, h) > 2:
            k += .12 if y == 0 else -.14 if y == h - 1 else -.05 if x in (0, w - 1) else 0
        if gold_edge and face not in ("top", "bottom") and y == h - 1:
            return lit(gilt, k + .1)
        return lit(colour, k)
    return paint


def gilt(colour=GOLD):
    """La feuille d'or : des éclats larges, et l'usure là où la mer frappe."""
    plain, colour = rgb(colour), shop.rgb(AGED) if livery in WOODS else rgb(colour)

    def paint(face, x, y, w, h, seed):
        if livery in WOODS and (0 < y < h - 1 and min(w, h) > 3 or noise(seed, face, x // 2, y, 3) > .6):
            return lit(plain, FACE[face] + noise(seed, face, x, y // 3) * .05)
        k = FACE[face] + .2 * (1 - (x + y) / max(1, w + h - 2)) - .08 + noise(seed, face, x // 2, y // 2) * .05
        if h > 2 and y == h - 1:
            k -= .2
        return lit(colour, k + (.14 if noise(seed, face, x, y) > .86 else 0))
    return paint


def scaled(colour, rim):
    """Des écailles en quinconce."""
    colour, rim = rgb(colour), rgb(rim)

    def paint(face, x, y, w, h, seed):
        row = y // 2
        edge = (x + 2 * (row % 2)) % 4
        k = FACE[face] + noise(seed, face, x // 2, row) * .06
        return lit(rim, k) if y % 2 and edge in (1, 2) else lit(colour, k - .14 * (edge in (0, 3) and y % 2))
    return paint


def maned(colour, tip):
    """Des mèches qui tombent, claires au bout."""
    colour, tip = rgb(colour), rgb(tip)

    def paint(face, x, y, w, h, seed):
        lock = noise(seed, face, x // 2)
        k = FACE[face] + lock * .12 - (.16 if x % 2 == 0 and y % 5 else 0) + noise(seed, face, x, y) * .03
        return lit(tip if y >= h - 2 - (lock > 0) and face not in ("top", "bottom") else colour, k)
    return paint


def feathered(colour, tip, long=3, up=False):
    """Des rangs de plumes, le bout des grandes d'une autre couleur, en bas ou en haut."""
    colour, tip = rgb(colour), rgb(tip)

    def paint(face, x, y, w, h, seed):
        y = h - 1 - y if up else y
        k = FACE[face] + noise(seed, x // 2, y // 3) * .06 - (.16 if (y + x // 2 % 2) % 3 == 2 else 0)
        return lit(tip if y >= h - long + x // 2 % 2 else colour, k)
    return paint


# ------------------------------------------------------------------ sculpter

def spin(point, pivot, turn):
    """Tourne autour de x, puis y, puis z. Un x positif lève ce qui pointe vers l'avant."""
    x, y, z = (p - q for p, q in zip(point, pivot))
    a, b, c = map(math.radians, turn)
    y, z = y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)
    x, z = x * math.cos(b) + z * math.sin(b), z * math.cos(b) - x * math.sin(b)
    x, y = x * math.cos(c) - y * math.sin(c), x * math.sin(c) + y * math.cos(c)
    return x + pivot[0], y + pivot[1], z + pivot[2]


class Figure:
    """Des os et des boîtes, comme un modèle d'entité, mais figés dans un maillage."""

    def __init__(self, name, grow=1):
        """@param grow les grands navires portent plus grand, à plus gros points, comme les grandes bêtes du jeu"""
        self.name, self.grow, self.bones, self.boxes = name, grow, {None: ()}, []
        self.bone("socle", (0, 0, 8))

    def bone(self, name, pivot, turn=(0, 0, 0), parent=None):
        self.bones[name] = ((pivot, turn), *self.bones[parent])
        return self.on(name)

    def on(self, name):
        """Revient à un os déjà fait."""
        self.last = self.bones[name]
        return self

    def box(self, at, size, paint, puff=0):
        """Une boîte sur le dernier os. `at` : son coin du côté des plus petits x, y et z."""
        self.boxes.append((at, size, paint, puff, self.last))
        return self

    def faces(self):
        """Chaque face : sa place sur la texture, ses quatre coins, et d'où elle se voit."""
        for (u, v), (at, size, paint, puff, bones) in zip(self.places, self.boxes):
            (x0, y0, z0), (w, h, d) = (c - puff for c in at), size
            x1, y1, z1 = x0 + w + 2 * puff, y0 + h + 2 * puff, z0 + d + 2 * puff
            for (fu, fv, fw, fh), corners, normal in (
                    ((d, 0, w, d), ((x1, y1, z1), (x0, y1, z1), (x0, y1, z0), (x1, y1, z0)), (0, 1, 0)),
                    ((d + w, 0, w, d), ((x1, y0, z0), (x0, y0, z0), (x0, y0, z1), (x1, y0, z1)), (0, -1, 0)),
                    ((0, d, d, h), ((x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)), (1, 0, 0)),
                    ((d, d, w, h), ((x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)), (0, 0, -1)),
                    ((d + w, d, d, h), ((x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)), (-1, 0, 0)),
                    ((2 * d + w, d, w, h), ((x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)), (0, 0, 1))):
                for pivot, turn in bones:
                    corners = [spin(c, pivot, turn) for c in corners]
                    normal = spin(normal, (0, 0, 0), turn)
                corners = [(x * self.grow, y * self.grow, 8 + (z - 8) * self.grow) for x, y, z in corners]
                spots = ((u + fu, v + fv), (u + fu + fw, v + fv), (u + fu + fw, v + fv + fh), (u + fu, v + fv + fh))
                yield spots, corners, normal, paint is hull

    def pack(self):
        order = sorted((i for i, box in enumerate(self.boxes) if box[2] is not hull), key=lambda i: -(self.boxes[i][1][1] + self.boxes[i][1][2]))
        for side in (32, 64, 128, 256):
            self.places, x, y, tall = [(0, 0)] * len(self.boxes), 0, 0, 0
            for i in order:
                w, h, d = self.boxes[i][1]
                if x + 2 * (w + d) > side:
                    x, y, tall = 0, y + tall, 0
                self.places[i], x, tall = (x, y), x + 2 * (w + d), max(tall, h + d)
            if y + tall <= side and max(2 * (b[1][0] + b[1][2]) for b in self.boxes) <= side:
                break
        else:
            raise SystemExit(f"{self.name} : texture trop grande")
        sheet, used = Image.new("RGB", (side, side)), []
        for seed, ((u, v), (_, (w, h, d), paint, _, _)) in enumerate(zip(self.places, self.boxes)):
            if paint is hull:
                continue
            for face, fx, fy, fw, fh in (("top", d, 0, w, d), ("bottom", d + w, 0, w, d), ("right", 0, d, d, h),
                                         ("front", d, d, w, h), ("left", d + w, d, d, h), ("back", 2 * d + w, d, w, h)):
                for px in range(fw):
                    for py in range(fh):
                        # Le dessus se lit de l'arrière vers l'avant : on le retourne pour peindre de l'avant.
                        colour = paint(face, px, fh - 1 - py if face == "top" else py, fw, fh, seed)
                        if livery in WOODS:
                            colour = weather(colour, face, px, py, fw, fh, seed)
                        sheet.putpixel((u + fx + px, v + fy + py), tuple(colour[:3]))
                        used.append((u + fx + px, v + fy + py))
        # De loin, le jeu mélange les points voisins : le vide prend la teinte moyenne, pas du noir.
        colours = [sheet.getpixel(at) for at in used]
        mean, used = tuple(sum(c[i] for c in colours) // len(colours) for i in range(3)), set(used)
        for px in range(side):
            for py in range(side):
                if (px, py) not in used:
                    sheet.putpixel((px, py), mean)
        return sheet

    def save(self):
        side = self.pack().width
        models = ASSETS / "models/block/proue"
        models.mkdir(exist_ok=True)
        number = lambda value: f"{round(value, 4) + 0.0:g}"
        points, spots, normals, quads = {}, {}, {}, ([], [])
        rank = lambda known, *values: known.setdefault(" ".join(map(number, values)), len(known) + 1)
        for uv, corners, normal, timber in self.faces():
            side_of, wide = rank(normals, *normal), side
            if timber:  # une planche du jeu : seize points, le fil couché
                low, wide = [min(at[i] for at in uv) for i in range(2)], 16
                uv = [(u - low[0], v - low[1]) for u, v in uv]
            quads[timber].append(" ".join("{}/{}/{}".format(rank(points, x / 16 + .5, y / 16, z / 16 + .5),
                                                            rank(spots, u / wide, 1 - v / wide), side_of)
                                          for (x, y, z), (u, v) in reversed(list(zip(corners, uv)))))
        (models / f"{self.name}.obj").write_text("\n".join(
            ["# scripts/sculpter_proues.py", "mtllib proue.mtl", *(f"v {p}" for p in points),
             *(f"vt {p}" for p in spots), *(f"vn {p}" for p in normals), "usemtl figure",
             *(f"f {q}" for q in quads[0]), "usemtl coque", *(f"f {q}" for q in quads[1])]) + "\n")

    def paint(self, suffix=""):
        folder = ASSETS / "textures/block/proue"
        folder.mkdir(exist_ok=True)
        self.pack().save(folder / f"{self.name}{suffix}.png", optimize=True)


def sides():
    """Bâbord puis tribord : +1 et -1, et de quoi retourner une boîte."""
    for side in (1, -1):
        yield side, lambda x, w, side=side: x if side > 0 else -x - w


def volute(m, low=0, tall=8):
    """Le pied de toute figure : une console taillée dans le bois de la coque, filets et enroulements dorés."""
    m.bone("socle", (0, 0, 8))
    m.box((-3, low, 3), (6, tall, 5), hull).box((-2, low - 3, 5), (4, 3, 3), hull)
    m.box((-3, low, 3), (6, 1, 5), gilt(), .15).box((-2, low - 3, 5), (4, 1, 3), gilt(), .15)
    for side, at in sides():
        m.box((at(3, 1), low + tall - 5, 3), (1, 4, 4), drawn("gggg gwwg gwgg gggg", dict(g=GOLD, w=0x8A5A1E),
                                                              gilt(), "right" if side > 0 else "left"))


def goeland():
    """La yole : un goéland qui prend son envol."""
    white, grey = feathered(0xEFEBDD, 0xCFCBBE), feathered(0x9AA6AE, 0x2B2A30, 4)
    m = Figure("goeland")
    volute(m, 0, 6)
    m.bone("corps", (0, 8, 4), (24, 0, 0)).box((-3, 5, -5), (6, 6, 11), white)
    m.box((-2, 6, 6), (4, 2, 4), white)
    m.bone("cou", (0, 9, -3), (-14, 0, 0), "corps").box((-2, 7, -7), (4, 8, 5), white)
    m.box((-2, 14, -8), (4, 4, 6), drawn(".... .... .... ....", {}, cloth(0xF4F0E4)))
    m.box((-1, 14, -12), (2, 2, 4), carved(0xE2A12B)).box((-1, 13, -12), (2, 1, 1), carved(RED))
    for side, at in sides():
        m.box((at(2, 1) - .6 * side, 16, -7), (1, 1, 1), cloth(INK), .1)
    for side, at in sides():
        m.bone("aile", (3 * side, 11, -3), (14, 24 * side, 20 * -side), "corps")
        m.box((at(3, 1), 6, -4), (1, 7, 9), feathered(0xA9B4BA, 0xEFEBDD, 2))
        m.bone("aile_2", (4 * side, 12, 5), (16, 10 * side, 0), "aile").box((at(3, 1), 7, 4), (1, 6, 9), grey, -.05)
    return m


def dauphin():
    """La pinasse : un dauphin doré qui saute devant l'étrave."""
    back, belly = gilt(), carved(CREAM)
    m = Figure("dauphin", 1.2)
    volute(m, 0, 5)
    for n, (y, z, wide, tall) in enumerate(((3, 4, 5, 5), (7, 0, 6, 6), (10, -5, 7, 7), (10, -11, 6, 6))):
        turn = (62, 40, 8, -26)[n]
        m.bone(f"dos_{n}", (0, y, z), (turn, 0, 0)).box((-wide / 2, y - tall / 2 + 1, z - 5), (wide, tall, 8), back)
        m.box((-(wide - 2) / 2, y - tall / 2 + .4, z - 5), (wide - 2, 1, 8), belly)
    m.bone("tete", (0, 9, -15), (-34, 0, 0)).box((-3, 6, -19), (6, 6, 5), back)
    m.box((-1, 6, -24), (3 - 1, 2, 5), back, .2).box((-1, 5, -23), (2, 1, 4), carved(RED))
    for side, at in sides():
        m.on("tete").box((at(3, 1), 8, -18), (1, 2, 2), cloth(INK), -.2)
        m.bone("nageoire", (3 * side, 9, -8), (18, 30 * side, -38 * side)).box((at(3, 1), 1, -9), (1, 8, 4), carved(TEAL, gold_edge=True))
    m.bone("aileron", (0, 13, -4), (26, 0, 0)).box((-1, 13, -6), (2, 5, 4), carved(TEAL), -.2)
    m.box((-1, 15, -4), (2, 3, 3), carved(TEAL), -.3)
    for side, at in sides():
        m.bone("queue", (0, 1, 7), (10, 0, 62 * -side)).box((at(0, 7), 0, 4), (7, 2, 4), carved(TEAL, gold_edge=True))
    return m


def espadon():
    """Le sloop : un espadon, le rostre en avant."""
    back, flank = carved(NAVY), carved(0xB9C4C8)
    m = Figure("espadon", 1.2)
    volute(m, 0, 6)
    m.bone("corps", (0, 6, 6), (26, 0, 0))
    m.box((-3, 5, -10), (6, 5, 15), back).box((-3, 2, -10), (6, 3, 15), flank)
    m.box((-3, 5, -10), (6, 1, 15), gilt(), .12)
    m.box((-2, 3, -15), (4, 6, 5), back).box((-2, 2, -14), (4, 2, 4), flank)
    m.box((-1, 5, -21), (2, 2, 6), gilt()).box((-1, 5, -31), (2, 2, 10), gilt(0xF0D48A), -.4)
    for side, at in sides():
        m.box((at(2, 1), 6, -14), (1, 2, 2), cloth(0xF3E9C8), -.2).box((at(2, 1), 6, -14), (1, 1, 1), cloth(INK), .1)
    m.bone("voile", (0, 10, -8), (-12, 0, 0), "corps")
    for n, tall in enumerate((9, 8, 6, 5, 4)):
        m.box((-.5, 9, -9 + 3 * n), (1, tall, 3), feathered(0x3E6AA6, GOLD, 1))
    for side, at in sides():
        m.bone("nageoire", (3 * side, 4, -7), (26, 24 * side, -46 * side), "corps")
        m.box((at(3, 1), -5, -8), (1, 9, 4), feathered(0x3E6AA6, GOLD, 1))
    return m


def hippocampe():
    """Le cotre : un cheval marin, la crinière en nageoire et la queue enroulée."""
    body, belly, fin = scaled(TEAL, 0x6FC0AE), carved(0xE3C37A), feathered(0xC5452F, GOLD, 1)
    m = Figure("hippocampe", 1.1)
    volute(m, 2, 7)
    m.bone("ventre", (0, 4, 3), (-22, 0, 0)).box((-3, 1, -3), (6, 10, 7), body)
    m.box((-2, 1, -4), (4, 10, 1), belly)
    m.bone("poitrail", (0, 11, 0), (-10, 0, 0), "ventre").box((-3, 10, -5), (6, 8, 8), body, .2)
    m.box((-2, 10, -6), (4, 8, 1), belly, .2)
    m.bone("cou", (0, 17, -1), (30, 0, 0), "poitrail").box((-2, 16, -4), (4, 9, 6), body, .2)
    m.box((-1, 16, -5), (2, 8, 1), belly)
    m.bone("tete", (0, 24, -1), (16, 0, 0), "cou").box((-2.5, 22, -6), (5, 6, 8), carved(TEAL))
    m.box((-1.5, 21, -12), (3, 4, 7), carved(TEAL)).box((-2, 21, -13), (4, 4, 1), gilt())
    m.box((-2.5, 25, -7), (5, 2, 1), gilt(), .1)
    for side, at in sides():
        m.on("tete").box((at(2, 1) + .2 * side, 24, -5), (1, 2, 2), cloth(0xF3E9C8)).box((at(2, 1) + .4 * side, 24, -5), (1, 1, 1), cloth(INK), .1)
        m.bone("oreille", (2 * side, 27, 0), (20, 0, -22 * side), "tete").box((at(1, 1), 27, -1), (1, 4, 2), gilt())
        m.bone("nageoire", (3 * side, 13, 1), (0, 38 * side, 0), "poitrail").box((at(3, 1), 9, 0), (1, 8, 6), fin)
    for n, tall in enumerate((5, 5, 4)):
        m.bone("crete", (0, 27 - 4 * n, 2), (-24, 0, 0), "cou").box((-.5, 24 - 5 * n, 1), (1, tall, 4), fin)
    m.bone("couronne", (0, 28, -3), (0, 0, 0), "tete").box((-2, 28, -5), (4, 1, 4), gilt())
    for x, z in ((-2, -5), (1, -5), (-2, -2), (1, -2)):
        m.box((x, 29, z), (1, 2, 1), gilt())
    # La queue s'enroule vers l'avant, sous le ventre.
    m.bone("queue_1", (0, 2, 3), (38, 0, 0)).box((-2, -5, 0), (4, 8, 5), body, .1)
    m.bone("queue_2", (0, -4, 3), (-50, 0, 0), "queue_1").box((-2, -10, 1), (4, 7, 4), body, -.2)
    m.bone("queue_3", (0, -9, 3), (-75, 0, 0), "queue_2").box((-1.5, -14, 1), (3, 6, 3), body)
    m.bone("queue_4", (0, -13, 3), (-85, 0, 0), "queue_3").box((-1.5, -17, 1), (3, 5, 3), gilt(), -.3)
    return m


FACE_ROWS = "...... ...... wk..kw wk..kw ...... ..rr.."


def sirene():
    """Le brick : une sirène, les cheveux au vent et la queue le long de l'étrave."""
    skin, tail, hair = carved(SKIN, .02), scaled(0x2E8F7E, 0x8FD0A4), maned(0xB8482A, 0xE08A3C)
    dress = carved(0x27586E, gold_edge=True)
    m = Figure("sirene", 1.4)
    volute(m, 3, 6)
    m.bone("taille", (0, 6, 4), (-34, 0, 0))
    m.box((-3, 4, 0), (6, 5, 5), tail, .3).box((-3, 8, 0), (6, 2, 5), gilt(), .5)
    m.bone("buste", (0, 9, 3), (8, 0, 0), "taille")
    m.box((-3, 9, 0), (6, 6, 4), dress, .2).box((-4, 14, 0), (8, 4, 4), dress, .2)
    m.box((-2, 17, 1), (4, 2, 2), skin, .1).box((-3, 17, -.5), (6, 1, 1), gilt(), .1)
    m.box((-1, 14, -1), (2, 2, 1), gilt(0xF0D48A))
    m.bone("tete", (0, 19, 2), (26, 0, 0), "buste")
    m.box((-3, 19, -1), (6, 6, 6), drawn(FACE_ROWS, dict(w=0xF6F0E0, k=0x2F6F66, r=0xB5503E), skin))
    m.box((-3, 23, -1), (6, 3, 6), hair, .5).box((-3, 18, 2), (6, 6, 4), hair, .6)
    m.box((-3, 25, -2), (6, 1, 2), gilt(), .3).box((-1, 26, -2), (2, 2, 1), gilt(), .2)
    m.bone("meches", (0, 20, 6), (-42, 0, 0), "tete").box((-4, 10, 5), (8, 11, 3), hair)
    m.bone("meches_2", (0, 11, 7), (-24, 0, 0), "meches").box((-3, 4, 5), (6, 8, 2), hair)
    for side, at in sides():
        m.bone("bras", (4 * side, 17, 2), (-48, 0, 14 * side), "buste").box((at(4, 2), 10, 1), (2, 8, 3), skin)
        m.box((at(4, 2), 15, 1), (2, 3, 3), dress, .3)
        m.bone("main", (5 * side, 10, 2), (-26, 0, -10 * side), "bras").box((at(4, 2), 3, 1), (2, 7, 3), skin, -.2)
        m.box((at(4, 2), 5, 1), (2, 1, 3), gilt(), .2)
    m.bone("queue_1", (0, 6, 4), (22, 0, 0)).box((-3, -3, 1), (6, 9, 5), tail)
    m.bone("queue_2", (0, -2, 4), (-16, 0, 0), "queue_1").box((-2, -10, 1), (4, 8, 4), tail, .2)
    m.bone("queue_3", (0, -9, 3), (-58, 0, 0), "queue_2").box((-1.5, -16, 1), (3, 7, 3), tail, .2)
    for side, at in sides():
        m.bone("nageoire", (0, -15, 2), (0, 0, 40 * side), "queue_3").box((at(0, 4), -23, 2), (4, 9, 1), feathered(0x46B09A, GOLD, 2))
        m.bone("hanche", (3 * side, 8, 4), (0, 30 * side, -26 * -side), "taille").box((at(3, 1), 3, 2), (1, 6, 4), feathered(0x46B09A, GOLD, 1))
    return m


def loup():
    """La corvette : un loup gueule ouverte, lancé sur sa proie."""
    coat, pale, dark = fur(0x6C7078, 0xB9B6AC), fur(0xC9C4B6), fur(0x3E4048)
    ruff = maned(0x565A64, 0xC9C4B6)
    m = Figure("loup", 1.3)
    volute(m, 1, 8)
    m.bone("poitrail", (0, 6, 6), (18, 0, 0))
    m.box((-4, 2, -5), (8, 9, 11), ruff).box((-3, 1, -6), (6, 8, 3), pale)
    m.bone("cou", (0, 9, -3), (24, 0, 0), "poitrail").box((-3.5, 6, -10), (7, 8, 9), ruff, .3)
    m.box((-3.5, 6, -5), (7, 8, 2), carved(RED), .8).box((-3.5, 6, -5), (7, 8, 1), gilt(), .9)
    m.box((-1, 3, -5), (2, 3, 2), gilt(), .2)
    m.bone("tete", (0, 11, -9), (-30, 0, 0), "cou")
    m.box((-4, 7, -15), (8, 7, 7), drawn("........ ........ dd....dd ydd..ddy .yk..ky. ........ ........",
                                     dict(d=0x3E4048, y=0xF2C23C, k=INK), coat))
    m.box((-5, 6, -12), (10, 5, 3), ruff)
    m.box((-2, 9, -22), (4, 3, 7), coat).box((-1, 11, -22.4), (2, 1, 2), cloth(INK), .1)
    for side, at in sides():
        m.on("tete").box((at(1, 1), 7, -22), (1, 2, 1), carved(CREAM)).box((at(1, 1), 8, -19), (1, 1, 3), carved(CREAM), -.1)
        m.bone("oreille", (3 * side, 14, -10), (16, 0, -12 * side), "tete")
        m.box((at(1, 3), 13, -11), (3, 3, 2), dark).box((at(2, 1), 16, -11), (1, 2, 1), dark)
    m.bone("machoire", (0, 8, -14), (-24, 0, 0), "tete").box((-2, 5, -21), (4, 2, 7), pale)
    m.box((-1, 7, -20), (2, 1, 6), carved(0xB8433C), -.1)
    for side, at in sides():
        m.box((at(1, 1), 7, -21), (1, 2, 1), carved(CREAM), -.1)
    for side, at in sides():
        m.bone("patte", (3 * side, 5, -3), (66 if side > 0 else 48, 0, 0), "poitrail").box((at(3, 3), -3, -5), (3, 9, 4), coat)
        m.bone("griffe", (4 * side, -3, -3), (-38, 0, 0), "patte").box((at(3, 3), -10, -5), (3, 8, 3), coat, -.1)
        m.box((at(3, 3), -12, -6), (3, 3, 4), pale, .2)
        for x in (3, 5):
            m.box((at(x, 1), -13, -6), (1, 1, 1), carved(INK))
    return m


def lion():
    """La frégate : le lion d'or couronné, dressé sur l'étrave."""
    gold, mane, pale = gilt(0xD9A036), maned(0x9C4A1E, GOLD), carved(0xF0D48A)
    m = Figure("lion", 1.4)
    volute(m, 1, 8)
    m.bone("corps", (0, 4, 5), (-16, 0, 0))
    m.box((-4, 2, -1), (8, 13, 7), gold).box((-3, 3, -2), (6, 11, 1), pale)
    m.box((-5, 10, -3), (10, 9, 9), mane, .2).box((-3, 6, -4), (6, 5, 2), mane)
    m.bone("tete", (0, 19, 1), (18, 0, 0), "corps")
    m.box((-6, 16, -3), (12, 12, 5), mane).box((-5, 15, 1), (10, 12, 4), mane, .2)
    m.box((-4, 18, -8), (8, 8, 6), drawn("........ bbb..bbb .wk..kw. ........ ........ ........ ........ ........",
                                       dict(b=0x8A4A1C, w=0xF6F0E0, k=INK), gold))
    m.box((-2, 20, -12), (4, 3, 4), pale).box((-1, 22, -12.5), (2, 1, 2), cloth(0x5A2A1C), .2)
    m.box((-2, 17, -10), (4, 1, 3), pale).box((-1.5, 18, -10), (3, 2, 2), carved(RED))
    for side, at in sides():
        m.box((at(1, 1), 18, -12), (1, 2, 1), carved(CREAM))
        m.box((at(4, 2), 25, -4), (2, 3, 2), gold)
    m.box((-4, 26, -6), (8, 2, 7), gilt(0xF0C050), .1)
    for x in (-4, -1, 2):
        m.box((x, 28, -6), (2, 2 + (x == -1), 1), gilt(0xF0C050), .1).box((x, 28, 0), (2, 2, 1), gilt(0xF0C050), .1)
    m.box((-1, 26, -7), (2, 2, 1), carved(RED), .1)
    for side, at in sides():
        m.bone("bras", (4 * side, 13, 0), (72 if side > 0 else 40, 0, 0), "corps").box((at(4, 3), 4, -2), (3, 10, 4), gold, .2)
        m.bone("patte", (5 * side, 5, 0), (-34, 0, 0), "bras").box((at(4, 3), -3, -2), (3, 8, 4), gold)
        m.box((at(4, 3), -5, -3), (3, 3, 5), pale, .3)
        for x in (4, 6):
            m.box((at(x, 1), -7, -3), (1, 2, 1), carved(CREAM))
        m.bone("cuisse", (4 * side, 4, 3), (26, 0, 0)).box((at(3, 3), -4, 1), (3, 9, 5), gold, .2)
        m.box((at(3, 3), -6, -2), (3, 3, 7), pale, .1)
    return m


def serpent():
    """Le trois-mâts : un dragon de mer, le cou en col de cygne et la gueule ouverte."""
    skin, belly, fin = scaled(0x1F6B58, 0x49A37E), carved(0xE0B65A), feathered(0xB23626, GOLD, 1)
    m = Figure("serpent", 1.4)
    volute(m, 1, 8)
    last = None
    chain = (((0, 2, 5), 6, 10, 9), ((0, 9, 3), -44, 9, 8), ((0, 16, 3), 34, 9, 7), ((0, 23, 3), 30, 8, 6))
    for n, (pivot, turn, tall, wide) in enumerate(chain):
        m.bone(f"cou_{n}", pivot, (turn, 0, 0), last)
        last = f"cou_{n}"
        y, half = pivot[1] - 1, wide / 2
        m.box((-half, y, pivot[2] - 4), (wide, tall, wide), skin)
        m.box((-half + 1, y, pivot[2] - 5), (wide - 2, tall, 1), belly)
        m.box((-.5, y + 1, pivot[2] - 4 + wide), (1, tall - 2, 4 - n // 2), fin)
    m.bone("tete", (0, 29, 2), (-10, 0, 0), last)
    m.box((-4, 28, -5), (8, 6, 8), drawn("........ gg....gg yyg..gyy .ky..yk. ........ ........",
                                       dict(g=GOLD, y=0xF6D24A, k=INK), skin))
    m.box((-3, 30, -14), (6, 3, 9), skin).box((-3, 33, -14), (6, 1, 2), gilt()).box((-4, 33, -6), (8, 1, 3), gilt(), .1)
    for side, at in sides():
        m.on("tete").box((at(2, 1), 34, -14), (1, 1, 2), skin)
        for z in (-14, -11, -8):
            m.box((at(2, 1), 28, z), (1, 2, 1), carved(CREAM), -.05)
        m.bone("corne", (3 * side, 33, 2), (-24, 14 * side, 0), "tete").box((at(2, 2), 32, 2), (2, 2, 7), gilt())
        m.bone("corne_2", (3 * side, 33, 8), (-26, 0, 0), "corne").box((at(2, 2), 32, 8), (2, 2, 5), gilt(0xF0D48A), -.3)
        m.bone("oreille", (4 * side, 31, 1), (0, 42 * side, 0), "tete").box((at(4, 1), 27, 1), (1, 7, 7), fin)
    m.bone("machoire", (0, 28, -2), (-28, 0, 0), "tete").box((-3, 26, -13), (6, 2, 11), belly)
    for side, at in sides():
        for z in (-13, -9):
            m.box((at(2, 1), 28, z), (1, 2, 1), carved(CREAM), -.05)
    m.bone("langue", (0, 29, -6), (16, 0, 0), "machoire").box((-1, 28, -16), (2, 1, 11), carved(0xC23A30))
    for side, at in sides():
        m.bone("aile", (4 * side, 8, 4), (-10, 42 * side, -18 * side)).box((at(4, 1), 4, 3), (1, 10, 8), fin)
    return m


def victoire():
    """Le galion : une Victoire ailée, toute d'or et de blanc, la trompette levée."""
    skin, robe, gold = carved(SKIN, .02), cloth(0xEDE4CC, GOLD, folds=4), gilt()
    hair, wing = maned(0x8A5A24, 0xD9A84A), feathered(0xEFE6CE, GOLD, 4, up=True)
    m = Figure("victoire", 1.6)
    volute(m, 0, 9)
    m.bone("jupe", (0, 2, 5), (-22, 0, 0))
    m.box((-5, -3, 0), (10, 6, 8), robe, .3).box((-4, 2, 0), (8, 12, 6), robe, .3)
    m.box((-4, 13, 0), (8, 2, 6), gold, .5)
    m.bone("pan", (0, 12, 0), (10, 0, 0), "jupe").box((-2, 1, -2), (4, 12, 2), cloth(NAVY, GOLD, folds=4))
    m.bone("buste", (0, 14, 3), (4, 0, 0), "jupe")
    m.box((-4, 14, 0), (8, 9, 5), carved(0xEDE4CC), .25).box((-4, 18, -1), (8, 4, 2), gold, .1)
    m.box((-5, 21, 0), (10, 2, 5), gold, .2).box((-1, 18, -2), (2, 3, 1), carved(RED), .1)
    m.box((-2, 23, 1), (4, 2, 3), skin)
    m.bone("tete", (0, 25, 3), (14, 0, 0), "buste")
    m.box((-4, 24, -2), (8, 8, 7), drawn("........ ........ ........ .bb..bb. .wk..kw. ........ ...rr... ........",
                                       dict(b=0x8A5A24, w=0xF6F0E0, k=0x3A5C8C, r=0xB5503E), skin))
    m.box((-4, 30, -2), (8, 3, 7), hair, .5).box((-4, 23, 2), (8, 8, 4), hair, .6)
    m.box((-4, 30, -2), (8, 1, 7), gold, .9)
    for side, at in sides():
        for n in range(3):
            m.bone("laurier", (4 * side, 31, 1), (0, 0, -24 * side), "tete")
            m.box((at(4, 1), 30 + n % 2, -2 + 3 * n), (1, 3, 2), gold)
    m.bone("meches", (0, 24, 6), (-26, 0, 0), "tete").box((-3, 17, 4), (6, 8, 2), hair)
    for side, at in sides():
        # Trois volées de plumes, de plus en plus hautes, qui passent de chaque côté du beaupré.
        m.bone("aile", (3 * side, 19, 4), (-8, 52 * side, -6 * side), "buste")
        m.box((at(3, 2), 14, 4), (2, 12, 6), wing).box((at(3, 2), 13, 4), (2, 2, 7), gold, .15)
        m.bone("aile_2", (4 * side, 20, 10), (-12, -14 * side, 0), "aile").box((at(3, 2), 16, 9), (2, 17, 6), wing, -.2)
        m.bone("aile_3", (4 * side, 22, 15), (-12, -14 * side, 0), "aile_2").box((at(3, 1), 18, 14), (1, 21, 6), wing)
    m.bone("bras_g", (5, 21, 2), (112, 0, 34), "buste").box((4, 13, 1), (3, 9, 3), skin).box((4, 19, 1), (3, 3, 3), gold, .3)
    m.bone("avant_g", (5, 14, 2), (20, 0, -26), "bras_g").box((4, 6, 1), (3, 8, 3), skin, -.1)
    m.bone("trompette", (5, 7, 2), (-8, 0, 12), "avant_g").box((5, -6, 2), (1, 15, 1), gold, .25)
    m.box((4, -8, 1), (3, 2, 3), gold, .1).box((3, -10, 0), (5, 2, 5), gold, .2)
    m.bone("bras_d", (-5, 21, 2), (-14, 0, -10), "buste").box((-7, 13, 1), (3, 9, 3), skin).box((-7, 19, 1), (3, 3, 3), gold, .3)
    m.bone("avant_d", (-5, 14, 2), (40, 0, 16), "bras_d").box((-7, 7, 1), (3, 7, 3), skin, -.1)
    m.box((-7, 9, 1), (3, 1, 3), gold, .2)
    return m


def faucheur():
    """Le pirate : un squelette en haillons sous le beaupré, sa lanterne à bout de bras."""
    bone, rag = carved(BONE), cloth(0x2A2630, 0x15121A, folds=4)
    m = Figure("faucheur", 1.3)
    m.bone("socle", (0, 0, 8)).box((-3, -2, 4), (6, 7, 4), hull).box((-3, 4, 4), (6, 1, 4), carved(RED), .1)
    m.bone("corps", (0, 2, 5), (-52, 0, 0))
    m.box((-3, 0, -1), (6, 4, 5), rag, .4).box((-1, 3, 1), (2, 5, 2), bone)
    for n in range(4):
        m.box((-4 + (n == 0), 7 + 2 * n, -2), (8 - 2 * (n == 0), 1, 5), bone)
    m.box((-1, 7, -2.3), (2, 8, 1), bone).box((-1, 7, 2), (2, 9, 2), bone)
    m.box((-5, 15, -1), (10, 2, 3), bone).box((-4, 7, 3), (8, 10, 1), rag, .2)
    m.bone("tete", (0, 17, 1), (40, 0, 0), "corps")
    m.box((-3, 19, -4), (7 - 1, 6, 6), drawn("...... .kk.kk .kr.rk ...... ..kk.. ......",
                                          dict(k=INK, r=0xE0442A), bone))
    m.box((-2, 17, -4), (4, 2, 4), drawn("k.k. .k.k", dict(k=INK), bone))
    m.box((-3, 23, -3), (6, 3, 6), rag, .5).box((-3, 18, 0), (6, 6, 3), rag, .6)
    m.box((-3, 24, -4), (6, 1, 1), carved(RED), .55)
    m.bone("bras_g", (4, 16, 0), (112, 0, 10), "corps").box((4, 9, -1), (2, 8, 2), bone, -.2).box((4, 13, -1), (2, 4, 3), rag, .3)
    m.bone("avant_g", (5, 9, 0), (18, 0, -12), "bras_g").box((4, 1, -1), (2, 8, 2), bone, -.3)
    m.box((4, 0, -1), (2, 2, 2), bone)
    m.bone("lanterne", (5, 1, 0), (-78, 0, 2), "avant_g").box((4.5, -2, -.5), (1, 3, 1), gilt(0x8A6A3A), -.2)
    m.box((3, -3, -2), (4, 1, 4), gilt(0x8A6A3A)).box((3, -8, -2), (4, 5, 4), drawn(
        "gyyg yhhy yhhy yhhy gyyg", dict(g=0x6A4A22, y=0xF2A83A, h=0xFFE89A), carved(0xF0A83A)))
    m.box((3, -9, -2), (4, 1, 4), gilt(0x8A6A3A), .2)
    m.bone("bras_d", (-4, 16, 0), (26, 0, -16), "corps").box((-6, 9, -1), (2, 8, 2), bone, -.2).box((-6, 12, -1), (2, 5, 3), rag, .3)
    m.bone("avant_d", (-5, 9, 0), (34, 0, 20), "bras_d").box((-6, 2, -1), (2, 8, 2), bone, -.3)
    for side, at in sides():
        m.bone("jambe", (2 * side, 1, 2), (74, 0, 4 * side), "corps").box((at(1, 2), -8, 1), (2, 9, 2), bone, -.2)
        m.box((at(1, 2), -4, 1), (2, 6, 2), rag, .4)
    return m


DATA = ASSETS.parents[1] / "data"

# Chacune, et ce qu'il faut pour la tailler en plus du bois et de la dorure.
FIGURES = {goeland: "feather", dauphin: "cod", espadon: "salmon", hippocampe: "kelp", sirene: "nautilus_shell",
           loup: "bone", lion: "gold_ingot", serpent: "scute", victoire: "goat_horn", faucheur: "lantern"}


def write(path, tree):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(tree, indent=2) + "\n")


def shelve(figure, item):
    """Le reste d'un bloc, pareil pour toutes. Dans la main et dans une case, la figure tient en entier."""
    name, block = figure.name, f"proue_{figure.name}"
    write(ASSETS / f"models/block/proue/{name}.json", {
        "loader": "forge:obj", "model": f"waterline:models/block/proue/{name}.obj", "flip_v": True,
        "automatic_culling": False, "ambientocclusion": False, "render_type": "minecraft:solid",
        "textures": {"figure": f"waterline:block/proue/{name}", "coque": "minecraft:block/spruce_planks", "particle": "minecraft:block/spruce_planks"}})
    write(ASSETS / f"blockstates/{block}.json", {"variants": {
        f"facing={side}": {"model": f"waterline:block/proue/{name}", **({"y": turn} if turn else {})}
        for side, turn in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    points = [c for _, corners, *_ in figure.faces() for c in corners]
    low, high = ([pick(p[i] for p in points) for i in range(3)] for pick in (min, max))
    fit = 15 / max(high[1] - low[1], math.hypot(high[0] - low[0], high[2] - low[2]) * .85)

    def show(turn, scale, lift=0):
        """Ramène le milieu de la figure au milieu de la case."""
        middle = [(a + b) / 2 - (8 if i == 1 else 0) for i, (a, b) in enumerate(zip(low, high))]
        x, y, z = (c * scale for c in middle)
        b, a = math.radians(turn[1]), math.radians(turn[0])
        x, z = x * math.cos(b) + z * math.sin(b), z * math.cos(b) - x * math.sin(b)
        y, z = y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)
        return {"rotation": list(turn), "translation": [round(-x, 2), round(lift - y, 2), round(-z, 2)],
                "scale": [round(scale, 3)] * 3}
    write(ASSETS / f"models/item/{block}.json", {"parent": f"waterline:block/proue/{name}", "gui_light": "side", "display": {
        "gui": show((20, 215, 0), fit), "fixed": show((0, 180, 0), fit), "ground": show((0, 0, 0), fit * .6, 3),
        "head": show((0, 180, 0), fit, 14),
        **{f"thirdperson_{hand}hand": show((10, 200, 0), fit * .7, 3) for hand in ("right", "left")},
        **{f"firstperson_{hand}hand": show((0, 215, 0), fit * .7, 3) for hand in ("right", "left")}}})
    write(DATA / f"waterline/loot_tables/blocks/{block}.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": f"waterline:{block}"}],
        "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    write(DATA / f"waterline/recipes/{block}.json", {
        "type": "minecraft:crafting_shaped", "pattern": ["NIN", "PPP", " P "],
        "key": {"N": {"item": "minecraft:gold_nugget"}, "P": {"tag": "minecraft:planks"},
                "I": {"item": f"minecraft:{item}"}}, "result": {"item": f"waterline:{block}"}})


if __name__ == "__main__":
    for sculpt, item in FIGURES.items():
        one = sculpt()
        one.save()
        one.paint()
        for livery in COATS:
            sculpt().paint(f"_livree_{livery}")
        for livery in WOODS:
            if livery != "sapin":
                sculpt().paint(f"_{livery}")
        livery = "sapin"
        shelve(one, item)
        print(one.name, len(one.boxes), "pièces")
    (ASSETS / "models/block/proue/proue.mtl").write_text("newmtl figure\nmap_Kd #figure\nnewmtl coque\nmap_Kd #coque\nforge_TintIndex 1\n")
    blocks = [f"waterline:proue_{sculpt.__name__}" for sculpt in FIGURES]
    write(DATA / "minecraft/tags/blocks/mineable/axe.json", {"values": blocks})
    write(DATA / "waterline/vs_mass/proues.json", [{"block": one, "mass": 20.0, "friction": 0.5} for one in blocks])
