#!/usr/bin/env python3
"""Bâtit les pièces des ports pirates : taverne, entrepôt, maisons, phare, navire amarré…

    python3 scripts/batir_ports.py [pirates-1.20.1-1.9.3-forge.jar]

Écrit des structures Minecraft dans data/waterline/structures/port. Bibliothèque standard seulement, et
aucun tirage qui change : relancer le script redonne les mêmes pièces.

Les deux navires viennent de Valkyrien Pirates (licence MIT, voir META-INF/LICENSE-ValkyrienPirates.txt).
Sans son jar, tiré de https://modrinth.com/mod/valkyrien-pirates, ils restent tels qu'ils sont.

Repère d'une pièce : x va vers la façade, z est sa largeur, la couche 0 remplace le sol.
Une case absente ne change rien au monde ; dans une maison, tout le vide est de l'air.
"""
import gzip, io, pathlib, struct, sys, zipfile

OUT = pathlib.Path(__file__).resolve().parent.parent / "forge/src/main/resources/data/waterline/structures/port"
DATA_VERSION = 3465  # Minecraft 1.20.1
FACES = {"east": (1, 0), "west": (-1, 0), "south": (0, 1), "north": (0, -1)}


# ---------------------------------------------------------------------- le format de Minecraft

def read_nbt(raw):
    data = io.BytesIO(gzip.decompress(raw) if raw[:2] == b"\x1f\x8b" else raw)

    def take(fmt):
        return struct.unpack(">" + fmt, data.read(struct.calcsize(">" + fmt)))

    def text():
        return data.read(take("H")[0]).decode("utf-8", "replace")

    def value(kind):
        if kind in (1, 2, 3, 4, 5, 6):
            return take(" bhiqfd"[kind])[0]
        if kind == 8:
            return text()
        if kind == 9:
            inner, count = take("bi")
            return [value(inner) for _ in range(count)]
        if kind == 10:
            found = {}
            while (inner := take("b")[0]) != 0:
                name = text()
                found[name] = value(inner)
            return found
        return list(take(f"{take('i')[0]}{ {7: 'b', 11: 'i', 12: 'q'}[kind] }"))

    kind = take("b")[0]
    text()
    return value(kind)


def write_nbt(root):
    def text(s):
        raw = s.encode()
        return struct.pack(">H", len(raw)) + raw

    def kind(v):
        return 3 if isinstance(v, int) else 8 if isinstance(v, str) else 9 if isinstance(v, list) else 10

    def body(v):
        if isinstance(v, int):
            return struct.pack(">i", v)
        if isinstance(v, str):
            return text(v)
        if isinstance(v, list):
            return struct.pack(">bi", kind(v[0]) if v else 0, len(v)) + b"".join(map(body, v))
        return b"".join(struct.pack(">b", kind(x)) + text(k) + body(x) for k, x in v.items()) + b"\0"

    return gzip.compress(b"\x0a\0\0" + body(root), mtime=0)


def state(block):
    """« spruce_stairs[facing=east] » → nom complet et propriétés."""
    name, _, rest = block.partition("[")
    name = name if ":" in name else "minecraft:" + name
    return name, tuple(sorted(tuple(p.split("=")) for p in rest.rstrip("]").split(",") if p))


# ---------------------------------------------------------------------- l'établi

