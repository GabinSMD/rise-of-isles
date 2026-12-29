#!/usr/bin/env python3
"""Peint les livrées des navires : quatre bois et une toile chacune. Rien ne vient de Minecraft ni d'un autre mod.

    python3 scripts/peindre_livrees.py
"""
import math

from PIL import Image

from modeler_recompenses import ASSETS, lit, mix, noise, rgb

# coque (bois sombres), bordage (bois clairs), lisse (rondins, barrières, trappes), mât, toile, rayure, or, mousse
LIVERIES = {
    "sang": dict(coque=0x7A1F1C, bordage=0xC08A3E, lisse=0xD3A33C, mat=0x9C6B34, toile=0xE4D5AF, rayure=0x8E2520),
    "nuit": dict(coque=0x1E1C26, bordage=0x35303F, lisse=0xB98A35, mat=0x2A2630, toile=0x3A3644, rayure=0x24212C),
    "fantome": dict(coque=0x4A5B55, bordage=0x76857A, lisse=0x9BAA98, mat=0x5C6A62, toile=0xA9BFB0, rayure=0x8DA698),
}


def wood(name, part, colour):
    """Quatre planches couchées, ou un fût veiné pour les pièces de bout."""
    out = Image.new("RGBA", (16, 16))
    ghost = name == "fantome"
    for y in range(16):
        for x in range(16):
            along, plank, row = (x, y // 4, y % 4) if part in ("coque", "bordage") else (y, x // 4, x % 4)
            k = noise(name, part, plank) * .05 + noise(name, part, along // 3, plank, row) * .05 + noise(name, part, x, y) * .03
            if part in ("coque", "bordage"):
                if row == 3:
                    k -= .24  # le joint
                elif row == 0:
                    k += .08
                if along == (plank * 7 + 3) % 16 and row != 3:
                    k -= .2  # deux planches bout à bout
                if (along - plank * 7 - 3) % 16 in (1, 15) and row == 1:
                    k += .16 if name == "nuit" else -.12  # un clou
            else:
                k += .1 if row == 1 else -.12 if row == 3 else 0
            base = rgb(colour)
            if ghost:
                rot = noise("rot", part, x // 3, y // 3) + noise("rot", part, x, y) * .5
                if rot > .75:
                    base = mix(base, rgb(0x5E8F6B), .55)  # l'algue
                elif rot < -.95:
                    base = mix(base, rgb(0xD5D8C6), .55)  # les balanes
            out.putpixel((x, y), lit(base, k) + (255,))
    out.save(ASSETS / f"textures/block/livree_{name}_{part}.png", optimize=True)


def canvas(name, colours):
    """La toile, quatre blocs sur quatre, dans ses trois états d'usure. Celle du fantôme part en lambeaux dès le premier."""
    import random
    size, ghost = 64, name == "fantome"
    sheet = Image.new("RGBA", (size, size * 3))
    for level in range(3):
        worn = level + ghost
        tears = []
        for n in range((0, 5, 9, 13)[worn]):
            dice = random.Random(f"{name}{level}{n}")
            tears.append((dice.uniform(0, size), dice.uniform(0, size), dice.uniform(1, 2.2) * min(2, worn),
                          dice.uniform(2, 5) * min(2, worn)))
        for y in range(size):
            for x in range(size):
                gap = min((max(abs((x - tx + (y - ty) * .3 + 32) % 64 - 32) / rx, abs((y - ty + 32) % 64 - 32) / ry)
                           + noise(level, x, y) * .22 for tx, ty, rx, ry in tears), default=9)
                if gap < 1:
                    continue
                k = noise("voile", x // 2, y // 3) * .035 + noise("voile", x, y) * .03 + .06 * math.sin(x * math.pi / 16)
                if x % 32 == 0:
                    k -= .2
                if y in (20, 24) or 20 < y < 24 and x % 8 == 4:
                    k -= .16
                if gap < 1.35:
                    k -= .22
                k -= .05 * worn * (noise("sale", x // 5, y // 6) > .1)
                # Jamais un bord de rayure au bord du motif : la maille qui l'enjambe le dentellerait.
                base = rgb(colours["rayure"] if (x + 8) // 16 % 2 else colours["toile"])
                if ghost:
                    base = mix(base, rgb(0x5F7F70), .35 * (noise("moisi", x // 4, y // 5) > .35))
                sheet.putpixel((x, y + level * size), lit(base, k) + (255,))
    sheet.save(ASSETS / f"textures/entity/recompense/voile_{name}.png", optimize=True)


if __name__ == "__main__":
    for name, colours in LIVERIES.items():
        for part in ("coque", "bordage", "lisse", "mat"):
            wood(name, part, colours[part])
        canvas(name, colours)
