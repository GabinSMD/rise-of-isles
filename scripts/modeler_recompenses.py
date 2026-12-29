#!/usr/bin/env python3
"""Sculpte et peint les récompenses de rang. Tout est fait ici : rien ne vient de Minecraft ni d'un autre mod.

    python3 scripts/modeler_recompenses.py

Chaque modèle donne un fichier `modeles/<nom>.json`, au format « geometry » de Bedrock, que Blockbench sait ouvrir, et
sa texture. Un point de texture vaut un seizième de bloc, comme dans le reste du jeu.
Repère : y vers le haut, l'avant vers -z, la droite du modèle vers -x.
"""
import json, math, pathlib, random

from PIL import Image, ImageDraw

ASSETS = pathlib.Path(__file__).resolve().parents[1] / "forge/src/main/resources/assets/waterline"


# ------------------------------------------------------------------ peindre

def rgb(value):
    return value >> 16 & 255, value >> 8 & 255, value & 255


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def lit(colour, k):
    """Plus clair vers le jaune, plus sombre vers le bleu : une matière éclairée, pas grisée."""
    return mix(colour, (255, 236, 190), k) if k > 0 else mix(colour, (18, 12, 34), -k)


def noise(*key):
    return random.Random(repr(key)).random() * 2 - 1


FACE = dict(top=.12, bottom=-.35, front=.03, back=-.06, left=-.04, right=-.04)


def cloth(colour, hem=None, weave=.05, folds=0):
    colour, hem = rgb(colour), hem and rgb(hem)

    def paint(face, x, y, w, h, seed):
        k = FACE[face] + noise(seed, face, x, y) * weave
        if folds and face in ("front", "back", "left", "right"):
            k += math.sin((x + (seed % 3)) * 2 * math.pi / folds) * .1
        if face not in ("top", "bottom"):
            k -= .13 * y / max(1, h - 1)
        base = hem if hem and face not in ("top", "bottom") and y == h - 1 else colour
        return lit(base, k)
    return paint


