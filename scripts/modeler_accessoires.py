#!/usr/bin/env python3
"""Sculpte et peint les accessoires de pirate, portés et en objet. Tout est fait ici, rien ne vient d'un autre mod.

    python3 scripts/modeler_accessoires.py

Mêmes matières, même format et même repère que `modeler_recompenses.py`. Un os porte le nom du membre qu'il suit ;
« traine » n'en suit aucun et reste au sol.
"""
from PIL import Image

from modeler_recompenses import (ASSETS, BLACK, BONE, BRASS, DARK_LEATHER, DARK_RED, LEATHER, RED, Model, cloth, drawn,
                                 leather, lit, metal as shiny, noise, rgb)

STEEL, IRON, WOOD, GLASS = 0xA4A9B2, 0x54565F, 0x8A5E36, 0xFFC65A


def metal(colour):
    """Le métal d'un accessoire garde sa couleur : pas de seconde image à teindre."""
    paint = shiny(colour)
    paint.metal = False
    return paint


def wood(colour):
    colour = rgb(colour)

    def paint(face, x, y, w, h, seed):
        vein = noise(seed, face, x) * .13 if face not in ("top", "bottom") else noise(seed, x, y) * .1
        return lit(colour, vein + noise(seed, face, x, y) * .04 - (.12 if face in ("back", "bottom") else 0))
    return paint


def only(faces, over):
    """Ne peint que ces faces : les autres restent vides."""
    return lambda face, x, y, w, h, seed: over(face, x, y, w, h, seed) if face in faces else None


def ring(over, glass=None):
    """Un cercle : le tour seulement, et un reflet au milieu s'il y a un verre."""
    def paint(face, x, y, w, h, seed):
        inside = 0 < x < w - 1 and 0 < y < h - 1
        return glass if inside else over(face, x, y, w, h, seed)
    return paint


