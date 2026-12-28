"""Composer un bâtiment de plusieurs corps : chacun a son plan, ses étages, son toit, et ils se mêlent."""
import math

from .maitre import *


class Style:
    """De quoi une ville est faite."""

    def __init__(self, stone, infill, tiles, rim, post, beam, bare, brace, glass, shutter, rock, soil, blooms, timber=True,
                 steps="cobblestone", ivy=("oak", "azalea"), rafter="spruce_planks"):
        self.stone, self.infill, self.tiles, self.rim = stone, infill, tiles, rim
        self.post, self.beam, self.bare, self.brace = post, beam, bare, brace
        self.glass, self.shutter, self.rock, self.soil, self.blooms = glass, shutter, rock, soil, blooms
        self.timber, self.steps, self.ivy, self.rafter = timber, steps, ivy, rafter


class Mass:
    """
    Un corps de bâtiment.

    base    : le haut du rez-de-chaussée de pierre
    storeys : la hauteur de chaque étage de bois ; chacun avance de « jetty » cases sur le précédent
    roof    : "x" ou "z" pour un faîte dans ce sens, "spire" pour une flèche, None pour rien
    dormers : (côté, place) de chaque lucarne
    """

    def __init__(self, x1, x2, z1, z2, base=4, storeys=(4,), jetty=1, roof="z", over=1, steep=1.5, flare=3, sag=1, kick=1,
                 dormers=(), stone=0, ends=(True, True), salt=0, spike=True, windows=True, ground=True):
        self.plan = x1, x2, z1, z2
        self.base, self.storeys, self.jetty, self.roof, self.over = base, storeys, jetty, roof, over
        self.steep, self.flare, self.sag, self.kick, self.dormers = steep, flare, sag, kick, dormers
        self.stone, self.ends, self.salt, self.spike, self.windows, self.ground = stone, ends, salt, spike, windows, ground
        # (plan de l'étage, première et dernière couche)
        self.levels = [(self.plan, 0, base)]
        y, grown = base + 2, 0
        for n, high in enumerate(storeys):
            grown += jetty if n >= stone else 0
            self.levels.append(((x1 - grown, x2 + grown, z1 - grown, z2 + grown), y, y + high - 1))
            y += high + 1
        self.top = y - 1          # la sablière

    @property
    def crown(self):
        return self.levels[-1][0]


SIDES = ("west", "east", "north", "south")


def faces(p, plan):
    x1, x2, z1, z2 = plan
    return ((Face(p, "west", x1), z1, z2), (Face(p, "east", x2), z1, z2),
            (Face(p, "north", z1), x1, x2), (Face(p, "south", z2), x1, x2))


def spread(a, b, every):
    """Des poteaux à intervalles presque égaux, un à chaque bout."""
    n = max(1, round((b - a) / every))
    return [a + round((b - a) * i / n) for i in range(n + 1)]


def rubble(face, a, b, top, s, windows=True, salt=0):
    """Un rez-de-chaussée de moellons : contreforts, pied taluté, petites baies profondes sous linteau."""
    face.wall(a, b, 0, top, s.stone)
    posts = spread(a, b, 4)
    for u in range(a, b + 1):
        if u in posts:
            face.wall(u, u, 0, top - 2, s.stone, 1)
            face.put(u, top - 1, 1, f"{s.steps}_stairs[facing={face.inward},half=bottom]")
        else:
            face.put(u, 0, 1, s.stone, True)
            if grain(u, 1, face.line, salt) > .45:
                face.put(u, 1, 1, f"mossy_{s.steps}_stairs[facing={face.inward},half=bottom]" if s.steps == "cobblestone"
                         else f"{s.steps}_stairs[facing={face.inward},half=bottom]", True)
    if windows:
        for n, (u, v) in enumerate(zip(posts, posts[1:])):
            if v - u >= 3 and (n + salt) % 3 != 2:
                middle = (u + v) // 2
                face.put(middle, 2, 0, s.glass), face.put(middle, 3, 0, s.glass)
                face.put(middle, 1, 1, f"{s.steps}_stairs[facing={face.inward},half=top]")
                face.put(middle, 4, 1, f"{s.steps}_slab[type=top]")