def leather(colour, stitched=False):
    colour = rgb(colour)

    def paint(face, x, y, w, h, seed):
        edge = x in (0, w - 1) or y in (0, h - 1)
        k = FACE[face] + noise(seed, face, x // 2, y // 2) * .05 + noise(seed, face, x, y) * .035
        if edge and min(w, h) > 2:
            k += .1 if y == 0 or x == 0 else -.14
        if stitched and min(w, h) > 4 and (x in (1, w - 2) or y in (1, h - 2)) and (x + y) % 2:
            k += .22
        return lit(colour, k)
    return paint


def metal(colour):
    colour = rgb(colour)

    def paint(face, x, y, w, h, seed):
        k = FACE[face] + .34 * (1 - (x + y) / max(1, w + h - 2)) - .14 + noise(seed, face, x, y) * .03
        if y == h - 1 and h > 1:
            k -= .2
        return lit(colour, k)
    paint.metal = True
    return paint


def fur(colour, belly=None):
    colour, belly = rgb(colour), rgb(belly if belly is not None else colour)

    def paint(face, x, y, w, h, seed):
        base = belly if face == "bottom" else colour
        lock = noise(seed, face, x, (y + (x * 7) % 3) // 3)  # des mèches de trois points, pas de la neige
        k = FACE[face] * .8 + lock * .1 + (noise(seed, face, x, y) > .8) * .1
        if face not in ("top", "bottom"):
            k -= .1 * y / max(1, h - 1)
        return lit(base, k)
    return paint


def drawn(rows, palette, over, face="front"):
    """Un dessin point par point sur une face, sur une autre matière. Un point laissé « . » montre celle-ci."""
    rows = rows.split()

    def paint(at, x, y, w, h, seed):
        if at == face and y < len(rows) and x < len(rows[y]) and rows[y][x] != ".":
            return lit(rgb(palette[rows[y][x]]), noise(seed, x, y) * .03)
        return over(at, x, y, w, h, seed)
    paint.metal = getattr(over, "metal", False)
    return paint


def striped(a, b, tall=2, weave=.04):
    first, second = cloth(a, weave=weave), cloth(b, weave=weave)

    def paint(face, x, y, w, h, seed):
        return (first if y // tall % 2 == 0 else second)(face, x, y, w, h, seed)
    return paint


# ------------------------------------------------------------------ sculpter

class Model:
    """Des os et des boîtes. `metal` part dans une seconde image, que le jeu peut teindre."""

    def __init__(self, name):
        self.name, self.bones, self.boxes = name, [], []

    def bone(self, name, pivot, parent=None, turn=(0, 0, 0)):
        self.bones.append(dict(name=name, pivot=list(pivot), cubes=[], **({"parent": parent} if parent else {}),
                               **({"rotation": list(turn)} if any(turn) else {})))
        return self

    def box(self, at, size, paint, puff=0):
        """Une boîte sur le dernier os. `at` : son coin bas, droit, avant."""
        cube = dict(origin=list(at), size=list(size), **({"inflate": puff} if puff else {}))
        self.bones[-1]["cubes"].append(cube)
        self.boxes.append((cube, paint))
        return self

    def save(self, shelf="recompense"):
        faces = lambda w, h, d: dict(top=(d, 0, w, d), bottom=(d + w, 0, w, d), right=(0, d, d, h), front=(d, d, w, h),
                                     left=(d + w, d, d, h), back=(2 * d + w, d, w, h))
        order = sorted(self.boxes, key=lambda b: -(b[0]["size"][1] + b[0]["size"][2]))
        for width in (32, 64, 128, 256):
            shelves, x, y, tall, fits = [], 0, 0, 0, True
            for cube, _ in order:
                w, h, d = cube["size"]
                if 2 * (w + d) > width:
                    fits = False
                    break
                if x + 2 * (w + d) > width:
                    x, y, tall = 0, y + tall, 0
                shelves.append((x, y))
                x, tall = x + 2 * (w + d), max(tall, h + d)
            if fits and y + tall <= width:
                break
        else:
            raise SystemExit(f"{self.name} : texture trop grande")
        height = next(n for n in (16, 32, 64, 128, 256) if n >= y + tall)
        plain, bright = (Image.new("RGBA", (width, height)) for _ in range(2))
        for seed, ((cube, paint), (u, v)) in enumerate(zip(order, shelves)):
            cube["uv"] = [u, v]
            sheet = bright if getattr(paint, "metal", False) else plain
            for face, (fx, fy, fw, fh) in faces(*cube["size"]).items():
                for px in range(fw):
                    for py in range(fh):
                        # Le dessus se lit de l'arrière vers l'avant : on le retourne pour peindre de l'avant.
                        colour = paint(face, px, fh - 1 - py if face == "top" else py, fw, fh, seed)
                        if colour:
                            sheet.putpixel((u + fx + px, v + fy + py), tuple(colour[:3]) + (255,))
        geometry = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
            "identifier": f"geometry.waterline.{self.name}", "texture_width": width, "texture_height": height},
            "bones": self.bones}]}
        (ASSETS / "modeles").mkdir(exist_ok=True)
        (ASSETS / f"modeles/{self.name}.json").write_text(json.dumps(geometry, separators=(",", ":")) + "\n")
        folder = ASSETS / "textures/entity" / shelf
        folder.mkdir(exist_ok=True)
        plain.save(folder / f"{self.name}.png", optimize=True)
        if bright.getbbox():
            bright.save(folder / f"{self.name}_metal.png", optimize=True)
            pale = Image.new("RGBA", bright.size)  # sans couleur propre : le jeu lui donne celle du métal porté
            for px in range(width):
                for py in range(height):
                    r, g, b, a = bright.getpixel((px, py))
                    if a:
                        grey = min(255, round((r * .4 + g * .45 + b * .15) * 1.35))
                        pale.putpixel((px, py), (grey, grey, grey, 255))
            if self.name == "flibustier":
                pale.save(folder / f"{self.name}_metal_nu.png", optimize=True)