def dotted(base, dot):
    under = cloth(base)

    def paint(face, x, y, w, h, seed):
        return lit(rgb(dot), noise(x, y) * .05) if (x + 2 * (y // 2 % 2)) % 4 == 1 and y % 2 == 0 \
            else under(face, x, y, w, h, seed)
    return paint


def glowing(face, x, y, w, h, seed):
    if face in ("top", "bottom"):
        return rgb(0xE8953A)
    return lit(rgb(GLASS), .5 if 0 < x < w - 1 and y > 0 else -.05)


def cache_oeil():
    m = Model("cache_oeil").bone("head", (0, 24, 0))
    m.box((.6, 26, -4.9), (3, 3, 1), leather(BLACK))
    m.bone("sangle", (0, 28, 0), "head", (0, 0, 9))
    m.box((-4, 28, -4), (8, 1, 8), only(("front", "back", "left", "right"), leather(BLACK)), .56)
    return m


def monocle():
    m = Model("monocle").bone("head", (0, 24, 0))
    for shift in (-1.5, 1.5):  # un cercle fin, l'œil reste visible dedans
        m.box((0, 27 + shift, -5), (4, 1, 1), metal(BRASS), -.3)
        m.box((1.5 + shift, 25.5, -5), (1, 4, 1), metal(BRASS), -.3)
    for n, y in enumerate((23.9, 22.4, 20.9)):
        m.box((3.1 + .25 * n, y, -4.9), (1, 2, 1), metal(0xD8AE58), -.34)
    return m


def foulard():
    red = dotted(RED, 0xE9DCC4)
    m = Model("foulard").bone("head", (0, 24, 0))
    m.box((-4, 29, -4), (8, 3, 8), red, .62)
    m.box((-4, 29, -4), (8, 1, 8), only(("front", "back", "left", "right"), cloth(DARK_RED)), .75)
    m.bone("noeud", (2.5, 29.5, 4.6), "head", (10, 0, 0)).box((1.5, 28.5, 4.4), (2, 2, 2), cloth(RED))
    m.bone("pan_long", (2, 29, 5), "noeud", (16, 0, -14)).box((1, 23, 5), (2, 6, 1), cloth(RED, DARK_RED))
    m.bone("pan_court", (3, 29, 5), "noeud", (22, 0, 20)).box((2.5, 25, 5), (2, 4, 1), cloth(RED, DARK_RED))
    return m


def tricorne():
    brown, brass = leather(0x4A3222), metal(BRASS)
    m = Model("tricorne").bone("head", (0, 24, 0))
    m.box((-4, 29, -4), (8, 5, 8), brown, .62)
    m.box((-4, 30, -4), (8, 1, 8), only(("front", "back", "left", "right"), cloth(DARK_RED)), .8)
    m.box((-6, 29, -6), (12, 1, 12), brown)
    for side, turn in ((-1, 38), (1, -38)):
        x = -9 if side < 0 else -2
        m.bone(f"aile_{'droite' if side < 0 else 'gauche'}", (3 * side, 30, -6), "head", (-14, turn, 0))
        m.box((x, 30, -6), (11, 4, 1), brown).box((x, 34, -6), (11, 1, 1), brass, -.1)
    m.bone("aile_arriere", (0, 30, 6), "head", (14, 0, 0))
    m.box((-7, 30, 5), (14, 4, 1), brown).box((-7, 34, 5), (14, 1, 1), brass, -.1)
    m.bone("cocarde", (4.5, 32, -6), "head", (-10, -38, 0))
    m.box((3.5, 31, -7.2), (3, 3, 1), drawn("kkk kbk kkk", dict(b=BONE, k=RED), cloth(0x8E2B25)), -.1)
    return m


def anneau_d_or():
    m = Model("anneau_d_or").bone("head", (0, 24, 0))
    m.box((4, 26.2, -.5), (1, 1, 1), metal(BRASS), -.1)
    m.bone("anneau", (4.5, 26, 0), "head", (0, 0, 6))
    m.box((4, 22.8, -2), (1, 4, 4), lambda face, *at: ring(metal(0xE8B948))(face, *at)
          if face in ("left", "right") else metal(0xE8B948)(face, *at), -.1)
    return m


def collier_de_dents():
    cord = "c......c .c....c. ..cccc.. ........"

    def string(face, x, y, w, h, seed):
        if face == "front":
            return rgb(0x3B2720) if cord.split()[y][x] == "c" else None
        return rgb(0x3B2720) if y == 0 and face in ("back", "left", "right") else None
    m = Model("collier_de_dents").bone("body", (0, 24, 0))
    m.box((-4, 20, -2), (8, 4, 4), string, .4)
    tooth = cloth(BONE)
    for x, y, tall in ((-3.5, 20.4, 2), (-2.1, 19.2, 2), (-.5, 18, 3), (1.1, 19.2, 2), (2.5, 20.4, 2)):
        m.box((x, y, -3.3), (1, tall, 1), tooth, -.12)
    return m


def epaulette():
    gold = metal(BRASS)
    m = Model("epaulette").bone("rightArm", (-5, 22, 0))
    m.bone("plateau", (-5, 24, 0), "rightArm", (0, 0, 7))
    m.box((-9, 24, -3), (6, 1, 6), lambda face, x, y, w, h, seed: rgb(0x26304F)
          if face == "top" and 0 < x < w - 1 and 0 < y < h - 1 else gold(face, x, y, w, h, seed))
    m.box((-7.5, 24.6, -1), (2, 1, 2), metal(0xE8B948))
    fringe = lambda face, x, y, w, h, seed: lit(rgb(0xD9AE58), -.38 * (x % 2) - .08 * y) if face != "top" else None
    m.box((-9.3, 21, -3), (1, 3, 6), fringe)
    m.box((-9, 22, -3.3), (4, 2, 1), fringe).box((-9, 22, 2.3), (4, 2, 1), fringe)
    return m


def crochet():
    steel = metal(0xC2C7CF)
    m = Model("crochet").bone("leftArm", (5, 22, 0))
    m.box((4, 13, -2), (4, 4, 4), leather(LEATHER, True), .5)
    m.box((4, 16, -2), (4, 1, 4), leather(DARK_LEATHER), .75)
    m.box((4, 12, -2), (4, 1, 4), metal(BRASS), .3)
    # La courbe se lit de face : elle s'ouvre vers le corps.
    m.box((5.5, 10, -.5), (1, 2, 1), steel, .15).box((6.2, 7.6, -.5), (1, 3, 1), steel, .1)
    m.box((4.2, 6.8, -.5), (3, 1, 1), steel, .05)
    m.box((3.4, 7.4, -.5), (1, 2, 1), steel).box((3.4, 9, -.5), (1, 1, 1), steel, -.2)
    return m


def jambe_de_bois():
    m = Model("jambe_de_bois").bone("rightLeg", (-1.9, 12, 0))
    m.box((-3.9, 5, -2), (4, 4, 4), leather(LEATHER, True), .45)
    m.box((-3.9, 8, -2), (4, 1, 4), leather(DARK_LEATHER), .7)
    m.box((-3.9, 4, -2), (4, 1, 4), metal(BRASS), .1)
    m.box((-2.9, 1, -1), (2, 3, 2), wood(WOOD), .2)
    m.box((-2.9, 0, -1), (2, 1, 2), metal(IRON), .35)
    return m


def ceinture(name, colour=DARK_LEATHER):
    m = Model(name).bone("body", (0, 24, 0))
    m.box((-4, 11, -2), (8, 2, 4), leather(colour), .5)
    m.box((-1.5, 10.5, -3.3), (3, 3, 1), ring(metal(BRASS), rgb(0x2A1B14)))
    return m


def pistolets():
    m = ceinture("pistolets")
    stock, steel, brass = wood(0x6E4527), metal(STEEL), metal(BRASS)
    for side in (-1, 1):
        x = 2.6 * side - .5
        m.bone(f"pistolet_{'droit' if side < 0 else 'gauche'}", (2.6 * side, 12, -3), "body", (0, 0, 24 * side))
        m.box((x, 8, -3.9), (1, 4, 1), steel, .1).box((x, 7.6, -3.9), (1, 1, 1), brass, .2)
        m.box((x, 11, -3.9), (1, 3, 1), stock, .25)
        m.box((x - .9 * (side < 0), 13.6, -3.9), (2, 2, 1), stock, .15)
        m.box((x + side, 15, -3.9), (1, 1, 1), brass, .1)
    return m


def lanterne():
    m = ceinture("lanterne", LEATHER)
    iron = metal(0x6E6A62)
    m.bone("anse", (2.5, 11, 3), "body", (6, 0, 0))
    m.box((2, 9, 3.5), (1, 2, 1), iron, -.2)
    m.box((.5, 8, 2.5), (4, 1, 4), iron).box((1, 4, 3), (3, 4, 3), glowing)
    for x in (.6, 3.4):
        for z in (2.6, 5.4):
            m.box((x, 4, z), (1, 4, 1), iron, -.2)
    m.box((.5, 3, 2.5), (4, 1, 4), iron)
    return m


def boulet_au_pied():
    iron = metal(IRON)
    m = Model("boulet_au_pied").bone("rightLeg", (-1.9, 12, 0))
    m.box((-3.9, 1, -2), (4, 2, 4), metal(0x7A7D86), .5).box((-2.4, 1.2, 2.3), (1, 1, 1), metal(0x7A7D86), .2)
    m.bone("traine", (-1.9, 0, 0))
    for n, z in enumerate((3.2, 4.6, 6, 7.4)):
        m.box((-2.4 + .3 * (n % 2), 0, z), (1, 1, 1), metal(0x8A8D96), .1 if n % 2 else -.05)
    m.box((-4.4, 0, 8.6), (5, 5, 5), iron).box((-3.4, 1, 8.6), (3, 3, 5), iron, .6)
    m.box((-2.4, 4.6, 10.6), (1, 1, 1), metal(0x8A8D96), .2)
    return m


# ------------------------------------------------------------------ en objet

INKS = dict(r=0xA8322A, R=0x701C1E, w=0xEFE3CC, W=0xC9B48E, b=0x8A5A34, B=0x55351F, k=0x332D38, K=0x1E1A22,
            g=0xDDA83F, G=0x9A6A24, y=0xFFE08A, s=0xB4BAC4, S=0x757A86, l=0xE6EAF0, o=0xFFB347, O=0xE57F2C, n=0x2F3B63)

ICONS = dict(
    cache_oeil="""
................
................
................
..BB............
....BB..........
......Bkkkkk....
......kkkkkkk...
......kkSkkkkBB.
......kSkkkkk..B
......kkkkkkk...
.......kkkkKB...
........kKK..BB.
...............B
................
................
................""",
    foulard="""
................
................
.....rrrrr......
...rrrwrrrrr....
..rwrrrrrwrrr...
..rrrrwrrrrrr...
.rrrrrrrrrrwrr..
.rwrrrwrrrrrrrr.
.RRRRRRRRRRRRRr.
.RRRRRRRRRRRRRrr
............rRrr
............rr.r
...........rrR..
...........rr...
..........rR....
................""",
    collier_de_dents="""
................
..B..........B..
..B..........B..
.B............B.
.B............B.
.B............B.
.wB..........Bw.
.wwB........Bww.
.W.wB......Bw.W.
...ww.B..B.ww...
...W..wwww..W...
......wwww......
......wWWw......
.......ww.......
.......W........
................""",
    crochet="""
................
....bbbbbb......
....bBbbBb......
....bbbbbb......
....BBBBBB......
....ggyygG......
......sS........
......sS........
......lS........
......sS....l...
......sS....s...
......sS...sS...
......lsS.ssS...
.......lsssS....
........SSS.....
................""",
    jambe_de_bois="""
................
...bbbbbbbb.....
...bBbbbbBb.....
...bbbbbbbb.....
....bBbbBb......
....BBBBBB......
....ggyygG......
.....bbbB.......
.....bWbB.......
.....bbbB.......
.....bbWB.......
......bbB.......
......bbB.......
......sSS.......
......SSS.......
................""",
    boulet_au_pied="""
................
.sss............
s...s...........
s...s...........
.sSSs...........
....S.s.........
.....s.S........
.......s.kkkk...
........kkkkkk..
.......kkskkkkk.
.......kskkkkkk.
.......kkkkkkkK.
.......kkkkkkKK.
........kkkKKK..
.........KKKK...
................""",
    tricorne="""
................
................
.....bbbbbb.....
....bbbbbbbb....
....bbbbbbbb....
g...bbbbbbbb...g
bg..RRRRRRRR..gb
bbg.RRRRRRRR.gbb
Bbbgg.bbbb.ggbbB
.BbbbggwwggbbbB.
..BbbbwrrwbbbB..
...BBbbwwbbBB...
.....BBBBBB.....
................
................
................""",
    monocle="""
................
....gyyg........
..gg....gg......
..g..l...g......
.g..l.....g.....
.y.l......g.....
.y........G.....
.g........G.....
..g......Gg.....
..gg....GG.y....
....gGGG...g....
............y...
............g...
...........y....
..........g.....
................""",
    anneau_d_or="""
................
.......gG.......
.......yG.......
......gggg......
....gg....gG....
...gy......gG...
...y........G...
..gy........gG..
..gy........gG..
..gg........gG..
...g........G...
...gg......GG...
....ggg.gGGG....
......gggG......
................
................""",
    epaulette="""
................
................
.....gggggg.....
...ggnnnnnngg...
..gnnnnyynnnng..
..gnnnyyyynnng..
..gnnnnyynnnng..
..gggggggggggg..
..yGyGyGyGyGyG..
..gGgGgGgGgGgG..
..gGgGgGgGgGgG..
..gGgGgGgGgGgG..
..G.G.G.G.G.G...
................
................
................""",
    pistolets="""
................
................
ggssssssssk.....
ySSSSSSSSSSskk..
..bbbbbbbbSSkb..
.......Gkbbbbbb.
.......G.Gbbbbb.
........GG..bbbg
..............gg
ggssssssssk.....
ySSSSSSSSSSskk..
..bbbbbbbbSSkb..
.......Gkbbbbbb.
.......G.Gbbbbb.
........GG..bbbg
..............gg""",
    lanterne="""
.......ss.......
......s..S......
......s..S......
.....ssssSS.....
....ssssssSS....
....SooooooS....
....SoyyyyoS....
....SoywwyoS....
....SoywwyoS....
....SoywwyoS....
....SOyyyyOS....
....SOOOOOOS....
....ssssssSS....
...sssssssSSS...
................
................""")


def icon(name):
    rows = ICONS[name].split()
    assert len(rows) == 16 and all(len(row) == 16 for row in rows), (name, [len(row) for row in rows])
    out = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, ink in enumerate(row):
            if ink != ".":
                out.putpixel((x, y), lit(rgb(INKS[ink]), noise(name, x, y) * .05) + (255,))
    full = out.copy()
    for y in range(16):  # un contour sombre, comme les objets du jeu
        for x in range(16):
            near = [full.getpixel((x + a, y + b)) for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))
                    if 0 <= x + a < 16 and 0 <= y + b < 16]
            if not full.getpixel((x, y))[3] and any(one[3] for one in near):
                r, g, b, _ = next(one for one in near if one[3])
                out.putpixel((x, y), (r // 4, g // 4, b // 3, 255))
    out.save(ASSETS / f"textures/item/{name}.png", optimize=True)


if __name__ == "__main__":
    for make in (cache_oeil, foulard, collier_de_dents, crochet, jambe_de_bois, boulet_au_pied, tricorne, monocle,
                 anneau_d_or, epaulette, pistolets, lanterne):
        make().save("accessoire")
        icon(make.__name__)
