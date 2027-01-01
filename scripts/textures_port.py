#!/usr/bin/env python3
"""Dessine les images des ports, des canons, de la couronne, de la carte et de l'accueil.

Les écrans eux-mêmes n'ont pas d'image : `Look`, côté client, les dessine.

    pip install pillow numpy
    python3 scripts/textures_port.py

Tirages fixés : relancer le script redonne exactement les mêmes fichiers.
"""
import pathlib

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "forge/src/main/resources/assets/waterline/textures"
INK, BRASS = "#1a1008", "#c08f3c"


def rgb(c, k=1.0):
    return tuple(min(255, int(int(c[i:i + 2], 16) * k)) for i in (1, 3, 5)) + (255,)


class Sheet:
    def __init__(self, w, h):
        self.a = np.zeros((h, w, 4), np.uint8)

    def rect(self, x, y, w, h, c, k=1.0):
        self.a[y:y + h, x:x + w] = rgb(c, k)

    def grain(self, x, y, w, h, c, shade):
        rgb_ = np.array(rgb(c)[:3]) * shade[..., None]
        self.a[y:y + h, x:x + w, :3] = rgb_.clip(0, 255)
        self.a[y:y + h, x:x + w, 3] = 255

    def wood(self, x, y, w, h, c, seed, upright=False):
        """Une planche : veines en long, usure, arête claire en haut et sombre en bas."""
        r = np.random.default_rng(seed)
        length, width = (h, w) if upright else (w, h)
        k = 1 + np.repeat(r.normal(0, .05, (width, length // 9 + 1)), 9, 1)[:, :length]
        k += r.normal(0, .02, (width, length))
        for _ in range(length * width // 180):
            a, b = r.integers(0, max(1, length - 3)), r.integers(0, width)
            k[b, a:a + r.integers(2, 8)] *= r.choice((.75, 1.18))
        k[0] *= 1.22
        k[-1] *= .7
        self.grain(x, y, w, h, c, k.T if upright else k)

    def cloth(self, x, y, w, h, c, seed):
        r = np.random.default_rng(seed)
        k = np.linspace(1.1, .9, h)[:, None] * np.ones((1, w)) + r.normal(0, .018, (h, w))
        k += np.repeat(r.normal(0, .03, (h, w // 5 + 1)), 5, 1)[:, :w]
        self.grain(x, y, w, h, c, k)

    def paper(self, x, y, w, h, c, seed):
        r = np.random.default_rng(seed)
        k = 1 + r.normal(0, .014, (h, w))
        k += np.kron(r.normal(0, .01, (h // 8 + 1, w // 8 + 1)), np.ones((8, 8)))[:h, :w]
        yy, xx = np.mgrid[0:h, 0:w]
        edge = np.minimum.reduce([xx, yy, w - 1 - xx, h - 1 - yy])
        self.grain(x, y, w, h, c, k * np.where(edge < 1, .7, np.where(edge < 3, .9, 1)))

    def nail(self, x, y):
        self.rect(x, y, 3, 3, BRASS, .7)
        self.rect(x, y, 2, 2, BRASS)
        self.rect(x, y, 1, 1, BRASS, 1.5)

    def rope(self, x, y, size):
        for j in range(size):
            for i in range(size):
                band = j % 4
                k = .55 if (i + j) % 5 == 0 else {0: 1.15, 3: .68}.get(band, 1)
                self.a[y + j, x + i] = rgb("#c9a873", k)

    def art(self, x, y, rows, colours):
        for j, row in enumerate(rows):
            for i, key in enumerate(row):
                if key in colours:
                    self.a[y + j, x + i] = rgb(colours[key])

    def save(self, name):
        path = OUT / name
        path.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(self.a, "RGBA").save(path)


def crown_glyphs():
    """Les signes de la couronne des mers. Leurs places sont celles de CrownScreen."""
    s = Sheet(512, 256)
    # Une île en deux couches : le liseré, blanc, que l'écran teint aux couleurs du tenant.
    yy, xx = np.mgrid[0:17, 0:22]
    ring = np.hypot((xx - 10.5) / 10.8, (yy - 8) / 8.3) + .06 * np.sin(np.arctan2(yy - 8, xx - 10.5) * 3)
    s.a[0:17, 320:342][ring < 1] = (255, 255, 255, 255)
    for limit, c in ((.8, "#d9c48c"), (.62, "#5c9444"), (.4, "#6fa851")):
        s.a[20:37, 320:342][ring < limit] = rgb(c)
    # Pavillon à teindre, épées croisées d'un siège, couronne du meneur.
    s.rect(344, 0, 8, 6, "#ffffff")
    s.rect(344, 0, 1, 6, "#404040")
    s.art(344, 20, ["w.......w", ".w.....w.", "..w...w..", "...w.w...", "....w....", "...w.w...",
                    ".bw...wb.", "..b...b..", ".b.b.b.b."], {"w": "#f4f4f4", "b": "#c0392b"})
    s.art(356, 0, ["o....o....o", "oo..ooo..oo", "ooooooooooo", "olooloolooo", "ooooooooooo", "ddddddddddd",
                   "ooooooooooo"], {"o": "#c9861e", "l": "#fdeeb5", "d": "#8a5a14"})
    s.save("gui/couronne.png")


def logbook():
    """La rose des vents du contrat et le pavillon de l'équipage. Les cotes sont celles de leurs écrans."""
    s = Sheet(256, 128)
    yy, xx = np.mgrid[0:66, 0:66] - 32.5
    d, angle = np.hypot(xx, yy), np.arctan2(xx, -yy)
    r = np.random.default_rng(220)
    s.grain(0, 0, 66, 66, "#e6d4a8", 1 + r.normal(0, .02, (66, 66)))
    dial = s.a[0:66, 0:66]
    dial[d > 27] = rgb("#7c5c36")
    # Le cercle de laiton, éclairé d'en haut à gauche.
    ring = (d > 28) & (d < 32)
    light = 1 + .35 * np.cos(angle + np.pi / 4)
    dial[ring, :3] = (np.array(rgb(BRASS)[:3]) * light[..., None])[ring].clip(0, 255)
    dial[d >= 32] = rgb(INK)
    dial[d > 33] = 0
    # Huit pointes, les quatre grandes par-dessus : une face claire, une face sombre.
    for start, reach, wide, pale, dark in ((np.pi / 4, 15, 4.5, "#c9b27c", "#a88a55"), (0, 20, 6, "#b98d55", "#5b3b1a")):
        for k in range(4):
            a = start + k * np.pi / 2
            along, across = xx * np.sin(a) - yy * np.cos(a), xx * np.cos(a) + yy * np.sin(a)
            tip = (along > 0) & (np.abs(across) < wide * np.minimum(along / 5, 1 - along / reach))
            dial[tip & (across < 0)] = rgb(pale)
            dial[tip & (across >= 0)] = rgb(dark)
    s.art(30, 7, ["r...r", "rr..r", "r.r.r", "r..rr", "r...r"], {"r": "#a8321f"})
    # L'aiguille : rouge vers le but, acier de l'autre côté.
    yy, xx = np.mgrid[0:51, 0:9]
    half = 3.6 * (1 - np.abs(yy - 25) / 25.5)
    needle = np.abs(xx - 4) <= half + .5
    s.a[0:51, 70:79][needle] = rgb(INK)
    core = np.abs(xx - 4) <= half - .6
    for part, left, right in ((yy < 25, "#d8442f", "#a02a1c"), (yy > 25, "#dfe4e6", "#98a2a8")):
        s.a[0:51, 70:79][core & part & (xx <= 4)] = rgb(left)
        s.a[0:51, 70:79][core & part & (xx > 4)] = rgb(right)
    s.rect(72, 23, 5, 5, INK)
    s.rect(73, 24, 3, 3, BRASS, 1.2)
    # Le pavillon, blanc : l'écran le teint. Ses plis restent, son emblème n'est pas teint.
    for x in range(34):
        lift = round(1.6 * np.sin(x / 5.2) * min(1, x / 8))
        fold = .86 + .14 * np.cos(x / 5.2 + .6)
        s.rect(84 + x, 2 + lift, 1, 22, INK)
        s.rect(84 + x, 3 + lift, 1, 20, "#ffffff", .5 if x == 33 else fold)
    skull = ["...kkkkkkk...", "..kwwwwwwwk..", ".kwwwwwwwwwk.", ".kwkkwwwkkwk.", ".kwkkwwwkkwk.", ".kwwwwkwwwwk.",
             "..kwwwwwwwk..", "kk.kwkwkwk.kk", "kwkkkkkkkkkwk", ".kwwkkwkkwwk.", "..kkwwwwwkk..", ".kwwkkkkkwwk.",
             "kwkk.....kkwk", "kk.........kk"]
    s.art(130, 6, skull, {"k": INK, "w": "#f1e8d5"})
    s.save("gui/journal.png")


def chart():
    """Ce qu'on pose sur la carte des mers. Les places sont celles de ChartScreen."""
    s = Sheet(128, 64)
    gold = {"o": INK, "g": "#f6d48a", "d": "#c8963c", "w": "#fdf3d2"}
    s.art(0, 0, ["....ooooo....", "....ogggo....", "....ogogo....", "..ooogggooo..", "..ogggggggo..", "..ooodgdooo..",
                 "....ogdo.....", "ooo.ogdo.ooo.", "ogo.ogdo.ogo.", "oggoogdooggo.", "ogdgogdogdgo.", ".odggggggdo..",
                 "..odggggdo...", "...ooggoo....", ".....oo......"], gold)
    hull = {"o": INK, "b": "#b98d55", "l": "#d9b27a", "s": "#f1e8d5", "k": "#8a5a30"}
    s.art(16, 0, [".....o.....", "....obo....", "....olo....", "...oblbo...", "..oblllbo..", ".ossssssso.", ".ossssssso.",
                  ".oobllboo..", "..oblllbo..", "ossssssssso", "ossssssssso", ".oobllboo..", "..oblllbo..", ".ossssssso.",
                  ".oobllboo..", "..oblllbo..", "..obkkkbo..", "..obbbbbo..", "...ooooo..."], hull)
    s.art(32, 0, [".....o.....", "....owo....", "....owo....", "...owrdo...", "...owrdo...", "..owrrddo..", "..owrrddo..",
                  ".owrrrdddo.", ".owrrrdddo.", "owrrroddddo", "owrroooddfo", "owoo...oodo", "oo.......oo"],
          {"o": INK, "w": "#ffb59a", "r": "#e0492f", "d": "#a82a1b", "f": "#a82a1b"})
    yy, xx = np.mgrid[-15:16, -15:16]
    ax, ay = abs(xx), abs(yy)
    # Huit pointes, les quatre grandes par-dessus, une moitié claire et l'autre sombre.
    small = 3 * abs(ax - ay) <= 10 - np.maximum(ax, ay)
    big = np.minimum(ax, ay) * 4 <= 15 - np.maximum(ax, ay)
    shape = small | big
    ink = shape.copy()
    for d in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        ink |= np.roll(shape, d, (0, 1))
    rose = s.a[0:31, 48:79]
    rose[ink] = rgb(INK)
    rose[small] = rgb("#8a6a34")
    lit = np.where(ay >= ax, xx < 0, yy > 0)
    rose[big & lit], rose[big & ~lit] = rgb("#f6d48a"), rgb("#c8963c")
    # Le pavillon : la hampe, puis la toile, blanche, que l'écran teint aux couleurs du tenant.
    s.rect(96, 0, 3, 17, INK)
    s.rect(97, 1, 1, 15, "#d9b27a")
    s.rect(99, 1, 10, 1, INK)
    s.rect(99, 9, 10, 1, INK)
    s.rect(108, 1, 1, 9, INK)
    s.rect(115, 2, 9, 7, "#ffffff")
    s.rect(115, 7, 9, 2, "#c8c8c8")
    s.rect(118, 2, 1, 7, "#d8d8d8")
    s.art(80, 16, ["ww.......ww", "www.....www", ".www...www.", "..www.www..", "...wwwww...", "....www....", "...wwwww...",
                   "bbwww.wwwbb", ".bbw...wbb.", ".bbb...bbb.", "bb.......bb"], {"w": "#f4f4f4", "b": "#c0392b"})
    # Le phare : sa tour claire et son feu.
    s.art(0, 18, ["...ooo...", "..obbbo..", ".oowwwoo.", "oywwwwwyo", ".oowwwoo.", "..obbbo..", "..ossdo..",
                  "..ossdo..", "..occco..", "..ossdo..", "..ossdo..", ".osssddo.", ".occccco.", ".ooooooo."],
          {"o": INK, "b": "#8a5a30", "w": "#fff3b8", "y": "#f6d48a", "s": "#f1e8d5", "d": "#c9bda2", "c": "#b3271b"})
    s.save("gui/carte.png")


def crate():
    side = Sheet(16, 16)
    for i in range(4):
        side.wood(0, i * 4, 16, 4, "#9a6b3a", 30 + i)
    for x in (0, 13):
        side.wood(x, 0, 3, 16, "#7a5029", 40 + x, True)
    for y in (0, 13):
        side.wood(0, y, 16, 3, "#80552c", 50 + y)
    for x in (1, 13):
        for y in (1, 13):
            side.rect(x, y, 1, 1, "#d8b06a")
    # La marque du port, au fer.
    side.art(5, 5, ["..xx..", ".x..x.", "xxxxxx", "..xx..", "x.xx.x", ".xxxx."], {"x": "#3a2210"})
    side.save("block/crate_side.png")
    top = Sheet(16, 16)
    for i in range(4):
        top.wood(i * 4, 0, 4, 16, "#a87641", 60 + i, True)
    for y in (0, 13):
        top.wood(0, y, 16, 3, "#80552c", 70 + y)
    top.save("block/crate_top.png")


def port_board():
    front = Sheet(16, 16)
    front.wood(0, 0, 16, 16, "#7a5029", 80)
    front.cloth(1, 1, 14, 14, "#25523b", 81)
    for i, (x, y, w, h) in enumerate(((2, 2, 5, 7), (8, 3, 6, 5), (4, 10, 6, 4), (11, 9, 3, 5))):
        front.paper(x, y, w, h, "#e6d4a8", 82 + i)
        for line in range(y + 2, y + h - 1, 2):
            front.rect(x + 1, line, w - 2, 1, "#7c5c36")
        front.rect(x + w // 2, y, 1, 1, "#e0b45a")
    front.save("block/port_board_front.png")
    back = Sheet(16, 16)
    for i in range(4):
        back.wood(0, i * 4, 16, 4, "#7a5029", 90 + i)
    back.save("block/port_board_back.png")


def items():
    coin = Sheet(16, 16)
    yy, xx = np.mgrid[0:16, 0:16]
    d = np.hypot(xx - 7.5, yy - 7.5)
    lit = (xx + yy) < 15
    for limit, light, dark in ((7.2, "#6e4a1e", "#4d3110"), (6.3, "#f2c250", "#c4801f"), (4.6, "#dc9c2c", "#e8b040")):
        coin.a[(d < limit) & lit] = rgb(light)
        coin.a[(d < limit) & ~lit] = rgb(dark)
    coin.rect(7, 4, 2, 8, "#fdeeb5")
    coin.rect(4, 7, 8, 2, "#fdeeb5")
    coin.save("item/doubloon.png")
    letter = Sheet(16, 16)
    letter.rect(1, 3, 14, 10, INK)
    letter.paper(2, 4, 12, 8, "#ead9ae", 100)
    for i in range(5):
        letter.rect(2 + i, 4 + i, 1, 1, "#8a6a40")
        letter.rect(13 - i, 4 + i, 1, 1, "#8a6a40")
    letter.art(6, 7, [".xx.", "xoxx", "xxxx", ".xx."], {"x": "#b3271b", "o": "#ee7a62"})
    letter.save("item/letter.png")
    # Un marché à monter : la toile rayée roulée sur ses deux perches, tenue par une corde.
    kit = Sheet(16, 16)
    kit.rect(1, 3, 14, 11, INK)
    kit.rect(2, 4, 12, 1, "#8a5a2c"), kit.rect(2, 12, 12, 1, "#6d4522")
    for i in range(6):
        cloth = "#b3271b" if i % 2 == 0 else "#ead9ae"
        kit.rect(2 + 2 * i, 5, 2, 7, cloth), kit.rect(2 + 2 * i, 5, 2, 1, cloth, 1.2), kit.rect(2 + 2 * i, 10, 2, 2, cloth, .75)
    for x in (4, 11):
        kit.rect(x, 4, 1, 9, BRASS)
    kit.save("item/market_kit.png")
    # Un phare à monter : la tour en modèle réduit, son feu allumé, sur une planche.
    light = Sheet(16, 16)
    light.art(3, 0, ["....oo....", "...orro...", "..orrrro..", "..oyyyyo..", "..oywwyo..", ".obbbbbbo.", "..ossddo..", "..ossddo..",
                     "..occcco..", "..ossddo..", ".osssdddo.", ".occcccco.", ".osssdddo.", "obbbbbbbbo", "oooooooooo"],
              {"o": INK, "r": "#5b3b1a", "y": "#f6d48a", "w": "#fffbe0", "b": "#8a5a2c", "s": "#f1e8d5", "d": "#c9bda2",
               "c": "#b3271b"})
    light.save("item/light_kit.png")



def gunnery():
    """Fonte sombre du canon, gargousse de toile et boulet."""
    iron = Sheet(16, 16)
    r = np.random.default_rng(140)
    shade = np.repeat(np.linspace(1.25, .75, 16)[:, None], 16, 1) + r.normal(0, .06, (16, 16))
    iron.grain(0, 0, 16, 16, "#3b4148", shade)
    iron.save("block/cannon_iron.png")
    bag = Sheet(16, 16)
    bag.art(3, 1, ["...oo.oo..", "...oooo...", "...rrrr...", "..olllko..", ".olllllko.", "olllllllko",
                   "ollllllkko", "ollllllkko", "ollllllkko", "ollllllkko", "ollllkkkko", ".okkkkkko.", "..oooooo.."],
            {"o": "#5b4a33", "r": "#a8321f", "l": "#dccba2", "k": "#b9a478"})
    bag.save("item/powder_charge.png")
    ball = Sheet(16, 16)
    yy, xx = np.mgrid[0:16, 0:16]
    d, lit = np.hypot(xx - 7.5, yy - 7.5), np.hypot(xx - 5, yy - 5)
    for limit, c in ((6.6, "#16191d"), (5.7, "#33393f")):
        ball.a[d < limit] = rgb(c)
    ball.a[(d < 5.7) & (lit < 4.2)] = rgb("#4c545c")
    ball.a[lit < 1.6] = rgb("#8d969e")
    ball.save("item/round_shot.png")


def title():
    """Le nom du serveur en lettres d'or, comme sur le site et dans le launcher."""
    font = ImageFont.truetype(str(OUT.parent / "font/grenze_gotisch.ttf"), 92)
    mask = Image.new("1", (430, 100))
    ImageDraw.Draw(mask).text((6, -14), "Rise of Isles", fill=1, font=font)
    # Dessiné petit puis doublé : de vrais pixels, à la taille de ceux du jeu.
    letters = np.array(mask.resize((215, 50), Image.NEAREST)).repeat(2, 0).repeat(2, 1)
    s = Sheet(512, 128)
    body = np.zeros((128, 512), bool)
    body[4:104, 4:434] = letters
    ink = body.copy()
    for dx, dy in ((-2, 0), (2, 0), (0, -2), (0, 2), (2, 2), (-2, -2), (2, -2), (-2, 2), (0, 4), (2, 4)):
        ink |= np.roll(body, (dy, dx), (0, 1))
    s.a[ink] = rgb(INK)
    light, dark = np.array(rgb("#fbeab8")), np.array(rgb("#d99a45"))
    for y in range(128):
        s.a[y, body[y]] = light + (dark - light) * min(1, max(0, (y // 2 * 2 - 14) / 64))
    s.save("gui/titre.png")


def backdrop():
    """La flotte du site, derrière l'accueil et les écrans d'attente."""
    image = Image.open(ROOT / "site/public/img/flotte.webp").convert("RGB")
    image.resize((1600, 840), Image.LANCZOS).save(OUT / "gui/large.png", optimize=True)
    (OUT / "gui/large.png.mcmeta").write_text('{ "texture": { "blur": true } }\n')


crown_glyphs()
chart()
logbook()
crate()
port_board()
items()
gunnery()
title()
backdrop()
