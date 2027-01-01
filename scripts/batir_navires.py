#!/usr/bin/env python3
"""Arme les navires qui mènent leur propre route, le pirate et le marchand, et ceux que vend le chantier naval.

    python3 scripts/batir_navires.py pirates-1.20.1-1.9.3-forge.jar

Leurs plans viennent de Valkyrien Pirates (licence MIT, voir META-INF/LICENSE-ValkyrienPirates.txt), tiré de
https://modrinth.com/mod/valkyrien-pirates. Là-bas, des flotteurs les portent. Ici, un navire flotte par sa
coque : le script lui refait donc une carène creuse, cloisonnée, étanche et lestée, sans toucher à ses lignes.

Étrave au nord. Des repères disent au jeu où se tiennent les marins et où sont les caisses.
"""
import sys, zipfile

from ports.etabli import Piece, read_nbt, turn

THIN = ("fence", "ladder", "sign", "button", "lever", "pane", "bars", "wall", "torch", "banner", "chain")
AXIS = 7  # les deux plans font quinze blocs de large
AIR = ("air", "structure_void", "structure_block")


def plan(archive, name):
    """Les blocs d'un navire de Valkyrien Pirates, étrave au nord : {(x, y, z): (bloc, propriétés)}."""
    root = read_nbt(archive.read(f"data/pirates_eureka/structures/ship/{name}.nbt"))
    (sx, _, sz), cells = root["size"], {}
    for block in root["blocks"]:
        entry = root["palette"][block["state"]]
        if entry["Name"].endswith(AIR):
            continue
        x, y, z = block["pos"]
        props = dict(entry.get("Properties", {}))
        for _ in range(3 if sx > sz else 2):  # l'étrave regardait à l'est, ou au sud
            props = turn(props)
        cells[(z, y, sx - 1 - x) if sx > sz else (sx - 1 - x, y, sz - 1 - z)] = entry["Name"].split(":")[1], props
    return cells


def outline(cells, y):
    """Par tranche de la couche y, les deux bords de la coque : {z: (bâbord, tribord)}."""
    rows = {}
    for (x, h, z), (kind, _) in cells.items():
        if h == y and not kind.endswith(AIR) and not kind.endswith(THIN):
            low, high = rows.get(z, (x, x))
            rows[z] = min(low, x), max(high, x)
    return rows


def careen(cells, wood, floor, ballast, bulkheads, full):
    """
    Refait la carène, de la quille à la couche « floor », qui devient un pont étanche. Le bordé garde ses blocs,
    ses trous se bouchent, l'intérieur se vide, et le lest va au plus bas. Les couches « full » prennent
    toute la largeur du pont : sous l'eau, cela ne se voit pas, et c'est ce qui tient un navire droit.
    """
    rows = [outline(cells, y) for y in range(floor + 1)]
    for y in full:
        rows[y] = rows[floor]

    def inside(x, y, z):
        return 0 <= y <= floor and z in rows[y] and rows[y][z][0] <= x <= rows[y][z][1]

    for y in range(floor + 1):
        for z, (low, high) in rows[y].items():
            for x in range(low, high + 1):
                open_side = any(not inside(x + a, y + b, z + c) for a, b, c in
                                ((1, 0, 0), (-1, 0, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)))
                kind = cells.get((x, y, z), ("air", {}))[0]
                if y == floor and not open_side:
                    cells[x, y, z] = wood.replace("planks", "slab"), {"type": "top"}  # étanche, et moitié moins lourd
                elif open_side or z in bulkheads:
                    if kind.endswith(AIR + THIN + ("floater", "ballast")) or not open_side:
                        cells[x, y, z] = wood, {}
                else:
                    cells.pop((x, y, z), None)
    for x, y, z in ballast:
        if inside(x, y, z):
            cells[x, y, z] = "iron_block", {}