# ------------------------------------------------------------------ saison 1 : le crâne

RED, DARK_RED, BLACK, BONE = 0x9C2A22, 0x64181A, 0x26222B, 0xE6DBC0
BRASS, LEATHER, DARK_LEATHER, CREAM = 0xC99A45, 0x6B4428, 0x3B2720, 0xD9C6A0


def singe():
    """Le singe de gabier : un capucin, son foulard, son maillot rayé, son anneau."""
    coat, dark, face = fur(0x5A3D2A, 0x7A5A3E), fur(0x2E2019), fur(0xD2AE84)
    shirt = striped(0xD8CDB4, 0x8E2B25, 1)
    m = Model("singe")
    m.bone("corps", (0, 7, 3))
    m.box((-2, 5, -3), (4, 5, 8), coat).box((-2, 5, -3), (4, 5, 5), shirt, .3)
    m.bone("tete", (0, 10, -3), "corps")
    m.box((-3, 9, -7), (6, 5, 5), coat)
    m.box((-2, 9, -8), (4, 4, 1), drawn("ffff kaak faaf .ff.", dict(f=0xDDBB92, a=0xEBDDBE, k=0x1B1210), face))
    m.box((-1, 9, -9), (2, 2, 1), drawn("dd ff", dict(d=0x6B4634, f=0xC79B72), face))
    m.box((-4, 10, -5), (1, 3, 2), face).box((3, 10, -5), (1, 3, 2), face)
    m.box((3, 9, -4), (1, 1, 1), metal(BRASS))
    m.box((-3, 13, -7), (6, 2, 5), drawn("...... .c..c.", dict(c=BONE), cloth(RED, DARK_RED)), .3)
    m.bone("noeud", (2, 13, -2), "tete", (25, 20, 0))
    m.box((1, 12, -2), (2, 2, 1), cloth(RED)).box((0, 9, -2), (1, 4, 1), cloth(RED, DARK_RED))
    m.box((3, 10, -2), (1, 3, 1), cloth(DARK_RED))
    for side, x in (("droit", -2), ("gauche", 1)):
        m.bone(f"bras_{side}", (x + .5, 7, -2), "corps")
        m.box((x - .5, 1, -3), (2, 6, 2), coat).box((x - .5, 5, -3), (2, 2, 2), shirt, .25)
        m.box((x - .5, 0, -4), (2, 1, 3), dark)
        m.bone(f"jambe_{side}", (x + .5, 7, 4), "corps")
        m.box((x - .5, 3, 2), (2, 4, 4), coat).box((x - .5, 1, 4), (2, 2, 2), coat)
        m.box((x - .5, 0, 2), (2, 1, 4), dark)
    m.bone("queue", (0, 9, 5), "corps", (45, 0, 0)).box((-1, 8, 4), (2, 2, 5), coat)
    m.bone("queue_2", (0, 9, 9), "queue", (30, 0, 0)).box((-1, 8, 9), (2, 2, 4), coat, -.2)
    m.bone("queue_3", (0, 9, 13), "queue_2", (-60, 0, 0)).box((-1, 8, 13), (2, 2, 3), dark, -.3)
    m.save()


