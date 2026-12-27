"""Matières du site (bois, corde, tissu, parchemin), dans la même direction que le jeu et le launcher.

Une case = un pixel de texture, affiché en 2 ou 3 pixels d'écran par style.css.
Usage : python matieres.py ../public/matieres   (demande numpy et Pillow)
"""
import sys
import numpy as np
from PIL import Image

SORTIE = sys.argv[1]
CLAIR, FONCE, BORD = '#d9b274', '#8a6238', '#1a1008'


def rvb(c):
    return np.array([int(c[i:i + 2], 16) for i in (1, 3, 5)], float)


def teinte(c, k):
    o = np.full((*k.shape, 4), 255, 'uint8')
    o[..., :3] = (rvb(c) * k[..., None]).clip(0, 255)
    return o


def bois(w, h, c, graine, relief=True):
    r = np.random.default_rng(graine)
    k = 1 + np.repeat(r.normal(0, .05, (h, w // 8)), 8, 1) + r.normal(0, .02, (h, w))
    for _ in range(w * h // 180):
        a, b = r.integers(0, w - 8), r.integers(0, h)
        k[b, a:a + r.integers(2, 8)] *= r.choice((.78, 1.15))
    for _ in range(w // 50):
        a, b = r.integers(0, w - 4), r.integers(1, h - 3)
        k[b:b + 2, a:a + 3] *= .72
    if relief:
        k[0] *= 1.22
        k[-1] *= .7
    return teinte(c, k)


def corde(w, h):
    k = np.array([[.55 if (i + j) % 5 == 0 else 1 for i in range(w)] for j in range(h)])
    k *= np.array([1.15, 1, 1, .68])[np.arange(h) % 4][:, None]
    return teinte('#c9a873', k)


def tissu(c, graine):
    r = np.random.default_rng(graine)
    return teinte(c, 1 + r.normal(0, .02, (96, 96)) + np.repeat(r.normal(0, .035, (96, 16)), 6, 1))


def parchemin():
    r = np.random.default_rng(5)
    return teinte('#e6d4a8', 1 + r.normal(0, .014, (96, 96)) + np.kron(r.normal(0, .01, (12, 12)), np.ones((8, 8))))


def cadre():
    # Neuf tranches de 16 : coins liés à la corde, planches clouées entre les deux.
    n, o = 112, np.zeros((112, 112, 4), 'uint8')
    noir = (*rvb(BORD), 255)
    for tour, graine in enumerate((3, 4, 5, 6)):
        bande = np.zeros((16, n, 4), 'uint8')
        bande[3:14] = noir
        bande[4:13] = bois(n, 9, '#b98d55', graine)
        bande[7:10, 55:58] = noir
        bande[7:9, 55:57] = (*rvb('#f2d488'), 255)
        vue = np.rot90(o, tour)
        plein = bande[..., 3] > 0
        vue[:16][plein] = bande[plein]
    for x in (0, n - 16):
        for y in (0, n - 16):
            o[y + 1:y + 15, x + 1:x + 15] = noir
            o[y + 2:y + 14, x + 2:x + 14] = corde(12, 12)
    return o


for nom, image in {
    'bois-clair': bois(128, 24, CLAIR, 1, False), 'bois-fonce': bois(128, 24, FONCE, 2, False), 'corde': corde(5, 4),
    'tissu': tissu('#1d3f2e', 3), 'tissu-sombre': tissu('#12281c', 4), 'parchemin': parchemin(), 'cadre': cadre(),
}.items():
    Image.fromarray(image).save(f'{SORTIE}/{nom}.png', optimize=True)