class Piece:
    def __init__(self, sx, sy, sz, air=True):
        self.size, self.cells, self.data = (sx, sy, sz), {}, {}
        if air:
            self.fill(0, 1, 0, sx - 1, sy - 1, sz - 1, "air")

    def set(self, x, y, z, block):
        sx, sy, sz = self.size
        if not (0 <= x < sx and 0 <= y < sy and 0 <= z < sz):
            raise ValueError(f"{block} hors de la pièce : {x}, {y}, {z}")
        self.data.pop((x, y, z), None)
        if block is None:
            self.cells.pop((x, y, z), None)
        else:
            self.cells[x, y, z] = state(block)

    def fill(self, x1, y1, z1, x2, y2, z2, block):
        for x in range(x1, x2 + 1):
            for y in range(y1, y2 + 1):
                for z in range(z1, z2 + 1):
                    self.set(x, y, z, block(x, y, z) if callable(block) else block)

    def door(self, x, y, z, wood, facing, hinge="left"):
        for half, up in (("lower", 0), ("upper", 1)):
            self.set(x, y + up, z, f"{wood}_door[facing={facing},half={half},hinge={hinge},open=false]")

    def bed(self, x, y, z, colour, facing):
        dx, dz = FACES[facing]
        self.set(x, y, z, f"{colour}_bed[facing={facing},part=foot]")
        self.set(x + dx, y, z + dz, f"{colour}_bed[facing={facing},part=head]")

    def dweller(self, x, y, z, role):
        """Un habitant naît ici : le jeu remplace ce repère par quelqu'un."""
        self.set(x, y, z, "structure_block[mode=data]")
        self.data[x, y, z] = {"id": "minecraft:structure_block", "mode": "DATA", "metadata": role}

    def save(self, name):
        # La hauteur demandée est large : on s'arrête au dernier vrai bloc.
        sx, _, sz = self.size
        top = max(y for (_, y, _), (kind, _) in self.cells.items() if kind != "minecraft:air")
        self.size = (sx, top + 1, sz)
        self.cells = {pos: cell for pos, cell in self.cells.items() if pos[1] <= top}
        palette, blocks = {}, []
        for pos in sorted(self.cells, key=lambda p: (p[1], p[0], p[2])):
            index = palette.setdefault(self.cells[pos], len(palette))
            block = {"pos": list(pos), "state": index}
            if pos in self.data:
                block["nbt"] = self.data[pos]
            blocks.append(block)
        root = {"DataVersion": DATA_VERSION, "size": list(self.size), "entities": [], "blocks": blocks,
                "palette": [{"Name": n, "Properties": dict(p)} if p else {"Name": n} for n, p in palette]}
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / f"{name}.nbt").write_bytes(write_nbt(root))
        print(f"{name} : {' × '.join(map(str, self.size))}, {len(blocks)} cases")


class Style:
    """Ce qui distingue un port de l'autre : Port-Braise est de bois et de rouge, Fort-Galet de pierre et de bleu."""

    def __init__(self, base, base_old, frame, wall, planks, roof, floor, accent, trim):
        self.base, self.base_old, self.frame, self.wall = base, base_old, frame, wall
        self.planks, self.roof, self.floor, self.accent, self.trim = planks, roof, floor, accent, trim

    def stone(self, x, y, z):
        """Une pierre sur quatre est moussue, toujours les mêmes."""
        return self.base_old if (x * 7 + y * 13 + z * 5) % 11 in (0, 4, 7) else self.base


BRAISE = Style("cobblestone", "mossy_cobblestone", "dark_oak_log", "white_terracotta", "spruce_planks", "dark_oak",
               "spruce_planks", "red", "spruce")
GALET = Style("stone_bricks", "mossy_stone_bricks", "spruce_log", "calcite", "oak_planks", "deepslate_tile",
              "oak_planks", "blue", "oak")


def gable(p, s, x1, x2, z1, z2, y, along="z", fill=True):
    """Un toit à deux pentes qui déborde d'une case ; son faîte suit « along »."""
    if along == "z":
        low, high, a, b, up, down = x1 - 1, x2 + 1, z1 - 1, z2 + 1, "east", "west"
    else:
        low, high, a, b, up, down = z1 - 1, z2 + 1, x1 - 1, x2 + 1, "south", "north"

    def put(across, height, length, block):
        p.set(*((across, height, length) if along == "z" else (length, height, across)), block)

    while low < high:
        for length in range(a, b + 1):
            put(low, y, length, f"{s.roof}_stairs[facing={up}]")
            put(high, y, length, f"{s.roof}_stairs[facing={down}]")
        for across in range(low + 1, high):
            for length in (a + 1, b - 1) if fill else ():
                put(across, y, length, s.wall if across not in (low + 1, high - 1) else s.planks)
        low, high, y = low + 1, high - 1, y + 1
    if low == high:
        for length in range(a, b + 1):
            put(low, y, length, f"{s.roof}_slab[type=bottom]")
        for length in (a + 1, b - 1) if fill else ():
            put(low, y - 1, length, s.wall)
    return y