def frame(face, a, b, y1, y2, s, salt=0, windows=True, plain=False):
    """Un étage de bois : l'enduit en retrait, la charpente devant, des fenêtres, des croix, des oriels."""
    face.wall(a, b, y1, y2, s.infill)
    posts = spread(a - 1, b + 1, 5)
    for u in posts:
        face.post(u, y1, y2, f"{s.post}[axis=y]")
    face.beam(a - 1, b + 1, y1 - 1, s.beam)
    face.beam(a - 1, b + 1, y2 + 1, s.beam)
    if not windows:
        return
    bays = list(zip(posts, posts[1:]))
    for n, (left, right) in enumerate(bays):
        gap = right - left - 1
        if gap < 2:
            continue
        face.braces(left + 1, right - 1, y2, s.brace)
        middle = (left + right) // 2
        mood = (n * 2 + salt) % 5
        if mood == 3 and len(bays) > 2:
            for i in range(y2 - y1 + 1):
                face.put(left + 1 + i % gap, y1 + i, 1, f"{s.bare}[axis={face.axis}]", True)
            continue
        if mood == 1 and gap >= 3 and y2 - y1 >= 3 and not plain and y1 > 8:
            face.bay(left + 1, right - 1, y1 + 1, y2 - 1, "yellow_stained_glass_pane", s.brace)
            continue
        last = middle + (gap % 2 == 0)
        face.window(middle, last, y1 + 1, y2 if y2 - y1 < 3 else y2 - 1, s.glass, s.shutter if gap >= 3 else None, s.shutter,
                    leaf(s.blooms) if grain(n, y1, salt, 5) > .5 else None)


def plaster(face, a, b, y1, y2, s, salt=0, windows=True, plain=False):
    """Un étage enduit : angles de pierre, corniche, hautes fenêtres à volets sous chambranle."""
    face.wall(a, b, y1, y2, s.infill)
    for u, step in ((a, 1), (b, -1)):
        for y in range(y1, y2 + 1):
            face.put(u, y, 0, s.stone)
            if (y - y1) % 3 != 2:
                face.put(u + step, y, 0, s.stone)
    for u in range(a - 1, b + 2):
        face.put(u, y1 - 1, 1, "smooth_quartz_slab[type=top]", True)
        face.put(u, y2 + 1, 1, f"smooth_quartz_stairs[facing={face.inward},half=top]", True)
    face.wall(a, b, y1 - 1, y1 - 1, s.stone), face.wall(a, b, y2 + 1, y2 + 1, s.stone)
    if not windows:
        return
    posts = spread(a, b, 4)
    for n, (left, right) in enumerate(zip(posts, posts[1:])):
        if right - left < 3:
            continue
        u, high = (left + right) // 2, min(y2, y1 + 3)
        for y in range(y1 + 1, high):
            face.put(u, y, 0, s.glass)
            for off in (-1, 1):
                face.put(u + off, y, 1, f"{s.shutter}_trapdoor[facing={face.side},open=true,half=bottom]")
        for off in (-1, 0, 1):
            face.put(u + off, high, 1, "smooth_quartz_slab[type=bottom]")
        face.put(u, high, 0, "chiseled_quartz_block")
        if grain(n, y1, salt, 5) > .45:
            face.put(u, y1, 1, leaf(s.blooms)), face.put(u, y1, 2, f"{s.brace}_trapdoor[facing={face.side},open=true,half=bottom]")
        else:
            face.put(u, y1, 1, f"smooth_quartz_stairs[facing={face.inward},half=top]")


