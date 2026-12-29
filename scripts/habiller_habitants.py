#!/usr/bin/env python3
"""Habille les gens des ports et de l'île de départ : leurs habits, leurs visages, leurs chapeaux.

    python3 scripts/habiller_habitants.py

Tout est dessiné ici, point par point : aucune image de Minecraft ni d'une autre œuvre. Quinze tenues, hommes et femmes,
quatre personnes par tenue. Ce qui dépasse du corps (tricornes, chapeaux, basques, barbes) est sculpté à part, au format
de Blockbench. Les noms des fichiers sont ceux de `core.folk.Garb`.
"""
import json, math

from PIL import Image

from modeler_recompenses import ASSETS, FACE, Model, cloth, drawn, fur, leather, lit, metal, mix, noise, rgb

OUT = ASSETS / "textures/entity/habitant"
TURN = ("right", "front", "left", "back")

SKINS = 0xE3B48E, 0xC98F63, 0x9A6240, 0x6B4129
HAIRS = 0x4A2E1C, 0x1F1713, 0x8A4A22, 0xB98D4C
GREY = 0xB9B2A6
EYES = 0x3E6B8A, 0x4B3320, 0x4F6E3A, 0x33241A
BRASS, BONE, INK, LINEN = 0xC99A45, 0xE6DBC0, 0x1D171A, 0xDCCFB2


class Skin:
    """Une peau de 64 × 64, au plan du jeu. Une seconde couche, un peu plus large, porte ce qui recouvre."""

    def __init__(self, woman, seed):
        self.art = Image.new("RGBA", (64, 64))
        self.seed, self.arm = seed, 3 if woman else 4
        a = self.arm
        self.plan = {
            "head": ((0, 0), (32, 0), (8, 8, 8)), "body": ((16, 16), (16, 32), (8, 12, 4)),
            "armR": ((40, 16), (40, 32), (a, 12, 4)), "armL": ((32, 48), (48, 48), (a, 12, 4)),
            "legR": ((0, 16), (0, 32), (4, 12, 4)), "legL": ((16, 48), (0, 48), (4, 12, 4))}

    def size(self, part, face):
        w, h, d = self.plan[part][2]
        return {"top": (w, d), "bottom": (w, d), "right": (d, h), "left": (d, h)}.get(face, (w, h))

    def put(self, part, face, x, y, colour, k=0., over=False):
        """Un point. Hors de la face, rien. L'ombre dépend du côté et de la hauteur."""
        w, h = self.size(part, face)
        if colour is None or not (0 <= x < w and 0 <= y < h):
            return
        (u, v), (pw, _, d) = self.plan[part][over], self.plan[part][2]
        fx, fy = {"top": (d, 0), "bottom": (d + pw, 0), "right": (0, d), "front": (d, d), "left": (d + pw, d),
                  "back": (2 * d + pw, d)}[face]
        shade = FACE[face] * .8 + noise(self.seed, part, face, x, y) * .035 + k
        if face not in ("top", "bottom"):
            shade -= .1 * y / h
        self.art.putpixel((u + fx + x, v + fy + y), lit(rgb(colour), shade) + (255,))

    def fill(self, part, colour, top=0, bottom=99, over=False, k=None, ends=True, faces=TURN):
        """Une matière tout autour, d'une hauteur à l'autre."""
        height = self.size(part, "front")[1]
        at = 0
        for face in TURN:
            w, _ = self.size(part, face)
            for y in range(max(0, top), min(height, bottom)):
                for x in range(w):
                    if face in faces:
                        self.put(part, face, x, y, colour, k(at + x, y) if k else 0, over)
            at += w
        if ends:
            for face, there in (("top", top <= 0), ("bottom", bottom >= height)):
                if there:
                    w, h = self.size(part, face)
                    for x in range(w):
                        for y in range(h):
                            self.put(part, face, x, y, colour, 0, over)

    def rows(self, part, face, x, y, drawing, palette, over=False):
        for j, row in enumerate(drawing.split()):
            for i, letter in enumerate(row):
                if letter in palette:
                    self.put(part, face, x + i, y + j, palette[letter], 0, over)

    def arms(self, *args, **kw):
        self.fill("armR", *args, **kw)
        self.fill("armL", *args, **kw)

    def legs(self, *args, **kw):
        self.fill("legR", *args, **kw)
        self.fill("legL", *args, **kw)


# ------------------------------------------------------------------ le corps

def folds(step, deep=.09):
    return lambda x, y: math.sin((x + y * .35) * 2 * math.pi / step) * deep


