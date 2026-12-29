#!/usr/bin/env python3
"""Reprend une construction d'un vieux monde Minecraft (1.7.10 compris) pour en faire l'île de départ.

    python3 scripts/importer_ile.py regarder MONDE
        Ce que contient le monde : sa version, ses mods, où l'on a bâti, ses personnages.

    python3 scripts/importer_ile.py importer MONDE x1 z1 x2 z2 --serveur server.jar [--table table.json] [--sortie DOSSIER]
        Découpe ce rectangle, le convertit en blocs de Minecraft 1.20.1 et l'écrit en structures.

Le monde d'origine n'est jamais modifié : on travaille sur une copie des seuls tronçons utiles.

La conversion des blocs de Minecraft est faite par Minecraft lui-même : son serveur 1.20.1 ouvre la copie, et sait
lire tous les mondes depuis la 1.2. Les blocs des vieux mods lui sont inconnus. On les remplace ici d'après la
table, un fichier JSON : {"mod:bloc": "oak_planks", "mod:bloc:3": "spruce_stairs[facing=east]"}. La même table rajeunit
une construction : {"minecraft:torch": "lantern"} s'applique après la conversion. Un bloc de mod absent de la table
est laissé vide et compté dans le compte rendu.

Bibliothèque standard seulement. Le serveur se télécharge chez Mojang, et demande d'accepter son contrat (EULA).
"""
import argparse, collections, gzip, json, pathlib, re, struct, subprocess, sys, tempfile, time, zlib

from ports.etabli import DATA_VERSION, state

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "forge/src/main/resources/data/waterline/structures/depart"
TILE = 48             # le côté d'une structure, en blocs
WATER_TOP = 62        # le même dans Minecraft et dans nos mers
MARGIN = 2            # tronçons copiés en plus, pour que l'eau et les clôtures aient leurs voisins
BOTTOM = 12           # plus bas que nos fonds : ce que le vieux monde avait dessous ne sert à rien
VANILLA = 175         # le dernier bloc de Minecraft 1.7.10
SPOKEN = ("sign", "banner", "skull", "head")   # les blocs dont on garde le contenu : jamais un coffre

# Ce qui trahit une main humaine, par numéro de bloc : planches, verre, laine, briques, clôtures, escaliers, dalles…
HANDMADE = frozenset((5, 20, 22, 23, 25, 26, 35, 41, 42, 43, 44, 45, 47, 53, 54, 57, 58, 61, 63, 64, 65, 67, 68, 85, 89,
                      95, 96, 98, 101, 102, 107, 108, 109, 113, 114, 125, 126, 128, 134, 135, 136, 139, 145, 155, 156,
                      159, 160, 163, 164, 171))


# ---------------------------------------------------------------------- le format de Minecraft, types compris

class Tag(collections.namedtuple("Tag", "kind value")):
    """Une valeur et son type. Une liste vaut (type des éléments, [valeurs nues]) ; un groupe, {nom: Tag}."""

    def __getitem__(self, name):
        return self.value[name].value

    def get(self, name, default=None):
        return self.value[name].value if name in self.value else default


FIXED = {1: ">b", 2: ">h", 3: ">i", 4: ">q", 5: ">f", 6: ">d"}
ARRAYS = {7: (1, "b"), 11: (4, "i"), 12: (8, "q")}


def read_nbt(raw):
    at = 0

    def take(fmt):
        nonlocal at
        found = struct.unpack_from(fmt, raw, at)[0]
        at += struct.calcsize(fmt)
        return found

    def text():
        nonlocal at
        size = take(">H")
        at += size
        return raw[at - size:at].decode("utf-8", "replace")

    def value(kind):
        nonlocal at
        if kind in FIXED:
            return take(FIXED[kind])
        if kind == 8:
            return text()
        if kind == 9:
            inner, count = take(">b"), take(">i")
            return inner, [value(inner) for _ in range(count)]
        if kind == 10:
            found = {}
            while (inner := take(">b")) != 0:
                name = text()
                found[name] = Tag(inner, value(inner))
            return found
        width, letter = ARRAYS[kind]
        count = take(">i")
        at += count * width
        part = raw[at - count * width:at]
        return part if kind == 7 else struct.unpack(f">{count}{letter}", part)

    kind = take(">b")
    text()
    return Tag(kind, value(kind))


