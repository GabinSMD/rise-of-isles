"""L'établi : le format de Minecraft, une pièce à remplir, et les gestes communs à tous les bâtiments.

Repère d'une pièce : x va vers la façade, z est sa largeur, la couche 0 remplace le sol.
Une case absente ne change rien au monde ; dans une maison, tout le vide est de l'air.
"""
import gzip, io, pathlib, struct

OUT = pathlib.Path(__file__).resolve().parents[2] / "forge/src/main/resources/data/waterline/structures/port"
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


class Piece:
    def __init__(self, sx, sy, sz, air=True):
        self.size, self.cells, self.data = (sx, sy, sz), {}, {}
        if air:
            self.fill(0, 1, 0, sx - 1, sy - 1, sz - 1, "air")

    def holds(self, x, y, z):
        sx, sy, sz = self.size
        return 0 <= x < sx and 0 <= y < sy and 0 <= z < sz

    def span(self):
        """Où l'on peut poser : (x1, x2, z1, z2), bornes comprises."""
        return 0, self.size[0] - 1, 0, self.size[2] - 1

    def set(self, x, y, z, block):
        if not self.holds(x, y, z):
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

    def about(self):
        """La même pièce, après un demi-tour."""
        sx, sy, sz = self.size
        other = Piece(sx, sy, sz, air=False)
        for (x, y, z), (kind, props) in self.cells.items():
            at = sx - 1 - x, y, sz - 1 - z
            other.cells[at] = kind, tuple(sorted(turn(turn(dict(props))).items()))
            if (x, y, z) in self.data:
                other.data[at] = self.data[x, y, z]
        return other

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


class Draft(Piece):
    """
    Un brouillon : on y pose sans compter la place, débords et palmiers compris. « finish » en fait une pièce
    à la bonne taille, et laisse le terrain de l'île comme il est là où rien n'est bâti.
    """
    ROOM = 40

    def __init__(self):
        super().__init__(0, 80, 0, air=False)
        self.gate = None

    def holds(self, x, y, z):
        return -self.ROOM <= x <= self.ROOM and 0 <= y < self.size[1] and -self.ROOM <= z <= self.ROOM

    def span(self):
        return -self.ROOM, self.ROOM, -self.ROOM, self.ROOM

    def finish(self, path):
        """« path » : la matière de l'allée, du bord de la pièce à la porte (« gate »)."""
        solid = [at for at, (kind, _) in self.cells.items() if kind != "minecraft:air"]
        x1, x2 = min(x for x, _, _ in solid), max(x for x, _, _ in solid)
        z1, z2 = min(z for _, _, z in solid), max(z for _, _, z in solid)
        if (z2 - z1) % 2:
            z2 += 1
        if (x2 - x1) % 2:
            x1 -= 1
        gx, gz = self.gate
        middle, bend = (z1 + z2) // 2, (gx + x2 + 1) // 2
        lane = {(x, gz + w) for x in range(gx, bend + 1) for w in (0, 1)}
        lane |= {(bend + w, z) for z in range(min(gz, middle), max(gz, middle) + 1) for w in (0, 1)}
        lane |= {(x, middle + w) for x in range(bend, x2 + 1) for w in (0, 1)}
        for x, z in lane:
            if (x, 0, z) not in self.cells and x1 <= x <= x2:
                paint(self, x, 0, z, path)
                solid.append((x, 0, z))
                for y in (1, 2, 3):
                    if y == 1 or has(self, x, y, z) and self.cells[x, y, z][0].endswith("leaves"):
                        self.set(x, y, z, "air")
        whole = Piece(x2 - x1 + 1, max(y for _, y, _ in solid) + 1, z2 - z1 + 1, air=False)
        foot = {(x + a, z + b) for x, y, z in solid if y <= 4 for a in (-1, 0, 1) for b in (-1, 0, 1)}
        foot |= {(x, z) for x, _, z in solid}
        for x, z in foot:
            if x1 <= x <= x2 and z1 <= z <= z2:
                whole.fill(x - x1, 1, z - z1, x - x1, whole.size[1] - 1, z - z1, "air")
        for (x, y, z), cell in self.cells.items():
            if x1 <= x <= x2 and z1 <= z <= z2 and y < whole.size[1]:
                whole.cells[x - x1, y, z - z1] = cell
                if (x, y, z) in self.data:
                    whole.data[x - x1, y, z - z1] = self.data[x, y, z]
        return whole


