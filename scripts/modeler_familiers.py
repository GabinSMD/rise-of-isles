#!/usr/bin/env python3
"""Sculpte et peint les familiers à aptitude : le singe, le perroquet et le bernard-l'ermite, puis leurs objets.

    python3 scripts/modeler_familiers.py

Même façon de faire que `modeler_recompenses.py`. Chaque bête a une forme et trois robes.
"""
from PIL import Image

import modeler_recompenses as atelier
from modeler_recompenses import ASSETS, BONE, BRASS, Model, drawn, fur, leather, metal, noise, lit, rgb

SHELF = "familier"


def robes(name, sculpt, coats):
    """La même forme, une peau par robe. Le jeu ne lit que la forme de la première."""
    for i, coat in enumerate(coats):
        m = Model(f"{name}_{i}")
        sculpt(m, *coat)
        m.save(SHELF)
        if i:
            (ASSETS / f"modeles/{m.name}.json").unlink()


def singe(m, coat, pale, skin):
    """Un capucin : calotte sombre, face claire, plastron pâle. Rien sur le dos : l'habit de gabier se gagne au rang.
    Les os portent les noms du singe de gabier, pour prendre les mêmes gestes."""
    hide, cap, chest, face = fur(coat), fur(0x2A1D17), fur(pale), fur(skin)
    m.bone("corps", (0, 7, 3))
    m.box((-2, 5, -3), (4, 5, 8), hide).box((-2, 5, -4), (4, 4, 2), chest, .2)
    m.bone("tete", (0, 10, -3), "corps")
    m.box((-3, 9, -7), (6, 5, 5), chest).box((-3, 12, -7), (6, 2, 5), cap, .25)
    m.box((-2, 9, -8), (4, 4, 1), drawn("ssss wkkw skks .ss.", dict(s=skin, w=0xF4EBD6, k=0x1B1210), face))
    m.box((-1, 9, -9), (2, 2, 1), drawn("dd ss", dict(d=0x5B3A2C, s=skin), face))
    m.box((-4, 10, -5), (1, 3, 2), face).box((3, 10, -5), (1, 3, 2), face)
    for side, x in (("droit", -2), ("gauche", 1)):
        m.bone(f"bras_{side}", (x + .5, 7, -2), "corps")
        m.box((x - .5, 1, -3), (2, 6, 2), hide).box((x - .5, 5, -3), (2, 2, 2), chest, .15)
        m.box((x - .5, 0, -4), (2, 1, 3), cap)
        m.bone(f"jambe_{side}", (x + .5, 7, 4), "corps")
        m.box((x - .5, 3, 2), (2, 4, 4), hide).box((x - .5, 1, 4), (2, 2, 2), hide)
        m.box((x - .5, 0, 2), (2, 1, 4), cap)
    m.bone("queue", (0, 9, 5), "corps", (45, 0, 0)).box((-1, 8, 4), (2, 2, 5), hide)
    m.bone("queue_2", (0, 9, 9), "queue", (30, 0, 0)).box((-1, 8, 9), (2, 2, 4), hide, -.2)
    m.bone("queue_3", (0, 9, 13), "queue_2", (-60, 0, 0)).box((-1, 8, 13), (2, 2, 3), cap, -.3)


def plumes(base, tip, edge=None):
    """Des rangs de plumes : la base en haut, la pointe en bas."""
    a, b, c = rgb(base), rgb(tip), rgb(edge if edge is not None else tip)

    def paint(face, x, y, w, h, seed):
        t = y / max(1, h - 1)
        colour = a if t < .4 else b if t < .8 else c
        return lit(colour, atelier.FACE[face] * .8 + noise(seed, face, x, y) * .06 - (.12 if (x + y) % 3 == 0 else 0))
    return paint