def person(woman, n, garb):
    """Peau, visage, cheveux. La tenue vient par-dessus."""
    s = Skin(woman, f"{garb}{woman}{n}")
    turn = sum(map(ord, garb)) + n + 2 * woman
    s.tone, s.old = SKINS[turn % 4], n == 3
    s.hair = GREY if s.old else HAIRS[1] if s.tone == SKINS[3] else HAIRS[(turn * 3 + n // 2 + woman) % 4]
    s.woman, s.n = woman, n
    for part in s.plan:
        s.fill(part, s.tone)
    lash, dark = lit(rgb(s.hair), -.35), lit(rgb(s.tone), -.28)
    flat = lambda c: c[0] << 16 | c[1] << 8 | c[2]
    lip = flat(mix(rgb(s.tone), (150, 48, 44), .55 if woman else .28))
    ink = dict(b=flat(lash), w=0xF2ECE0, e=EYES[(turn + n) % 4], n=flat(lit(rgb(s.tone), -.13)), m=lip, d=flat(dark),
               r=flat(mix(rgb(s.tone), (196, 84, 60), .22)))
    face = ".bb..bb. .we..ew. ...nn... r......r ..mmmm.." if not woman else ".bb..bb. bwe..ewb ...nn... r......r ...mm..."
    s.rows("head", "front", 0, 3, face, ink)
    if s.old:
        for x, y in ((0, 4), (7, 4), (2, 6), (5, 6)):
            s.put("head", "front", x, y, ink["d"], .12)
    hair(s)
    return s


def hair(s):
    c, lock = s.hair, lambda x, y: noise(s.seed, "meche", x) * .12
    s.fill("head", c, 0, 1, k=lock)
    w, h = s.size("head", "top")
    for x in range(w):
        for y in range(h):
            s.put("head", "top", x, y, c, noise(s.seed, "meche", x) * .1)
    if s.woman:
        length = (8, 8, 8, 6)[s.n]
        s.fill("head", c, 0, length, k=lock, ends=False, faces=("back",))
        for face in ("right", "left"):
            for y in range(length):
                for x in range(8):
                    behind = x if face == "right" else 7 - x
                    if behind < (7 if y < 3 else 5):
                        s.put("head", face, x, y, c, lock(x, y))
        s.rows("head", "front", 0, 1, "hhh.hhhh hh....hh h......h h......h", dict(h=c))
        if s.n in (0, 2):  # les cheveux tombent sur les épaules
            for y in range(5):
                for x in range(1, 7):
                    if y < 4 or x % 2:
                        s.put("body", "back", x, y, c, lock(x, y), True)
            for x in (0, 7):
                for y in range(3 + (x == 0)):
                    s.put("body", "front", x, y, c, lock(x, y), True)
        if s.n == 1:  # une tresse sur l'épaule
            for y in range(6):
                s.put("body", "front", 6 - (y % 2), y, c, .06 * (y % 2), True)
                s.put("body", "front", 7 - (y % 2), y, c, -.1 * (y % 2), True)
            s.put("body", "front", 6, 6, 0x9C2A22, 0, True)
    else:
        length = (4, 7, 5, 4)[s.n]
        s.fill("head", c, 0, length, k=lock, ends=False, faces=("back",))
        for face in ("right", "left"):
            for y in range(length):
                for x in range(8):
                    behind = x if face == "right" else 7 - x
                    if behind < (6 if y < 2 else 4 if y < 4 else 3):
                        s.put("head", face, x, y, c, lock(x, y))
        s.rows("head", "front", 0, 1, ("hh.hhhhh h......h", "hhhhhh.h hh.....h", "h.hhhh.h h......h", "h......h")[s.n],
               dict(h=c))
        beard(s)


def beard(s):
    """Rasé de près, barbe pleine, moustache et bouc, barbe grise."""
    if s.n == 0:
        for face, w in (("front", 8), ("right", 3), ("left", 3)):
            for x in range(w):
                at = x + 5 if face == "right" else x
                if (x * 7 + len(face)) % 3 and (face != "front" or x not in (3, 4)):
                    s.put("head", face, at, 7, s.hair, .3)
        return
    full = "..bbbb.. bb.mm.bb bbbbbbbb" if s.n != 2 else "..bbbb.. .b.mm.b. ..bbbb.."
    mouth = 0x7A3A30
    s.rows("head", "front", 0, 5, "...nn..." + " " + full.split()[1].replace("m", "b") + " " + full.split()[2],
           dict(b=s.hair))
    s.rows("head", "front", 2, 6, "bbbb", dict(b=s.hair))
    s.rows("head", "front", 3, 7, "mm", dict(m=mouth))
    if s.n != 2:
        for face, side in (("right", (5, 6, 7)), ("left", (0, 1, 2))):
            for x in side:
                for y in range(4, 8):
                    if y > 5 or x in (5, 2):
                        s.put("head", face, x, y, s.hair, noise(s.seed, x, y) * .1)


# ------------------------------------------------------------------ les habits

def shirt(s, colour=LINEN, sleeves=12, open_=True, stripes=None):
    k = folds(4, .05)
    s.fill("body", colour, k=k)
    s.arms(colour, 0, sleeves, k=folds(3.5, .07), ends=sleeves == 12)
    for part in ("armR", "armL"):
        w, h = s.size(part, "top")
        for x in range(w):
            for y in range(h):
                s.put(part, "top", x, y, colour)
        if sleeves < 12:  # la manche roulée
            s.fill(part, colour, sleeves - 1, sleeves + 1, True, lambda x, y: -.1 * (y % 2), ends=False)
            for x in range(w):
                for y in range(h):
                    s.put(part, "bottom", x, y, s.tone)
    if stripes:
        for y in range(1, 12, 3):
            s.fill("body", stripes, y, y + 1, ends=False)
            if y < sleeves:
                s.arms(stripes, y, y + 1, ends=False)
    if open_:
        s.rows("body", "front", 2, 0, "tttt .tt. .ts." if not s.woman else "tttt .tt.", dict(t=s.tone, s=0x8C7A5A))


def trousers(s, colour, boots=None, cuff=None, knee=12):
    """Des braies, et des bottes à revers. Sans bottes : pieds nus, et le bas de la toile est usé."""
    s.fill("body", colour, 10, 12, ends=False)
    s.legs(colour, 0, knee, k=folds(4, .07), ends=False)
    for part in ("legR", "legL"):
        w, h = s.size(part, "top")
        for x in range(w):
            for y in range(h):
                s.put(part, "top", x, y, colour)
    if boots is None:
        for part in ("legR", "legL"):
            for face in TURN:
                for x in range(4):
                    if (x + len(face)) % 3 == 0:
                        s.put(part, face, x, knee, colour, -.12)
        return
    for part in ("legR", "legL"):
        s.fill(part, boots, 6, 12)
        s.fill(part, boots, 6, 12, True, lambda x, y: .05 if y == 6 else 0)
        s.fill(part, cuff or boots, 5, 7, True, lambda x, y: .16 if y == 5 else .02, ends=False)
        s.rows(part, "front", 1, 9, "gg", dict(g=0x9A7434), True)
        s.fill(part, INK, 11, 12, True, ends=True)


def belt(s, colour, y=9, buckle=BRASS):
    s.fill("body", colour, y, y + 1, True, ends=False)
    s.rows("body", "front", 3, y, "gg", dict(g=buckle), True)


def sash(s, colour, y=8):
    """Une écharpe nouée à la taille, dont les pans tombent sur la cuisse."""
    s.fill("body", colour, y, y + 3, True, lambda x, j: -.12 * ((x + j) % 3 == 0) + .05 * (j == y), ends=False)
    s.rows("body", "front", 6, y, "k k", dict(k=colour), True)
    for i, tall in ((0, 6), (1, 4)):
        for j in range(tall):
            s.put("legL", "front", 1 + i, j, colour, -.06 * i + .04 * (j % 2), True)
            if j < tall - 2:
                s.put("legL", "left", 0, j, colour, -.12, True)


def coat(s, colour, trim, lining, long_=True, cuffs=None, buttons=True):
    """Un habit ouvert sur la chemise : revers, boutons, parements. Les basques sont sculptées."""
    k = folds(5, .07)
    s.fill("body", colour, 0, 12, True, k, faces=("right", "left", "back"), ends=False)
    for y in range(12):
        for x in (0, 1, 6, 7):
            s.put("body", "front", x, y, colour, k(x, y), True)
        for x in ((2, 5) if y < 7 else ()):
            s.put("body", "front", x, y, lining, -.05, True)
        if y > 1:
            s.put("body", "front", 1, y, trim, -.06 * (y % 2), True)
            s.put("body", "front", 6, y, trim, -.06 * (y % 2), True)
        if buttons and y in (3, 5, 7):
            s.put("body", "front", 0, y, trim, .2, True)
            s.put("body", "front", 7, y, trim, .2, True)
        s.put("body", "back", 3, y, colour, -.2, True)
    s.fill("body", lining, 0, 1, True, ends=False)
    s.arms(colour, 0, 12, True, folds(3.5, .07))
    s.arms(cuffs or lining, 8, 11, True, lambda x, y: .08 if y == 8 else -.02, ends=False)
    s.arms(trim, 8, 9, True, ends=False)
    if long_:
        for part in ("legR", "legL"):
            side = "right" if part == "legR" else "left"
            for face in (side, "back"):
                for y in range(6):
                    for x in range(4):
                        s.put(part, face, x, y, trim if y == 5 else colour, k(x, y), True)


def vest(s, colour, trim=None, buttons=False):
    k = folds(6, .05)
    s.fill("body", colour, 0, 10, True, k, faces=("right", "left", "back"), ends=False)
    for y in range(10):
        for x in (0, 1, 6, 7) + ((2, 5) if y > 3 or buttons else ()) + ((3, 4) if buttons and y > 2 else ()):
            s.put("body", "front", x, y, colour, k(x, y), True)
        if trim and not buttons:
            for x in (1, 6) if y < 4 else (2, 5):
                s.put("body", "front", x, y, trim, 0, True)
        if buttons and y in (3, 5, 7):
            s.put("body", "front", 4, y, trim or BRASS, .15, True)


def baldric(s, colour, metal_=BRASS):
    """Un baudrier en travers, d'une épaule à la hanche."""
    for y in range(10):
        x = 6 - y * 6 // 9
        for i in (0, 1):
            s.put("body", "front", x + i, y, colour, .06 * (i == 0), True)
            s.put("body", "back", x + i, y, colour, 0, True)
    s.rows("body", "front", 3, 4, "g", dict(g=metal_), True)


def bandana(s, colour, dots=None):
    s.fill("head", colour, 0, 3, True, lambda x, y: -.1 * ((x + y) % 4 == 0) + .04 * (y == 2), ends=False)
    w, h = s.size("head", "top")
    for x in range(w):
        for y in range(h):
            s.put("head", "top", x, y, colour, -.08 * ((x + y) % 4 == 0), True)
    if dots:
        for x in (1, 4, 7):
            for face in TURN:
                s.put("head", face, x, 1, dots, 0, True)
    for y in range(3, 7):  # le nœud, sur la nuque
        s.put("head", "back", 3 + y % 2, y, colour, -.06, True)


def cap(s, colour, band):
    """Un bonnet de laine à revers."""
    s.fill("head", colour, 0, 3, True, lambda x, y: -.09 * (x % 2), ends=True)
    s.fill("head", band, 2, 4, True, lambda x, y: -.09 * (x % 2), ends=False)
    for x in range(8):  # le dessous n'existe pas : on l'a rempli avec le reste
        for y in range(8):
            s.art.putpixel((48 + x, y), (0, 0, 0, 0))


def hood(s, colour, lining):
    s.fill("head", colour, 0, 8, True, lambda x, y: folds(7, .06)(x, y), faces=("right", "left", "back"), ends=False)
    for x in range(8):
        for y in range(8):
            s.put("head", "top", x, y, colour, -.15 * (x in (3, 4)), True)
    s.rows("head", "front", 0, 0, "cccccccc cllccllc cl....lc c......c c......c c......c c......c cc....cc",
           dict(c=colour, l=lining), True)
    s.fill("body", colour, 0, 3, True, lambda x, y: -.12 * (y == 2), ends=False)


def apron(s, colour, bib=True):
    for y in range(2 if bib else 7, 12):
        for x in range(1 if y < 7 else 0, 7 if y < 7 else 8):
            s.put("body", "front", x, y, colour, .05 * (y in (2, 7)) - .05 * ((x + y) % 4 == 0), True)
    s.fill("body", colour, 7, 8, True, lambda x, y: -.12, ends=False, faces=("right", "left", "back"))
    for part, inner in (("legR", 4), ("legL", 4)):
        for y in range(7):
            for x in range(inner):
                s.put(part, "front", x, y, colour, -.05 * ((x + y) % 4 == 0) - .1 * (y == 6), True)
    if bib:
        s.rows("body", "front", 1, 0, "c....c c....c", dict(c=colour), True)
        s.rows("body", "front", 5, 9, "dd dd", dict(d=INK), False)


def jabot(s):
    s.rows("body", "front", 3, 0, "ll ll ll .l", dict(l=0xF3EDE0), True)


def skirt(s, colour, hem=None, over=True):
    """Une jupe longue, à plis, jusqu'aux chevilles."""
    s.fill("body", colour, 9, 12, over, folds(4, .1), ends=False)
    s.legs(colour, 0, 10, over, folds(4, .1), ends=False)
    if hem:
        s.legs(hem, 9, 10, over, ends=False)


def patch(s, part, face, x, y, colour):
    s.rows(part, face, x, y, "pp pp", dict(p=colour), True)


def eyepatch(s):
    s.rows("head", "front", 4, 3, "kkk kkk", dict(k=INK), True)
    for x in range(8):
        s.put("head", "front", x, 3 if x > 3 else 2, INK, 0, True)
        s.put("head", "right", x, 2, INK, 0, True)
        s.put("head", "left", x, 3, INK, 0, True)
        s.put("head", "back", x, 2, INK, 0, True)


def earring(s):
    s.put("head", "left", 3, 5, BRASS, .3, True)


def scar(s):
    for y, x in ((3, 6), (4, 6), (5, 6), (6, 5)):
        s.put("head", "front", x, y, s.tone, .28)


def bracers(s, colour):
    s.arms(colour, 7, 11, True, lambda x, y: .1 if y in (7, 10) else -.04, ends=False)


# ------------------------------------------------------------------ les tenues

def pirate(s):
    red = (0x9C2A22, 0x2F4A5A, 0x5A2C50, 0x7A3A1E)[s.n]
    shirt(s, (LINEN, 0xC9B48C, 0xD6CBB4, 0x8C2B26)[s.n], 6 if s.n % 2 else 9, stripes=(None, 0x7E2A26, 0x28384E, None)[s.n])
    trousers(s, (0x3A3230, 0x5A4632, 0x2B2C36, 0x4A3A2C)[s.n], (0x3B2720, None, 0x2A2022, 0x4A3020)[s.n], 0x6B4428, 9)
    vest(s, (0x4A2E20, 0x26222B, 0x5C3A22, 0x2D2A26)[s.n], 0x7A5A36)
    sash(s, red)
    if s.n != 1:
        baldric(s, 0x2E1D15)
    bandana(s, (0x9C2A22, 0x26222B, 0x3C5A6A, 0x7E2420)[s.n], (None, BONE, None, 0xD9B66A)[s.n])
    if s.n in (1, 3):
        eyepatch(s)
    if s.n == 2:
        scar(s)
    earring(s)
    bracers(s, 0x4A2E1E)


def corsaire(s):
    blue = (0x24395C, 0x1F4A52, 0x2C2F4A, 0x3A2230)[s.n]
    shirt(s, 0xEDE5D3)
    trousers(s, (0xD2C4A2, 0x3A3438, 0xC7B692, 0x4A4038)[s.n], 0x2E1F1A, 0x6B4428)
    vest(s, (0xB9A070, 0x7A2A26, 0x8C7440, 0xB9A070)[s.n], BRASS, True)
    coat(s, blue, BRASS, (0x8E2B25, 0xC9B48C, 0x8E2B25, BRASS)[s.n])
    jabot(s)
    sash(s, (0x9C2A22, 0xC99A45, 0x7A2A26, 0x9C2A22)[s.n])
    baldric(s, 0x3B2720)


def capitaine(s):
    red = (0x7A1F20, 0x2A2630, 0x4A2418, 0x1F3A34)[s.n]
    shirt(s, 0xEDE5D3)
    trousers(s, 0x2B2628, 0x33201A, 0x7B5232)
    vest(s, (0x2A2630, 0x8C6A34, 0x2A2630, 0x8C6A34)[s.n], BRASS, True)
    coat(s, red, BRASS, (0xC9A45A, 0x7A1F20, 0xC9B48C, 0xC9A45A)[s.n], cuffs=(0x2A2226, 0x7A1F20, 0x2A2226, 0x33201A)[s.n])
    jabot(s)
    s.arms(0xF3EDE0, 11, 12, True, ends=False)
    belt(s, 0x2E1D15)
    baldric(s, 0x2E1D15)
    if s.n == 1:
        eyepatch(s)
    elif s.n == 2:
        scar(s)


def matelot(s):
    blue = (0x2F4A74, 0x8E2B25, 0x2A4A44, 0x2F3A5A)[s.n]
    shirt(s, 0xE6DCC4, (6, 9, 12, 12)[s.n], stripes=blue, open_=s.n != 2)
    trousers(s, (0xB9A47A, 0x3C4250, 0xA8926A, 0x4A4640)[s.n], None, knee=(9, 8, 10, 9)[s.n])
    belt(s, 0x5A3A24, 9, BONE)
    if s.n in (0, 3):
        vest(s, (0x2B3A56, 0, 0, 0x2B3350)[s.n], None)
    if s.n == 1:
        bandana(s, 0x2F4A74, BONE)
    else:
        cap(s, (0x9C2A22, 0, 0x2E4468, 0x35404A)[s.n], (0x7A1F1C, 0, 0x22344F, 0x28323A)[s.n])
    s.rows("body", "front", 1, 0, "k....k .k..k. ..kk..", dict(k=(0x22344F, 0xC99A45, 0x8E2B25, 0x22344F)[s.n]), True)


def marchand(s):
    main = (0x3E5A38, 0x7A4A1E, 0x5A2A48, 0x2E4E5A)[s.n]
    shirt(s, 0xE6DCC4)
    trousers(s, 0x4A3A30, 0x4A3020, 0x5A3C26)
    if s.woman:
        skirt(s, (0x6A4A32, 0x3E4E3A, 0x4A3A4E, 0x5A3A2A)[s.n], main)
    vest(s, main, BRASS, True)
    s.fill("body", main, 10, 12, True, ends=False)
    s.legs(main, 0, 2, True, ends=False)
    belt(s, 0x3B2720)
    s.rows("body", "front", 0, 10, "pp pp", dict(p=0x8A6238), True)  # sa bourse
    s.rows("body", "front", 0, 9, "yy", dict(y=BRASS), True)
    s.rows("body", "front", 4, 6, "y.y .y.", dict(y=0xE8C060), True)
    if s.n in (0, 2):  # les autres ont un chapeau de feutre
        cap(s, lit_int(main, -.2), main)


def tavernier(s):
    shirt(s, (0xE6DCC4, 0xC9B48C, 0xD8CDB4, 0xB98C78)[s.n], 6)
    trousers(s, 0x4A3A30, 0x3B2720, 0x4A3020)
    if s.woman:
        skirt(s, (0x7A2E28, 0x3C4E62, 0x4E5A34, 0x5A3A2A)[s.n])
        vest(s, (0x3B2720, 0x2C3644, 0x3A2A20, 0x2E2620)[s.n], LINEN)
    else:
        vest(s, (0x5A2E22, 0x3A4636, 0x4A3222, 0x33302C)[s.n], None)
    apron(s, 0xCFC4A8, bib=False)
    s.rows("body", "front", 5, 7, "rr rr rr", dict(r=0x9C4A3A), True)  # un torchon à la ceinture
    if s.n in (1, 3):
        bandana(s, (0, 0x8E2B25, 0, 0xCFC4A8)[s.n])


def forgeron(s):
    shirt(s, (0x7A6A58, 0x5A4A42, 0x6A5A4C, 0x4E4A4A)[s.n], 2)
    trousers(s, 0x3A3230, 0x2A201C, 0x3B2A20)
    apron(s, (0x5A3A24, 0x4A2E1E, 0x6B4428, 0x4A3424)[s.n])
    s.arms(0x3E2A1E, 8, 12, True, lambda x, y: .14 if y == 8 else 0)
    bandana(s, (0x2E2A2A, 0x5A2A22, 0x3A3A40, 0x2E2A2A)[s.n])
    for part, face, x, y in (("head", "front", 1, 6), ("armR", "front", 1, 4), ("armL", "right", 2, 5), ("head", "right", 6, 5)):
        s.put(part, face, x, y, s.tone, -.4)  # la suie
    s.rows("body", "right", 1, 8, "ss ww ww", dict(s=0x9A9CA4, w=0x7A5230), True)


def pecheur(s):
    oil = (0xB98A2E, 0x5A6A4A, 0x3E5668, 0x8A5A2E)[s.n]
    shirt(s, (0xD8CDB4, 0xB9A886, 0xE6DCC4, 0xC9B48C)[s.n], 9, stripes=(None, None, 0x3C5A7A, None)[s.n])
    trousers(s, 0x5A5244, (0x3E3A2E, None, 0x4A3A2A, 0x3A3A34)[s.n], 0x6A6248, 8)
    vest(s, oil, None)
    for y in range(1, 10):  # une bretelle de filet
        for x in range(8):
            if (x + y) % 4 == 0 and x < 5:
                s.put("body", "back", x, y, 0xD9CDA8, 0, True)
    belt(s, 0x7A5A36, 9, 0x9A9CA4)
    s.rows("body", "front", 1, 4, "ss s.", dict(s=0xB9C2C6), True)


def charpentier(s):
    shirt(s, (0xC9B48C, 0xA85A3A, 0x8A9A8A, 0xD8CDB4)[s.n], 6)
    trousers(s, (0x6A5236, 0x4A4640, 0x5A4632, 0x3E3A3A)[s.n], 0x4A3020, 0x5A3C26)
    for x in (1, 6):
        for y in range(9):
            s.put("body", "front", x, y, 0x4A2E1E, 0, True)
            s.put("body", "back", x, y, 0x4A2E1E, 0, True)
    belt(s, 0x5A3A24, 9)
    s.rows("body", "left", 0, 9, "bbbb swsw .w.w", dict(b=0x5A3A24, s=0xA8ACB2, w=0x8A6238), True)
    s.rows("legL", "left", 1, 0, "sw .w .w", dict(s=0xA8ACB2, w=0x8A6238), True)
    s.fill("head", (0x8E2B25, 0xC9B48C, 0x2F4A5A, 0x6A5236)[s.n], 1, 2, True, ends=False)
    s.put("head", "right", 5, 3, 0xD9A03A, .2, True)  # un crayon sur l'oreille


def paysan(s):
    shirt(s, (0xC9B48C, 0xB07A4A, 0x9AA27A, 0xD8CDB4)[s.n], 8)
    trousers(s, (0x6A5236, 0x5A5244, 0x4E4636, 0x6B5A44)[s.n], None, knee=10)
    if s.woman:
        skirt(s, (0x7A6A3E, 0x6A3E2E, 0x5A6A4A, 0x5A4A3A)[s.n], None)
        apron(s, 0xD8CDB4, bib=False)
    else:
        vest(s, (0x5A4632, 0x6A5A3A, 0x4A3A2A, 0x5A5244)[s.n], None)
    belt(s, 0x7A5A36, 9, 0x7A5A36)
    s.rows("body", "front", 2, 0, "nnnn .nn.", dict(n=(0x8E2B25, 0x3C5A6A, 0xB98A2E, 0x5A6A4A)[s.n]), True)


def garde(s):
    red = (0x8E2B25, 0x2C3E5E, 0x8E2B25, 0x5A5A4A)[s.n]
    shirt(s, 0xE6DCC4)
    trousers(s, 0xD8CDB4, 0x26201E, 0x33291F)
    vest(s, 0xD8CDB4, BRASS, True)
    coat(s, red, (0xE6DCC4, BRASS, BRASS, 0xE6DCC4)[s.n], (0xD8CDB4, 0x8E2B25, 0x2C3E5E, 0x2E2A26)[s.n])
    baldric(s, 0xEDE5D3)
    belt(s, 0xEDE5D3)
    s.rows("body", "front", 3, 0, "kk kk", dict(k=INK), True)


def savant(s):
    robe = (0x3A2E5A, 0x2E4E44, 0x5A2E2A, 0x33384A)[s.n]
    shirt(s, robe, open_=False)
    trousers(s, robe, 0x3B2720, 0x3B2720)
    skirt(s, robe, BRASS)
    s.fill("body", robe, 0, 9, True, folds(4, .1), ends=False)
    s.arms(robe, 0, 11, True, folds(3.5, .1), ends=False)
    s.arms(BRASS, 10, 11, True, ends=False)
    for y in range(12):
        s.put("body", "front", 3, y, BRASS if y % 3 else lit_int(BRASS, -.3), 0, True)
    belt(s, 0x5A3A24, 8)
    s.rows("body", "front", 5, 9, "gk bk", dict(g=0x6AC07A, b=0xB05AA0, k=0x8A6238), True)
    s.rows("body", "front", 1, 9, "r. rk", dict(r=0xD0563A, k=0x8A6238), True)
    if s.n in (0, 2):
        hood(s, robe, lit_int(robe, -.4))


def vagabond(s):
    rag = (0x7A6A52, 0x6A5A4A, 0x5E6450, 0x75604A)[s.n]
    shirt(s, rag, 7)
    trousers(s, (0x4A4036, 0x5A4A36, 0x3E3A3A, 0x54483A)[s.n], None, knee=(7, 9, 6, 8)[s.n])
    vest(s, lit_int(rag, -.3), None)
    s.fill("body", 0x8A7448, 9, 10, True, lambda x, y: -.2 * (x % 2), ends=False)
    patch(s, "body", "front", 5, 6, 0x7E3A2A)
    patch(s, "legR", "front", 1, 3, 0x8A7A4A)
    patch(s, "body", "back", 2, 4, 0x4E5A5A)
    for part, face, x, y in (("armR", "front", 1, 9), ("armL", "front", 2, 10), ("legR", "front", 2, 11), ("head", "front", 6, 6)):
        s.put(part, face, x, y, s.tone, -.25)
    if s.n == 1:
        cap(s, 0x5A4A3A, 0x4A3C30)


def notable(s):
    silk = (0x5A2A48, 0x2E4E5A, 0x6A5228, 0x2F3A2E)[s.n]
    shirt(s, 0xF3EDE0)
    trousers(s, lit_int(silk, -.15), None, knee=7)
    s.legs(0xE6DCC4, 7, 11, ends=False)  # bas de soie, souliers à boucle
    s.legs(INK, 10, 12)
    s.rows("legR", "front", 1, 10, "gg", dict(g=BRASS))
    s.rows("legL", "front", 1, 10, "gg", dict(g=BRASS))
    if s.woman:
        skirt(s, silk, 0xD9C27A)
        s.fill("body", silk, 0, 10, True, folds(4, .05), ends=False)
        s.rows("body", "front", 2, 0, "tttt ltlt lyyl .ll. .ll.", dict(t=s.tone, l=0xF3EDE0, y=0xE8C060), True)
        s.arms(silk, 0, 7, True, ends=False)
        s.arms(0xF3EDE0, 7, 9, True, ends=False)
    else:
        vest(s, 0xC9AE6A, BRASS, True)
        coat(s, silk, 0xD9C27A, lit_int(silk, .18))
        jabot(s)


def contrebandier(s):
    dark = (0x35302C, 0x2C333A, 0x3E3226, 0x2E2A33)[s.n]
    shirt(s, (0xB9A886, 0x8A8070, 0xC9B48C, 0x9A8E7A)[s.n])
    trousers(s, 0x2B2628, 0x2E1F1A, 0x5A3C26)
    vest(s, 0x4A3222, 0x7A5A36)
    coat(s, dark, lit_int(dark, .16), (0x6A2420, 0x4A5A5A, 0x6A2420, 0x5A4A2E)[s.n], buttons=False)
    hood(s, dark, lit_int(dark, -.5))
    sash(s, (0x7A1F20, 0x5A4A2E, 0x7A1F20, 0x3E5A5A)[s.n])
    baldric(s, 0x4A2E1E, 0x9A9CA4)
    bracers(s, 0x5A3A24)
    if s.n in (1, 3):  # un foulard sur le nez
        s.fill("head", (0, 0x6A2420, 0, 0x4A4438)[s.n], 5, 8, True, folds(5, .08), faces=("front",), ends=False)


def lit_int(colour, k):
    r, g, b = lit(rgb(colour), k)
    return r << 16 | g << 8 | b


GARBS = (pirate, corsaire, capitaine, matelot, marchand, tavernier, forgeron, pecheur, charpentier, paysan, garde, savant,
         vagabond, notable, contrebandier)


# ------------------------------------------------------------------ ce qui dépasse

def coiffes():
    """Chapeaux, basques, barbes et nœuds. Chaque pièce est un os à part : une tenue montre les siennes."""
    m = Model("coiffes")
    brass = metal(BRASS)

    def tricorne(name, felt, trim, plume=None):
        felt, edge = cloth(felt), metal(trim)
        m.bone(name, (0, 24, 0))
        m.box((-4, 30, -4), (8, 4, 8), felt, .55).box((-5, 30, -5), (10, 1, 10), felt, .3)
        m.bone(f"{name}_d", (-3, 31, -5), name, (-16, 36, 0)).box((-9, 31, -5), (10, 3, 1), felt)
        m.box((-9, 34, -5), (10, 1, 1), edge, -.1)
        m.bone(f"{name}_g", (3, 31, -5), name, (-16, -36, 0)).box((-1, 31, -5), (10, 3, 1), felt)
        m.box((-1, 34, -5), (10, 1, 1), edge, -.1)
        m.bone(f"{name}_a", (0, 31, 5), name, (16, 0, 0)).box((-6, 31, 4), (12, 3, 1), felt)
        m.box((-6, 34, 4), (12, 1, 1), edge, -.1)
        if plume:
            feather = cloth(plume, weave=.14)
            m.bone(f"{name}_p", (5, 32, 0), name, (-28, 0, -16)).box((5, 32, -1), (1, 5, 3), feather)
            m.bone(f"{name}_q", (5, 37, 0), f"{name}_p", (-48, 0, 0)).box((5, 36, -1), (1, 5, 3), feather)
    tricorne("tricorne_noir", 0x26222B, 0xC9BFA8)
    tricorne("tricorne_bleu", 0x22304C, BRASS)
    tricorne("tricorne_brun", 0x4A3020, BRASS, 0xD9CDB4)
    tricorne("tricorne_rouge", 0x2A2024, BRASS, 0x9C2A22)

    def straw(face, x, y, w, h, seed):
        ring = max(abs(x - (w - 1) / 2), abs(y - (h - 1) / 2)) if face in ("top", "bottom") else y
        return lit(rgb(0xD0AE62), FACE[face] + (-.13 if int(ring + x % 2 * .5) % 2 else .03) + noise(seed, face, x, y) * .06)
    m.bone("paille", (0, 24, 0), turn=(-4, 0, 0))
    m.box((-4, 31, -4), (8, 3, 8), straw, .5).box((-7, 30, -7), (14, 1, 14), straw)
    m.box((-4, 31, -4), (8, 1, 8), cloth(0x8E2B25), .7)
    felt = leather(0x5A4030)
    m.bone("feutre", (0, 24, 0), turn=(-3, 0, 4))
    m.box((-4, 31, -4), (8, 4, 8), felt, .4).box((-6, 30, -6), (12, 1, 12), felt)
    m.box((-4, 31, -4), (8, 1, 8), leather(0x2E1D15), .6)

    # Le nœud d'un bandana, et ses deux pans.
    for name, colour in (("noeud_rouge", 0x9C2A22), ("noeud_noir", 0x26222B), ("noeud_bleu", 0x3C5A6A)):
        m.bone(name, (0, 24, 0)).box((-1, 29, 4), (2, 2, 1), cloth(colour), .2)
        m.bone(f"{name}_1", (-1, 29, 5), name, (18, 0, 12)).box((-2, 25, 4), (2, 4, 1), cloth(colour), -.1)
        m.bone(f"{name}_2", (1, 29, 5), name, (26, 0, -14)).box((0, 26, 4), (2, 3, 1), cloth(colour), -.1)

    for name, colour in (("barbe_0", HAIRS[0]), ("barbe_1", HAIRS[1]), ("barbe_2", HAIRS[2]), ("barbe_3", HAIRS[3]),
                         ("barbe_grise", GREY)):
        hairy = fur(colour)
        m.bone(name, (0, 24, 0)).box((-3, 22, -5), (6, 3, 1), hairy, .1).box((-2, 20, -5), (4, 2, 1), hairy)
        m.box((-2, 25, -5), (4, 1, 1), hairy, -.15)
    for name, colour in (("chignon_0", HAIRS[0]), ("chignon_1", HAIRS[1]), ("chignon_2", HAIRS[2]), ("chignon_3", HAIRS[3]),
                         ("chignon_grise", GREY)):
        m.bone(name, (0, 24, 0)).box((-2, 28, 4), (4, 4, 2), fur(colour), .1)

    # Les basques d'un habit long, fendues dans le dos.
    for name, colour, trim in (("basques_bleu", 0x24395C, BRASS), ("basques_canard", 0x1F4A52, BRASS),
                               ("basques_nuit", 0x2C2F4A, BRASS), ("basques_prune", 0x3A2230, BRASS),
                               ("basques_rouge", 0x7A1F20, BRASS), ("basques_noir", 0x2A2630, BRASS),
                               ("basques_brun", 0x4A2418, BRASS), ("basques_vert", 0x1F3A34, BRASS)):
        m.bone(name, (0, 24, 0))
        for side, x, turn in (("d", -5, 5), ("g", 1, -5)):
            m.bone(f"{name}_{side}", (x + 2, 13, 2), name, (9, turn, 0))
            m.box((x, 3, 2), (4, 10, 1), cloth(colour, trim, folds=4))
    m.bone("epaulettes", (0, 24, 0))
    for x in (-8, 4):
        m.box((x, 23, -3), (4, 1, 6), brass, .15)
        m.box((x - 1 if x < 0 else x + 4, 21, -3), (1, 3, 6), drawn("bdbdbd bdbdbd bdbdbd", dict(b=0xD9AE58, d=0x8E6426), brass,
                                                               "right" if x < 0 else "left"))
    m.save("habitant")


def worn(garb, s):
    """Les pièces sculptées que porte cette personne : son chapeau, sa barbe, ses basques."""
    n, found = s.n, []
    tint = "grise" if s.old else HAIRS.index(s.hair)
    hat = {
        "pirate": ("noeud_rouge", "noeud_noir", "noeud_bleu", "tricorne_noir"), "corsaire": ("tricorne_bleu",) * 4,
        "capitaine": ("tricorne_rouge", "tricorne_brun", "tricorne_rouge", "tricorne_brun"),
        "matelot": (None, "noeud_bleu", None, None), "marchand": (None, "feutre", None, "feutre"),
        "tavernier": (None, "noeud_rouge", None, None), "forgeron": ("noeud_noir", None, "noeud_noir", None),
        "pecheur": ("paille", "feutre", "paille", "feutre"), "paysan": ("paille", "feutre", "paille", "paille"),
        "garde": ("tricorne_noir",) * 4, "vagabond": ("feutre", None, None, "feutre"),
        "notable": ("tricorne_brun", "tricorne_noir", None, None)}.get(garb, (None,) * 4)[n]
    if s.woman and garb == "notable":
        hat = None
    if hat:
        found.append(hat)
    if not s.woman and n in (1, 3) and garb not in ("notable", "garde", "contrebandier"):
        found.append(f"barbe_{tint}")
    if s.woman and n == 3 and garb not in ("contrebandier", "savant"):
        found.append(f"chignon_{tint}")
    tails = {"corsaire": ("bleu", "canard", "nuit", "prune"), "capitaine": ("rouge", "noir", "brun", "vert")}.get(garb)
    if tails:
        found.append(f"basques_{tails[n]}")
    if garb == "capitaine":
        found.append("epaulettes")
    return found


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.png"):
        old.unlink()
    pieces = {}
    for garb in GARBS:
        for woman in (False, True):
            for n in range(4):
                s = person(woman, n, garb.__name__)
                garb(s)
                name = f"{garb.__name__}_{'f' if woman else 'h'}{n}"
                s.art.save(OUT / f"{name}.png", optimize=True)
                pieces[name] = worn(garb.__name__, s)
    (ASSETS / "modeles/habitants.json").write_text(json.dumps(pieces, separators=(",", ":")) + "\n")
    coiffes()
