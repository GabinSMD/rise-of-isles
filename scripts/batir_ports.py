#!/usr/bin/env python3
"""Bâtit les pièces des ports pirates : taverne, halle, maisons, fort, nid d'épaves, navire amarré…

    python3 scripts/batir_ports.py [pirates-1.20.1-1.9.3-forge.jar]

Écrit des structures Minecraft dans data/waterline/structures/port. Bibliothèque standard seulement, et
aucun tirage qui change : relancer le script redonne les mêmes pièces.

Port-Braise est dessiné dans ports/braise.py, Fort-Galet dans ports/galet.py. Les deux navires et les épaves
du Nid viennent de Valkyrien Pirates (licence MIT, voir META-INF/LICENSE-ValkyrienPirates.txt). Sans son
jar, tiré de https://modrinth.com/mod/valkyrien-pirates, ils restent tels qu'ils sont.
"""
import sys, zipfile

from ports import braise, galet, navires

FOOD = ("melon", "pumpkin", "hay_block[axis=y]", "barrel[facing=up]")
CLOTH = ("dried_kelp_block", "barrel[facing=up]", "loom[facing=east]", "white_wool")


def houses():
    """Six maisons par port, toutes différentes. La place au sol est la même des deux côtés."""
    yield "a_braise", braise.house(15, 13, 3, "pecheur", "white", net=True)
    yield "b_braise", braise.house(17, 15, 2, "pecheur", "red", along="z", balcony=True)
    yield "c_braise", braise.house(13, 13, 1, "matelot", "brown")
    yield "d_braise", braise.house(15, 13, 2, "pecheur", "gray", balcony=True)
    yield "e_braise", braise.house(13, 13, 3, "matelot", "red", along="z")
    yield "f_braise", braise.house(17, 13, 2, "pecheur", "white", net=True)
    yield "a_galet", galet.house(15, 13, galet.OCHRE, "pecheur", "white")
    yield "b_galet", galet.house(17, 15, galet.ROSE, "pecheur", "blue", shutter="warped", tower=True)
    yield "c_galet", galet.house(13, 13, galet.SEA, "matelot", "brown", floors=1)
    yield "d_galet", galet.house(15, 13, galet.RUST, "pecheur", "yellow", shutter="dark_oak")
    yield "e_galet", galet.house(13, 13, galet.WHITE, "matelot", "red", shutter="warped")
    yield "f_galet", galet.house(17, 13, galet.OCHRE, "pecheur", "blue", tower=True)


def main():
    for name, piece in houses():
        piece.save(f"maison_{name}")
    for name, port, first, second in (("braise", braise, "red", "brown"), ("galet", galet, "blue", "yellow")):
        port.tavern().save(f"taverne_{name}")
        port.warehouse().save(f"entrepot_{name}")
        port.smithy().save(f"forge_{name}")
        port.well().save(f"puits_{name}")
        port.lighthouse().save(f"phare_{name}")
        braise.crane().save(f"grue_{name}")
        braise.stall(first, FOOD, "marchand").save(f"etal_a_{name}")
        braise.stall(second, CLOTH, None).save(f"etal_b_{name}")
    braise.gallows().save("gibet_braise")
    braise.gallows(galet.PAVING).save("gibet_galet")
    braise.shipyard().save("chantier_braise")
    galet.church().save("eglise_galet")
    galet.fort().save("fort_galet")
    if len(sys.argv) > 1:
        with zipfile.ZipFile(sys.argv[1]) as archive:
            for name, (source, waterline, hull) in navires.SHIPS.items():
                navires.moored(archive, source, waterline, hull).save(name)
            navires.nest(archive).save("nid_braise")


if __name__ == "__main__":
    main()
