#!/usr/bin/env python3
"""Taille les coffres de bord en cubes, couvercle fermé et levé, et peint leurs bois, leurs fers et leurs ors.

    pip install pillow numpy
    python3 scripts/modeler_coffres.py

Tirages fixés : relancer le script redonne exactement les mêmes fichiers.
"""
import json
import pathlib

import numpy as np
from PIL import Image

ASSETS = pathlib.Path(__file__).resolve().parent.parent / "forge/src/main/resources/assets/waterline"
FACES = ("north", "east", "south", "west", "up", "down")


def paint(name, colour, seed, planks=0, grain=.05, rows=None, colours=None):
    """Une matière de 16 pixels : des planches si `planks` en donne la hauteur, un métal martelé sinon."""
    dice = np.random.default_rng(seed)
    base = np.array([int(colour[i:i + 2], 16) for i in (1, 3, 5)], float)
    shade = 1 + dice.normal(0, grain, (16, 16))
    if planks:
        shade = 1 + np.repeat(dice.normal(0, grain, (16, 4)), 4, 1) + dice.normal(0, grain / 3, (16, 16))
        for y in range(0, 16, planks):
            shade[y:y + planks] *= dice.uniform(.9, 1.1)
            shade[y] *= 1.15
            shade[min(15, y + planks - 1)] *= .62
    pixels = (base * shade[..., None]).clip(0, 255)
    for y, row in enumerate(rows or ()):
        for x, key in enumerate(row):
            if key in (colours or {}):
                pixels[y, x] = [int(colours[key][i:i + 2], 16) for i in (1, 3, 5)]
    Image.fromarray(pixels.astype(np.uint8), "RGB").save(ASSETS / f"textures/block/{name}.png")


SKULL = ["................", ".....wwwwww.....", "....wwwwwwww....", "....wkkwwkkw....", "....wkkwwkkw....", "....wwwkkwww....",
         ".....wwwwww.....", ".....wkwwkw.....", "..w..........w..", "...ww......ww...", ".....wwwwww.....", ".....wwwwww.....",
         "...ww......ww...", "..w..........w.."]


def box(start, end, texture, tilt=None, face=None):
    """Un pavé. Chaque face prend le morceau d'image à sa place, sauf `face`, qui reçoit une image entière."""
    (x, y, z), (X, Y, Z) = start, end
    cut = {"north": (16 - X, 16 - Y, 16 - x, 16 - y), "south": (x, 16 - Y, X, 16 - y), "west": (z, 16 - Y, Z, 16 - y),
           "east": (16 - Z, 16 - Y, 16 - z, 16 - y), "up": (x, z, X, Z), "down": (x, 16 - Z, X, 16 - z)}
    faces = {side: {"texture": f"#{texture}", "uv": [round(min(16, max(0, v)), 2) for v in cut[side]]} for side in FACES}
    for side, other in (face or {}).items():
        faces[side] = {"texture": f"#{other}", "uv": [0, 0, 16, 16]}
    part = {"from": list(start), "to": list(end), "faces": faces}
    if tilt:
        part["rotation"] = {"origin": tilt, "axis": "x", "angle": 45}
    return part


def crew_chest(opened):
    """Une malle bombée cerclée de laiton, une tête de mort sur la serrure. Ouverte, on voit l'or."""
    hinge = [8, 8, 14] if opened else None
    parts = [box((1, 0, 2), (15, 1, 14), "wood"), box((1, 1, 2), (15, 8, 3), "wood"), box((1, 1, 13), (15, 8, 14), "wood"),
             box((1, 1, 3), (2, 8, 13), "wood"), box((14, 1, 3), (15, 8, 13), "wood")]
    parts += [box((2, 1, 3), (14, 6, 13), "gold"), box((4, 6, 5), (9, 7, 11), "gold"), box((9, 6, 4), (12, 6.6, 8), "gold")] \
        if opened else []
    # Le couvercle, en trois marches : un arrondi de cubes.
    parts += [box((1, 8, 2), (15, 10, 14), "wood", hinge), box((1, 10, 3), (15, 12, 13), "wood", hinge),
              box((1, 12, 5), (15, 13, 11), "wood", hinge)]
    for x in (2.5, 11.5):
        parts += [box((x, 0, 1.6), (x + 2, 8, 14.4), "brass"), box((x, 8, 1.6), (x + 2, 10.3, 14.4), "brass", hinge),
                  box((x, 10.3, 2.6), (x + 2, 12.3, 13.4), "brass", hinge), box((x, 12.3, 4.6), (x + 2, 13.3, 11.4), "brass", hinge)]
    if opened:  # évidés : les cercles ne traversent pas l'or
        parts = [part for part in parts if not (part["to"][1] == 8 and part["from"][2] == 1.6)]
        for x in (2.5, 11.5):
            parts += [box((x, 0, 1.6), (x + 2, 8, 3), "brass"), box((x, 0, 13), (x + 2, 8, 14.4), "brass")]
    parts += [box((.7, 0, 1.7), (2.2, 2, 3.2), "brass"), box((13.8, 0, 1.7), (15.3, 2, 3.2), "brass"),
              box((.7, 0, 12.8), (2.2, 2, 14.3), "brass"), box((13.8, 0, 12.8), (15.3, 2, 14.3), "brass")]
    parts.append(box((5.5, 4.5, 1), (10.5, 9.5, 2), "brass", hinge, {"north": "skull"}))
    for x in (.3, 14.9):  # les poignées
        parts.append(box((x, 4, 6), (x + .8, 5.2, 10), "iron"))
    return parts, {"wood": "stow_dark_wood", "brass": "stow_brass", "gold": "stow_gold", "iron": "stow_iron", "skull": "stow_skull",
                   "particle": "stow_dark_wood"}


