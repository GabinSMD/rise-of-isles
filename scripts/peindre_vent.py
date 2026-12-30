#!/usr/bin/env python3
"""Peint le vent : le cadran du coin de l'écran, les traînées et les embruns. Rien ne vient d'un autre mod.

    python3 scripts/peindre_vent.py
"""
import json, math, pathlib

from PIL import Image

ASSETS = pathlib.Path(__file__).resolve().parent.parent / "forge/src/main/resources/assets/waterline"

# Blanc et gris : le jeu les teinte.
SHIP = """
....#....
...###...
...#o#...
..##o##..
..#ooo#..
.##ooo##.
.#ooooo#.
.#o###o#.
##ooooo##
#ooooooo#
#oo###oo#
#ooooooo#
#ooooooo#
#oo###oo#
#ooooooo#
##ooooo##
.#ooooo#.
.##ooo##.
..#####..
"""
ARROW = """
....#....
...###...
..#####..
.###.###.
###...###
##..#..##
...###...
..##.##..
.##...##.
"""
SHADES = {"#": (255, 255, 255, 255), "o": (150, 150, 150, 255)}

# Une traînée de gauche à droite : la hauteur du trait à chaque pixel, puis une boucle au bout.
CURLS = {
    0: [],
    1: [(30, 2), (31, 1), (30, 0), (29, 0), (28, 1)],
    2: [(30, 5), (31, 6), (30, 7), (29, 7), (28, 6)],
}


def stamp(sheet, drawing, x, y):
    for row, line in enumerate(drawing.split()):
        for column, mark in enumerate(line):
            if mark in SHADES:
                sheet.putpixel((x + column, y + row), SHADES[mark])


def dial():
    sheet = Image.new("RGBA", (64, 64))
    middle = 18
    for x in range(37):
        for y in range(37):
            far = math.hypot(x - middle, y - middle)
            if far < 17.5:
                sheet.putpixel((x, y), (255, 255, 255, 70 if far > 16.4 else 16))
    stamp(sheet, SHIP, 40, 0)
    stamp(sheet, ARROW, 52, 0)
    sheet.save(ASSETS / "textures/gui/vent.png")


def gusts():
    folder = ASSETS / "textures/particle"
    folder.mkdir(exist_ok=True)
    for number, curl in CURLS.items():
        image = Image.new("RGBA", (32, 8))
        for x in range(30 if curl else 32):
            y = round(3.5 + (1.2 if number != 2 else -1.2) * math.sin(x / 31 * 2 * math.pi))
            image.putpixel((x, y), (255, 255, 255, min(255, 60 + 14 * x)))
            if 8 < x < 24 and number != 1:
                image.putpixel((x, y + 1), (226, 240, 246, 90))
        for x, y in curl:
            image.putpixel((x, y), (255, 255, 255, 255))
        image.save(folder / f"gust_{number}.png")
    for number, colour in enumerate([(255, 255, 255, 255), (214, 236, 245, 255)]):
        Image.new("RGBA", (2, 2), colour).save(folder / f"spray_{number}.png")
    lists = ASSETS / "particles"
    lists.mkdir(exist_ok=True)
    for name, count in ("gust", len(CURLS)), ("spray", 2):
        (lists / f"{name}.json").write_text(json.dumps(
            {"textures": [f"waterline:{name}_{n}" for n in range(count)]}, indent=2) + "\n")


if __name__ == "__main__":
    dial()
    gusts()
