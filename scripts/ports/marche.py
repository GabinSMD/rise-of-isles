"""Le marché d'une île : une halle ouverte, un comptoir au milieu, un étal de chaque côté.

La façade est vers l'est, et la couche 0 est la première au-dessus du sol. La laine rouge prend la couleur de
l'équipage : ne pas en mettre ailleurs que sur les toiles.
"""
from .etabli import Piece

CREW, SAIL = "red_wool", "white_wool"
FLAP = "spruce_trapdoor[facing=east,half=bottom,open=true]"


def post(p, x, z, high):
    p.fill(x, 0, z, x, high, z, "stripped_spruce_log[axis=y]")


def awning(p, z1, z2, high):
    """Une toile rayée, qui descend vers les clients. Les bords sont à l'équipage."""
    for z in range(z1, z2 + 1):
        for x in range(1, 7):
            p.set(x, high - (x - 1) // 2, z, CREW if (z - z1) % 2 == 0 else SAIL)


def counter(p):
    """Le marchand, sous la plus haute toile."""
    for z in (4, 8):
        post(p, 1, z, 5), post(p, 5, z, 3)
        p.set(4, 3, z, "spruce_stairs[facing=east,half=top]")
        p.set(2, 4, z, "spruce_stairs[facing=west,half=top]")
    p.fill(1, 0, 5, 1, 2, 7, "spruce_planks")
    p.fill(1, 3, 5, 1, 4, 7, "spruce_fence")
    p.fill(1, 5, 5, 1, 5, 7, "stripped_spruce_log[axis=z]")
    awning(p, 4, 8, 6)
    for z in (4, 5, 6, 7, 8):
        p.set(4, 0, z, "barrel[facing=east]" if z % 2 else "stripped_oak_log[axis=x]")
    p.set(4, 1, 5, "lantern[hanging=false]"), p.set(4, 1, 7, "potted_red_tulip")
    p.set(2, 0, 5, "barrel[facing=up]"), p.set(2, 1, 5, "cake")
    p.set(2, 0, 7, "barrel[facing=east]"), p.set(2, 1, 7, "barrel[facing=up]"), p.set(2, 2, 7, "potted_fern")
    p.dweller(3, 0, 6, "vendeur")
    # L'enseigne pend au bord de la toile, au-dessus des têtes.
    p.set(6, 3, 6, "spruce_fence")
    p.set(6, 2, 6, "spruce_hanging_sign[attached=false,rotation=12,waterlogged=false]")
    text = {"messages": ['{"text":""}', '{"text":"MARCHÉ"}', '{"text":"de l\'île"}', '{"text":""}'],
            "color": "white", "has_glowing_text": 1}
    p.data[6, 2, 6] = {"id": "minecraft:hanging_sign", "front_text": text, "back_text": text, "is_waxed": 1}


def wing(p, z1, z2, edge, goods, flat):
    """Un étal de trois cases. « edge » : le bord où sont les poteaux."""
    post(p, 1, edge, 3), post(p, 5, edge, 1)
    p.set(4, 2, edge, "spruce_fence"), p.set(5, 2, edge, "stripped_spruce_log[axis=y]")
    awning(p, z1, z2, 4)
    for z, ware in zip([z for z in range(z1, z2 + 1) if z != edge], goods):
        p.set(1, 0, z, "spruce_planks"), p.set(1, 1, z, "spruce_slab[type=bottom,waterlogged=false]")
        p.set(4, 0, z, flat), p.set(4, 1, z, ware), p.set(5, 0, z, FLAP)
    p.set(4, 0, edge, flat)
    p.set(6, 0, edge, "barrel[facing=up]"), p.set(6, 1, edge, "lantern[hanging=false]")


def market():
    p = Piece(7, 9, 13, air=False)
    wing(p, 0, 3, 0, ("melon", "pumpkin", "hay_block[axis=x]"), "spruce_planks")
    wing(p, 9, 12, 12, ("light_blue_carpet", "orange_carpet", "lime_carpet"), "barrel[facing=up]")
    counter(p)
    for x, y, z, ware in ((2, 0, 1, "hay_block[axis=x]"), (2, 0, 2, "melon"), (2, 1, 1, "pumpkin"), (2, 0, 9, "blue_wool"),
                          (2, 1, 9, "yellow_wool"), (2, 0, 10, "white_wool"), (2, 0, 11, "barrel[facing=east]"),
                          (2, 1, 11, "barrel[facing=up]")):
        p.set(x, y, z, ware)
    return p