# ---------------------------------------------------------------------- la matière

def grain(x, y, z, salt=0):
    """Un nombre entre 0 et 1, toujours le même pour une case : l'usure ne change pas d'un lancement à l'autre."""
    n = (x * 374761393 + y * 668265263 + z * 2147483647 + salt * 144665) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65536


def blend(*parts, salt=0):
    """Une matière usée : blend(("sandstone", 5), ("granite", 1)) rend tantôt l'une, tantôt l'autre."""
    total = sum(weight for _, weight in parts)

    def pick(x, y, z):
        left = grain(x, y, z, salt) * total
        for block, weight in parts:
            left -= weight
            if left < 0:
                return block
        return parts[-1][0]
    return pick


def cloud(x, y, z, scale, salt=0):
    """Un bruit doux entre 0 et 1 : des taches de la taille de « scale », au lieu d'un mouchetis."""
    gx, gy, gz = x / scale, y / scale, z / scale
    x0, y0, z0 = int(gx // 1), int(gy // 1), int(gz // 1)
    tx, ty, tz = (t * t * (3 - 2 * t) for t in (gx - x0, gy - y0, gz - z0))
    total = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1):
                weight = (tx if a else 1 - tx) * (ty if b else 1 - ty) * (tz if c else 1 - tz)
                total += weight * grain(x0 + a, y0 + b, z0 + c, salt)
    return total


def worn(clean, bare, share, scale=3, salt=0, foot=0):
    """Un enduit qui s'écaille par plaques, davantage au pied du mur (« foot » : combien en plus, à y = 1)."""
    def pick(x, y, z):
        patch = cloud(x, y, z, scale, salt) + .08 * grain(x, y, z, salt + 1)
        stuff = bare if patch < share + foot / max(1, y) else clean
        return stuff(x, y, z) if callable(stuff) else stuff
    return pick


def paint(p, x, y, z, stuff):
    p.set(x, y, z, stuff(x, y, z) if callable(stuff) else stuff)


def has(p, x, y, z):
    return p.cells.get((x, y, z), ("minecraft:air", ()))[0] != "minecraft:air"


def soft(p, x, y, z, block):
    """Pose seulement dans le vide, et seulement dans la pièce."""
    if p.holds(x, y, z) and not has(p, x, y, z):
        paint(p, x, y, z, block)


OPPOSITE = {"east": "west", "west": "east", "north": "south", "south": "north"}


def edge(x1, x2, z1, z2):
    """Le tour d'un rectangle : chaque case et le côté qu'elle regarde (les coins regardent x)."""
    for z in range(z1, z2 + 1):
        yield x1, z, "west"
        yield x2, z, "east"
    for x in range(x1 + 1, x2):
        yield x, z1, "north"
        yield x, z2, "south"


def lantern(p, x, y, z, chain=0):
    """Une lanterne sous le bloc du dessus, au bout d'une chaîne."""
    for up in range(chain):
        p.set(x, y - up, z, "chain[axis=y]")
    p.set(x, y - chain, z, "lantern[hanging=true]")


