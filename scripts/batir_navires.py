#!/usr/bin/env python3
"""Arme les navires qui mènent leur propre route : le pirate et le marchand.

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


def rig(cells, black, working):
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
    pairs = sorted((-drop(*at), at) for at in tops if at[0] < AXIS and (2 * AXIS - at[0], *at[1:]) in tops
                   and drop(*at) == drop(2 * AXIS - at[0], *at[1:]))
    for drops, (x, y, z) in pairs:
        gain = 2 * min(8, -drops - 1)
        if 0 < gain <= working:
            working -= gain
            for side in (x, 2 * AXIS - x):
                cells[side, y, z] = "waterline:yard", {"axis": "x"}


def flag(cells, x, y, z):
    """Le grand pavillon au bout du grand mât. Marqué : il n'est à personne, il ne tombe donc pas quand on le casse."""
    for at in [at for at in cells if at[0] == x and at[1] >= y and at[2] == z]:
        del cells[at]
    cells[x, y, z] = "waterline:great_flag", {}
    return {(x, y, z): {"id": "waterline:great_flag", "season": 1, "piece": "pavillon", "pirate": 1}}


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


def launch(cells, name, marks, data):
    piece = Piece(1 + max(x for x, _, _ in cells), 1 + max(y for _, y, _ in cells), 1 + max(z for _, _, z in cells),
                  air=False)
    for at, (kind, props) in cells.items():
        if not kind.endswith(AIR):
            props = {k: v for k, v in props.items() if k != "waterlogged"}
            piece.cells[at] = kind if ":" in kind else "minecraft:" + kind, tuple(sorted(props.items()))
    piece.data.update(data)
    for role, places in marks.items():
        for x, y, z in places:
            under = piece.cells.get((x, y - 1, z), ("",))[0]
            # La cale est refaite, creuse et close : ceux qui s'y tenaient restent à quai.
            if (x, y, z) not in piece.cells and under and not under.endswith(THIN + ("lantern", "carpet")):
                piece.dweller(x, y, z, role)
    piece.save(name, "mer")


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
    return cells, marks, flag(cells, AXIS, 38, 22)


def merchant(archive):
    """Le brick de commerce : deux mâts, voiles blanches, pas un canon."""
    cells = plan(archive, "hispaniola")
    marks = posts(cells, 3, 1)
    furnish(cells, "spruce_planks", False)
    cells = deepen(cells, 3, 1)
    careen(cells, "spruce_planks", 6, [(7, 1, z) for z in range(20, 30)], (17, 24, 31), range(2, 6))
    rig(cells, False, 16)
    for at, (kind, _) in list(cells.items()):
        if kind == "black_wool":
            cells[at] = "blue_wool", {}  # ses flammes étaient noires : on l'aurait pris pour l'autre
    return cells, marks, {}


def posts(cells, at, layers):
    """Où se tenaient leurs marins et leurs coffres, une fois la carène rehaussée par « deepen »."""
    def places(*kinds):
        return sorted((x, y + layers * (y > at), z) for (x, y, z), (kind, _) in cells.items() if kind.endswith(kinds))

    return {"marin": places("crew_spawner_block"), "caisse": places("chest", "barrel")}


if __name__ == "__main__":
    with zipfile.ZipFile(sys.argv[1]) as source:
        for name, build in (("pirate", pirate), ("marchand", merchant)):
            hull, marks, data = build(source)
            launch(hull, name, marks, data)
            print(name, len(hull), "blocs")