def locker(opened):
    """Le coffre d'un marin : bois clair, ferrures noires, poignées de corde, une ancre peinte."""
    hinge = [8, 7, 12] if opened else None
    parts = [box((2, 0, 4), (14, 1, 12), "wood"), box((2, 1, 4), (14, 7, 5), "wood"), box((2, 1, 11), (14, 7, 12), "wood"),
             box((2, 1, 5), (3, 7, 11), "wood"), box((13, 1, 5), (14, 7, 11), "wood")]
    parts += [box((3, 1, 5), (13, 5.5, 11), "cloth")] if opened else []
    parts += [box((1.7, 7, 3.7), (14.3, 9, 12.3), "lid", hinge)]
    for x in (2.8, 11.7):
        parts += [box((x, 0, 3.7), (x + 1.5, 7, 4.5), "iron"), box((x, 7, 3.4), (x + 1.5, 9.3, 12.5), "iron", hinge)]
    parts += [box((6.8, 5.2, 3.3), (9.2, 8, 4.2), "iron", hinge), box((7.5, 5.8, 3.1), (8.5, 6.8, 3.4), "brass", hinge)]
    for x in (1.2, 14):
        parts += [box((x, 3, 6), (x + .8, 5, 6.8), "rope"), box((x, 3, 9.2), (x + .8, 5, 10), "rope"),
                  box((x, 2.4, 6), (x + .8, 3.2, 10), "rope")]
    return parts, {"wood": "stow_light_wood", "lid": "stow_light_wood", "iron": "stow_iron", "brass": "stow_brass", "rope": "stow_rope",
                   "cloth": "stow_cloth", "particle": "stow_light_wood"}


def write(path, data):
    target = ASSETS / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(data, indent=2) + "\n")


def main():
    paint("stow_dark_wood", "#5a3420", 201, planks=4)
    paint("stow_light_wood", "#a8763f", 202, planks=3)
    paint("stow_brass", "#c8963a", 203, grain=.09)
    paint("stow_iron", "#3c4046", 204, grain=.08)
    paint("stow_gold", "#eebc42", 205, grain=.2)
    paint("stow_rope", "#c9a873", 206, planks=2, grain=.06)
    paint("stow_cloth", "#8e2f28", 207, grain=.05)
    paint("stow_skull", "#b98730", 208, grain=.05, rows=SKULL, colours={"w": "#f1e6c8", "k": "#2a170c"})
    for name, shape in (("crew_chest", crew_chest), ("locker", locker)):
        for opened in (False, True):
            parts, textures = shape(opened)
            write(f"models/block/{name}{'_open' if opened else ''}.json", {
                "parent": "minecraft:block/block",
                "textures": {key: f"waterline:block/{value}" for key, value in textures.items()}, "elements": parts})
        write(f"models/item/{name}.json", {"parent": f"waterline:block/{name}", "display": {"gui": {
            "rotation": [30, 225 - 90, 0], "translation": [0, 1, 0], "scale": [.66, .66, .66]}}})
        write(f"blockstates/{name}.json", {"variants": {
            f"facing={facing},open={str(opened).lower()}": {
                "model": f"waterline:block/{name}{'_open' if opened else ''}", **({"y": turn} if turn else {})}
            for facing, turn in (("north", 0), ("east", 90), ("south", 180), ("west", 270)) for opened in (False, True)}})


main()