def deepen(cells, at, layers):
    """
    Des couches de bordé en plus sous l'eau, copiées de la couche « at ». Un flotteur ne pèse rien, une vraie coque
    pèse son bois : il faut plus de carène pour porter les mêmes œuvres mortes à la même hauteur.
    """
    raised = {(x, y + layers * (y > at), z): cell for (x, y, z), cell in cells.items()}
    raised.update({(x, at + n, z): cell for (x, y, z), cell in cells.items() if y == at for n in range(1, layers + 1)})
    return raised


def rig(cells, black, working, axis=AXIS, gaff=False):
    """
    La toile devient celle du mod. Seules les chutes les plus longues, par paires, pendent à une vraie vergue et
    tirent le navire, jusqu'à « working » mètres carrés : toutes ensemble, elles le lanceraient à cent nœuds.
    """
    for at, (kind, _) in list(cells.items()):
        if kind in ("white_wool", "light_gray_wool"):
            cells[at] = cloth(black)

    def sail(x, y, z):
        return cells.get((x, y, z), ("",))[0] == "waterline:sail"

    def drop(x, y, z):
        return next(n for n in range(99) if not sail(x, y - n, z))

    tops = [at for at in cells if sail(*at) and not sail(at[0], at[1] + 1, at[2])]
    # Une voile aurique pend dans l'axe du navire : elle est sa propre paire, et sa vergue suit la quille.
    pairs = sorted((-drop(*at), at) for at in tops if at[0] < axis + gaff and (2 * axis - at[0], *at[1:]) in tops
                   and drop(*at) == drop(2 * axis - at[0], *at[1:]))
    for drops, (x, y, z) in pairs:
        sides = {x, 2 * axis - x}
        gain = len(sides) * min(8, -drops - 1)
        if 0 < gain <= working:
            working -= gain
            for side in sides:
                cells[side, y, z] = "waterline:yard", {"axis": "x" if len(sides) > 1 else "z"}


def flag(cells, x, y, z, corps="pirate"):
    """Le grand pavillon au bout du grand mât. Marqué : il n'est à personne, il ne tombe donc pas quand on le casse."""
    for at in [at for at in cells if at[0] == x and at[1] >= y and at[2] == z]:
        del cells[at]
    cells[x, y, z] = "waterline:great_flag", {}
    return {(x, y, z): {"id": "waterline:great_flag", "season": 1, "piece": "pavillon", corps: 1}}


def furnish(cells, wood, armed):
    """Ce que le jeu fournit lui-même : barre, canons. Le reste du mobilier de l'autre mod s'en va."""
    for at, (kind, props) in list(cells.items()):
        if kind == "dispenser_cannon_block":
            cells[at] = ("waterline:cannon", {"facing": props["facing"]}) if armed else (wood, {})
        elif kind.endswith("_ship_helm"):
            cells[at] = "waterline:helm", {"facing": "south"}
        elif kind in ("floater", "ballast", "raw_gold_block"):
            cells[at] = wood, {}
        elif kind == "nether_brick_wall":
            cells[at] = "dark_oak_fence", {}
        elif kind.endswith("_log"):
            cells[at] = "waterline:mast", {"axis": props.get("axis", "y")}  # un espar pèse moins qu'un tronc
        elif kind in ("stripped_dark_oak_wood", "spruce_wood"):
            cells[at] = "dark_oak_planks" if "dark" in kind else "spruce_planks", {}
        elif kind.endswith(("chest", "barrel", "bed", "note_block", "structure_block", "crew_spawner_block", "sign",
                            "cannon_priming_block", "motion_invoking_block", "ship_id_block", "stable_block",
                            "andesite", "deepslate", "ore", "furnace", "anvil", "cauldron", "smoker")):
            del cells[at]