def floor(p, plan, y, s):
    x1, x2, z1, z2 = plan
    p.fill(x1, y, z1, x2, y, z2, lambda x, _, z: s.rafter if (x * 3 + z // 4) % 7 else f"{s.brace}_planks")


def raise_mass(p, m, s):
    """Les murs d'un corps, ses planchers, ses consoles, puis le vide à l'intérieur."""
    storey = frame if s.timber else plaster
    before = None
    for n, (plan, y1, y2) in enumerate(m.levels):
        x1, x2, z1, z2 = plan
        floor(p, plan, 0 if n == 0 else y1 - 1, s)
        for k, (face, a, b) in enumerate(faces(p, plan)):
            if n <= m.stone:
                if n == 0 and not m.ground:
                    continue
                if n == 0:
                    rubble(face, a, b, y2, s, m.windows, m.salt + k)
                    face.wall(a, b, y2 + 1, y2 + 1, s.stone)
                else:
                    face.wall(a, b, y1 - 1, y2 + 1, s.stone)
                    middle = (a + b) // 2
                    face.put(middle, y1 + 1, 0, s.glass), face.put(middle, y1 + 2, 0, s.glass)
                    face.put(middle, y1, 1, f"{s.steps}_stairs[facing={face.inward},half=top]")
                    face.put(middle, y1 + 3, 1, f"{s.steps}_slab[type=bottom]")
            else:
                storey(face, a, b, y1, y2, s, m.salt + k + n, m.windows)
        if before and plan != before:
            for face, a, b in faces(p, before):
                for u in spread(a, b, 3):
                    for d in range(1, m.jetty + 2):
                        face.bracket(u, y1 - 2, s.brace, d)
                    face.put(u, y1 - 3, 1, f"{s.brace}_stairs[facing={face.inward},half=top]")
        before = plan
    for plan, y1, y2 in m.levels:
        hollow(p, plan, y1, y2)


def hollow(p, plan, y1, y2):
    x1, x2, z1, z2 = plan
    p.fill(x1 + 1, max(1, y1), z1 + 1, x2 - 1, y2, z2 - 1, "air")


def cover(p, masses, s):
    """Les toits d'une même hauteur, posés ensemble."""
    roofs = Roofs()
    for m in masses:
        x1, x2, z1, z2 = m.crown
        o = m.over + 1
        shape = bell(m.steep, m.flare)
        eave = m.top + 2 - shape(o)
        if m.roof == "spire":
            half = (min(x2 - x1, z2 - z1) + 2 * o) / 2
            rise = lambda d, half=half: shape(d) if d <= o else shape(o) + (d - o) * (1.3 + 1.5 * ((d - o) / max(1, half - o)) ** 2)
            roofs.spire(x1 - o, x2 + o, z1 - o, z2 + o, eave, rise)
        elif m.roof:
            e = (o + 1, o + 1)
            back, front = (e[0] if m.ends[0] else 0), (e[1] if m.ends[1] else 0)
            if m.roof == "z":
                roofs.gable(x1 - o, x2 + o, z1 - back, z2 + front, eave, "z", shape, m.sag, m.kick, m.ends)
            else:
                roofs.gable(x1 - back, x2 + front, z1 - o, z2 + o, eave, "x", shape, m.sag, m.kick, m.ends)
    roofs.lay(p, s.tiles, s.rafter, s.rim, s.infill)
    for m in masses:
        gables(p, m, roofs, s)
        for side, u in m.dormers:
            line = dict(zip(SIDES, (m.crown[0], m.crown[1], m.crown[2], m.crown[3])))[side]
            dormer(p, Face(p, side, line), u, m.top, roofs, s)
    return roofs


def dormer(p, face, u, top, roofs, s):
    """Une lucarne : son pignon à fleur du mur, sa fenêtre fleurie, son petit toit qui se perd dans le grand."""
    foot = math.ceil(roofs.at(*face.spot(u, 0)))
    y = foot + 3                                              # le haut de ses murs
    last = -99
    for d in range(1, -14, -1):
        now = roofs.at(*face.spot(u, d)) or 0
        if now > y + 3 or now < last:
            break                                             # le grand toit a pris le dessus, ou redescend
        last = now
        for off, up in ((-2, 0), (2, 0), (-1, 1), (1, 1), (0, 2)):
            x, z = face.spot(u + off, d)
            under = roofs.at(x, z)
            if under is not None and under > y + up + 1:
                continue
            rim = d >= 0
            block = (s.rim if rim else s.tiles)(x, y + up, z)
            if off:
                p.set(x, y + up, z, f"{block[1]}_stairs[facing={face.right if off < 0 else OPPOSITE[face.right]}]")
            else:
                p.set(x, y + up, z, block[0]), p.set(x, y + up + 1, z, block[1] + "_slab[type=bottom]")
            if d < 1 and abs(off) < 2:
                for level in range(math.ceil(under) if under is not None else y, y + up):
                    paint(p, x, level, z, s.infill)
    for y1 in range(foot, y):
        for off in (-1, 1):
            face.put(u + off, y1, 0, f"{s.bare}[axis=y]" if s.timber else s.stone)
        face.put(u, y1, 0, s.glass)
    face.put(u, y, 0, f"{s.bare}[axis={face.axis}]"), face.put(u, y + 1, 0, s.infill)
    face.put(u, foot, 0, s.infill), face.put(u, foot, 1, leaf(s.blooms))


def gables(p, m, roofs, s):
    """Monte les murs jusque sous les tuiles, et charpente les pignons."""
    for face, a, b in faces(p, m.crown):
        heights = {}
        for u in range(a, b + 1):
            h = roofs.at(*face.spot(u, 0))
            if h is None:
                continue
            heights[u] = math.ceil(h) - 1
            for y in range(m.top + 1, heights[u]):
                face.put(u, y, 0, s.infill, True)
        along = m.roof == face.axis
        if along or m.roof not in ("x", "z") or not heights:
            continue
        middle = (a + b) // 2
        tall = heights.get(middle, 0)
        if roofs.at(*face.spot(middle, 1)) is None or roofs.at(*face.spot(middle, 1)) > tall + 3:
            continue
        for u in range(a, b + 1):
            top = heights.get(u, 0)
            for y in range(m.top + 1, top - 1):
                if s.timber and ((u - middle) % 4 == 0 or y == m.top + 6):
                    face.put(u, y, 1, f"{s.bare}[axis={face.axis if y == m.top + 6 else 'y'}]", True)
        if tall - m.top > 6:
            for u in (middle - 1, middle, middle + 1):
                for y in range(m.top + 2, m.top + 5):
                    face.put(u, y, 1, "air")
            face.window(middle - 1, middle + 1, m.top + 3, m.top + 4, s.glass, s.shutter, s.shutter)
        elif tall - m.top > 4:
            face.put(middle, m.top + 2, 1, "air"), face.put(middle, m.top + 3, 1, "air")
            face.put(middle, m.top + 3, 0, s.glass)
    if m.spike and m.roof:
        x1, x2, z1, z2 = m.crown
        cx, cz, o = (x1 + x2) // 2, (z1 + z2) // 2, m.over + 2
        spots = [(cx, cz)] if m.roof == "spire" else [(cx, z1 - o), (cx, z2 + o)] if m.roof == "z" else [(x1 - o, cz), (x2 + o, cz)]
        for n, (x, z) in enumerate(spots):
            if m.roof != "spire" and not m.ends[n]:
                continue
            h = roofs.at(x, z)
            if h is not None:
                y = math.ceil(h)
                p.set(x, y, z, "dark_oak_fence"), p.set(x, y + 1, z, "lightning_rod[facing=up]")


def build(p, masses, s):
    """Du corps le plus bas au plus haut : les hauts percent les toits des bas."""
    tops = sorted({m.top for m in masses})
    for top in tops:
        group = [m for m in masses if m.top == top]
        for m in group:
            raise_mass(p, m, s)
        for m in group:                      # les murs mitoyens du même niveau s'effacent
            for plan, y1, y2 in m.levels:
                hollow(p, plan, y1, y2)
        cover(p, group, s)
    for m in masses:
        if m.ground:
            hollow(p, m.levels[0][0], 0, m.base)


def door(p, side, line, u, s, base=4, steps=1):
    """Une porte au fond d'un porche de pierre, deux lanternes, un perron."""
    face = Face(p, side, line)
    p.gate = face.spot(u, steps + 2)
    for v in range(u - 1, u + 2):
        for y in range(1, 5):
            for d in (1, 2, 3):
                face.put(v, y, d, "air")
        face.wall(v, v, 1, 3, f"{s.brace}_planks")
        for d in range(1, steps + 1):
            face.put(v, 0, d, s.stone)
        face.put(v, 0, steps + 1, f"{s.steps}_stairs[facing={face.inward}]")
        face.put(v, 4, 1, s.stone), face.put(v, 4, 0, s.stone)
    for v in (u - 2, u + 2):
        face.wall(v, v, 0, 4, s.stone, 1), face.wall(v, v, 0, 4, s.stone)
        face.put(v, 1, 2, f"{s.steps}_stairs[facing={face.inward}]")
        face.put(v, 4, 2, f"{s.steps}_stairs[facing={face.inward},half=top]")
        x, z = face.spot(v, 2)
        p.set(x, 3, z, "lantern[hanging=true]")
    left = OPPOSITE[face.right]
    face.put(u - 1, 3, 1, f"{s.steps}_stairs[facing={left},half=top]"), face.put(u + 1, 3, 1, f"{s.steps}_stairs[facing={face.right},half=top]")
    x, z = face.spot(u, 0)
    p.door(x, 1, z, s.brace, face.inward)


def shed(p, face, a, b, y, deep, s, posts=True, wood=("spruce", "dark_oak"), rail=True, base=0):
    """Un appentis : un toit de planches qui descend du mur sur ses poteaux."""
    for u in range(a, b + 1):
        for d in range(1, deep + 2):
            h = y + .5 - (d - 1) * .5
            tone = wood[cloud(u, d, y, 2, 3) > .55]
            if d <= deep:
                for up in range(base + 1, int(h)):
                    face.put(u, up, d, "air")
                face.put(u, base, d, s.rafter)
            face.put(u, int(h // 1), d, f"{tone}_slab[type={'top' if h % 1 else 'bottom'}]")
    if posts:
        low = int(y + .5 - (deep - 1) * .5)
        for u in spread(a, b, 4):
            for up in range(base, low):
                face.put(u, up, deep, f"{s.post}[axis=y]")
            face.put(u, low - 1, deep - 1, f"{s.brace}_stairs[facing={face.side},half=top]")
        if rail:
            for u in range(a, b + 1):
                if (u - a) % 4 in (0, 1, 3) and grain(u, 3, y) > .15:
                    face.put(u, base + 1, deep, f"{s.brace}_fence", True)


def chimney_stack(p, x, z, top, s, wide=1, foot=6):
    """Une souche de pierre qui s'amincit, sa couronne, son feu."""
    for y in range(0, top + 1):
        r = wide + (y < foot)
        for a in range(-r, r + 1):
            for b in range(-r, r + 1):
                paint(p, x + a, y, z + b, s.stone)
    for a in range(-wide - 1, wide + 2):
        for b in range(-wide - 1, wide + 2):
            if max(abs(a), abs(b)) == wide + 1:
                face = "east" if a == -wide - 1 else "west" if a == wide + 1 else "south" if b < 0 else "north"
                p.set(x + a, top - 1, z + b, f"{s.steps}_stairs[facing={face},half=top]")
    p.set(x, top + 1, z, "campfire[lit=true,facing=south]")
    for a in range(-wide, wide + 1):
        for b in range(-wide, wide + 1):
            if a or b:
                p.set(x + a, top + 1, z + b, f"{s.steps}_wall" if a and b else f"{s.steps}_slab[type=bottom]")


def clutter(p, spots, s, salt=0):
    """Futs, ballots et caisses, empilés contre un mur."""
    kinds = ("barrel[facing=up]", "barrel[facing=east]", "barrel[facing=south]", "spruce_planks", "hay_block[axis=x]", "composter")
    for x, z, high in spots:
        for y in range(1, high + 1):
            soft(p, x, y, z, kinds[int(grain(x, y, z, salt) * len(kinds))])


def glow(p, m, every=6):
    """Une lanterne par étage et par travée, pour que les fenêtres vivent la nuit."""
    for plan, y1, y2 in m.levels:
        x1, x2, z1, z2 = plan
        for x in range(x1 + 3, x2 - 1, every):
            for z in range(z1 + 3, z2 - 1, every):
                if has(p, x, y2 + 1, z):
                    soft(p, x, y2, z, "lantern[hanging=true]")


def bunk(p, x, z, colour, role=None):
    """De quoi vivre au rez-de-chaussée, et quelqu'un."""
    p.bed(x, 1, z, colour, "west")
    soft(p, x - 1, 1, z + 1, "crafting_table")
    if role:
        p.dweller(x + 2, 1, z, role)


def turret(p, cx, cz, r, top, s, high=9, windows=(6, 12, 18), foot=0):
    """Une tour ronde : un fût qui s'évase sous la sablière, un cône d'ardoise."""
    for y in range(foot, top + 1):
        flare = .6 if y >= top - 1 else 0
        for x, z in (ring(cx, cz, r + flare) if foot < y < top else disc(cx, cz, r + flare)):
            paint(p, x, y, z, s.stone)
        if foot < y < top:
            for x, z in disc(cx, cz, r - 1):
                p.set(x, y, z, "air")
    for i in range(high):
        t = i / (high - 1)
        for x, z in disc(cx, cz, (r + 1.6) * (1 - t) ** 1.25):
            y = top + 1 + i
            paint(p, x, y, z, lambda a, b, c: s.tiles(a, b, c)[0])
    p.set(cx, top + 1 + high, cz, "dark_oak_fence"), p.set(cx, top + 2 + high, cz, "lightning_rod[facing=up]")
    out = int(r + .5)
    for n, y in enumerate(windows):
        if y < top - 2:
            for dx, dz in ((out, 0), (-out, 0), (0, out), (0, -out)):
                if p.cells.get((cx + dx, y, cz + dz)) and not has(p, cx + dx + (dx > 0) - (dx < 0), y, cz + dz + (dz > 0) - (dz < 0)):
                    p.set(cx + dx, y, cz + dz, s.glass), p.set(cx + dx, y + 1, cz + dz, s.glass)


def stairs_up(p, face, u, y, s, sign=1, wide=2):
    """Un escalier de pierre qui longe le mur et finit sur un palier, à la hauteur « y »."""
    for i in range(y):
        for d in range(1, wide + 1):
            at = u - sign * (y - 1 - i)
            for low in range(0, i):
                face.put(at, low, d, s.stone)
            for up in range(i + 1, i + 4):
                face.put(at, up, d, "air")
            face.put(at, i, d, f"{s.steps}_stairs[facing={face.right if sign > 0 else OPPOSITE[face.right]}]")
        face.put(at, i + 1, wide + 1, f"{s.brace}_fence")
        face.put(at, i, wide + 1, s.stone)
    for off in range(1, 4):
        for d in range(1, wide + 1):
            for low in range(0, y):
                face.put(u + sign * off, low, d, s.stone if low == y - 1 or off == 3 else "air")
            for up in range(y, y + 3):
                face.put(u + sign * off, up, d, "air")
        face.put(u + sign * off, y - 1, wide + 1, s.stone), face.put(u + sign * off, y, wide + 1, f"{s.brace}_fence")
    for d in range(1, wide + 1):
        face.put(u + sign * 4, y, d, f"{s.brace}_fence"), face.put(u + sign * 4, y - 1, d, s.stone)
    x, z = face.spot(u + sign * 2, 0)
    p.door(x, y, z, s.brace, face.inward)


def balcony(p, face, a, b, y, s, deep=2, roofed=True, tiles=None):
    """Un balcon de bois couvert, sur ses consoles."""
    for u in range(a, b + 1):
        for d in range(1, deep + 1):
            face.put(u, y, d, f"{s.brace}_planks")
            for up in (1, 2, 3):
                face.put(u, y + up, d, "air")
        face.put(u, y + 1, deep, f"{s.brace}_fence")
        if roofed:
            for d in range(1, deep + 2):
                x, z = face.spot(u, d)
                name = (tiles or s.tiles)(x, y + 4, z)[1]
                face.put(u, y + 4, d, f"{name}_slab[type={'top' if d < deep else 'bottom'}]")
    for u in (a, b):
        for d in range(1, deep):
            face.put(u, y + 1, d, f"{s.brace}_fence")
    for u in spread(a, b, 3):
        for d in range(1, deep + 1):
            face.put(u, y - 1, d, f"{s.brace}_stairs[facing={face.inward},half=top]")
        if roofed:
            face.wall(u, u, y + 1, y + 3, f"{s.brace}_fence", deep)
        face.put(u, y - 2, 1, f"{s.brace}_stairs[facing={face.inward},half=top]")


def stamp(p, q, dx, dy, dz, air=False):
    """Reporte un dessin dans un autre, déplacé."""
    for (x, y, z), cell in sorted(q.cells.items()):
        if (air or cell[0] != "minecraft:air") and p.holds(x + dx, y + dy, z + dz):
            p.cells[x + dx, y + dy, z + dz] = cell
            if (x, y, z) in q.data:
                p.data[x + dx, y + dy, z + dz] = q.data[x, y, z]


# ---------------------------------------------------------------------- la rue, commune aux deux ports

def stall(s, colour, goods, role, salt=0):
    """Un étal : une cahute de travers, une voile rapiécée pour auvent, la pêche du jour."""
    p = Draft()
    p.fill(-3, 0, -4, 3, 0, 4, s.rafter)
    cloth = blend(("white_wool", 5), ("light_gray_wool", 1), (colour + "_wool", 5), salt=8 + salt)
    for z in (-4, 0, 4):
        high = 6 + (z == 4 * (-1) ** salt)
        pillar(p, -3, 0, high, z, f"{s.post}[axis=y]"), pillar(p, 3, 0, 4, z, f"{s.bare}[axis=y]")
        p.set(2, 4, z, f"{s.brace}_stairs[facing=east,half=top]"), p.set(-2, 5, z, f"{s.brace}_stairs[facing=west,half=top]")
    for z in range(-5, 6):                                    # la voile, creusée entre les perches
        dip = 0 if z % 4 == 0 else 1
        for x in range(-4, 6):
            h = 7.4 - .42 * (x + 4) - .5 * dip - (.5 if x == 5 else 0) + .8 * (z * (-1) ** salt < -2)
            stripe = colour + "_wool" if (z // 2) % 2 else cloth
            paint(p, x, round(h), z, stripe)
    if salt:
        for z in range(-4, 5):
            for y in range(1, 4):
                soft(p, -3, y, z, s.infill)
    for z in range(-3, 4):
        if z == 1:
            continue
        p.set(2, 1, z, f"{s.brace}_planks" if z % 2 else "barrel[facing=up]"), p.set(3, 1, z, f"{s.brace}_stairs[facing=west,half=top]")
        p.set(2, 2, z, goods[(z + 3) % len(goods)]) if z % 3 else p.set(3, 2, z, f"{s.brace}_trapdoor[facing=east,half=bottom,open=false]")
    for x, z, high in ((-2, -3, 3), (-1, -3, 1), (-2, 3, 2), (4, -4, 2), (5, -4, 1), (4, 5, 1)):
        for y in range(1, high + 1):
            soft(p, x, y, z, ("barrel[facing=up]", "spruce_planks", "barrel[facing=east]", "composter")[int(4 * grain(x, y, z, salt))])
    p.set(3, 3, -4, f"{s.bare}[axis=y]"), p.set(4, 3, 4, "lantern[hanging=true]"), p.set(4, 4, 4, f"{s.brace}_fence")
    p.dweller(0, 1, 0, role) if role else None
    p.gate = 4, 1
    yard(p, 1, s.soil, salt)
    return p.finish(s.soil)


def well(s):
    """Le puits : une margelle sur ses degrés, quatre poteaux tors, un chapeau pointu, le seau au bout de sa chaîne."""
    p = Draft()
    for y, r in ((0, 5.2), (1, 3.9)):
        for x, z in disc(0, 0, r):
            paint(p, x, y, z, s.stone)
    for x, z in ring(0, 0, 5.2):
        if grain(x, 0, z) > .4:
            side = "west" if x > abs(z) else "east" if -x > abs(z) else "north" if z > 0 else "south"
            p.set(x, 1, z, f"{s.steps}_stairs[facing={side}]")
    for x, z in ring(0, 0, 2.3):
        paint(p, x, 2, z, s.stone), p.set(x, 3, z, f"{s.steps}_slab[type=bottom]")
    for x, z in disc(0, 0, 1.2):
        p.set(x, 1, z, s.stone(x, 1, z)), p.set(x, 2, z, "water")
    for x in (-3, 3):
        for z in (-3, 3):
            pillar(p, x, 1, 7, z, f"{s.post}[axis=y]")
            soft(p, x - (x > 0) + (x < 0), 7, z, f"{s.brace}_stairs[facing={'east' if x > 0 else 'west'},half=top]")
            soft(p, x, 7, z - (z > 0) + (z < 0), f"{s.brace}_stairs[facing={'south' if z > 0 else 'north'},half=top]")
    roofs = Roofs()
    roofs.spire(-5, 5, -5, 5, 8, lambda d: (0, .5, 1.5, 3, 5, 8)[int(d)])
    roofs.lay(p, s.tiles, s.rafter, s.rim)
    p.set(0, 16, 0, "lightning_rod[facing=up]")
    for z in (-3, 3):
        p.set(0, 7, z, f"{s.bare}[axis=y]")
    p.fill(0, 6, -3, 0, 6, 3, f"{s.bare}[axis=z]")            # le treuil
    p.set(0, 5, 0, "chain[axis=y]"), p.set(0, 4, 0, "cauldron")
    p.set(-3, 6, 0, "bell[attachment=ceiling,facing=east]"), p.fill(-3, 7, 0, 3, 7, 0, f"{s.bare}[axis=x]")
    lantern(p, 3, 6, 0)
    clutter(p, [(5, 3, 1), (4, 4, 2)], s, 3)
    p.gate = 6, 0
    yard(p, 2, s.soil, 31)
    return p.finish(s.soil)


def gallows(s):
    """Le gibet, sur son rocher, à l'entrée du port : « Pirates, vous êtes prévenus. »"""
    p = Draft()
    crag(p, -1, 0, 6.5, 7.5, 3.2, s.rock, 14)
    for x in range(-3, 4):
        for z in range(-4, 5):
            for y in range(4, 12):
                p.set(x, y, z, "air")
            p.set(x, 4, z, s.rafter if grain(x, 4, z) > .08 else "dark_oak_slab[type=bottom]")
    for x in (-3, 0, 3):
        for z in (-4, 4):
            for y in range(0, 4):
                soft(p, x, y, z, f"{s.post}[axis=y]")
    for x, z, _ in edge(-3, 3, -4, 4):
        soft(p, x, 3, z, f"{s.beam}[axis={'z' if abs(x) == 3 else 'x'}]")
        if x < 3:
            p.set(x, 5, z, "dark_oak_fence") if grain(x, 5, z) > .2 else None
    for i in range(5):
        for z in (0, 1):
            p.set(4 + i, 4 - i, z, "dark_oak_stairs[facing=west]")
            for y in range(0, 4 - i):
                p.set(4 + i, y, z, s.rock(4 + i, y, z))
            for y in range(5 - i, 8 - i):
                p.set(4 + i, y, z, "air")
    for z in (-4, 4):
        for y in range(4, 14):
            p.set(-1, y, z, "stripped_dark_oak_log[axis=y]")
        p.set(-2, 5, z, "dark_oak_stairs[facing=east]")
        inner = 1 if z < 0 else -1
        p.set(-1, 13, z + inner, f"dark_oak_stairs[facing={'north' if z < 0 else 'south'},half=top]")
        p.set(-1, 12, z + inner, "dark_oak_fence")
    for z in range(-7, 8):
        p.set(-1, 14 + (abs(z) == 7), z, "stripped_dark_oak_log[axis=z]")
    p.set(-1, 15, 0, "black_wool"), p.set(-1, 16, 0, "skeleton_skull[rotation=4]")
    for z, low in ((-2, 11), (0, 9), (2, 10)):
        for y in range(low, 14):
            p.set(-1, y, z, "chain[axis=y]")
    p.set(-1, 9, 0, "dark_oak_slab[type=top]"), p.set(-1, 6, 0, "dark_oak_slab[type=top]")
    for y in (7, 8):
        for x, z in ((-2, 0), (0, 0), (-1, -1), (-1, 1)):
            p.set(x, y, z, "iron_bars")
    p.set(-1, 7, 0, "skeleton_skull[rotation=4]")
    for z in (-7, 7):
        for y in range(11, 14):
            p.set(-1, y, z, "chain[axis=y]")
        p.set(-1, 10, z, "lantern[hanging=true]")
    for x, z, y in ((3, -4, 5), (3, 4, 5)):
        p.set(x, y, z, "dark_oak_fence"), p.set(x, y + 1, z, "skeleton_skull[rotation=6]")
    p.gate = 9, 0
    yard(p, 2, s.soil, 32)
    return p.finish(s.soil)