def perroquet(m, body, wing, tip, belly):
    """Un ara : gros bec, joue blanche, longue queue, et un anneau de laiton à la patte."""
    coat, cheek, beak = fur(body, belly), 0xF2E8D2, fur(0x2B2629)
    m.bone("corps", (0, 4, 0), None, (-28, 0, 0))
    m.box((-2, 3, -2), (4, 7, 4), drawn(".... .bb. .bb. bbbb bbbb .bb.", dict(b=belly), coat))
    m.bone("tete", (0, 9, -1), "corps", (28, 0, 0))
    m.box((-2, 9, -3), (4, 4, 4), drawn(".... wkww wwww wwww", dict(w=cheek, k=0x15100F), drawn(
        ".... wwkw wwww wwww", dict(w=cheek, k=0x15100F), coat, "right"), "left"))
    m.box((-1, 10, -5), (2, 3, 2), beak).box((-1, 9, -5), (2, 1, 1), beak)
    m.bone("huppe", (0, 13, 0), "tete", (-30, 0, 0)).box((-1, 12, 0), (2, 1, 3), coat)
    for side, x in (("droite", -3), ("gauche", 2)):
        m.bone(f"aile_{side}", (x + .5, 9, 0), "corps")
        m.box((x, 2, -2), (1, 7, 4), plumes(body, wing, tip))
        m.bone(f"bout_{side}", (x + .5, 3, 1), f"aile_{side}").box((x, -1, 0), (1, 4, 2), plumes(wing, tip), -.1)
        m.bone(f"patte_{side}", (x + (1.5 if x < 0 else -.5), 4, 0), "corps", (28, 0, 0))
        m.box((x + (1 if x < 0 else -1), 1, 0), (1, 3, 1), beak)
        m.box((x + (1 if x < 0 else -1), 1, -1), (1, 1, 1), beak)
    m.bones[-1]["cubes"] and m.box((1, 2, 0), (1, 1, 1), metal(BRASS), .2)
    m.bone("queue", (0, 3, 1), "corps", (-12, 0, 0)).box((-1, -4, 1), (2, 7, 1), plumes(body, wing, tip))
    m.bone("queue_2", (0, -4, 1), "queue", (-6, 0, 0)).box((-1, -8, 1), (2, 4, 1), plumes(wing, tip), -.15)


def ermite(m, home, band, shell):
    """Un bernard-l'ermite qui a pris un coffret pour coquille. Une pince plus grosse que l'autre."""
    plank, iron, hide = leather(home), metal(band), fur(shell)
    eye = drawn("kk kk", dict(k=0x17110F), hide)
    m.bone("corps", (0, 3, 0))
    m.box((-2, 2, -4), (4, 3, 5), hide)
    m.bone("coffre", (0, 4, 0), "corps", (-10, 0, 0))
    m.box((-4, 3, -1), (8, 5, 7), drawn("........ ........ ...kk... ...kk...", dict(k=0x2A1C12), plank))
    for x in (-4, 2):
        m.box((x, 3, -1), (2, 5, 7), iron, .12)
    m.bone("couvercle", (0, 8, 6), "coffre", (14, 0, 0))
    m.box((-4, 8, -1), (8, 2, 7), plank).box((-4, 8, -1), (2, 2, 7), iron, .12).box((2, 8, -1), (2, 2, 7), iron, .12)
    m.box((-1, 7, -2), (2, 2, 1), metal(0xE0B95A))
    m.bone("or", (0, 8, 2), "coffre").box((-3, 7, -1), (6, 2, 6), drawn(".g.g.. g.gg.g", dict(g=0xFFE08A), metal(0xD9A63C)), -.2)
    for side, x in (("droit", -1), ("gauche", 1)):
        m.bone(f"oeil_{side}", (x * 1.2, 5, -4), "corps", (10, 0, -8 * x))
        m.box((x - .5, 5, -5), (1, 2, 1), hide).box((x - 1, 7, -5), (2, 2, 2), eye)
        for i in range(3):
            m.bone(f"patte_{side}_{i}", (x * 2, 3, -3 + 1.6 * i), "corps", (0, x * (24 - 24 * i), x * 20))
            at = (2, 2, -3.5 + 1.6 * i) if x > 0 else (-6, 2, -3.5 + 1.6 * i)
            m.box(at, (4, 1, 1), hide)
            m.box((5 if x > 0 else -6, 0, -3.5 + 1.6 * i), (1, 2, 1), fur(0x7A3B26))
        big = x < 0
        m.bone(f"pince_{side}", (x * 2, 3, -4), "corps", (0, -12 * x, 0))
        m.box((x * 2 - 1, 2, -6), (2, 2, 2), hide)
        m.box((x * 2 - (2 if big else 1), 1, -10 if big else -8), (4, 4, 4) if big else (2, 2, 2), hide)
        m.bone(f"doigt_{side}", (x * 2, 4, -9 if big else -8), f"pince_{side}", (-16, 0, 0))
        m.box((x * 2 - (1 if big else .5), 3, -13 if big else -10), (2, 1, 3) if big else (1, 1, 2), fur(0xF0D9B8))