def launch(cells, name, marks, data, folder="mer"):
    piece = Piece(1 + max(x for x, _, _ in cells), 1 + max(y for _, y, _ in cells), 1 + max(z for _, _, z in cells),
                  air=False)
    for at, (kind, props) in cells.items():
        if not kind.endswith(AIR):
            props = {k: v for k, v in props.items() if k != "waterlogged"}
            piece.cells[at] = kind if ":" in kind else "minecraft:" + kind, tuple(sorted(props.items()))
    for (x, y, z), (kind, _) in piece.cells.items():
        if kind == "waterline:helm" and ((x, y, z + 1) in piece.cells or (x, y + 1, z + 1) in piece.cells):
            raise SystemExit(f"{name} : le timonier n'a pas sa place derrière la barre")
    piece.data.update(data)
    for role, places in marks.items():
        for x, y, z in places:
            under = piece.cells.get((x, y - 1, z), ("",))[0]
            # La cale est refaite, creuse et close : ceux qui s'y tenaient restent à quai.
            if (x, y, z) not in piece.cells and under and not under.endswith(THIN + ("lantern", "carpet")):
                piece.dweller(x, y, z, role)
    piece.save(name, folder)


def cloth(black):
    return "waterline:sail", {"hoisted": "true", "integrity": "4", "black": str(black).lower()}


def pirate(archive):
    """La Murène : coque noire, voiles noires, six pièces."""
    cells = plan(archive, "deep-sea-moray")
    marks = posts(cells, 2, 4)
    furnish(cells, "dark_oak_planks", True)
    cells = deepen(cells, 2, 4)
    careen(cells, "dark_oak_planks", 7, [(7, 1, z) for z in range(14, 22)], (14, 21), range(1, 7))
    rig(cells, True, 40)
    data = flag(cells, AXIS, 38, 22)
    return prow(cells, "faucheur", (7, 11, 4)), marks, data


def merchant(archive, layers=1, ballast=tuple((7, 1, z) for z in range(20, 30)), sails=16):
    """Le brick de commerce : deux mâts, voiles blanches, pas un canon. Plus de couches, plus de cale."""
    cells = plan(archive, "hispaniola")
    marks = posts(cells, 3, layers)
    furnish(cells, "spruce_planks", False)
    cells = deepen(cells, 3, layers)
    floor = 5 + layers
    careen(cells, "spruce_planks", floor, ballast, (17, 24, 31), range(2, floor))
    rig(cells, False, sails)
    for at, (kind, _) in list(cells.items()):
        if kind == "black_wool":
            cells[at] = "blue_wool", {}  # ses flammes étaient noires : on l'aurait pris pour l'autre
    return prow(cells, "sirene", (7, 6 + layers, 9), [(7, 6 + layers, 10)]), marks, {}


def royal(archive):
    """La frégate de la Marine royale : deux mâts, dix pièces, voiles blanches et bande ocre à hauteur des sabords."""
    cells = plan(archive, "midnight-barracuda")
    marks = posts(cells, 3, 4)
    furnish(cells, "dark_oak_planks", True)
    cells = deepen(cells, 3, 4)
    careen(cells, "dark_oak_planks", 8, [(x, 1, z) for x in (7, 9) for z in range(21, 35)], (13, 22, 31, 39), range(2, 8))
    rig(cells, False, 60, 8)
    guns = [y for (_, y, _), (kind, _) in cells.items() if kind == "waterline:cannon"]
    band = max(set(guns), key=guns.count)
    for (x, y, z), (kind, props) in list(cells.items()):
        if band - 1 <= y <= band + 1 and kind == "dark_oak_planks" and not {(x - 1, y, z), (x + 1, y, z)} <= cells.keys():
            cells[x, y, z] = "bamboo_planks" if y < band + 1 else "birch_planks", props
        elif kind == "black_wool":
            cells[x, y, z] = "blue_wool", {}
    data = flag(cells, 8, 46, 32, "marine")
    return prow(cells, "lion", (8, 10, 7), [(8, 10, 8), (8, 10, 9)]), marks, data


# ---------------------------------------------------------------------- à vendre

