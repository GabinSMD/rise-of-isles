#!/usr/bin/env python3
"""Sculpte et peint la barque. Tout est fait ici : rien ne vient de Minecraft ni d'un autre mod.

    python3 scripts/modeler_barque.py

Écrit `modeles/barque.json`, au format « geometry » de Bedrock, et sa texture. Un point vaut un seizième de bloc.
Repère : y vers le haut, zéro à la quille, l'étrave vers -z. L'eau arrive vers y = 8.

La coque est à clins : chaque virure est une suite de planches droites, tournées pour suivre les formes.
"""
import json, math, pathlib, random

from PIL import Image

ASSETS = pathlib.Path(__file__).resolve().parents[1] / "forge/src/main/resources/assets/waterline"

TAR, OAK, PALE, RED, CREAM = 0x2B2522, 0x7A5532, 0x9A7347, 0x8E2B25, 0xCDB98F
IRON, BRASS, ROPE, GLOW, CLOTH = 0x3A3B40, 0xB98A3C, 0xB39A68, 0xFFD27A, 0x3E5A5E

BOW, STERN = -36., 34.
STATIONS = [BOW, -31, -24, -15, -5, 5, 15, 25, STERN]
STRAKES = [0, .24, .44, .62, .81, 1]


# ------------------------------------------------------------------ les formes

def smooth(points, at):
    """Passe par ces points sans cassure."""
    for (a, va), (b, vb) in zip(points, points[1:]):
        if at <= b:
            t = (at - a) / (b - a)
            t = t * t * (3 - 2 * t) * .5 + t * .5
            return va + (vb - va) * t
    return points[-1][1]


def beam(z):
    return smooth([(BOW, .8), (-30, 5.6), (-22, 9.8), (-10, 12.8), (2, 13.6), (16, 12.6), (STERN, 8.6)], z)


def sheer(z):
    return smooth([(BOW, 23.5), (-22, 18.2), (-4, 16), (12, 16), (STERN, 19)], z)


def keel(z):
    return smooth([(BOW, 7), (-31, 2.2), (-22, 0), (20, 0), (STERN, 2.5)], z)


def skin(side, z, t):
    """Un point de la coque : t va de la quille au plat-bord."""
    low, high = keel(z), sheer(z)
    full = 1 - .45 * max(0, (-z - 12) / 24)  # l'étrave est fine, le milieu rond
    x = beam(z) * (math.sin(min(1, t * 1.02) * math.pi / 2) ** (.62 / full) * .9 + .1 * t)
    return (side * max(x, .5), low + (high - low) * (t ** 1.45), z)


def room(z, y):
    """La demi-largeur libre à l'intérieur, à cette hauteur."""
    low, high = keel(z), sheer(z)
    return 0 if y <= low else skin(1, z, min(1, ((y - low) / (high - low)) ** (1 / 1.45)))[0] - 1.1


# ------------------------------------------------------------------ un peu de géométrie

def sub(a, b): return tuple(x - y for x, y in zip(a, b))
def add(a, b, k=1.): return tuple(x + y * k for x, y in zip(a, b))
def dot(a, b): return sum(x * y for x, y in zip(a, b))
def cross(a, b): return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
def size(a): return math.sqrt(dot(a, a))
def unit(a): return tuple(x / size(a) for x in a)


def turn(ax, ay, az):
    """Les angles que le jeu attend (Z, puis Y, puis X, y vers le bas) pour des axes donnés, en degrés."""
    # Le jeu compte y vers le bas : on change le signe des termes qui mêlent y et un autre axe.
    m = [[ax[0], -ay[0], az[0]], [-ax[1], ay[1], -az[1]], [ax[2], -ay[2], az[2]]]
    y = math.asin(max(-1, min(1, -m[2][0])))
    return tuple(math.degrees(v) for v in (math.atan2(m[2][1], m[2][2]), y, math.atan2(m[1][0], m[0][0])))


# ------------------------------------------------------------------ peindre