def objet(name, rows, palette):
    rows = rows.split()
    art = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                art.putpixel((x, y), rgb(palette[c]) + (255,))
    art.save(ASSETS / f"textures/item/{name}.png", optimize=True)


def cris():
    """Le perroquet au milieu de son cadran, un par robe."""
    rows = """
        ................ ................ .....kkkk....... ....kxxxxkk..... ...kxxwwxyyk.... ...kxxkwxyyyk... ...kxxxxxkyk....
        ...kxxxxxxkk.... ..kuxxxxxxk..... ..kuuvxxxxk..... ..kuuvvxxxk..... ...kuuvxxk...... ....kuukkk...... .....kuuk.......
        ......kkk....... ................""".split()
    art = Image.new("RGBA", (48, 16))
    for coat, (x, u, v) in enumerate([(0xC8402C, 0x2A5DB0, 0xE0A92E), (0x3A84D8, 0x1E4F9A, 0xE8B030), (0x46A653, 0x25713A, 0xC8402C)]):
        palette = dict(k=0x17110C, x=x, u=u, v=v, w=0xF2E8D2, y=0x4A4348)
        for row, line in enumerate(rows):
            for column, c in enumerate(line):
                if c != ".":
                    art.putpixel((coat * 16 + column, row), rgb(palette[c]) + (255,))
    art.save(ASSETS / "textures/gui/perroquet.png", optimize=True)


def objets():
    gold = dict(k=0x3A2410, d=0x8E6426, b=0xC99A45, l=0xF1CF7C, r=0x9C2A22, s=0x64181A)
    objet("sifflet", """
        ................ ................ .rr............. r..r............ r...r........... .r..kk.......... ..rkllk.........
        ...klbdk........ ...kbdkkkkkkkk.. ....kkllllllllk. ....kbbbkkbbbbk. ...kbbddkkddddk. ...kbddk..kkkk.. ...kddk.........
        ....kk.......... ................""", gold)
    cage = dict(gold, W=0x6B4428, m=0x3B2720)
    top = """
        .......kk....... ......kllk...... .......kk....... .....kkbbkk..... ....kblllbbk.... ...kbbddddbbk... """
    # Les barreaux du bord passent toujours devant.
    barred = lambda rows: " ".join(row[:3] + "b" + row[4:12] + "b" + row[13:] for row in rows.split())
    bars = {"vide": "...b..b..b..b... " * 7, "singe": """...b..b..b..b... ...b.nnnnnnb.... ...b.nffffnb.... ...b.fkffkfb....
        ...bnnffffnb.... ...bnnnnnnbn.... ...b.nn.nnbnn... """, "perroquet": """...b..b..b..b... ...b.xxxx.bb.... ...b.xwkyyb.....
        ...b.xxwykb..... ...bxxxx..b..... ...buuxx..b..... ...buu.k..b..... """, "ermite": """...b..b..b..b... ...b..b..b..b...
        ...b.pppp.b..... ...bpllllpb..... ...bppkkppb..... ...beeppee.b.... ...be.e.e.eb.... """}
    for name, inside in bars.items():
        objet(f"cage_{name}", top + barred(inside) + " ..kWWWWWWWWWWk.. ..kmmmmmmmmmmk.. ...kkkkkkkkkk...",
              dict(cage, n=0x5A3D2A, f=0xDDBB92, x=0xB3261E, y=0x2B2629, w=0xF2E8D2, u=0x2A5DB0, p=0x7B5232, e=0xD9633A))


if __name__ == "__main__":
    robes("familier_singe", singe, [(0x5A3D2A, 0xCDAE82, 0xDDBB92), (0x33261F, 0xE2D6BE, 0xE3C4A2), (0x8A5A2E, 0xE0BE84, 0xC99C72)])
    robes("familier_perroquet", perroquet, [(0xB3261E, 0xE0A92E, 0x2A5DB0, 0xC8402C), (0x2468B8, 0x1E4F9A, 0x173A73, 0xE8B030),
                                           (0x2F8A3E, 0x25713A, 0xB8322A, 0x86B83C)])
    robes("familier_ermite", ermite, [(0x7B5232, 0xA9803E, 0xD9633A), (0x4B3A52, 0xB9BEC6, 0xC94F5E), (0x3E5A4A, 0xC99A45, 0xD98A4A)])
    objets()
    cris()