def anchor(cells, floor, axis, near, room=0):
    """L'ancre sur le pont, au plus près de l'étrave, là où un joueur peut l'atteindre. « room » cases libres derrière elle."""
    for z in range(near, near + 30):
        for x in (axis - 1, axis + 1, axis, axis - 2, axis + 2)[:5 if room else 3]:
            free = all((x, floor + up, z + back) not in cells for up in (1, 2) for back in range(room + 1))
            if free and cells.get((x, floor, z), ("",))[0].endswith(("planks", "slab")):
                cells[x, floor + 1, z] = "waterline:anchor", {}
                return cells
    raise ValueError("nulle place pour l'ancre")


def prow(cells, figure, at, knee=()):
    """
    La figure de proue, un bloc devant l'étrave, tournée vers le large. « knee » : la guibre, les planches qui la
    portent quand la coque s'arrête trop tôt. Si elle sort du plan, tout le navire recule d'une case.
    """
    for spot in knee:
        cells[spot] = "dark_oak_planks", {}
    x, y, z = at
    if at in cells or not cells.get((x, y, z + 1), ("",))[0].endswith(("planks", "stairs", "slab", "wood", "copper")):
        raise ValueError(f"{figure} : rien pour la porter en {at}, ou la place est prise")
    cells[at] = f"waterline:proue_{figure}", {"facing": "north"}
    return {(x, y, z + 1): cell for (x, y, z), cell in cells.items()} if z < 0 else cells


def shove(cells, near, top, up, ahead):
    """Pousse au bout du beaupré la petite voile qui pendait devant l'étrave : la figure de proue prend sa place."""
    sprit = [at for at, (kind, props) in cells.items() if at[2] <= near and at[1] <= top
             and (kind == "waterline:sail" or kind in ("waterline:mast", "waterline:yard") and props["axis"] == "x")]
    for (x, y, z), cell in [(at, cells.pop(at)) for at in sprit]:
        cells[x, y + up, z - ahead] = cell


def pinnace(archive):
    """La pinasse : un mât, une voile, de quoi partir seul dès le premier soir."""
    cells = plan(archive, "barnacle-hopper")
    furnish(cells, "spruce_planks", False)
    for at, (kind, _) in list(cells.items()):
        if at[1] <= 1 and kind.endswith("trapdoor"):
            cells[at] = "spruce_planks", {}  # ses mantelets restaient ouverts sous l'eau
    cells = deepen(cells, 1, 3)
    careen(cells, "spruce_planks", 4, [(4, 1, 10), (4, 1, 12)], (11,), range(1, 4))
    # Leur barque a une voile roulée et le pont à ras de l'eau : une vraie voile carrée, un liston et des pavois.
    mast = max((y, z) for (x, y, z), (kind, _) in cells.items() if x == 4 and kind in ("dark_oak_fence", "waterline:mast"))[1]
    for at in [at for at in cells if at[1] > 6]:
        del cells[at]
    for y in range(5, 18):
        cells[4, y, mast] = "waterline:mast", {"axis": "y"}
    for x in range(1, 8):
        # Les bouts de la vergue sont de simples espars : toute la toile ensemble la ferait voler.
        cells[x, 16, mast - 1] = ("waterline:yard" if 3 <= x <= 5 else "waterline:mast"), {"axis": "x"}
        for y in range(9 if 2 <= x <= 6 else 10, 16):
            cells[x, y, mast - 1] = cloth(False)
    for x in range(5, 8):
        cells[4, 18, mast + x - 5] = "blue_wool", {}
    deck = outline(cells, 4)
    for z, (low, high) in deck.items():
        for x in {low, high}:
            cells[x, 4, z] = "dark_oak_planks", {}
            # Aux deux pointes, un pavois prendrait la place du timonier.
            if (x, 5, z) not in cells and low < high:
                cells[x, 5, z] = "spruce_trapdoor", {"facing": "east" if x == low else "west", "half": "bottom",
                                                     "open": "true", "powered": "false"}
    return prow(anchor(cells, 4, 4, 3), "dauphin", (4, 5, -1))


def cutter(archive):
    """Le cotre : une grande voile aurique, trois pièces par bord."""
    cells = plan(archive, "antelope")
    furnish(cells, "spruce_planks", True)
    cells = deepen(cells, 2, 3)
    careen(cells, "spruce_planks", 7, [(5, 1, z) for z in range(24, 32)], (24, 33), range(2, 7))
    rig(cells, False, 30, 5, gaff=True)
    return prow(anchor(cells, 7, 5, 14), "hippocampe", (5, 6, 16))


