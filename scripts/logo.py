"""Le logo de Rise of Isles : le R de nos titres devenu un bateau. Ses deux fûts font le mât, sa jambe la voile.

Refait l'icône du site, celle du panel, la marque de son en-tête et l'icône du launcher, toutes pareilles.
    pip install pillow && python scripts/logo.py
"""
from pathlib import Path

from PIL import Image

DEPOT = Path(__file__).resolve().parent.parent
COTE, HAUT = 32, 2
FOND, LISERE = '#151311', '#3a342f'
# L'or des titres du jeu : clair en haut, plus chaud en bas.
OR = ['#ffe3a3'] * 4 + ['#ffd88a'] * 5 + ['#f2be5c'] * 6 + ['#dfa244'] * 9
COULEURS = {'t': '#f6ecd9', 'u': '#d8c8a8', 'l': '#f2be5c', 'b': '#a8642e', 'n': '#7c4520', 'v': '#f6ecd9'}

# o : l'or de la lettre, d'après Grenze Gotisch. t, u : la toile et son ombre. l, b, n : la lisse et la coque. v : la houle.
DESSIN = '''
......ooooo...oooooo............
......oooooo.ooooooooo..........
......oooooo.oo..oooooo.........
........oooo.oo...oooooo........
........oooo.oo...oooooo........
........oooo.oo...oooooo........
........oooo.oo...oooooo........
........oooo.oo...ooooo.........
........oooo.oooooooo...........
........oooo.ooooooo............
........oooo.oo.ttt.............
........oooo.oo.ttttt...........
........oooo.oo.ttttttt.........
........oooo.oo..ttttttt........
........oooo.oo..tttttttt.......
........oooo.oo..ttttttttt......
........oooo.oo..ttttttttt......
........oooo.oo.ttttttttttt.....
........oooo.oo.uuuuuuuuuuu.....
........oooo.oo.................
...ll...oooo.oo............lll..
...llllllllllllllllllllllllll...
....bbbbbbbbbbbbbbbbbbbbbbbb....
.....bbbbbbbbbbbbbbbbbbbbbb.....
......nvvvnnnvvvnnnvvvnnnvvv....
....vvvvvvvvvvvvvvvvvvvvvvvv....
....vvv...vvv...vvv...vvv.......
'''.split()


def marque():
    """{(x, y): couleur} : le bateau seul."""
    return {(x, HAUT + y): OR[y] if c == 'o' else COULEURS[c]
            for y, ligne in enumerate(DESSIN) for x, c in enumerate(ligne) if c != '.'}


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
