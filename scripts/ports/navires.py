"""Les navires de Valkyrien Pirates (licence MIT, voir META-INF/LICENSE-ValkyrienPirates.txt) : amarrés au
ponton, ou empilés en épaves pour faire le Nid."""
import math
from .etabli import *

SHIPS = {"navire_braise": ("queen-annes-revenge", 5, "minecraft:dark_oak_planks"),
         "navire_galet": ("whydah", 5, "minecraft:mangrove_planks")}
FLAGS = {"queen-annes-revenge": "crane", "whydah": "marine"}
DYED = ("black_wool", "red_wool", "yellow_wool")


def ship(archive, name, hull):
    """Les blocs d'un navire, traduits en blocs de Minecraft. Ni équipage, ni coffre."""
    root = read_nbt(archive.read(f"data/pirates_eureka/structures/ship/{name}.nbt"))
    solid = {}
    for block in root["blocks"]:
        entry = root["palette"][block["state"]]
        kind, props = entry["Name"], dict(entry.get("Properties", {}))
        short = kind.split(":")[1]
        if short in ("floater", "raw_gold_block"):
            kind, props = hull, {"axis": "x"} if "wood" in hull else {}
        elif short == "dispenser_cannon_block":
            kind, props = "waterline:cannon", {"facing": props["facing"]}
        elif short in ("chest", "trapped_chest", "note_block", "dispenser"):
            kind, props = "minecraft:barrel", {"facing": "up"}
        elif short.endswith("_ship_helm"):
            kind, props = "waterline:helm", {"facing": props["facing"]}
        elif not kind.startswith("minecraft:") or short.endswith(("air", "_bed", "structure_void", "structure_block")):
            continue
        if short == "white_wool" and cloud(*block["pos"], 4, 43) < .42:
            kind = "minecraft:light_gray_wool"  # la toile a vu du pays
        elif short == "blue_wool":
            kind = "minecraft:yellow_wool"
        props.pop("waterlogged", None)
        solid[tuple(block["pos"])] = kind, props
    return root["size"], solid


def moored(archive, name, waterline, hull):
    """
    Un navire à quai, étrave vers +x. Il ne naviguera pas.

    waterline : la dernière couche sous l'eau. Dessous, l'intérieur de la coque est mis au sec.
    """
    (sx, sy, sz), solid = ship(archive, name, hull)
    turned = sx < sz  # l'étrave de celui-ci regarde au sud : trois quarts de tour la mènent à l'est
    piece = Piece(sz if turned else sx, sy, sx if turned else sz, air=False)
    for y in range(waterline + 1):
        layer = {(x, z) for x, h, z in solid if h == y}
        outside, queue = set(), [(-1, -1)]
        while queue:
            x, z = queue.pop()
            if (x, z) in outside or (x, z) in layer or not (-1 <= x <= sx and -1 <= z <= sz):
                continue
            outside.add((x, z))
            queue += [(x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)]
        for x in range(sx):
            for z in range(sz):
                if (x, z) not in layer and (x, z) not in outside:
                    solid[x, y, z] = "minecraft:air", {}
    for (x, y, z), (kind, props) in solid.items():
        if turned:
            props = turn(turn(turn(props)))
            x, z = z, sx - 1 - x
        piece.cells[x, y, z] = kind, tuple(sorted(props.items()))
    hoist(piece, FLAGS[name])
    return piece


def hoist(piece, cloth):
    """Les pavillons en laine du modèle s'en vont ; un vrai flotte en haut du plus grand mât, comme sur les navires des joueurs."""
    def kind(at):
        return piece.cells.get(at, ("minecraft:air", ()))[0].split(":")[1]

    def near(x, y, z):
        return [(x + a, y + b, z + c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1)]

    cloths = {at for at in piece.cells if at[1] > 12 and kind(at).endswith("_wool")}  # plus bas, c'est la coque
    while cloths:
        flag, queue = set(), [next(iter(cloths))]
        while queue:
            at = queue.pop()
            if at in cloths:
                cloths.remove(at), flag.add(at)
                queue += near(*at)
        if len(flag) < 40 and any(kind(at) in DYED for at in flag):  # une voile est bien plus grande
            for at in flag:
                del piece.cells[at]
    x, y, z = max((at for at in piece.cells if not kind(at).endswith(("air", "wool"))), key=lambda at: at[1])
    piece.size = piece.size[0], max(piece.size[1], y + 2), piece.size[2]
    piece.flag(x, y + 1, z, cloth)


# ---------------------------------------------------------------------- le Nid