def trader(archive):
    """Le brick de commerce, celui que croisent les joueurs, plus haut sur l'eau, avec une ancre."""
    # Lesté sur l'avant : le château arrière le faisait asseoir sur sa poupe, le pont dans l'eau.
    cells, _, _ = merchant(archive, 5, [(x, y, z) for x in (6, 7, 8) for y in (2, 3) for z in range(11, 15)], 30)
    return anchor(cells, 10, AXIS, 8)


def threemaster(archive):
    """Le trois-mâts de guerre : dix pièces par bord, et ce qu'il faut de monde pour les servir."""
    cells = plan(archive, "queen-annes-revenge")
    furnish(cells, "spruce_planks", True)
    cells = deepen(cells, 3, 2)
    careen(cells, "spruce_planks", 7, [(9, 1, z) for z in range(20, 36)], (19, 26, 33), range(2, 7))
    rig(cells, False, 60, 9)
    shove(cells, 5, 12, 2, 3)
    return prow(anchor(cells, 7, 9, 10), "serpent", (9, 9, 6), [(9, 9, 7)])


def sloop(archive):
    """Le sloop : deux petits mâts, deux pièces par bord. Le premier navire d'un petit équipage."""
    cells = plan(archive, "anetum-contatum")
    repaint(cells, {"oxidized_cut_copper": "oak", "acacia": "oak", "mangrove": "oak", "brown_terracotta": "oak_planks",
                    "brown_concrete": "oak_planks", **CLUTTER})
    furnish(cells, "spruce_planks", True)
    cells = deepen(cells, 2, 2)
    careen(cells, "spruce_planks", 7, [(6, 1, z) for z in range(9, 18)], (10, 17), range(3, 7))
    # Leurs voiles étaient brassées de travers, donc sans prise pour nos vergues : on regrée, deux voiles carrées.
    masts = (7, 13)
    for at in [at for at in cells if at[1] > (13 if at[2] < 18 else 16) or cells[at][0].endswith("wool")]:
        del cells[at]
    square(cells, 6, masts[0], 8, 22, 3, 11)
    square(cells, 6, masts[1], 8, 27, 4, 12)
    cells = trim(cells)
    return prow(anchor(cells, 7, 6, 2, 2), "espadon", (6, 7, -1))


def corvette(archive):
    """La corvette : cinq pièces par bord sous une grande voile aurique, faite pour rattraper."""
    cells = about(plan(archive, "revenge"))
    repaint(cells, CLUTTER)
    furnish(cells, "spruce_planks", True)
    cells = deepen(cells, 2, 6)
    careen(cells, "spruce_planks", 10, [(x, 1, z) for x in (6, 7, 8) for z in range(20, 28)], (20, 29), range(1, 10))
    rig(cells, False, 40, 7, gaff=True)
    cells[7, 11, 30] = cells.pop((7, 11, 31))  # un pas en avant : le timonier était coincé contre la cabine
    return prow(anchor(cells, 10, 7, 14, 2), "loup", (7, 9, 12))


def frigate(archive):
    """La frégate : trois mâts, huit pièces par bord, la coque rouge et haute."""
    cells = about(plan(archive, "whydah"))
    repaint(cells, CLUTTER)
    furnish(cells, "spruce_planks", True)
    cells = deepen(cells, 3, 3)
    careen(cells, "spruce_planks", 9, [(9, 1, z) for z in range(24, 46)], (22, 30, 38, 46), range(2, 9))
    rig(cells, False, 70, 9)
    shove(cells, 9, 17, 2, 2)
    return prow(anchor(cells, 10, 9, 14, 2), "lion", (9, 9, 11), [(9, 9, 12), (9, 9, 13)])