def storey(p, s, x1, x2, z1, z2, y, height, stone):
    """Quatre murs : des poteaux, des poutres, et du remplissage."""
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            if x not in (x1, x2) and z not in (z1, z2):
                continue
            corner = x in (x1, x2) and z in (z1, z2)
            post = corner or (z in (z1, z2) and (x - x1) % 4 == 0) or (x in (x1, x2) and (z - z1) % 4 == 0)
            for up in range(height):
                p.set(x, y + up, z, f"{s.frame}[axis=y]" if (corner if stone else post)
                      else s.stone(x, y + up, z) if stone else s.wall)
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            edge = x in (x1, x2) or z in (z1, z2)
            axis = "z" if x in (x1, x2) and z not in (z1, z2) else "x"
            p.set(x, y + height, z, f"{s.frame}[axis={axis}]" if edge else s.floor)


def window(p, s, x, y, z, side):
    """Un carreau et ses deux volets ouverts, contre le mur."""
    p.set(x, y, z, "glass_pane")
    dx, dz = FACES[side]
    for off in (-1, 1):
        at = (x + dx, y, z + off) if dx else (x + off, y, z + dz)
        p.set(*at, f"{s.trim}_trapdoor[facing={side},half=bottom,open=true]")


def flowers(p, s, x, y, z, side, plant):
    dx, dz = FACES[side]
    p.set(x + dx, y, z + dz, f"{s.trim}_trapdoor[facing={side},half=top,open=false]")
    p.set(x + dx, y + 1, z + dz, plant)


def sign_lamp(p, s, x, y, z, side):
    """Une potence et sa lanterne, au-dessus d'une porte."""
    dx, dz = FACES[side]
    p.set(x + dx, y, z + dz, f"{s.trim}_fence")
    p.set(x + dx, y - 1, z + dz, "lantern[hanging=true]")


# ---------------------------------------------------------------------- les bâtiments