SHORE = blend(("stone", 5), ("andesite", 3), ("cobblestone", 2), ("mossy_cobblestone", 2), ("tuff", 1))
WRECK = blend(("dark_oak_planks", 5), ("spruce_planks", 3), ("stripped_dark_oak_wood", 2), salt=6)


def plain(kind, props):
    """Un navire tourné de travers ne garde que des blocs pleins, et sa toile part en lambeaux."""
    short = kind.split(":")[1]
    if short.endswith(("_stairs", "_slab")):
        wood = short.rsplit("_", 1)[0]
        return f"{wood}_planks" if wood in ("spruce", "dark_oak", "oak", "mangrove", "birch", "jungle") else "spruce_planks"
    if short.endswith(("_planks", "_wood", "_log")):
        return short.replace("_log", "_wood")
    if short.endswith("_wool"):
        return "wool"
    return None


def beach(p, cells, size, centre, yaw, pitch, roll, keep=lambda *_: True):
    """Pose une coque dans la pièce, tournée de ces angles en degrés autour de son milieu."""
    a, b, c = (math.radians(v) for v in (yaw, pitch, roll))
    middle = (size[0] / 2, size[1] * .18, size[2] / 2)
    sx, sy, sz = p.size
    for x in range(sx):
        for y in range(1, sy):
            for z in range(sz):
                u, v, w = x - centre[0], y - centre[1], z - centre[2]
                u, w = u * math.cos(a) + w * math.sin(a), -u * math.sin(a) + w * math.cos(a)
                u, v = u * math.cos(b) + v * math.sin(b), -u * math.sin(b) + v * math.cos(b)
                v, w = v * math.cos(c) + w * math.sin(c), -v * math.sin(c) + w * math.cos(c)
                at = (round(u + middle[0]), round(v + middle[1]), round(w + middle[2]))
                cell = cells.get(at)
                if cell is None or not keep(*at):
                    continue
                block = plain(*cell)
                if block == "wool":
                    if grain(x // 3, y // 5, z // 3, 41) < .7:
                        p.set(x, y, z, "light_gray_wool" if grain(x, y, z, 42) < .4 else "white_wool")
                elif block:
                    p.set(x, y, z, block + ("[axis=y]" if block.endswith("_wood") else ""))


def nest(archive):
    """
    Le Nid : les épaves de quatre navires, hissées sur un rocher, étayées et habitées, façon baie des Naufragés.
    Un escalier tourne autour du grand mât, de la grève à la hune.
    """
    p = Piece(47, 90, 47)
    c = 23
    for x in range(47):
        for z in range(47):
            far = math.hypot(x - c, z - c) + 5 * (grain(x // 5, 0, z // 5, 50) - .5)
            top = round(5.5 * (1 - (far / 22) ** 3)) if far < 22 else -1
            for y in range(top + 1):
                paint(p, x, y, z, SHORE)
    fleet = {name: ship(archive, name, "minecraft:spruce_planks")
             for name in ("midnight-barracuda", "whydah", "revenge", "queen-annes-revenge")}

    def lay(name, centre, yaw, pitch, roll, keep):
        size, cells = fleet[name]
        if name != "revenge":  # une seule garde ses voiles
            cells = {at: cell for at, cell in cells.items() if not cell[0].endswith("_wool")}
        beach(p, cells, size, centre, yaw, pitch, roll, keep)

    # Du plus bas au plus haut : la grande coque sur le roc, une deuxième en travers, une poupe dressée.
    lay("midnight-barracuda", (c, 11, c), 22, 0, 9, lambda x, y, z: y < 17)
    lay("whydah", (c + 1, 23, c), 38, 7, -8, lambda x, y, z: y < 16)
    lay("queen-annes-revenge", (c - 12, 16, c - 10), 118, 72, 0, lambda x, y, z: y < 17 and x > 14)
    lay("revenge", (c - 1, 35, c + 1), 150, -10, 6, lambda x, y, z: y < 34)
    trunk(p, c, 52)
    # La grotte qui mène de la rue à l'escalier.
    p.fill(c + 3, 0, c - 1, 46, 0, c + 1, "dirt_path")
    p.fill(c + 3, 1, c - 1, 46, 3, c + 1, "air")
    for x in (c + 6, c + 13):
        for z in (c - 2, c + 2):
            pillar(p, x, 0, 3, z, "stripped_dark_oak_log[axis=y]")
        p.fill(x, 4, c - 2, x, 4, c + 2, "dark_oak_log[axis=z]")
        lantern(p, x, 3, c)
    drift(p, c)
    props(p, c)
    hamlet(p)
    return p


def hamlet(p):
    """Le hameau accroché aux épaves : une tour de guet, deux cahutes, des aiguilles de roc, des palmiers."""
    from .corps import Mass, balcony, build, crag, glow, ivy, palm, Face
    from .repaire import BRICK, DARKRIM, LIME, MOSSY, ROCK, SHINGLE, style
    slate, wood = style(MOSSY, infill=BRICK, shutter="dark_oak"), style(SHINGLE, DARKRIM, LIME, "spruce")
    for n, (x, z, r, tall) in enumerate(((5, 23, 4, 13), (12, 40, 4.6, 17), (24, 43, 3.4, 9), (41, 9, 4, 11), (20, 4, 4.4, 15), (4, 10, 3, 7))):
        crag(p, x, z, r, r, tall, ROCK, 70 + n)
    tower = Mass(33, 39, 31, 37, 9, (5, 5, 4), roof="spire", over=1, salt=3, stone=1)
    hut = Mass(31, 39, 10, 16, 8, (4,), roof="x", over=1, salt=1, dormers=(("north", 35),))
    shack = Mass(6, 13, 27, 34, 9, (4,), roof="z", over=1, salt=2)
    build(p, [tower], slate), build(p, [hut, shack], wood)
    balcony(p, Face(p, "east", 40), 32, 36, 16, slate, 2, False)
    for m in (tower, hut, shack):
        glow(p, m, 5)
    for x, z, tall, lean, salt in ((42, 17, 11, (1, -1), 1), (42, 40, 10, (0, 1), 2), (9, 18, 14, (-2, 0), 3)):
        palm(p, x, 1, z, tall, lean, salt)
    ivy(p, Face(p, "south", 38), 33, 38, 4, 14, 1, 13)


def drift(p, c):
    """Ce qui ne tient à rien tombe à la mer : on ne garde que ce qui touche au rocher."""
    held, queue = set(), [(c, 0, c)]
    while queue:
        at = queue.pop()
        if at in held or not has(p, *at):
            continue
        held.add(at)
        x, y, z = at
        queue += [(x + a, y + b, z + d) for a in (-1, 0, 1) for b in (-1, 0, 1) for d in (-1, 0, 1)
                  if abs(a) + abs(b) + abs(d) in (1, 2)]
    for at in [at for at in p.cells if at not in held and has(p, *at)]:
        p.set(*at, "air")


def trunk(p, c, top):
    """Le mât maître et son escalier à vis, percé à travers les coques."""
    for y in range(1, top - 6):
        for x, z in disc(c, c, 3.3):
            p.set(x, y, z, "air")
    for x, z in disc(c, c, 3.3):
        paint(p, x, 0, z, WRECK)
    pillar(p, c, 0, top + 9, c, "stripped_dark_oak_log[axis=y]")
    for i in range((top - 7) * 2):
        angle = i * math.pi / 6
        y = 1 + i // 2
        for r in (1, 2, 2.9):
            x, z = round(c + r * math.cos(angle)), round(c + r * math.sin(angle))
            if (x, z) != (c, c) and not has(p, x, y, z):
                p.set(x, y, z, f"spruce_slab[type={'top' if i % 2 else 'bottom'}]")
        if i % 10 == 0:
            x, z = round(c + 3.3 * math.cos(angle)), round(c + 3.3 * math.sin(angle))
            soft(p, x, y + 3, z, "dark_oak_planks")
            soft(p, x, y + 2, z, "lantern[hanging=true]")


def props(p, c):
    """Les étais, sous les coques, et des lanternes à tous les sabords."""
    for x in range(3, 44, 5):
        for z in range(3, 44, 5):
            if math.hypot(x - c, z - c) < 5:
                continue
            for y in range(7, 34):
                if has(p, x, y, z) and not has(p, x, y - 1, z):
                    low = y - 1
                    while low > 0 and not has(p, x, low, z):
                        low -= 1
                    if has(p, x, low, z) and 2 < y - low < 16:
                        pillar(p, x, low + 1, y - 1, z, "stripped_spruce_log[axis=y]")
                    break
    for x in range(1, 46):
        for z in range(1, 46):
            for y in range(6, 50):
                if has(p, x, y, z) and not has(p, x, y - 1, z) and not has(p, x, y - 2, z) \
                        and p.cells[x, y, z][0].endswith(("_planks", "_wood")) and grain(x, y, z, 61) < .035:
                    p.set(x, y - 1, z, "chain[axis=y]")
                    p.set(x, y - 2, z, "lantern[hanging=true]")