def flibustier():
    """L'armure du flibustier : tricorne, cuirasse au crâne, épaule bardée, basques et bottes à revers."""
    red, black, hide, boot = cloth(RED, folds=5), cloth(BLACK), leather(LEATHER, True), leather(DARK_LEATHER)
    brass, steel = metal(BRASS), metal(0x8E9099)
    skull = ".bbbbbb. bbbbbbbb bkkbbkkb bkkbbkkb bbbkkbbb .bbbbbb. .bkbkbb. ...bb..."
    m = Model("flibustier")
    m.bone("head", (0, 24, 0))
    m.box((-4, 29, -4), (8, 4, 8), black, .6)
    m.box((-6, 29, -6), (12, 1, 12), black)
    m.bone("aile_avant_droite", (-3, 30, -6), "head", (-14, 38, 0)).box((-9, 30, -6), (11, 4, 1), black)
    m.box((-9, 34, -6), (11, 1, 1), brass)
    m.bone("aile_avant_gauche", (3, 30, -6), "head", (-14, -38, 0)).box((-2, 30, -6), (11, 4, 1), black)
    m.box((-2, 34, -6), (11, 1, 1), brass)
    m.bone("aile_arriere", (0, 30, 6), "head", (14, 0, 0)).box((-7, 30, 5), (14, 4, 1), black)
    m.box((-7, 34, 5), (14, 1, 1), brass)
    m.bone("plume", (5, 31, 0), "head", (-30, 0, -14)).box((5, 31, -1), (1, 6, 3), cloth(RED, weave=.12))
    m.bone("plume_2", (5, 37, 0), "plume", (-45, 0, 0)).box((5, 36, -1), (1, 5, 3), cloth(0xB43A2C, weave=.12))
    m.bone("plume_3", (5, 41, 0), "plume_2", (-50, 0, 0)).box((5, 40, -1), (1, 4, 2), cloth(0xC95A3E, weave=.12))

    m.bone("body", (0, 24, 0))
    m.box((-4, 12, -2), (8, 12, 4), red, .45)
    m.box((-4, 15, -4), (8, 8, 2), drawn(skull, dict(b=BONE, k=0x1A1210), hide), .1)
    m.box((-3, 13, -3), (6, 2, 1), hide, .2)
    m.box((-4, 11, -2), (8, 2, 4), leather(DARK_LEATHER), .75)
    m.box((-2, 11, -4), (4, 3, 1), drawn(".... .kk. ....", dict(k=0x3A2618), brass))
    for x in (-4, 3):
        m.box((x, 21, -5), (1, 1, 1), brass).box((x, 16, -5), (1, 1, 1), brass)
    m.bone("col", (0, 24, 2), "body", (-18, 0, 0)).box((-4, 23, 2), (8, 4, 1), red, .3)
    m.box((-4, 27, 2), (8, 1, 1), brass, .1)
    for side, x, turn in (("droite", -5, 6), ("gauche", 1, -6)):
        m.bone(f"basque_{side}", (x + 2, 12, 2), "body", (12, turn, 0))
        m.box((x, 3, 2), (4, 9, 1), cloth(RED, BRASS, folds=4))
        m.bone(f"pan_{side}", (x + 2, 12, -2), "body", (-6, 0, 0))
        m.box((x if x < 0 else x + 2, 5, -3), (2, 7, 1), cloth(RED, BRASS))

    m.bone("rightArm", (-5, 22, 0))
    m.box((-8, 17, -2), (4, 7, 4), red, .35)
    m.box((-8, 12, -2), (4, 3, 4), cloth(BLACK), .8).box((-8, 15, -2), (4, 1, 4), brass, .85)
    m.bone("epaulette", (-6, 24, 0), "rightArm", (0, 0, 10)).box((-9, 24, -3), (5, 1, 6), brass)
    m.box((-9, 22, -3), (1, 2, 6), drawn("bdbdbd bdbdbd", dict(b=0xD9AE58, d=0x8E6426), brass, "right"))
    m.bone("leftArm", (5, 22, 0))
    m.box((4, 17, -2), (4, 7, 4), red, .35)
    m.box((4, 12, -2), (4, 5, 4), hide, .6)
    m.box((8, 13, -1), (1, 3, 2), steel, .1)
    m.bone("plaque_1", (4, 24, 0), "leftArm", (0, 0, -12)).box((3, 23, -3), (6, 2, 6), steel, .25)
    m.bone("plaque_2", (6, 22, 0), "leftArm", (0, 0, -24)).box((6, 20, -3), (3, 3, 6), steel, .1)
    m.bone("plaque_3", (7, 20, 0), "leftArm", (0, 0, -16)).box((7, 17, -2), (2, 3, 4), steel, .15)
    m.box((8, 21, -1), (1, 2, 2), brass)

    for name, x in (("rightLeg", -4), ("leftLeg", 0)):
        m.bone(name, (-1.9 if x < 0 else 1.9, 12, 0))
        m.box((x + (.1 if x < 0 else -.1), 0, -2), (4, 7, 4), boot, .4)
        m.box((x + (.1 if x < 0 else -.1), 6, -2), (4, 2, 4), leather(0x7B5232), .95)
        m.box((x + (.1 if x < 0 else -.1), 0, -4), (4, 2, 2), boot, .3)
        m.box((x + 1 + (.1 if x < 0 else -.1), 1, -5), (2, 1, 1), brass)
    m.save()


