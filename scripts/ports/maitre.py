"""Les gestes d'un bâtisseur : toits galbés qui se croisent, façades en trois plans, rochers, palmiers."""
import math

from .etabli import *

OUT_OF = {"east": (1, 0), "west": (-1, 0), "south": (0, 1), "north": (0, -1)}


# ---------------------------------------------------------------------- les toits

def bell(steep=2.0, flare=3):
    """Un profil de toit : presque plat à l'égout, il se redresse vers le faîte. Rend la hauteur à « d » cases du bord."""
    def height(d):
        total = 0
        for i in range(1, int(d) + 1):
            total += .5 if i <= flare - 1 else min(steep, .5 + (i - flare + 1) * .5)
        return total
    return height


class Roofs:
    """
    Plusieurs toits d'un même tenant. Chacun donne sa hauteur, la plus haute l'emporte : les noues et les
    croisements se font tout seuls, comme sur un vrai comble.
    """

    def __init__(self):
        self.top, self.rim = {}, set()

    def _raise(self, x, z, h, rim):
        h = round(h * 2) / 2
        if h > self.top.get((x, z), -99):
            self.top[x, z] = h
            (self.rim.add if rim else self.rim.discard)((x, z))

    def gable(self, x1, x2, z1, z2, y, along, profile, sag=0, kick=0, open_ends=(True, True), clip=1):
        """Deux pentes, faîte selon « along ». « kick » relève les bouts du faîte, « sag » creuse son milieu."""
        a, b, low, high = (z1, z2, x1, x2) if along == "z" else (x1, x2, z1, z2)
        for length in range(a, b + 1):
            bow = abs(2 * (length - a) / (b - a) - 1)
            for across in range(low, high + 1):
                d = min(across - low, high - across)
                near = d / max(1, (high - low) / 2)          # 0 à l'égout, 1 au faîte
                h = y + profile(d) - sag * (1 - bow * bow) * near + kick * max(0, bow - .75) * 4 * near
                rim = length <= a + 1 and open_ends[0] or length >= b - 1 and open_ends[1]
                if rim and length in (a, b):
                    h += .5
                self._raise(*((across, length) if along == "z" else (length, across)), h, rim)

    def spire(self, x1, x2, z1, z2, y, profile):
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                d = min(x - x1, x2 - x, z - z1, z2 - z)
                self._raise(x, z, y + profile(d), False)

    def at(self, x, z):
        return self.top.get((x, z))

    def lay(self, p, tiles, body, rim, infill=None):
        """Pose les tuiles : un escalier par marche, une dalle par demi-marche, du plein dans les raides."""
        sx, sy, sz = p.size
        for (x, z), h in self.top.items():
            around = {side: self.top.get((x + dx, z + dz)) for side, (dx, dz) in OUT_OF.items()}
            present = {s: v for s, v in around.items() if v is not None}
            low = min(list(present.values()) + [h - .5])
            base = int(low // 1)
            stuff = rim if (x, z) in self.rim else tiles
            cap = int(h // 1) if h % 1 else int(h) - 1
            for y in range(min(base - 1, cap - 1), cap):
                if infill and cap - y > 3 and (x, z) in self.rim:
                    paint(p, x, y, z, infill)                # un pignon qui sort d'un autre toit
                else:
                    p.set(x, y, z, stuff(x, y, z)[0] if (x, z) in self.rim or y >= base else body)
            block = stuff(x, cap, z)
            if h % 1:
                p.set(x, cap, z, block[1] + "_slab[type=bottom]")
                continue
            side = max(present, key=lambda s: present[s]) if present else "east"
            opposite = around.get(OPPOSITE[side])
            if present and present[side] > h and (opposite is None or opposite < h):
                p.set(x, cap, z, f"{block[1]}_stairs[facing={side}]")
            elif opposite is None and present and present[side] >= h and (x, z) not in self.rim:
                p.set(x, cap, z, f"{block[1]}_stairs[facing={side}]")
            else:
                p.set(x, cap, z, block[0])

    def close(self, p, cells, y, wall):
        """Monte un mur jusque sous les tuiles : les pignons."""
        for x, z in cells:
            h = self.at(x, z)
            if h is not None:
                for level in range(y, int(h) + 1):
                    soft(p, x, level, z, wall)


# ---------------------------------------------------------------------- les façades

class Face:
    """Un mur vu de face : « u » le long du mur, « d » vers le dehors, à partir de son enduit."""

    def __init__(self, p, side, line):
        self.p, self.side, self.line = p, side, line
        self.inward = OPPOSITE[side]
        self.right = {"east": "south", "west": "south", "north": "east", "south": "east"}[side]  # u croissant
        self.axis = "z" if side in ("east", "west") else "x"

    def spot(self, u, d):
        dx, dz = OUT_OF[self.side]
        return (self.line + d * dx, u) if dx else (u, self.line + d * dz)

    def put(self, u, y, d, block, gently=False):
        x, z = self.spot(u, d)
        sx, sy, sz = self.p.size
        if 0 <= x < sx and 0 <= y < sy and 0 <= z < sz:
            (soft if gently else paint)(self.p, x, y, z, block)

    def wall(self, a, b, y1, y2, block, d=0):
        for u in range(a, b + 1):
            for y in range(y1, y2 + 1):
                self.put(u, y, d, block)

    def post(self, u, y1, y2, block, d=1):
        for y in range(y1, y2 + 1):
            self.put(u, y, d, block)

    def beam(self, a, b, y, wood, d=1):
        for u in range(a, b + 1):
            self.put(u, y, d, f"{wood}[axis={self.axis}]")

    def bracket(self, u, y, wood, d=1):
        """Une console sous un encorbellement."""
        self.put(u, y, d, f"{wood}_stairs[facing={self.inward},half=top]")

    def braces(self, a, b, y, wood, d=1):
        """Deux écharpes dans les coins hauts d'une travée."""
        left = OPPOSITE[self.right]
        self.put(a, y, d, f"{wood}_stairs[facing={left},half=top]", True)
        self.put(b, y, d, f"{wood}_stairs[facing={self.right},half=top]", True)

    def window(self, a, b, y1, y2, glass, shutter=None, sill=None, bloom=None, hood=None):
        """Une fenêtre en retrait, ses volets, son appui, sa jardinière, son auvent."""
        for u in range(a, b + 1):
            for y in range(y1, y2 + 1):
                self.put(u, y, 0, glass)
                self.put(u, y, 1, "air")
            if sill:
                self.put(u, y1 - 1, 1, f"{sill}_stairs[facing={self.inward},half=top]" if not bloom else bloom)
                if bloom:
                    self.put(u, y1 - 1, 2, f"{sill}_trapdoor[facing={self.side},open=true,half=bottom]")
            if hood:
                self.put(u, y2 + 1, 1, f"{hood}_stairs[facing={self.inward},half=bottom]")
        if shutter:
            for u in (a - 1, b + 1):
                for y in range(y1, y2 + 1):
                    self.put(u, y, 1, f"{shutter}_trapdoor[facing={self.side},open=true,half=bottom]")

    def bay(self, a, b, y1, y2, glass, wood):
        """Un oriel : une fenêtre en saillie sur ses consoles, sous un petit toit."""
        for u in range(a, b + 1):
            corner = u in (a, b)
            for y in range(y1, y2 + 1):
                self.put(u, y, 0, "air")
                self.put(u, y, 1, f"stripped_{wood}_log[axis=y]" if corner else "air")
                self.put(u, y, 2, "air" if corner else glass)
            self.put(u, y1 - 1, 1, f"{wood}_planks")
            self.put(u, y1 - 1, 2, f"{wood}_stairs[facing={self.inward},half=top]")
            self.put(u, y1 - 2, 1, f"{wood}_stairs[facing={self.inward},half=top]")
            if not corner:
                self.put(u, y2, 2, f"{wood}_stairs[facing={self.inward},half=top]")
            self.put(u, y2 + 1, 1, f"{wood}_planks")
            self.put(u, y2 + 1, 2, f"{wood}_slab[type=bottom]")


# ---------------------------------------------------------------------- le terrain

def leaf(kind):
    return f"{kind}_leaves[persistent=true]"


def ivy(p, face, a, b, y1, y2, d=1, salt=0, kind="oak", share=.5):
    """Du lierre qui tombe d'un bord, plus épais en haut."""
    for u in range(a, b + 1):
        drop = int((y2 - y1) * grain(u, 7, y2, salt))
        for y in range(y2 - drop, y2 + 1):
            if cloud(u, y, 3, 2, salt) < share + .3 * (y - y1) / max(1, y2 - y1):
                face.put(u, y, d, leaf(kind), True)


def palm(p, x, y, z, tall, lean, salt=0):
    """Un palmier penché : un tronc courbe, et huit palmes qui montent puis retombent."""
    dx, dz = lean
    last = None
    for i in range(tall):
        at = round(x + dx * (i / tall) ** 1.8), round(z + dz * (i / tall) ** 1.8)
        if last and at != last:
            soft(p, at[0], y + i - 1, at[1], "jungle_log[axis=y]")
        soft(p, at[0], y + i, at[1], "jungle_log[axis=y]")
        last = at
    cx, cz = last
    cy = y + tall
    soft(p, cx, cy, cz, leaf("jungle"))
    for n in range(8):
        angle = 2 * math.pi * (n + .5 * grain(n, 1, 1, salt)) / 8
        reach, high = 5 + n % 2, 1 + (n + salt) % 2
        before = cx, cz
        for r in range(1, reach + 1):
            h = cy + (min(r, high) if r < reach - 2 else high - (0, 1, 3)[r - reach + 2])
            a, b = round(cx + r * math.cos(angle)), round(cz + r * math.sin(angle))
            soft(p, a, h, b, leaf("jungle"))
            if abs(before[0] - a) + abs(before[1] - b) == 2:
                soft(p, a, h, before[1], leaf("jungle"))
            if r == reach:
                soft(p, a, h + 1, b, leaf("jungle"))
            before = a, b
    for a, b in ((1, 0), (0, 1), (-1, 0)):
        soft(p, cx + a, cy - 1, cz + b, "cocoa[age=2,facing=%s]" % {(1, 0): "west", (0, 1): "north", (-1, 0): "east"}[a, b])


def crag(p, cx, cz, rx, rz, tall, stuff, salt=0):
    """Un rocher : une bosse déchiquetée, plus haute au milieu."""
    sx, sy, sz = p.size
    for x in range(max(0, int(cx - rx - 1)), min(sx, int(cx + rx + 2))):
        for z in range(max(0, int(cz - rz - 1)), min(sz, int(cz + rz + 2))):
            r = math.hypot((x - cx) / rx, (z - cz) / rz)
            h = tall * (1 - r ** 2.4) + 2.4 * (cloud(x, salt, z, 3, salt) - .5)
            for y in range(0, int(h) + 1):
                if r < 1.05:
                    soft(p, x, y, z, stuff)


def yard(p, wide, stuff, salt=0):
    """Le sol foulé autour des murs, et l'herbe qui pousse au pied."""
    sx, _, sz = p.size
    solid = {(x, z) for x in range(sx) for z in range(sz) if has(p, x, 0, z)}
    for x in range(sx):
        for z in range(sz):
            if (x, z) in solid:
                continue
            near = min((max(abs(a), abs(b)) for a in range(-wide, wide + 1) for b in range(-wide, wide + 1)
                        if (x + a, z + b) in solid), default=99)
            if near < 99 and cloud(x, 0, z, 3, salt) > .22 + .16 * near:
                p.set(x, 0, z, stuff(x, 0, z))
            elif near < 99 and not has(p, x, 1, z) and grain(x, 1, z, salt) > .62:
                p.set(x, 0, z, "grass_block")
                p.set(x, 1, z, ("grass", "fern", "grass", leaf("azalea"), "poppy")[int(grain(x, 2, z, salt) * 5)])