def rgb(value): return value >> 16 & 255, value >> 8 & 255, value & 255
def mix(a, b, t): return tuple(round(x + (y - x) * t) for x, y in zip(a, b))
def lit(colour, k): return mix(colour, (255, 236, 190), k) if k > 0 else mix(colour, (18, 12, 34), min(1, -k))
def noise(*key): return random.Random(repr(key)).random() * 2 - 1


FACE = dict(top=.12, bottom=-.3, front=.02, back=-.05, left=-.03, right=-.03)


def wood(colour, along="z", worn=.0, nails=False):
    """Du fil dans le sens de la planche, des chants usés et, tous les pas, deux clous."""
    colour = rgb(colour)

    def paint(face, x, y, w, h, seed):
        run = {"z": face in ("left", "right"), "x": face != "left" and face != "right", "y": False}[along]
        if face in ("top", "bottom") and along == "z":
            run = False
        length, across, span = (x, y, h) if run else (y, x, w)
        k = FACE[face] + noise(seed, "ton") * .07 + noise(seed, face, across, (length + across * 5) // 6) * .07 \
            + noise(seed, face, x, y) * .035
        if span > 2 and across == 0:
            k += .09 + worn
        if span > 2 and across == span - 1:
            k -= .17
        if nails and run and across == 1 and length % 9 in (2, 6):
            k -= .4
        if noise(seed, face, x // 2, y, "usure") > .93:
            k += worn * 1.6
        return lit(colour, k)
    return paint


def plain(colour, grain=.05):
    colour = rgb(colour)

    def paint(face, x, y, w, h, seed):
        return lit(colour, FACE[face] + noise(seed, face, x, y) * grain + (.14 if x == 0 or y == 0 else 0))
    return paint


def rope():
    colour = rgb(ROPE)

    def paint(face, x, y, w, h, seed):
        return lit(colour, FACE[face] - (.28 if (x + y) % 3 == 0 else 0) + noise(seed, x, y) * .05)
    return paint


# ------------------------------------------------------------------ sculpter

class Model:
    def __init__(self, name):
        self.name, self.bones, self.boxes = name, [], []

    def bone(self, name, pivot, parent=None, angles=(0, 0, 0)):
        self.bones.append(dict(name=name, pivot=[round(v, 3) for v in pivot], cubes=[],
                               **({"parent": parent} if parent else {}),
                               **({"rotation": [round(v, 2) for v in angles]} if any(angles) else {})))

    def box(self, at, dims, paint):
        """Une boîte droite, par son coin bas."""
        cube = dict(origin=[round(v, 3) for v in at], size=[round(v, 3) for v in dims])
        self.bones[-1]["cubes"].append(cube)
        self.boxes.append((cube, paint))

    def beam(self, parent, middle, ax, ay, az, dims, paint):
        """Une boîte tournée, par son milieu et ses axes."""
        self.bone(f"p{len(self.bones)}", middle, parent, turn(ax, ay, az))
        self.box([m - d / 2 for m, d in zip(middle, dims)], dims, paint)

    def stick(self, parent, a, b, wide, tall, paint, up=(0, 1, 0), more=0.):
        """Une pièce qui va d'un point à un autre, dans la longueur de son axe z."""
        az = unit(sub(b, a))
        ax = unit(cross(up, az))
        self.beam(parent, tuple((p + q) / 2 for p, q in zip(a, b)), ax, cross(az, ax), az,
                  (wide, tall, size(sub(b, a)) + more), paint)

    def save(self):
        cells = [[math.ceil(v) for v in cube["size"]] for cube, _ in self.boxes]
        order = sorted(range(len(cells)), key=lambda i: -(cells[i][1] + cells[i][2]))
        width, x, y, tall = 256, 0, 0, 0
        for i in order:
            w, h, d = cells[i]
            if x + 2 * (w + d) > width:
                x, y, tall = 0, y + tall, 0
            self.boxes[i][0]["uv"] = [x, y]
            x, tall = x + 2 * (w + d), max(tall, h + d)
        height = next(n for n in (64, 128, 256, 512) if n >= y + tall)
        sheet = Image.new("RGBA", (width, height))
        for seed, ((cube, paint), (w, h, d)) in enumerate(zip(self.boxes, cells)):
            u, v = cube["uv"]
            fw, fh, fd = cube["size"]
            # Le jeu découpe la texture avec les vraies mesures, à virgule : on peint chaque point selon son milieu.
            for px in range(2 * (w + d)):
                for py in range(h + d):
                    upper = py + .5 < fd
                    edges = ((fd, None), (fd + fw, "top"), (fd + 2 * fw, "bottom")) if upper else (
                        (fd, "right"), (fd + fw, "front"), (2 * fd + fw, "left"), (2 * fd + 2 * fw, "back"))
                    left = 0
                    for right, face in edges:
                        if px + .5 < right:
                            break
                        left = right
                    if px + .5 >= edges[-1][0]:
                        left = edges[-2][0]
                    face = face or "top"
                    wide = max(1, math.ceil((w if face in ("top", "bottom", "front", "back") else d) - .01))
                    tall = d if upper else h
                    at = min(wide - 1, max(0, int(px + .5 - left))), min(tall - 1, max(0, int(py + .5 - (0 if upper else fd))))
                    sheet.putpixel((u + px, v + py), paint(face, *at, wide, tall, seed) + (255,))
        (ASSETS / "modeles").mkdir(exist_ok=True)
        (ASSETS / f"modeles/{self.name}.json").write_text(json.dumps({
            "format_version": "1.12.0", "minecraft:geometry": [{"description": {
                "identifier": f"geometry.waterline.{self.name}", "texture_width": width, "texture_height": height},
                "bones": self.bones}]}, separators=(",", ":")) + "\n")
        sheet.save(ASSETS / f"textures/entity/{self.name}.png", optimize=True)
        print(f"{self.name} : {len(self.boxes)} pièces, texture {width} × {height}")


# ------------------------------------------------------------------ la barque

def hull(m):
    m.bone("coque", (0, 0, 0))
    paints = [wood(TAR), wood(TAR, worn=.05), wood(OAK, nails=True), wood(OAK, nails=True), wood(RED, worn=.12, nails=True)]
    for side in (-1, 1):
        for z0, z1 in zip(STATIONS, STATIONS[1:]):
            for k, (t0, t1) in enumerate(zip(STRAKES, STRAKES[1:])):
                a, b, c, d = skin(side, z0, t0), skin(side, z1, t0), skin(side, z0, t1), skin(side, z1, t1)
                az = unit(sub(add(b, d), add(a, c)))
                rise = sub(add(c, d), add(a, b))
                rise = add(rise, az, -dot(rise, az))
                ay = unit(rise)
                ax = cross(ay, az)
                middle = tuple(sum(v) / 4 for v in zip(a, b, c, d))
                # À clins : le haut de chaque planche passe sous la suivante.
                out = unit((side, 0, 0))
                middle = add(middle, out, -.35 + (.12 if k % 2 else 0))
                lean = math.radians(5) * side
                ax, ay = (tuple(math.cos(lean) * p - math.sin(lean) * q for p, q in zip(ax, ay)),
                          tuple(math.sin(lean) * p + math.cos(lean) * q for p, q in zip(ax, ay)))
                long = max(size(sub(b, a)), size(sub(d, c)))
                m.beam("coque", middle, ax, ay, az, (.9, size(rise) / 2 + 1.1, long + .5), paints[k])
            # Le plat-bord, puis un liston de corde.
            a, b = skin(side, z0, 1), skin(side, z1, 1)
            m.stick("coque", add(a, (-.3 * side, .5, 0)), add(b, (-.3 * side, .5, 0)), 2, 1, wood(PALE, worn=.06), more=.4)
            a, b = skin(side, z0, .93), skin(side, z1, .93)
            m.stick("coque", add(a, (.55 * side, 0, 0)), add(b, (.55 * side, 0, 0)), 1, 1, rope(), more=.3)
        # Les membrures, qu'on voit de l'intérieur.
        for z in (-27, -19, -5, 3, 13, 21, 29):
            for t0, t1 in ((.12, .4), (.4, .68), (.68, .98)):
                along = unit(sub(skin(side, z, t1), skin(side, z, t0)))
                inward = (-along[1] * side, along[0] * side, 0)
                a, b = (add(skin(side, z, t), inward, 1.3) for t in (t0, t1))
                m.stick("coque", a, b, 1.4, 1, wood(PALE), up=(0, 0, 1), more=.4)
    # La quille, l'étrave et l'étambot.
    dark = wood(TAR, worn=.08)
    spine = [(0, keel(z) - .6, z) for z in (-31, -22, -8, 6, 20, STERN)]
    for a, b in zip(spine, spine[1:]):
        m.stick("coque", a, b, 1.6, 2, dark, more=.5)
    stem = [(0, 1.4, -31), (0, 7, -35), (0, 15, -37), (0, 25, -38)]
    for a, b in zip(stem, stem[1:]):
        m.stick("coque", a, b, 1.8, 2.4, wood(OAK, worn=.1), up=(1, 0, 0), more=.8)
    m.stick("coque", (0, 25, -38), (0, 27.4, -36.6), 2.2, 2.6, wood(RED, worn=.12), up=(1, 0, 0))
    # Le tableau arrière.
    for k, (t0, t1) in enumerate(zip(STRAKES, STRAKES[1:])):
        low, high = skin(1, STERN, t0), skin(1, STERN, t1)
        wide = (low[0] + high[0]) if k else high[0] * 1.7
        m.bone(f"tableau{k}", (0, 0, 0), "coque")
        m.box((-wide / 2, low[1], STERN - .4), (wide, high[1] - low[1] + .2, 1), wood((TAR, TAR, OAK, OAK, RED)[k], "x", .06))
    m.bone("arriere", (0, 0, 0), "coque")
    m.box((-8.8, sheer(STERN), STERN - 1), (17.6, 1, 2), wood(PALE, "x", .06))
    m.box((-.8, 1, STERN + .6), (1.6, 17, 1.4), wood(OAK, "y", .06))
    m.box((-.5, -1, STERN + 2), (1, 13, 5), wood(OAK, "y", .06))      # le safran
    for y in (4, 10):
        m.box((-1, y, STERN + 1), (2, 1, 3), plain(IRON))


def inside(m):
    m.bone("dedans", (0, 0, 0), "coque")
    for i in range(-3, 4):  # le plancher suit les formes
        x = i * 2.3
        ends = [z for z in range(-29, 33) if room(z, 3) > abs(x) + 1.05]
        if ends:
            m.box((x - 1.05, 3.1 + abs(i) * .12, ends[0]), (2.1, 1, ends[-1] - ends[0]), wood(PALE if i % 2 else OAK))
    for z, y in ((-15, 9), (6, 9)):  # les bancs de nage
        half = min(room(z - 3, y), room(z + 3, y))
        for row in (0, 3.1):
            m.box((-half, y, z - 3 + row), (2 * half, 1, 2.9), wood(PALE, "x", .07))
        for side in (-1, 1):
            m.box((side * (half - 1.5) - .6, y - 4, z - .6), (1.2, 4, 1.2), wood(OAK, "y"))
        m.box((-.7, 4, z - .7), (1.4, 5, 1.4), wood(OAK, "y"))
    half = room(32, 10)                       # la chambre, à l'arrière
    for row in range(3):
        m.box((-half, 10, 23 + row * 3.1), (2 * half, 1, 2.9), wood(PALE, "x", .07))
    m.box((-half + 1, 10.9, 24), (2 * half - 2, .8, 7), plain(CLOTH, .04))
    for z in (-30, -26.8, -23.6):              # la tille, à l'avant
        half = room(z, 11)
        m.box((-half, 11, z), (2 * half, 1, 3), wood(PALE, "x", .07))
    # Une glène de filin et un seau, pour que la barque ait servi.
    for ring, y in ((3.2, 4.2), (2.7, 5), (2.9, 5.8)):
        for a in range(6):
            t = a * math.pi / 3
            m.bone(f"filin{len(m.bones)}", (0, y, -8), "dedans", (0, -math.degrees(t), 0))
            m.box((-ring * .62, y, -8 + ring - 1), (ring * 1.24, .9, 1), rope())
    m.bone("seau", (0, 0, 0), "dedans")
    m.box((5, 4.2, 14), (4, 4, 4), wood(OAK, "y"))
    m.box((4.8, 5, 13.8), (4.4, .8, 4.4), plain(IRON))
    # Le fanal, au bout de sa potence.
    m.bone("potence", (0, 0, 0), "coque")
    m.box((5.4, 19, STERN - .7), (1, 12, 1), plain(IRON))
    m.box((5.4, 31, STERN - 4.7), (1, 1, 5), plain(IRON))
    m.box((5.6, 29.6, STERN - 4.4), (.6, 1.4, .6), plain(IRON))
    m.box((4, 29, STERN - 6), (3.8, .8, 3.8), plain(BRASS))
    m.box((4, 24.4, STERN - 6), (3.8, .8, 3.8), plain(BRASS))
    for x in (4, 7):
        for z in (0, 3):
            m.box((x, 25, STERN - 6 + z), (.8, 4, .8), plain(BRASS))
    m.bone("lueur", (0, 0, 0))
    m.box((4.6, 25.2, STERN - 5.4), (2.6, 3.6, 2.6), plain(GLOW, .1))


OARLOCKS = dict(nage=(2., 17.2), pointe=(-19., 18.4))


def oar(m, name, pivot, side):
    """Une rame : le manche vers l'intérieur, la pelle au large."""
    x, y, z = pivot
    m.bone(name, pivot)
    shaft = wood(PALE, "x", .04)
    m.box((x - 12 if side > 0 else x - 27, y - .6, z - .6), (39, 1.2, 1.2), shaft)
    m.box((x - 2 if side > 0 else x - 2, y - .9, z - .9), (4, 1.8, 1.8), plain(0x5A3A26))  # le cuir
    for step, (wide, long) in enumerate(((2.2, 3), (3.8, 9))):
        at = 25 + 3 * step
        m.box((x + (at if side > 0 else -at - long), y - wide / 2, z - .35), (long, wide, .7),
              wood(RED if step else PALE, "x", .1))
    m.box((x + (37 if side > 0 else -38), y - 1.9, z - .4), (1, 3.8, .8), plain(CREAM))


def oars(m):
    for pair, (z, y) in OARLOCKS.items():
        for side, word in ((-1, "droite"), (1, "gauche")):
            x = side * (beam(z) - .4)
            m.bone(f"dame_{pair}_{word}", (0, 0, 0), "coque")
            for dz in (-1.5, .7):
                m.box((x - .4, y - 1.2, z + dz), (.8, 2.8, .8), plain(BRASS))
            oar(m, f"rame_{pair}_{word}", (x, y, z), side)
    # Les rames de pointe, rangées à plat sur les bancs tant que personne ne les tient.
    m.bone("rangees", (0, 0, 0))
    for side in (-1, 1):
        x = side * 8.2
        m.box((x - .6, 10.1, -20), (1.2, 1.2, 30), wood(PALE))
        m.box((x - 1.8, 10.3, 10), (3.6, .7, 9), wood(RED, "z", .1))


def dry(m):
    """Un volume invisible, que le jeu dessine pour effacer la mer à l'intérieur de la coque."""
    m.bone("etanche", (0, 0, 0))
    for z0, z1 in zip(STATIONS, STATIONS[1:]):
        half = min(beam(z0), beam(z1)) * .93
        m.box((-half, 9.2, z0), (2 * half, 3.4, z1 - z0), plain(TAR))


def main():
    m = Model("barque")
    hull(m)
    inside(m)
    oars(m)
    dry(m)
    m.save()


if __name__ == "__main__":
    main()
