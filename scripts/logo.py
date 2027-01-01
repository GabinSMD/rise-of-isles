"""Le logo de Rise of Isles : le R de nos titres posé sur la houle, sur une grille de 32 pixels.

Refait l'icône du site, celle du panel, la marque de son en-tête et l'icône du launcher, toutes pareilles.
    pip install fonttools brotli pillow && python scripts/logo.py
"""
import io
from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from PIL import Image, ImageDraw, ImageFont

DEPOT = Path(__file__).resolve().parent.parent
COTE, HAUT = 32, 20
FOND, LISERE = '#151311', '#3a342f'
# L'or des titres du jeu : clair en haut, plus chaud en bas.
OR = ['#ffe3a3'] * 4 + ['#ffd88a'] * 5 + ['#f2be5c'] * 6 + ['#dfa244'] * 5
TOILE = '#f6ecd9'


def lettre():
    """Le R en pixels : dessiné huit fois trop grand, puis réduit."""
    police = TTFont(DEPOT / 'site/public/fonts/grenze-gotisch-latin-wght-normal.woff2')
    police.flavor = None
    octets = io.BytesIO()
    instantiateVariableFont(police, {'wght': 700}).save(octets)
    for taille in range(HAUT * 6, HAUT * 20):
        octets.seek(0)
        f = ImageFont.truetype(octets, taille)
        g, h, d, b = f.getbbox('R')
        if b - h >= HAUT * 8:
            break
    grand = Image.new('L', (-(-(d - g) // 8) * 8, HAUT * 8))
    ImageDraw.Draw(grand).text((-g, -h), 'R', 255, font=f)
    return grand.resize((grand.width // 8, HAUT), Image.BOX).point(lambda v: 255 * (v > 110))


def marque():
    """{(x, y): couleur} : la lettre, et deux vagues en escalier dessous."""
    r, pixels = lettre(), {}
    for y in range(HAUT):
        for x in range(r.width):
            if r.getpixel((x, y)):
                pixels[(COTE - r.width) // 2 + x, 3 + y] = OR[y]
    for x in range(5, 26):
        pixels[x, 26 - ((x - 5) // 3 % 2)] = pixels[x, 27 - ((x - 5) // 3 % 2)] = TOILE
    return pixels


def carre():
    """Le fond des icônes, aux coins en escalier de nos cartes."""
    dedans = lambda x, y: min(x, COTE - 1 - x) + min(y, COTE - 1 - y) >= 3
    return {(x, y): LISERE if y == 0 else FOND for x in range(COTE) for y in range(COTE) if dedans(x, y)}


def svg(pixels):
    traits = {}
    for y in range(COTE):
        x = 0
        while x < COTE:
            c, n = pixels.get((x, y)), 1
            while x + n < COTE and pixels.get((x + n, y)) == c:
                n += 1
            if c:
                traits.setdefault(c, []).append(f'M{x} {y}h{n}v1h-{n}z')
            x += n
    formes = ''.join(f'<path fill="{c}" d="{"".join(t)}"/>' for c, t in traits.items())
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {COTE} {COTE}" shape-rendering="crispEdges">{formes}</svg>\n'


if __name__ == '__main__':
    seule = marque()
    icone = carre() | seule
    for outil in ('site', 'capitainerie'):
        (DEPOT / outil / 'public/favicon.svg').write_text(svg(icone))
    (DEPOT / 'capitainerie/public/logo.svg').write_text(svg(seule))
    image = Image.new('RGBA', (COTE, COTE))
    for xy, c in icone.items():
        image.putpixel(xy, tuple(bytes.fromhex(c[1:])) + (255,))
    image = image.resize((512, 512), Image.NEAREST)
    image.save(DEPOT / 'launcher-ui/src/main/resources/img/icone.png', optimize=True)
    image.save(DEPOT / 'launcher-ui/windows/icone.ico', sizes=[(n, n) for n in (16, 24, 32, 48, 64, 128, 256)])