def house(s, depth, width, role, bed, storeys=2, plant="potted_red_tulip"):
    """Une maison de port : pierre en bas, colombages en haut, et le lit en bas pour qu'on l'atteigne."""
    p = Piece(depth + 2, 24, width + 2)
    x1, x2, z1, z2 = 1, depth, 1, width
    p.fill(x1, 0, z1, x2, 0, z2, lambda x, y, z: s.stone(x, y, z) if x in (x1, x2) or z in (z1, z2) else s.floor)
    storey(p, s, x1, x2, z1, z2, 1, 3, True)
    mid = (z1 + z2) // 2
    p.door(x2, 1, mid, s.trim, "west")
    sign_lamp(p, s, x2, 4, mid, "east")
    window(p, s, x2, 2, z2 - 1, "east") if width > 6 else None
    window(p, s, (x1 + x2) // 2, 2, z1, "north")
    window(p, s, (x1 + x2) // 2, 2, z2, "south")
    top = 5
    if storeys == 2:
        storey(p, s, x1, x2, z1, z2, 5, 3, False)
        p.fill(x1 + 1, 8, z1 + 1, x2 - 1, 8, z2 - 1, "air")
        window(p, s, x2, 6, mid, "east")
        flowers(p, s, x2, 5, mid, "east", plant)
        window(p, s, (x1 + x2) // 2, 6, z1, "north")
        window(p, s, (x1 + x2) // 2, 6, z2, "south")
        for y in range(1, 5):
            p.set(x1 + 1, y, z2 - 1, "ladder[facing=north]")
        p.set(x1 + 2, 5, z1 + 1, "chest[facing=south]")
        p.set(x2 - 1, 7, z2 - 1, "lantern[hanging=true]")
        p.set(x2 - 1, 8, z2 - 1, s.planks)
        top = 9
    gable(p, s, x1, x2, z1, z2, top, "x" if depth > width else "z")
    p.bed(x1 + 2, 1, z1 + 1, bed, "west")
    p.set(x2 - 1, 3, z1 + 1, "lantern[hanging=true]")
    p.set(x2 - 1, 1, z1 + 1, "barrel[facing=up]")
    p.set(x1 + 3, 1, z2 - 1, "crafting_table")
    p.dweller(x2 - 1, 1, mid, role)
    return p


def tavern(s):
    """Une grande salle, un comptoir, un feu, et quatre lits à l'étage."""
    p = Piece(13, 24, 17)
    x1, x2, z1, z2 = 1, 10, 1, 15
    p.fill(x1, 0, z1, x2, 0, z2, lambda x, y, z: s.stone(x, y, z) if x in (x1, x2) or z in (z1, z2) else s.floor)
    storey(p, s, x1, x2, z1, z2, 1, 4, True)
    storey(p, s, x1, x2, z1, z2, 6, 3, False)
    p.fill(x1 + 1, 9, z1 + 1, x2 - 1, 9, z2 - 1, "air")
    gable(p, s, x1, x2, z1, z2, 10)
    # La façade : deux battants, de grandes fenêtres, une galerie sur poteaux.
    p.door(x2, 1, 8, s.trim, "west", "left")
    p.door(x2, 1, 7, s.trim, "west", "right")
    for z in (3, 4, 11, 12):
        p.set(x2, 2, z, "glass_pane")
        p.set(x2, 3, z, "glass_pane")
    for z in (3, 7, 11, 13):
        window(p, s, x2, 7, z, "east") if z != 7 else p.set(x2, 7, 7, "glass_pane")
    for x in (4, 7):
        for z, side in ((z1, "north"), (z2, "south")):
            window(p, s, x, 2, z, side)
            window(p, s, x, 7, z, side)
    p.fill(11, 0, 1, 12, 0, 15, s.planks)
    for z in (1, 5, 10, 15):
        p.fill(12, 1, z, 12, 3, z, f"{s.trim}_fence")
    p.fill(11, 4, 1, 12, 4, 15, f"{s.roof}_slab[type=bottom]")
    for z in (3, 12):
        p.set(11, 3, z, "lantern[hanging=true]")
    # L'enseigne : une bannière de chaque côté de la porte.
    for z in (6, 9):
        p.set(11, 3, z, f"{s.accent}_wall_banner[facing=east]")
    p.set(11, 1, 2, "barrel[facing=up]")
    p.set(11, 1, 14, "barrel[facing=up]")
    p.set(11, 2, 14, "potted_fern")
    # Le comptoir et ses tonneaux.
    for z in range(4, 12):
        p.set(4, 1, z, f"{s.roof}_stairs[facing=west,half=top]" if z != 11 else f"{s.trim}_fence_gate[facing=west]")
    for z in range(3, 13):
        p.set(2, 1, z, "barrel[facing=east]")
        p.set(2, 3, z, "barrel[facing=east]" if z % 2 else f"{s.trim}_slab[type=top]")
    p.set(2, 2, 5, "potted_dead_bush")
    p.set(2, 2, 8, "brown_candle[candles=3,lit=true]")
    p.set(4, 2, 6, "brown_candle[candles=2,lit=true]")
    p.set(2, 1, 9, "smoker[facing=east]")
    # Le foyer, contre le mur nord, et sa cheminée.
    p.fill(6, 1, 2, 8, 3, 2, "bricks")
    p.fill(6, 4, 1, 8, 9, 2, None)
    p.fill(6, 4, 1, 8, 9, 1, s.wall)
    p.fill(6, 4, 2, 8, 9, 2, "bricks")
    p.fill(7, 10, 2, 7, 16, 2, "bricks")
    p.set(7, 1, 2, "campfire[lit=true,facing=south]")
    p.set(7, 2, 2, "air")
    p.set(7, 0, 2, "bricks")
    p.set(7, 17, 2, "campfire[lit=true,facing=south]")
    # Trois tables et leurs bancs.
    for x, z in ((7, 5), (7, 10), (7, 13)):
        p.set(x, 1, z, f"{s.trim}_fence")
        p.set(x, 2, z, f"{s.trim}_pressure_plate")
        p.set(x - 1, 1, z, f"{s.trim}_stairs[facing=west]")
        p.set(x + 1, 1, z, f"{s.trim}_stairs[facing=east]")
    for x, z in ((5, 4), (8, 8), (5, 12)):
        p.set(x, 4, z, "lantern[hanging=true]")
        p.set(x, 5, z, s.planks)
    # L'escalier, le long du mur sud, et les chambres.
    for i in range(5):
        p.set(3 + i, 1 + i, 14, f"{s.trim}_stairs[facing=east]")
        for y in range(2 + i, 6):
            p.set(3 + i, y, 14, "air")
    for z, side in ((4, "west"), (7, "west"), (10, "west"), (12, "west")):
        p.bed(3, 6, z, s.accent, side)
    for z in (5, 8):
        p.set(2, 6, z, "chest[facing=east]")
    p.set(9, 6, 5, "bookshelf")
    p.set(9, 6, 12, "bookshelf")
    for z in (5, 11):
        p.set(6, 8, z, "lantern[hanging=true]")
        p.set(6, 9, z, f"{s.frame}[axis=z]")
    p.dweller(3, 1, 7, "tavernier")
    p.dweller(8, 1, 6, "vieux-marin")
    return p


def warehouse(s):
    """Un hangar ouvert en grand sur la rue, plein de fûts, de foin et de ballots."""
    p = Piece(13, 24, 13)
    x1, x2, z1, z2 = 1, 11, 1, 11
    p.fill(x1, 0, z1, x2, 0, z2, s.stone)
    storey(p, s, x1, x2, z1, z2, 1, 5, False)
    p.fill(x1 + 1, 6, z1 + 1, x2 - 1, 6, z2 - 1, "air")
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            if (x in (x1, x2) or z in (z1, z2)) and p.cells[x, 1, z][0] == "minecraft:" + s.wall:
                p.set(x, 1, z, s.stone(x, 1, z))
                for y in (2, 3, 4, 5):
                    p.set(x, y, z, s.planks)
    gable(p, s, x1, x2, z1, z2, 7, "x")
    p.fill(x2, 1, 5, x2, 4, 7, "air")
    p.set(x2, 4, 5, f"{s.trim}_stairs[facing=north,half=top]")
    p.set(x2, 4, 7, f"{s.trim}_stairs[facing=south,half=top]")
    p.set(x2 + 1, 4, 4, "lantern[hanging=true]")
    p.set(x2 + 1, 5, 4, f"{s.trim}_fence")
    p.set(x2 + 1, 4, 8, "lantern[hanging=true]")
    p.set(x2 + 1, 5, 8, f"{s.trim}_fence")
    for x, z, up in ((2, 2, 3), (3, 2, 2), (2, 3, 2), (2, 9, 2), (2, 10, 3), (3, 10, 1), (6, 2, 1), (7, 2, 2)):
        for y in range(1, up + 1):
            p.set(x, y, z, "barrel[facing=up]" if (x + y + z) % 2 else "barrel[facing=east]")
    for x, y, z in ((6, 1, 10), (7, 1, 10), (6, 2, 10), (8, 1, 10)):
        p.set(x, y, z, "hay_block[axis=x]")
    for x, y, z, c in ((9, 1, 2, "white"), (9, 1, 3, s.accent), (9, 2, 2, "brown"), (10, 1, 2, "white")):
        p.set(x, y, z, f"{c}_wool")
    p.fill(2, 6, 6, 10, 6, 6, f"{s.frame}[axis=x]")
    for x in (4, 8):
        p.set(x, 5, 6, "chain[axis=y]")
        p.set(x, 4, 6, "lantern[hanging=true]")
    p.set(5, 1, 5, "cartography_table")
    p.set(5, 1, 7, "composter[level=4]")
    p.bed(3, 1, 6, s.accent, "west")
    p.dweller(8, 1, 6, "maitre-du-port")
    p.dweller(6, 1, 4, "marchand")
    return p


def forge(s):
    """L'atelier du forgeron : un auvent, un foyer, des enclumes."""
    p = Piece(10, 24, 9)
    p.fill(1, 0, 1, 8, 0, 7, s.stone)
    storey(p, s, 1, 4, 1, 7, 1, 3, True)
    p.door(4, 1, 2, s.trim, "west")
    window(p, s, 2, 2, 1, "north")
    for x, z in ((8, 1), (8, 7)):
        p.fill(x, 1, z, x, 4, z, f"{s.frame}[axis=y]")
    p.fill(5, 4, 1, 7, 4, 1, f"{s.frame}[axis=x]")
    p.fill(5, 4, 7, 7, 4, 7, f"{s.frame}[axis=x]")
    p.fill(8, 4, 2, 8, 4, 6, f"{s.frame}[axis=z]")
    gable(p, s, 1, 8, 1, 7, 5, "x")
    p.fill(5, 1, 6, 6, 1, 6, s.stone)
    p.set(5, 1, 5, "blast_furnace[facing=east,lit=true]")
    p.set(5, 2, 5, s.stone(5, 2, 5))
    p.fill(5, 3, 5, 5, 10, 5, "bricks")
    p.set(6, 1, 6, "lava_cauldron")
    p.set(7, 1, 3, "anvil[facing=north]")
    p.set(5, 1, 3, "grindstone[face=floor,facing=east]")
    p.set(7, 1, 6, "water_cauldron[level=3]")
    p.set(7, 3, 4, "lantern[hanging=true]")
    p.set(7, 4, 4, s.planks)
    p.set(8, 1, 6, "barrel[facing=up]")
    p.bed(3, 1, 6, s.accent, "west")
    p.set(3, 3, 4, "lantern[hanging=true]")
    p.dweller(6, 1, 4, "forgeron")
    return p


def stall(s, colour, goods, role):
    """Un étal de marché sous sa toile rayée."""
    p = Piece(4, 5, 6)
    p.fill(0, 0, 0, 3, 0, 5, s.planks)
    for x in (0, 3):
        for z in (0, 5):
            p.fill(x, 1, z, x, 2, z, f"{s.trim}_fence")
    for x in range(4):
        for z in range(6):
            p.set(x, 4 if x in (1, 2) else 3, z, (colour if z % 2 else "white") + "_wool")
    for z in range(1, 5):
        p.set(2, 1, z, goods[z - 1])
    p.set(1, 3, 2, "lantern[hanging=true]")
    p.set(0, 1, 4, "barrel[facing=up]")
    p.dweller(1, 1, 2, role) if role else None
    return p


def well(s):
    """Le puits de la place, et la cloche où tout le port se retrouve à la nuit tombée."""
    p = Piece(5, 7, 5)
    p.fill(0, 0, 0, 4, 0, 4, s.stone)
    p.fill(1, 1, 1, 3, 1, 3, s.stone)
    p.set(2, 1, 2, "water")
    for x, z in ((1, 1), (1, 3), (3, 1), (3, 3)):
        p.fill(x, 2, z, x, 3, z, f"{s.trim}_fence")
    p.fill(1, 4, 1, 3, 4, 3, f"{s.roof}_slab[type=bottom]")
    p.set(2, 4, 2, s.planks)
    p.set(2, 3, 2, "bell[attachment=ceiling,facing=east]")
    p.set(2, 5, 2, f"{s.roof}_slab[type=bottom]")
    return p


def crane(s):
    """La grue du quai : son bras passe au-dessus de l'eau."""
    p = Piece(9, 10, 3, air=False)
    p.fill(0, 1, 0, 2, 1, 2, f"{s.trim}_slab[type=bottom]")
    p.fill(1, 1, 1, 1, 8, 1, f"stripped_{s.frame}[axis=y]")
    p.fill(0, 7, 1, 8, 7, 1, f"stripped_{s.frame}[axis=x]")
    p.set(2, 6, 1, f"{s.trim}_stairs[facing=west,half=top]")
    p.set(3, 8, 1, f"{s.trim}_fence")
    p.set(2, 8, 1, f"{s.trim}_fence")
    p.set(1, 9, 1, f"{s.trim}_slab[type=bottom]")
    for y in (6, 5):
        p.set(7, y, 1, "chain[axis=y]")
    p.set(7, 4, 1, "barrel[facing=up]")
    p.set(0, 6, 1, s.stone(0, 6, 1))
    p.set(0, 2, 0, "barrel[facing=up]")
    p.set(0, 1, 0, "barrel[facing=up]")
    p.set(2, 1, 2, "barrel[facing=east]")
    return p


def lighthouse(s):
    """Le phare : des bandes de couleur, une échelle, et un feu qu'on voit du large."""
    p = Piece(9, 25, 9)

    def disc(r):
        return [(x, z) for x in range(9) for z in range(9) if (x - 4) ** 2 + (z - 4) ** 2 <= r * r + 1]

    def ring(r):
        inner = set(disc(r - 1))
        return [c for c in disc(r) if c not in inner]

    for x, z in disc(4):
        p.set(x, 0, z, s.stone(x, 0, z))
    for y in range(1, 19):
        r = 3 if y < 13 else 2.4
        tone = None if y < 5 else s.accent if ((y - 5) // 3) % 2 == 0 else "white"
        for x, z in ring(r):
            p.set(x, y, z, s.stone(x, y, z) if tone is None else f"{tone}_terracotta" if tone == "white"
                  else f"{tone}_concrete")
    for y in range(1, 20):
        p.set(2, y, 4, "ladder[facing=east]")
        if y >= 13:
            p.set(1, y, 4, "white_terracotta")  # la tour s'affine : l'échelle garde son mur
    for x, z in disc(4):
        if (x, z) != (2, 4):
            p.set(x, 19, z, s.planks)
    for x, z in ring(4):
        p.set(x, 20, z, f"{s.trim}_fence")
    for y in (20, 21, 22):
        for x, z in ((3, 3), (3, 5), (5, 3), (5, 5)):
            p.set(x, y, z, "iron_bars")
    p.set(4, 20, 4, s.stone(4, 20, 4))
    p.set(4, 21, 4, "sea_lantern")
    p.set(4, 22, 4, "sea_lantern")
    for x, z in disc(2):
        p.set(x, 23, z, f"{s.roof}_slab[type=bottom]")
    p.set(4, 23, 4, s.planks)
    p.set(4, 24, 4, "lightning_rod[facing=up]")
    p.door(7, 1, 4, s.trim, "west")
    for y in (7, 14):
        p.set(4, y, 1 if y < 13 else 2, "glass_pane")
        p.set(4, y, 7 if y < 13 else 6, "glass_pane")
    p.set(5, 1, 5, "barrel[facing=up]")
    p.set(5, 2, 5, "lantern")
    return p


def shipyard(s):
    """Le chantier : une coque en construction sur sa cale, membrures à l'air."""
    p = Piece(19, 9, 11)
    p.fill(0, 0, 0, 18, 0, 10, lambda x, y, z: "gravel" if (x * 5 + z * 3) % 7 else "coarse_dirt")
    for x in (2, 6, 10, 14):
        p.fill(x, 1, 3, x, 1, 7, f"stripped_{s.frame}[axis=z]")
    p.fill(1, 2, 5, 16, 2, 5, f"{s.frame}[axis=x]")
    for y in (3, 4, 5, 6):
        p.set(17, y, 5, f"{s.frame}[axis=y]")
        p.set(1, y, 5, f"{s.frame}[axis=y]")
    for x in range(3, 16, 2):
        half = 3 if 4 < x < 13 else 2
        for side in (-1, 1):
            face = "north" if side < 0 else "south"
            for out in range(1, half + 1):
                p.set(x, 2 if out < half else 3, 5 + side * out,
                      f"{s.trim}_stairs[facing={face},half=top]" if out == half else f"{s.trim}_slab[type=top]")
            p.fill(x, 4, 5 + side * half, x, 5 if x % 4 == 3 else 6, 5 + side * half, f"{s.trim}_fence")
    # Un seul bord est déjà bordé.
    for x in range(3, 13):
        half = 3 if 4 < x < 13 else 2
        p.set(x, 3, 5 + half, f"{s.trim}_planks")
        if x < 10:
            p.set(x, 4, 5 + half, f"{s.trim}_planks")
    for x, y in ((5, 1), (5, 2), (5, 3), (9, 1), (9, 2), (9, 3)):
        p.set(x, y, 9, "scaffolding[distance=0,bottom=false]")
    p.fill(5, 4, 9, 9, 4, 9, f"{s.trim}_slab[type=bottom]")
    for x, y in ((14, 1), (15, 1), (16, 1), (15, 2)):
        p.set(x, y, 10, f"{s.frame}[axis=x]")
    p.set(1, 1, 1, "stonecutter[facing=south]")
    p.set(3, 1, 1, "crafting_table")
    p.set(16, 1, 1, "barrel[facing=up]")
    for x in (0, 18):
        p.fill(x, 1, 0, x, 2, 0, f"{s.trim}_fence")
        p.set(x, 3, 0, "lantern")
    p.dweller(6, 1, 1, "charpentier")
    return p


def battery(s):
    """La batterie de Fort-Galet : une tour carrée, trois pièces tournées vers la passe."""
    p = Piece(11, 13, 11)
    p.fill(0, 0, 0, 10, 0, 10, s.stone)
    for y in range(1, 8):
        for x in range(11):
            for z in range(11):
                if x in (0, 10) or z in (0, 10):
                    p.set(x, y, z, "polished_andesite" if x in (0, 10) and z in (0, 10) else s.stone(x, y, z))
    p.fill(1, 7, 1, 9, 7, 9, s.planks)
    for x in range(11):
        for z in range(11):
            if x in (0, 10) or z in (0, 10):
                p.set(x, 8, z, s.stone(x, 8, z) if (x + z) % 2 == 0 else "stone_brick_slab[type=bottom]")
    for z in (2, 5, 8):
        p.set(10, 8, z, "air")
        p.set(9, 8, z, "waterline:cannon[facing=east]")
        p.set(7, 8, z, "barrel[facing=up]") if z != 5 else None
    p.door(0, 1, 5, s.trim, "east")
    for y in range(1, 8):
        p.set(1, y, 1, "ladder[facing=south]")
    for z in (3, 7):
        p.set(10, 3, z, "iron_bars")
        p.set(5, 3, 0 if z == 3 else 10, "iron_bars")
    p.fill(5, 8, 5, 5, 11, 5, f"{s.trim}_fence")
    p.set(5, 12, 5, f"{s.accent}_banner[rotation=4]")
    for x, z in ((3, 3), (7, 7)):
        p.set(x, 6, z, "lantern[hanging=true]")
    p.set(2, 8, 8, "lantern")
    p.set(3, 1, 8, "smithing_table")
    p.bed(6, 1, 8, s.accent, "east")
    p.dweller(5, 1, 5, "canonnier")
    return p


# ---------------------------------------------------------------------- les navires de Valkyrien Pirates

SHIPS = {"navire_braise": ("antelope", 2, "minecraft:spruce_planks"),
         "navire_galet": ("deep-sea-moray", 3, "minecraft:stripped_dark_oak_wood")}


def moored(archive, name, waterline, hull):
    """
    Traduit un navire en blocs de Minecraft, étrave vers +x. Il ne naviguera pas : ni équipage, ni coffre.

    waterline : la dernière couche sous l'eau. Dessous, l'intérieur de la coque est mis au sec.
    """
    root = read_nbt(archive.read(f"data/pirates_eureka/structures/ship/{name}.nbt"))
    sx, sy, sz = root["size"]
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
        props.pop("waterlogged", None)
        solid[tuple(block["pos"])] = kind, props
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
    return piece


def turn(props):
    """Un quart de tour vers la droite, comme le ferait Minecraft."""
    after = {"north": "east", "east": "south", "south": "west", "west": "north"}
    turned = {after.get(k, k): v for k, v in props.items()}
    if turned.get("facing") in after:
        turned["facing"] = after[turned["facing"]]
    if turned.get("axis") in ("x", "z"):
        turned["axis"] = "z" if turned["axis"] == "x" else "x"
    if "rotation" in turned:
        turned["rotation"] = str((int(turned["rotation"]) + 4) % 16)
    return turned


def main():
    for name, s in (("braise", BRAISE), ("galet", GALET)):
        tavern(s).save(f"taverne_{name}")
        warehouse(s).save(f"entrepot_{name}")
        forge(s).save(f"forge_{name}")
        house(s, 7, 7, "pecheur", "white").save(f"maison_a_{name}")
        house(s, 9, 7, "pecheur", s.accent, plant="potted_oxeye_daisy").save(f"maison_b_{name}")
        house(s, 6, 8, "matelot", "brown", storeys=1).save(f"maison_c_{name}")
        stall(s, s.accent, ("melon", "pumpkin", "hay_block[axis=y]", "barrel[facing=up]"), "marchand").save(
            f"etal_a_{name}")
        stall(s, "yellow", ("dried_kelp_block", "barrel[facing=up]", "loom[facing=east]", "white_wool"), None).save(
            f"etal_b_{name}")
        well(s).save(f"puits_{name}")
        crane(s).save(f"grue_{name}")
        lighthouse(s).save(f"phare_{name}")
    shipyard(BRAISE).save("chantier_braise")
    battery(GALET).save("batterie_galet")
    if len(sys.argv) > 1:
        with zipfile.ZipFile(sys.argv[1]) as archive:
            for name, (source, waterline, hull) in SHIPS.items():
                moored(archive, source, waterline, hull).save(name)


if __name__ == "__main__":
    main()