def roof(p, x1, x2, z1, z2, y, tiles, body, along="z", pitch=2, sag=0, gable=None, inset=1):
    """
    Un toit à deux pentes, posé de x1 à x2 et de z1 à z2, débords compris ; son faîte suit « along ».

    pitch : combien il monte par case, 1 pour des tuiles, 1.5 ou 2 pour un toit de port pentu.
    sag   : de combien le faîte s'affaisse au milieu ; les bouts, eux, se relèvent.
    gable : la matière des pignons, « inset » cases en retrait du bord.
    """
    if along == "z":
        low, high, a, b, up, down = x1, x2, z1, z2, "east", "west"
    else:
        low, high, a, b, up, down = z1, z2, x1, x2, "south", "north"

    def cell(across, length):
        return (across, length) if along == "z" else (length, across)

    half = (high - low) // 2
    ridge = 0
    for length in range(a, b + 1):
        bow = abs(2 * (length - a) / max(1, b - a) - 1)       # 1 aux bouts, 0 au milieu
        dip = round(sag * (1 - bow * bow))
        under = y - 1 - dip
        for i in range(half + 1):
            h = y + int(i * pitch) - dip
            for across, face in ((low + i, up), (high - i, down)):
                x, z = cell(across, length)
                if i:
                    for fill in range(under + (0 if dip else 1), h):
                        paint(p, x, fill, z, body)
                flat = low + i == high - i
                p.set(x, h, z, tiles(x, h, z) + ("_slab[type=bottom]" if flat else f"_stairs[facing={face}]"))
            if gable and length in (a + inset, b - inset):
                for across in range(low + i + 1, high - i):
                    x, z = cell(across, length)
                    rake = across in (low + i + 1, high - i - 1)  # la planche de rive, sous les bardeaux
                    for level in range(max(under + 1, y - 1), h + 1):
                        soft(p, x, level, z, body if rake else gable)
            under = h
            ridge = max(ridge, h)
    return ridge


def hip(p, x1, x2, z1, z2, y, tiles, body, low=False):
    """Un toit à quatre pentes. « low » : la pente douce des tuiles rondes, un demi-bloc par rang."""
    rank = 0
    while x1 < x2 and z1 < z2:
        for x, z, side in edge(x1, x2, z1, z2):
            if x in (x1, x2) and z == z1:
                side = "north"
            elif x in (x1, x2) and z == z2:
                side = "south"
            p.set(x, y, z, tiles(x, y, z) + (f"_slab[type={'top' if rank % 2 else 'bottom'}]" if low
                                             else f"_stairs[facing={OPPOSITE[side]}]"))
        x1, x2, z1, z2 = x1 + 1, x2 - 1, z1 + 1, z2 - 1
        rise = rank % 2 if low else 1
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                if rise:
                    paint(p, x, y, z, body)
        y, rank = y + rise, rank + 1
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            p.set(x, y, z, f"{tiles(x, y, z)}_slab[type={'top' if low and rank % 2 else 'bottom'}]")
    return y


def disc(cx, cz, r):
    reach = int(r) + 1
    return [(x, z) for x in range(cx - reach, cx + reach + 1) for z in range(cz - reach, cz + reach + 1)
            if (x - cx) ** 2 + (z - cz) ** 2 <= r * r]


def ring(cx, cz, r):
    inner = set(disc(cx, cz, r - 1))
    return [c for c in disc(cx, cz, r) if c not in inner]


def pillar(p, x, y1, y2, z, block):
    for y in range(y1, y2 + 1):
        paint(p, x, y, z, block)


def chimney(p, x, z, y1, y2):
    """Une souche de brique usée, et sa fumée."""
    brick = blend(("bricks", 5), ("granite", 1), ("cobblestone", 1))
    for y in range(y1, y2 + 1):
        paint(p, x, y, z, brick)
    p.set(x, y2 + 1, z, "campfire[lit=true,facing=south]")


def crates(p, spots):
    """Des barils et des ballots, en tas."""
    kinds = ("barrel[facing=up]", "barrel[facing=east]", "barrel[facing=north]", "hay_block[axis=x]", "brown_wool")
    for x, y, z in spots:
        soft(p, x, y, z, kinds[int(grain(x, y, z, 5) * len(kinds))])