def galleon(archive):
    """Le galion : quatre mâts, soixante-douze blocs. Leur vaisseau fantôme, rendu aux vivants et rallongé."""
    cells = about(plan(archive, "the-phantom-leviathan"))
    repaint(cells, {"warped_hyphae": "dark_oak_planks", "stripped_warped_hyphae": "dark_oak_planks",
                    "warped_hanging_sign": None, "warped": "dark_oak", "bone_block": "birch_planks",
                    "smooth_quartz_": "birch_", "smooth_quartz": "birch_planks", "quartz_pillar": "birch_planks",
                    "prismarine_slab": "spruce_slab", "dark_prismarine_slab": "spruce_slab",
                    "prismarine_wall": "dark_oak_fence", "prismarine_brick_stairs": "spruce_stairs",
                    "prismarine_stairs": "spruce_stairs", "dark_prismarine": "spruce_planks",
                    "prismarine": "spruce_planks", "soul_lantern": "lantern", "black_wool": "white_wool",
                    "gray_wool": "white_wool", "gray_carpet": "red_carpet", "black_carpet": "red_carpet",
                    "light_gray_carpet": "red_carpet", "cyan_carpet": "red_carpet", "blue_carpet": "red_carpet",
                    "gray_stained_glass": "glass", "crimson_hyphae": "dark_oak_planks", "netherite_block": "dark_oak_planks",
                    "coal_block": "dark_oak_planks", "raw_iron_block": "dark_oak_planks",
                    "dried_kelp_block": "dark_oak_planks", **dict.fromkeys(
                        ("dead_", "sculk", "twisting", "tripwire", "cobweb", "wither", "skeleton", "potted", "lightning",
                         "sea_lantern"))})
    furnish(cells, "dark_oak_planks", True)
    cells = deepen(lengthen(cells, 21, 36), 3, 1)
    careen(cells, "dark_oak_planks", 9, [(x, 2, z) for x in (10, 11, 12) for z in range(16, 34)], (24, 34, 44, 54),
           range(2, 9))
    mend(cells, 11)
    rig(cells, False, 116, 11)
    return prow(anchor(cells, 12, 11, 15, 2), "victoire", (11, 12, 0))


def square(cells, axis, mast, foot, head, half, low):
    """Un mât et sa voile carrée, de la vergue à la bordure. Les bouts de vergue sont de simples espars."""
    for y in range(foot, head + 1):
        cells[axis, y, mast] = "waterline:mast", {"axis": "y"}
    for x in range(axis - half, axis + half + 1):
        cells[x, head - 2, mast - 1] = ("waterline:yard" if abs(x - axis) < 2 else "waterline:mast"), {"axis": "x"}
        for y in range(low + (abs(x - axis) == half), head - 2):
            cells[x, y, mast - 1] = cloth(False)
    for z in range(3):
        cells[axis, head + 1, mast + z] = "blue_wool", {}


def about(cells):
    """Demi-tour : certains de leurs plans ont l'étrave au sud."""
    wide, deep = max(x for x, _, _ in cells), max(z for _, _, z in cells)
    return {(wide - x, y, deep - z): (kind, turn(turn(props))) for (x, y, z), (kind, props) in cells.items()}


# Ce que d'autres navires avaient à bord, et que le mod ne connaît pas ou n'a pas à offrir.
CLUTTER = dict.fromkeys(("polished_deepslate", "emerald_block", "gold_block", "melon", "anchor"))


def repaint(cells, colours):
    """Change les matières. {début du nom: nouveau début}, ou None pour les retirer."""
    for at, (kind, props) in list(cells.items()):
        for old, new in colours.items():
            if kind.startswith(old):
                if new is None:
                    del cells[at]
                else:
                    cells[at] = new + kind[len(old):], props
                break


