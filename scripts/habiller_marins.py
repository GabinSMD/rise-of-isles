#!/usr/bin/env python3
"""Habille les marins : les deux pirates de Valkyrien Pirates (MIT) reprennent des couleurs, et deux matelots de
commerce en sont tirés, en bleu.

    python3 scripts/habiller_marins.py pirates-1.20.1-1.9.3-forge.jar
"""
import colorsys, io, pathlib, sys, zipfile

from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[1] / "forge/src/main/resources/assets/waterline/textures/entity"
TAN = (214, 160, 122), (176, 118, 84)


def dress(skin, tan, trade):
    skin = skin.convert("RGBA")
    for x in range(64):
        for y in range(64):
            r, g, b, a = skin.getpixel((x, y))
            hue, light, vivid = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
            face = y < 18 and x < 32
            if a and face and vivid < 0.09 and light > 0.3:  # une peau grise de noyé redevient vivante
                r, g, b = (min(255, int(c * (0.45 + light))) for c in tan)
            elif a and trade and vivid > 0.2 and (hue > 0.92 or hue < 0.02):  # la chemise rouge passe au bleu
                r, g, b = (int(255 * c) for c in colorsys.hls_to_rgb(0.6, min(1, light * 1.5), vivid * 0.8))
            skin.putpixel((x, y), (r, g, b, a))
    return skin


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(sys.argv[1]) as source:
        for n in (1, 2):
            skin = Image.open(io.BytesIO(source.read(f"assets/pirates/textures/entity/pirate{n}.png")))
            dress(skin, TAN[n - 1], False).save(OUT / f"pirate{n}.png")
            dress(skin, TAN[2 - n], True).save(OUT / f"matelot{n}.png")
