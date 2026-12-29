#!/usr/bin/env python3
"""Peint les livrées des navires : quatre bois et une toile chacune. Rien ne vient de Minecraft ni d'un autre mod.

    python3 scripts/peindre_livrees.py
"""
import math

from PIL import Image

from modeler_recompenses import ASSETS, lit, mix, noise, rgb

# Les bois : coque et bordage (planches sombres et claires), bande et frise (leurs ceintures), pont, lisse, mât.
# La toile : fond, rayure, ceinture. L'or passe partout, en filets.
LIVERIES = {
    "sang": dict(coque=0x7E1F1D, bordage=0xB4552F, bande=0xE2D2A8, frise=0x1F2A3C, pont=0xB07A45, lisse=0xDDAE3E,
                 mat=0x5A3522, or_=0xF0C24B, toile=0xE9DCB8, rayure=0x8E2520, ceinture=0x1F2A3C),
    "nuit": dict(coque=0x1D1B26, bordage=0x3B2C4A, bande=0x23427A, frise=0x4A1C3C, pont=0x5B4334, lisse=0xCF9D3A,
                 mat=0x2A2630, or_=0xE9B949, toile=0x25232E, rayure=0x1F3766, ceinture=0x4A1C3C),
    "fantome": dict(coque=0x35564F, bordage=0x6F8478, bande=0xC3CBB4, frise=0x23343B, pont=0x7F8878, lisse=0xA8935A,
                    mat=0x4E5A55, or_=0xB9A262, toile=0xC2CFBD, rayure=0x5E9484, ceinture=0x23343B),
}

LYING = "coque", "bordage", "bande", "pont"


def gold(colours, x, shade=0):
    """Un filet d'or : des éclats réguliers, comme une dorure à la feuille."""
    return lit(rgb(colours["or_"]), shade + (.35 if x % 8 == 2 else .12 if x % 8 in (1, 3) else -.08 * (x % 8 == 6)))


def wood(name, look, colours):
    """Quatre planches couchées, ou un fût veiné pour les pièces de bout. En « _or », un filet doré."""
    out = Image.new("RGBA", (16, 16))
    part, gilt = look.removesuffix("_or"), look.endswith("_or")
    for y in range(16):
        for x in range(16):
            lying = part in LYING
            along, plank, row = (x, y // 4, y % 4) if lying else (y, x // 4, x % 4)
            k = noise(name, part, plank) * .05 + noise(name, part, along // 3, plank, row) * .05 + noise(name, part, x, y) * .03
            if lying:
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
            base = rgb(colours[part])
            if name == "fantome":
                rot = noise("rot", part, x // 3, y // 3) + noise("rot", part, x, y) * .5
                if rot > .75:
                    base = mix(base, rgb(0x5E8F6B), .55)  # l'algue
                elif rot < -.95:
                    base = mix(base, rgb(0xD5D8C6), .55)  # les balanes
            colour = lit(base, k)
            if gilt and lying and y < 4:
                colour = lit(base, -.4) if y == 3 else gold(colours, x + y, (.12, 0, -.22)[y])
            elif gilt and not lying and 5 < y < 11:
                colour = lit(base, -.4) if y in (6, 10) else gold(colours, x + y, (.12, 0, -.2)[y - 7])
            out.putpixel((x, y), colour + (255,))
    out.save(ASSETS / f"textures/block/livree_{name}_{look}.png", optimize=True)


def frieze(name, colours):
    """La ceinture sculptée : deux filets d'or et des losanges."""
    out = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            far = abs(x % 8 - 3.5) + abs(y - 7.5)
            colour = lit(rgb(colours["frise"]), noise(name, "frise", x, y) * .04 + (.06 if y < 8 else -.04))
            if y in (0, 1, 14, 15):
                colour = gold(colours, x + y, .1 if y in (0, 14) else -.18)
            elif y in (2, 13):
                colour = lit(rgb(colours["frise"]), -.35)
            elif far <= 1:
                colour = lit(rgb(colours["bande"]), .05)
            elif far <= 4:
                colour = gold(colours, x, .12 if y < 8 else -.15)
            out.putpixel((x, y), colour + (255,))
    out.save(ASSETS / f"textures/block/livree_{name}_frise.png", optimize=True)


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
                dirt = k
                if (x + 8) % 16 in (0, 15):
                    base, dirt = rgb(colours["or_"]), k + .1 * ((y // 2) % 3 == 0)  # un galon sur chaque couture
                if 42 <= y < 58:
                    far = abs(x % 16 - 7.5) + abs(y - 49.5)
                    base = rgb(colours["or_"] if y in (42, 43, 56, 57) or 2 < far <= 5 else
                               colours["toile"] if far <= 2 and name != "nuit" else colours["ceinture"])
                    dirt = k + (.1 if y == 42 or y == 56 else 0)
                sheet.putpixel((x, y + level * size), lit(base, dirt) + (255,))
    sheet.save(ASSETS / f"textures/entity/recompense/voile_{name}.png", optimize=True)


if __name__ == "__main__":
    for name, colours in LIVERIES.items():
        for look in ("coque", "coque_or", "bordage", "bordage_or", "bande", "bande_or", "pont", "lisse", "mat", "mat_or"):
            wood(name, look, colours)
        frieze(name, colours)
        canvas(name, colours)