def write_nbt(root):
    def text(words):
        data = words.encode()
        return struct.pack(">H", len(data)) + data

    def body(kind, value):
        if kind in FIXED:
            return struct.pack(FIXED[kind], value)
        if kind == 8:
            return text(value)
        if kind == 9:
            inner, items = value
            return struct.pack(">bi", inner, len(items)) + b"".join(body(inner, item) for item in items)
        if kind == 10:
            return b"".join(struct.pack(">b", t.kind) + text(name) + body(t.kind, t.value)
                            for name, t in value.items()) + b"\0"
        if kind == 7:
            return struct.pack(">i", len(value)) + bytes(value)
        return struct.pack(f">i{len(value)}{ARRAYS[kind][1]}", len(value), *value)

    return struct.pack(">b", root.kind) + text("") + body(root.kind, root.value)


def chunks(path):
    """Les tronçons d'un fichier de région, encore comprimés : (x dans le monde, z, compression, octets)."""
    data = path.read_bytes()
    _, rx, rz, _ = path.name.split(".")
    if len(data) < 8192:
        return
    for i in range(1024):
        place = int.from_bytes(data[4 * i:4 * i + 3], "big") * 4096
        if not place or place + 5 > len(data):
            continue
        size, how = struct.unpack_from(">ib", data, place)
        if size > 1 and place + 4 + size <= len(data):
            yield int(rx) * 32 + i % 32, int(rz) * 32 + i // 32, how, data[place + 5:place + 4 + size]


def unpack(how, raw):
    """Un tronçon, ou None s'il est abîmé : un vieux disque en rend toujours quelques-uns."""
    try:
        return read_nbt(gzip.decompress(raw) if how == 1 else zlib.decompress(raw) if how == 2 else raw)
    except (zlib.error, OSError, struct.error, KeyError, IndexError):
        return None