def mend(cells, axis):
    """Recoud des voiles en lambeaux : pareilles des deux bords, sans trou."""
    wool = "white_wool", {}
    for (x, y, z), (kind, _) in list(cells.items()):
        if kind == "white_wool":
            cells.setdefault((2 * axis - x, y, z), wool)
    for step in ((1, 0, 0), (0, 1, 0)):
        for at, (kind, _) in list(cells.items()):
            if kind != "white_wool":
                continue
            gap = []
            for n in range(1, 24):
                spot = tuple(c + n * d for c, d in zip(at, step))
                if spot in cells:
                    if cells[spot][0] == "white_wool":
                        cells.update(dict.fromkeys(gap, wool))
                    break
                gap.append(spot)


def lengthen(cells, start, stop):
    """
    Répète la tranche de coque de « start » à « stop », mât et voiles compris : un mât de plus, la même ligne.
    Les haubans qui n'aboutissent plus nulle part s'en vont.
    """
    more = stop - start
    longer = {(x, y, z + more * (z >= stop)): cell for (x, y, z), cell in cells.items()}
    longer.update({(x, y, z + more): cell for (x, y, z), cell in cells.items() if start <= z < stop})
    return trim(longer)


def trim(cells):
    """Ne garde que ce qui tient à la coque, même par un coin."""
    kept = {min(cells, key=lambda at: (at[1], abs(at[2] - max(z for _, _, z in cells) // 2)))}
    front = list(kept)
    while front:
        x, y, z = front.pop()
        for a in (-1, 0, 1):
            for b in (-1, 0, 1):
                for c in (-1, 0, 1):
                    at = x + a, y + b, z + c
                    if at in cells and at not in kept:
                        kept.add(at)
                        front.append(at)
    return {at: cell for at, cell in cells.items() if at in kept}


def yawl(_):
    """La yole : une coque ouverte de onze blocs, un mât, une voile. Dessinée ici, trop petite pour leurs plans."""
    halves = {0: 0, 1: 1, 2: 1, 3: 2, 4: 2, 5: 2, 6: 2, 7: 2, 8: 2, 9: 2, 10: 1}
    cells = {}
    for y in range(4):
        for z, half in halves.items():
            half = min(half, 1 + y) if z else 0
            for x in range(2 - half, 3 + half):
                side = abs(x - 2) == half or z in (0, 10) or abs(x - 2) > halves[z + 1] or abs(x - 2) > halves[z - 1]
                if y == 0 or side:
                    cells[x, y, z] = "spruce_planks" if y < 3 else "dark_oak_planks", {}
                elif y == 3:
                    cells[x, y, z] = "spruce_slab", {"type": "top"}
    square(cells, 2, 4, 1, 12, 2, 6)
    cells[2, 4, 8] = "waterline:helm", {"facing": "south"}
    cells[2, 1, 6] = "iron_block", {}
    for z in range(3, 10):
        for x, facing in ((2 - halves[z], "east"), (2 + halves[z], "west")):
            cells[x, 4, z] = "spruce_trapdoor", {"facing": facing, "half": "bottom", "open": "true", "powered": "false"}
    cells[2, 4, 1] = "waterline:anchor", {}
    return prow(cells, "goeland", (2, 3, -1))


def posts(cells, at, layers):
    """Où se tenaient leurs marins et leurs coffres, une fois la carène rehaussée par « deepen »."""
    def places(*kinds):
        return sorted((x, y + layers * (y > at), z) for (x, y, z), (kind, _) in cells.items() if kind.endswith(kinds))

    return {"marin": places("crew_spawner_block"), "caisse": places("chest", "barrel")}


if __name__ == "__main__":
    with zipfile.ZipFile(sys.argv[1]) as source:
        for name, build in (("pirate", pirate), ("marchand", merchant), ("marine", royal)):
            hull, marks, data = build(source)
            launch(hull, name, marks, data)
            print(name, len(hull), "blocs")
        for name, build in (("pinasse", pinnace), ("cotre", cutter), ("brick", trader), ("trois_mats", threemaster),
                            ("yole", yawl), ("sloop", sloop), ("corvette", corvette), ("fregate", frigate),
                            ("galion", galleon)):
            hull = build(source)
            launch(hull, name, {}, {}, "chantier")
            print(name, len(hull), "blocs")