def manteau():
    """Le manteau de capitaine : col de fourrure, pèlerine au crâne, et cinq volées de drap qui suivent la marche."""
    red, lining = cloth(DARK_RED, folds=5), rgb(0x26181C)
    brass, collar = metal(BRASS), fur(0x33262A)
    m = Model("manteau")
    m.bone("body", (0, 24, 0))
    m.box((-5, 21, -3), (10, 4, 6), red, .55)
    m.box((-5, 24, -3), (10, 2, 6), collar, .75)
    m.box((-4, 22, -5), (2, 2, 1), brass).box((2, 22, -5), (2, 2, 1), brass)
    m.box((-2, 22, -5), (4, 1, 1), metal(0xA87B34), -.15)

    def sheet(row, last):
        def paint(face, x, y, w, h, seed):
            if face == "front":
                return lit(lining, noise(row, x, y) * .06)
            if last and face == "back" and y >= h - 1 and x % 4 == 1:
                return None  # un bas usé par le sel
            if face == "back" and (x in (0, w - 1) or last and y == h - 2):
                return lit(rgb(BRASS), noise(row, x, y) * .08 - .05)
            k = math.sin(x * 2 * math.pi / 5 + row * .4) * .12 - .035 * row + noise(row, face, x, y) * .04
            return lit(rgb(DARK_RED), k + FACE[face])
        return paint
    parent = "body"
    for row in range(5):
        wide = 12 + 2 * (row > 0) + 2 * (row > 2)
        y = 24 - 4 * row
        m.bone(f"drap_{row}", (0, y, 3), parent).box((-wide // 2, y - 4, 3), (wide, 4, 1), sheet(row, row == 4))
        parent = f"drap_{row}"

    def trimmed(face, x, y, w, h, seed):
        if face not in ("front", "top") and (y == h - 1 or face == "back" and x in (0, w - 1)):
            return lit(rgb(BRASS), noise(seed, face, x) * .08 - .05)
        return red(face, x, y, w, h, seed)
    skull = "." * 14 + (" " + "." * 14) + "".join(" " + "." * 5 + row + "." * 5 for row in
                                                     ("bbbb", "kbbk", "bbbb", ".bb."))
    m.bone("pelerine", (0, 25, 4), "body")
    m.box((-7, 18, 4), (14, 7, 1), drawn(skull, dict(b=BRASS, k=0x2A1012), trimmed, "back"))
    m.save()


def hampe():
    """La hampe du grand pavillon : son pied cerclé, et le crâne aux sabres croisés qui la coiffe."""
    wood, brass, steel, bone = leather(0x5A3A24), metal(BRASS), metal(0xB9BEC6), fur(BONE)
    m = Model("hampe")
    m.bone("hampe", (0, 0, 0))
    m.box((-2, 0, -2), (4, 3, 4), brass).box((-1, 3, -1), (2, 45, 2), wood)
    m.box((-1, 12, -1), (2, 1, 2), brass, .3).box((-1, 46, -1), (2, 1, 2), brass, .3)
    m.box((-2, 48, -2), (4, 1, 4), brass)
    m.box((-3, 51, -3), (6, 5, 6), drawn("...... kk..kk kk..kk ..kk..", dict(k=0x1A1210), bone))
    m.box((-2, 49, -3), (4, 2, 4), drawn("k.k. .k.k", dict(k=0x1A1210), bone))
    for side in (-1, 1):
        m.bone(f"sabre_{side}", (0, 51, 2), "hampe", (0, 0, 52 * side)).box((-1, 42, 1 if side > 0 else 2), (2, 18, 1), steel)
        m.box((-2, 45, 1), (4, 1, 2), brass, .2)
    m.save()


def jolly():
    """Le crâne aux deux sabres, sur fond rouge : le pavillon des pirates, et celui de la première saison."""
    w, h, big = 60, 36, 12
    art = Image.new("RGB", (w * big, h * big), rgb(RED))
    pen = ImageDraw.Draw(art)
    at = lambda *points: [(x * big, y * big) for x, y in points]
    blob = lambda x, y, rx, ry, c: pen.ellipse(at((x - rx, y - ry), (x + rx, y + ry)), fill=c)
    ink, edge, bone, dusk, steel, gold = map(rgb, (0x1C1014, 0x4A1216, BONE, 0xB9A98A, 0xAEB4BC, BRASS))
    cx, cy = 29, 16
    for side in (-1, 1):  # deux sabres croisés sous le crâne
        curve = [(cx + side * (34 * t - 17), 31 - 25 * t - 3 * math.sin(math.pi * t)) for t in
                 [i / 20 for i in range(21)]]
        for colour, thick in ((edge, 4.4), (steel, 2.3)):
            pen.line(at(*curve), fill=colour, width=round(thick * big), joint="curve")
        x, y = curve[3]
        pen.line(at((x - 2.6 * side, y - 3), (x + 2.6 * side, y + 3)), fill=gold, width=round(2.2 * big))
    for grow, colour in ((1.3, edge), (0, bone)):
        blob(cx, cy - 2, 9.5 + grow, 9 + grow, colour)
        pen.rectangle(at((cx - 6 - grow, cy + 3), (cx + 6 + grow, cy + 12 + grow)), fill=colour)
    pen.rectangle(at((cx + 4, cy + 7), (cx + 6, cy + 12)), fill=dusk)
    for side in (-1, 1):
        blob(cx + side * 4.2, cy, 3, 3.2, ink)
    pen.polygon(at((cx, cy + 3), (cx - 2, cy + 6.6), (cx + 2, cy + 6.6)), fill=ink)
    for x in (cx - 3, cx, cx + 3):
        pen.rectangle(at((x - .5, cy + 8.6), (x + .5, cy + 12)), fill=ink)
    return art.resize((w, h), Image.BOX)


def etoffe():
    """L'étoffe du pavillon des pirates, un point pour un seizième de bloc. Le mât est à gauche."""
    w, h, small = 60, 36, jolly()
    out = Image.new("RGBA", (w, h))
    dice = random.Random(1717)
    torn = [2]
    while len(torn) < h:  # le bord au vent s'effiloche
        torn.append(max(0, min(6, torn[-1] + dice.choice((-2, -1, 1, 2)))))
    holes = {(50, 9), (51, 9), (51, 10), (45, 30), (46, 30), (9, 31), (53, 24)}
    for y in range(h):
        for x in range(w):
            if x >= w - torn[y] or (x, y) in holes:
                continue
            weave = noise("trame", x, y) * .04 + .03 * ((x + y) % 2)
            shade = weave - .1 * y / h - .1 * x / w
            if x < 3:  # la gaine de toile, et ses points
                colour = lit(rgb(0xB59A6C), weave - .35 * (x == 1 and y % 6 == 3))
            elif x == 3 or y in (0, h - 1):
                colour = lit(rgb(DARK_RED), shade)
            elif y in (2, h - 3) and 4 < x < w - 7:
                colour = lit(rgb(BRASS), shade - .05)
            else:
                colour = lit(small.getpixel((x, y)), shade)
            out.putpixel((x, y), colour + (255,))
    out.save(ASSETS / "textures/entity/recompense/pavillon_crane.png", optimize=True)


def voiles():
    """La toile des voiles : quatre blocs sur quatre, neuve, usée, déchirée. Puis le crâne des pirates."""
    size, big = 64, 8
    for name, base in (("voile_claire", 0xD8C9A3), ("voile_noire", 0x2B282F)):
        sheet = Image.new("RGBA", (size, size * 3))
        for level in range(3):
            tears = []
            for n in range((0, 5, 9)[level]):
                dice = random.Random(f"{level}{n}")
                tears.append((dice.uniform(0, size), dice.uniform(0, size), dice.uniform(1, 2.2) * level,
                              dice.uniform(2, 5) * level))
            for y in range(size):
                for x in range(size):
                    # De biais, comme un accroc. Le motif se répète : on mesure à travers les bords.
                    gap = min((max(abs((x - tx + (y - ty) * .3 + 32) % 64 - 32) / rx,
                                   abs((y - ty + 32) % 64 - 32) / ry) + noise(level, x, y) * .22
                               for tx, ty, rx, ry in tears), default=9)
                    if gap < 1:
                        continue
                    k = noise("voile", x // 2, y // 3) * .035 + noise("voile", x, y) * .03
                    k += .06 * math.sin(x * math.pi / 16)
                    if x % 32 == 0:
                        k -= .2  # la couture de deux laizes
                    elif x % 32 == 1 or x % 32 == 31 and y % 3:
                        k += .07
                    if y % 64 in (20, 24) or 20 < y % 64 < 24 and x % 8 == 4:
                        k -= .16  # une bande de ris et ses œillets
                    if gap < 1.35:
                        k -= .22
                    k -= .05 * level * (noise("sale", x // 5, y // 6) > .1)
                    sheet.putpixel((x, y + level * size), lit(rgb(base), k) + (255,))
        sheet.save(ASSETS / f"textures/entity/recompense/{name}.png", optimize=True)
    w, h, edge = 80, 80, 24
    art = Image.new("L", (w * big, h * big))
    pen = ImageDraw.Draw(art)
    at = lambda *points: [(x * big, y * big) for x, y in points]
    blob = lambda x, y, rx, ry, c: pen.ellipse(at((x - rx, y - ry), (x + rx, y + ry)), fill=c)
    for side in (-1, 1):
        pen.line(at((40 - 33 * side, 50), (40 + 33 * side, 74)), fill=255, width=6 * big)
        for x, y in ((40 - 33 * side, 50), (40 + 33 * side, 74)):
            blob(x, y - 3, 4.4, 4.4, 255)
            blob(x, y + 3, 4.4, 4.4, 255)
    pen.rectangle(at((22, 40), (58, 62)), fill=0)
    blob(40, 27, 24, 23, 255)
    pen.rectangle(at((26, 40), (54, 59)), fill=255)
    for side in (-1, 1):
        blob(40 + side * 10.5, 31, 7, 7.6, 0)
    pen.polygon(at((40, 38), (35, 46), (45, 46)), fill=0)
    for x in (32, 37.3, 42.7, 48):
        pen.rectangle(at((x - .7, 51), (x + .7, 59)), fill=0)
    mask = art.resize((w, h), Image.BOX)
    out = Image.new("RGBA", (w + 2 * edge, h + 2 * edge))
    for y in range(h):
        for x in range(w):
            if mask.getpixel((x, y)) > 120 and noise("peint", x, y) < .93:  # peint à la brosse, un peu mangé
                out.putpixel((x + edge, y + edge), lit(rgb(BONE), -.1 + noise("os", x // 2, y // 2) * .06
                                         + noise("os", x, y) * .04) + (255,))
    out.save(ASSETS / "textures/entity/recompense/voile_crane.png", optimize=True)


if __name__ == "__main__":
    singe()
    flibustier()
    manteau()
    hampe()
    etoffe()
    voiles()