def write_region(path, kept):
    """kept : {(x, z): Tag}, pour une région de 32 × 32 tronçons."""
    table, body = bytearray(8192), bytearray()
    for (x, z), chunk in sorted(kept.items()):
        raw = zlib.compress(write_nbt(chunk))
        raw = struct.pack(">ib", len(raw) + 1, 2) + raw
        raw += b"\0" * (-len(raw) % 4096)
        struct.pack_into(">I", table, 4 * (x % 32 + z % 32 * 32), (2 + len(body) // 4096) << 8 | len(raw) // 4096)
        body += raw
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(table + body)


# ---------------------------------------------------------------------- le vieux monde

def old_names(world):
    """Les numéros que Forge avait donnés aux blocs des mods de ce monde : {numéro: "mod:bloc"}."""
    file = world / "level.dat"
    # Un dossier retrouvé ne garde parfois que ses régions : elles suffisent, sans les noms des blocs de mods.
    level = read_nbt(gzip.decompress(file.read_bytes())) if file.exists() else Tag(10, {"Data": Tag(10, {})})
    names = {}
    for item in level.get("FML", {}).get("ItemData", Tag(9, (10, []))).value[1]:
        name = item["K"].value
        if name.startswith("\x01") and not name[1:].startswith("minecraft:"):
            names[item["V"].value] = name[1:]
    return level, names


def nibble(data, i):
    return data[i >> 1] >> 4 & 15 if i & 1 else data[i >> 1] & 15


def section_ids(section):
    """Les numéros de bloc d'une section, au-delà de 255 compris."""
    low, high = section["Blocks"].value, section["Add"].value if "Add" in section else b""
    if not high.strip(b"\0"):
        return low
    return [low[i] | nibble(high, i) << 8 for i in range(4096)]


def listed(chunk, name):
    """Une liste d'un vieux tronçon : ses sections, ses bêtes… Vide si elle manque."""
    return chunk.value["Level"].value.get(name, Tag(9, (10, []))).value[1]


def sections(chunk):
    return [one for one in listed(chunk, "Sections") if "Blocks" in one]


def look(world):
    level, names = old_names(world)
    data = Tag(10, level["Data"])
    print(f"Monde « {data.get('LevelName', '?')} », "
          f"{'Minecraft ' + data['Version']['Name'].value if 'Version' in data.value else 'avant Minecraft 1.9'}")
    print(f"Point de départ : {data.get('SpawnX')}, {data.get('SpawnY')}, {data.get('SpawnZ')}")
    mods = collections.Counter(name.split(":")[0] for name in names.values())
    print("Blocs de mods déclarés :", ", ".join(f"{mod} ({n})" for mod, n in mods.most_common()) or "aucun")
    built, strange, people, total, broken = {}, collections.Counter(), [], 0, 0
    for path in sorted((world / "region").glob("r.*.*.mca")):
        for x, z, how, raw in chunks(path):
            chunk = unpack(how, raw)
            if chunk is None or "Level" not in chunk.value:
                broken += 1
                continue
            total += 1
            made = 0
            for section in sections(chunk):
                for number, count in collections.Counter(section_ids(section)).items():
                    if number in names:
                        strange[names[number]] += count
                        made += count
                    elif number in HANDMADE:
                        made += count
            if made >= 24:
                built[x, z] = made
            for one in listed(chunk, "Entities"):
                who = Tag(10, one)
                if "Name" in one or "npc" in who.get("id", "").lower():
                    people.append((who.get("Name") or who.get("CustomName") or "?", who.get("id"),
                                   [round(v) for v in who.get("Pos", (6, []))[1]]))
    print(f"{total} tronçons lus" + (f", {broken} illisibles" if broken else ""))
    print("\nLà où l'on a bâti, du plus grand au plus petit :")
    for places, weight in clusters(built)[:12]:
        xs, zs = [x for x, _ in places], [z for _, z in places]
        print(f"  {weight:>8} blocs posés, de {min(xs) * 16} {min(zs) * 16} à {max(xs) * 16 + 15} {max(zs) * 16 + 15}")
    if strange:
        print("\nBlocs de mods posés, à traduire dans la table :")
        for name, count in strange.most_common():
            print(f"  {count:>8}  {name}")
    if people:
        print("\nPersonnages :")
        for name, kind, at in people[:60]:
            print(f"  {name} ({kind}) en {', '.join(map(str, at))}")


def clusters(built):
    """Regroupe les tronçons bâtis voisins, à un tronçon près."""
    left, found = set(built), []
    while left:
        queue, group = [left.pop()], []
        while queue:
            x, z = queue.pop()
            group.append((x, z))
            for a in range(-2, 3):
                for b in range(-2, 3):
                    if (x + a, z + b) in left:
                        left.remove((x + a, z + b))
                        queue.append((x + a, z + b))
        found.append((group, sum(built[at] for at in group)))
    return sorted(found, key=lambda one: -one[1])


# ---------------------------------------------------------------------- la copie et sa conversion

def copy(world, names, box, target):
    """Copie les tronçons du rectangle. Un bloc de mod y devient de la pierre, et sa place est rendue."""
    x1, z1, x2, z2 = box
    span = range((x1 >> 4) - MARGIN, (x2 >> 4) + MARGIN + 1), range((z1 >> 4) - MARGIN, (z2 >> 4) + MARGIN + 1)
    strange, regions, seen = {}, collections.defaultdict(dict), 0
    for path in sorted((world / "region").glob("r.*.*.mca")):
        _, rx, rz, _ = path.name.split(".")
        if not (span[0].start >> 5 <= int(rx) <= span[0].stop - 1 >> 5
                and span[1].start >> 5 <= int(rz) <= span[1].stop - 1 >> 5):
            continue
        for x, z, how, raw in chunks(path):
            if x not in span[0] or z not in span[1]:
                continue
            chunk = unpack(how, raw)
            if chunk is None or "Level" not in chunk.value:
                print(f"tronçon {x} {z} illisible, laissé de côté", file=sys.stderr)
                continue
            seen += 1
            level = chunk.value["Level"].value
            # Ni bêtes ni personnages, ni coffres remplis, ni engins en attente : des blocs, et ce qui est écrit dessus.
            level["Entities"] = Tag(9, (10, []))
            level.pop("TileTicks", None)
            level["TileEntities"] = Tag(9, (10, [
                one for one in listed(chunk, "TileEntities")
                if any(word in one["id"].value.lower() for word in SPOKEN)]))
            for section in sections(chunk):
                ids, base = section_ids(section), section["Y"].value * 16
                known = set(ids)
                if not any(number > VANILLA or number in names for number in known):
                    continue
                low, meta = bytearray(section["Blocks"].value), section["Data"].value
                for i, number in enumerate(ids):
                    if number > VANILLA or number in names:
                        at = x * 16 + (i & 15), base + (i >> 8), z * 16 + (i >> 4 & 15)
                        strange[at] = names.get(number, f"inconnu:{number}"), nibble(meta, i)
                        low[i] = 1
                section["Blocks"] = Tag(7, bytes(low))
                section.pop("Add", None)
            regions[x >> 5, z >> 5][x, z] = chunk
    if not seen:
        sys.exit("aucun tronçon dans ce rectangle : vérifiez les coordonnées avec « regarder »")
    for (rx, rz), kept in regions.items():
        write_region(target / "region" / f"r.{rx}.{rz}.mca", kept)
    return strange, seen


def convert(home, server, box):
    """Le serveur de Minecraft ouvre la copie, la remet à jour, l'enregistre et s'arrête."""
    x1, z1, x2, z2 = box
    (home / "eula.txt").write_text("eula=true\n")
    (home / "server.properties").write_text(
        "server-ip=127.0.0.1\nserver-port=25599\nonline-mode=false\nlevel-name=world\nlevel-type=minecraft\\:flat\n"
        'generator-settings={"layers"\\:[],"biome"\\:"minecraft\\:the_void"}\ngenerate-structures=false\n'
        "spawn-monsters=false\nspawn-animals=false\nview-distance=2\nsimulation-distance=2\nmax-tick-time=-1\n")
    game = subprocess.Popen(["java", "-Xmx3G", "-jar", str(server), "--nogui"], cwd=home, stdin=subprocess.PIPE,
                            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace")
    journal = []

    def wait(pattern):
        for line in game.stdout:
            journal.append(line)
            if re.search(pattern, line):
                return line
        sys.exit("le serveur s'est arrêté trop tôt :\n" + "".join(journal[-30:]))

    def say(command):
        game.stdin.write(command + "\n")
        game.stdin.flush()

    try:
        wait(r"Done \(")
        for rule in ("randomTickSpeed 0", "doFireTick false", "doMobSpawning false"):
            say(f"gamerule {rule}")
        # Pas plus de 256 tronçons par commande.
        batches = 0
        for x in range(x1 >> 4, (x2 >> 4) + 1, 16):
            for z in range(z1 >> 4, (z2 >> 4) + 1, 16):
                say(f"forceload add {x * 16} {z * 16} {min(x + 15, x2 >> 4) * 16} {min(z + 15, z2 >> 4) * 16}")
                batches += 1
        for _ in range(batches):
            wait(r"to be force loaded|No chunks were marked")
        for x in range(x1 >> 4, (x2 >> 4) + 1):
            for z in range(z1 >> 4, (z2 >> 4) + 1):
                deadline = time.time() + 120
                while True:
                    say(f"execute if loaded {x * 16} 64 {z * 16}")
                    if "passed" in wait(r"Test passed|Test failed"):
                        break
                    if time.time() > deadline:
                        sys.exit(f"le tronçon {x} {z} ne s'ouvre pas")
                    time.sleep(.2)
        say("save-all flush")
        wait(r"Saved the game")
        say("stop")
        game.wait(120)
    finally:
        if game.poll() is None:
            game.kill()


# ---------------------------------------------------------------------- le monde converti

def named(entry):
    return entry["Name"].value, tuple(sorted((k, v.value) for k, v in entry["Properties"].value.items())) \
        if "Properties" in entry else ()


def modern(world, box):
    """Les blocs convertis du rectangle : {place: (nom, propriétés)}, et ce qui est écrit dessus."""
    x1, z1, x2, z2 = box
    cells, written, version = {}, {}, None
    for path in sorted((world / "region").glob("r.*.*.mca")):
        for cx, cz, how, raw in chunks(path):
            if not (x1 >> 4 <= cx <= x2 >> 4 and z1 >> 4 <= cz <= z2 >> 4):
                continue
            chunk = unpack(how, raw)
            version = chunk["DataVersion"]
            if version != DATA_VERSION:
                sys.exit(f"tronçon {cx} {cz} resté en version {version} : le serveur donné n'est pas en 1.20.1")
            for section in chunk["sections"][1]:
                base = section["Y"].value * 16
                if base < 0 or "block_states" not in section:
                    continue
                states = section["block_states"].value
                palette = [named(entry) for entry in states["palette"].value[1]]
                if len(palette) == 1 and palette[0][0] == "minecraft:air":
                    continue
                bits = max(4, (len(palette) - 1).bit_length())
                each, mask = 64 // bits, (1 << bits) - 1
                words = states["data"].value if "data" in states else None
                for i in range(4096):
                    kind = palette[words[i // each] >> i % each * bits & mask] if words else palette[0]
                    x, z = cx * 16 + (i & 15), cz * 16 + (i >> 4 & 15)
                    if kind[0] != "minecraft:air" and x1 <= x <= x2 and z1 <= z <= z2:
                        cells[x, base + (i >> 8), z] = kind
            for one in chunk["block_entities"][1]:
                at = one["x"].value, one["y"].value, one["z"].value
                if any(word in one["id"].value for word in SPOKEN):
                    written[at] = Tag(10, {k: v for k, v in one.items() if k not in ("x", "y", "z", "keepPacked")})
    return cells, written


def translate(cells, written, strange, table, box):
    """Pose les blocs de la table, et rend le compte de ceux qu'elle ne connaît pas."""
    x1, z1, x2, z2 = box
    lost = collections.Counter()
    for at, kind in list(cells.items()):
        if at not in strange and kind[0] in table:
            fresh = state(table[kind[0]])
            # Une torche qui devient lanterne garde ce qui peut l'être : le sens d'un escalier, le haut d'une dalle.
            kept = dict(kind[1]) if fresh[0].rsplit("_", 1)[-1] == kind[0].rsplit("_", 1)[-1] else {}
            cells[at] = fresh[0], tuple(sorted({**kept, **dict(fresh[1])}.items()))
            written.pop(at, None)
    for at, (name, meta) in strange.items():
        if not (x1 <= at[0] <= x2 and z1 <= at[2] <= z2):
            continue
        block = table.get(f"{name}:{meta}", table.get(name))
        cells.pop(at, None)
        if block is None:
            lost[f"{name}:{meta}"] += 1
        elif state(block)[0] != "minecraft:air":
            cells[at] = state(block)
    return lost


# Dans un vieux monde, du sable tient en l'air tant que rien n'y touche. Chez nous, il tomberait dès la pose.
FALLING = {"minecraft:sand": "minecraft:sandstone", "minecraft:red_sand": "minecraft:red_sandstone",
           "minecraft:gravel": "minecraft:cobblestone"}


def is_water(kind):
    return kind[0] in ("minecraft:water", "minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:kelp",
                       "minecraft:kelp_plant", "minecraft:bubble_column")


def sea_level(cells):
    """La dernière couche d'eau du vieux monde : celle où le plus de colonnes voient le ciel. None s'il n'y en a pas."""
    tops = {}
    for (x, y, z), kind in cells.items():
        if y > tops.get((x, z), (-1,))[0]:
            tops[x, z] = y, is_water(kind)
    found = collections.Counter(y for y, wet in tops.values() if wet)
    return found.most_common(1)[0][0] if found else None


def lift(places, up):
    return {(x, y + up, z): what for (x, y, z), what in places.items()}


def cut_out(cells, box, depth):
    """
    Sépare l'île de sa mer. On garde les colonnes où quelque chose monte à moins de « depth » blocs sous l'eau. La
    mer, elle, est déjà dans notre monde ; l'air d'une cale ou d'une cave, sous l'eau, se garde comme du vide.
    """
    x1, z1, x2, z2 = box
    tops = {}
    for (x, y, z), kind in cells.items():
        if not is_water(kind) and y > tops.get((x, z), -1):
            tops[x, z] = y
    island = {at for at, top in tops.items() if top >= WATER_TOP - depth}
    kept = {at: kind for at, kind in cells.items()
            if (at[0], at[2]) in island and at[1] >= BOTTOM and not (at[1] <= WATER_TOP and is_water(kind))}
    lowest = min(at[1] for at in kept) if kept else 0
    for (x, y, z), kind in kept.items():
        if kind[0] in FALLING and y > lowest and (x, y - 1, z) not in kept:
            kept[x, y, z] = FALLING[kind[0]], ()
    for x, z in island:
        for y in range(lowest, min(WATER_TOP, tops[x, z]) + 1):
            if (x, y, z) not in cells:
                kept[x, y, z] = "minecraft:air", ()
    return kept


def save(cells, written, out, name):
    """Écrit l'île en carreaux, et l'index que le mod relit."""
    solid = [at for at, kind in cells.items() if kind[0] != "minecraft:air"]
    if not solid:
        sys.exit("ce rectangle ne contient que de la mer")
    low = [min(at[i] for at in solid) for i in range(3)]
    high = [max(at[i] for at in solid) for i in range(3)]
    tiles = collections.defaultdict(list)
    for at in cells:
        if all(low[i] <= at[i] <= high[i] for i in range(3)):
            tiles[(at[0] - low[0]) // TILE, (at[2] - low[2]) // TILE].append(at)
    out.mkdir(parents=True, exist_ok=True)
    for old in out.glob(f"{name}_*.nbt"):
        old.unlink()
    places_kept = []
    for (i, k), places in sorted(tiles.items()):
        palette, blocks = {}, []
        for x, y, z in sorted(places, key=lambda p: (p[1], p[0], p[2])):
            index = palette.setdefault(cells[x, y, z], len(palette))
            block = {"pos": Tag(9, (3, [x - low[0] - i * TILE, y - low[1], z - low[2] - k * TILE])),
                     "state": Tag(3, index)}
            if (x, y, z) in written:
                block["nbt"] = written[x, y, z]
            blocks.append(block)
        size = [min(TILE, high[0] - low[0] + 1 - i * TILE), high[1] - low[1] + 1, min(TILE, high[2] - low[2] + 1 - k * TILE)]
        names = [{"Name": Tag(8, n), **({"Properties": Tag(10, {a: Tag(8, b) for a, b in p})} if p else {})}
                 for n, p in palette]
        root = Tag(10, {"DataVersion": Tag(3, DATA_VERSION), "size": Tag(9, (3, size)), "entities": Tag(9, (10, [])),
                        "blocks": Tag(9, (10, blocks)), "palette": Tag(9, (10, names))})
        (out / f"{name}_{i}_{k}.nbt").write_bytes(gzip.compress(write_nbt(root), mtime=0))
        places_kept.append([i, k])
    index = {"largeur": high[0] - low[0] + 1, "profondeur": high[2] - low[2] + 1, "bas": low[1], "haut": high[1],
             "carreau": TILE, "carreaux": places_kept, "origine": [low[0], low[2]]}
    (out / f"{name}.json").write_text(json.dumps(index) + "\n")
    return index


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    orders = parser.add_subparsers(dest="ordre", required=True)
    orders.add_parser("regarder").add_argument("monde", type=pathlib.Path)
    take = orders.add_parser("importer")
    take.add_argument("monde", type=pathlib.Path)
    for corner in ("x1", "z1", "x2", "z2"):
        take.add_argument(corner, type=int)
    take.add_argument("--serveur", type=pathlib.Path, required=True)
    take.add_argument("--table", type=pathlib.Path)
    take.add_argument("--sortie", type=pathlib.Path, default=OUT)
    take.add_argument("--mer", type=int, help="la dernière couche d'eau du vieux monde ; devinée sinon")
    take.add_argument("--fond", type=int, default=12, help="jusqu'à combien de blocs sous l'eau l'île se prolonge")
    args = parser.parse_args()
    if args.ordre == "regarder":
        return look(args.monde)
    box = min(args.x1, args.x2), min(args.z1, args.z2), max(args.x1, args.x2), max(args.z1, args.z2)
    table = {key if ":" in key else "minecraft:" + key: block
             for key, block in (json.loads(args.table.read_text()) if args.table else {}).items()}
    _, names = old_names(args.monde)
    with tempfile.TemporaryDirectory(prefix="ile-") as folder:
        home = pathlib.Path(folder)
        strange, seen = copy(args.monde, names, box, home / "world")
        print(f"{seen} tronçons copiés, {len(strange)} blocs de mods", flush=True)
        convert(home, args.serveur.resolve(), box)
        cells, written = modern(home / "world", box)
    lost = translate(cells, written, strange, table, box)
    sea = args.mer if args.mer is not None else sea_level(cells)
    if sea is None:
        sys.exit("pas de mer dans ce rectangle : donnez sa hauteur avec --mer")
    print(f"la mer du vieux monde est à y {sea}, la nôtre à {WATER_TOP}")
    cells, written = lift(cells, WATER_TOP - sea), lift(written, WATER_TOP - sea)
    kept = cut_out(cells, box, args.fond)
    index = save(kept, {at: tag for at, tag in written.items() if at in kept}, args.sortie, "ile")
    print(f"île de {index['largeur']} × {index['profondeur']}, de y {index['bas']} à {index['haut']}, "
          f"{len(index['carreaux'])} structures dans {args.sortie}")
    for name, count in lost.most_common():
        print(f"à traduire dans la table : {name}, {count} blocs laissés vides")


if __name__ == "__main__":
    main()
