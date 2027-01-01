#!/usr/bin/env python3
"""Bâtit les pièces des ports pirates : taverne, halle, maisons, fort, nid d'épaves, navire amarré…

    python3 scripts/batir_ports.py [pirates-1.20.1-1.9.3-forge.jar]

Écrit des structures Minecraft dans data/waterline/structures/port, l'étal du charpentier dans
structures/etal, le marché et le phare des îles dans structures/ile. Bibliothèque standard seulement, et
aucun tirage qui change : relancer le script redonne les mêmes pièces.

Port-Braise est dessiné dans ports/braise.py, Fort-Galet dans ports/galet.py. Les deux navires et les épaves
du Nid viennent de Valkyrien Pirates (licence MIT, voir META-INF/LICENSE-ValkyrienPirates.txt). Sans son
jar, tiré de https://modrinth.com/mod/valkyrien-pirates, ils restent tels qu'ils sont.
"""
import sys, zipfile

from ports import braise, corps, etal, fort, marche, navires, phare, posada, repaire, sirene, villa


def towns():
    """Les ouvrages des deux ports. Un même nom prend la même place au sol des deux côtés : on complète le plus petit."""
    wood, stone = repaire.style(), villa.style(villa.WHITE, villa.EMBER)
    yield "taverne", sirene.tavern().loosen(), posada.posada().loosen()
    yield "entrepot", repaire.warehouse(), villa.customs()
    yield "forge", repaire.forge(), villa.smithy()
    for name, left, right in (("a", repaire.captain, villa.merchant), ("b", repaire.lookout, villa.fisher),
                              ("c", repaire.stilts, villa.gablet), ("d", repaire.twins, villa.bridge),
                              ("e", repaire.rigger, villa.corner), ("f", repaire.passage, villa.court)):
        yield f"maison_{name}", left(), right()
    yield "etal_a", corps.stall(wood, "red", repaire.GOODS, "marchand"), corps.stall(stone, "blue", villa.GOODS, "marchand")
    yield "etal_b", corps.stall(wood, "brown", repaire.CLOTH, None, 1), corps.stall(stone, "yellow", villa.CLOTH, None, 1)
    yield "puits", corps.well(repaire.style(repaire.SHINGLE, repaire.DARKRIM)), corps.well(stone)
    yield "gibet", corps.gallows(wood), corps.gallows(stone)
    yield "phare", repaire.beacon(), villa.beacon()
    yield "grue", braise.crane(), braise.crane()


def main():
    for name, left, right in towns():
        room = [max(left.size[i], right.size[i]) for i in (0, 2)]
        left.fit(*room).save(f"{name}_braise")
        right.fit(*room).save(f"{name}_galet")
    repaire.shipyard().save("chantier_braise")
    villa.church().save("eglise_galet")
    fort.fort().save("fort_galet")
    for place in etal.COLOURS:
        etal.stall(place).save(place, "etal")
    marche.market().save("marche", "ile")
    phare.lighthouse().save("phare", "ile")
    if len(sys.argv) > 1:
        with zipfile.ZipFile(sys.argv[1]) as archive:
            for name, (source, waterline, hull) in navires.SHIPS.items():
                navires.moored(archive, source, waterline, hull).save(name)
            navires.nest(archive).save("nid_braise")


if __name__ == "__main__":
    main()
