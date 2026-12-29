#!/usr/bin/env python3
"""Essai de l'import : fabrique un petit monde 1.7.10 avec un bloc de mod, l'importe, et regarde ce qu'il en reste.

    python3 scripts/essai_import.py server.jar [dossier]
"""
import gzip, json, pathlib, struct, subprocess, sys, tempfile, zlib

import importer_ile as outil
from importer_ile import Tag

SCRIPT = pathlib.Path(outil.__file__).resolve()
MIDDLE, RADIUS = (520, -40), 30   # à cheval sur deux régions, et sur des coordonnées négatives
LOWER = 3                         # la mer de ce monde est plus basse que la nôtre
HULL = 1200                       # un numéro au-delà de 255, comme en donnait Forge


def ground(x, z):
    far = ((x - MIDDLE[0]) ** 2 + (z - MIDDLE[1]) ** 2) ** .5
    return 40 if far > RADIUS else round(68 - 10 * (far / RADIUS) ** 2)


def block(x, y, z):
    """(numéro, valeur) de l'époque, à la hauteur qu'ils auront chez nous."""
    u, v, top = x - MIDDLE[0], z - MIDDLE[1], ground(x, z)
    if (u, v) == (0, 6) and y == 69:
        return 63, 8                                   # un panneau
    if v == 0 and 0 <= u <= 4 and y == 69:
        return 85, 0                                   # une clôture, qui doit se relier
    if v == 3 and 0 <= u <= 2 and y == 69:
        return ((53, 0), (53, 2), (5, 5))[u]           # deux escaliers, une planche de chêne noir
    if (u, v) == (0, -4) and y == 69:
        return 54, 2                                   # un coffre plein
    if (u, v) == (3, -4) and y in (69, 70):
        return 64, 8 if y == 70 else 0                 # une porte en deux moitiés
    if (u, v) == (1, -4) and y == 69:
        return 50, 5                                   # une torche, à rajeunir
    if (u, v) in ((5, 5), (5, 6)) and y == 69:
        return HULL, 3 if v == 5 else 7                # deux blocs de mod, dont un inconnu de la table
    if abs(u) < 2 and abs(v) < 2 and 55 <= y <= 57:
        return 0, 0                                    # une cave sous le niveau de la mer
    if (u, v) == (8, 0) and y == 75:
        return 12, 0                                   # du sable en l'air, oublié là
    if y == LOWER:
        return 7, 0
    if y <= top:
        return (2 if top > 62 else 12, 0) if y == top else (1, 0)
    return (9, 0) if y <= 62 else (0, 0)


def build(folder):
    items = [{"K": Tag(8, "\x01shipsmod:hull"), "V": Tag(3, HULL)}, {"K": Tag(8, "\x02shipsmod:hull"), "V": Tag(3, HULL)},
             {"K": Tag(8, "\x01minecraft:stone"), "V": Tag(3, 1)}]
    data = {"LevelName": Tag(8, "Essai"), "SpawnX": Tag(3, MIDDLE[0]), "SpawnY": Tag(3, 69), "SpawnZ": Tag(3, MIDDLE[1])}
    folder.mkdir(parents=True)
    (folder / "level.dat").write_bytes(gzip.compress(outil.write_nbt(Tag(10, {
        "Data": Tag(10, data), "FML": Tag(10, {"ItemData": Tag(9, (10, items))})}))))
    regions = {}
    for cx in range((MIDDLE[0] - 64) >> 4, (MIDDLE[0] + 64 >> 4) + 1):
        for cz in range((MIDDLE[1] - 64) >> 4, (MIDDLE[1] + 64 >> 4) + 1):
            regions.setdefault((cx >> 5, cz >> 5), {})[cx, cz] = chunk(cx, cz)
    for (rx, rz), kept in regions.items():
        outil.write_region(folder / "region" / f"r.{rx}.{rz}.mca", kept)


def chunk(cx, cz):
    parts = []
    for level in range(5):
        low, high, meta = bytearray(4096), bytearray(2048), bytearray(2048)
        for i in range(4096):
            number, value = block(cx * 16 + (i & 15), level * 16 + (i >> 8) + LOWER, cz * 16 + (i >> 4 & 15))
            low[i] = number & 255
            high[i >> 1] |= number >> 8 << 4 * (i & 1)
            meta[i >> 1] |= value << 4 * (i & 1)
        parts.append({"Y": Tag(1, level), "Blocks": Tag(7, bytes(low)), "Add": Tag(7, bytes(high)), "Data": Tag(7, bytes(meta)),
                      "BlockLight": Tag(7, bytes(2048)), "SkyLight": Tag(7, b"\xff" * 2048)})
    tiles, beasts = [], []
    sign = MIDDLE[0], 69, MIDDLE[1] + 6
    chest = MIDDLE[0], 69, MIDDLE[1] - 4
    for kind, (x, y, z), more in (("Sign", sign, {f"Text{n}": Tag(8, words) for n, words in
                                                 enumerate(("Conquest", "of Islands", "", "2017"), 1)}),
                                  ("Chest", chest, {"Items": Tag(9, (10, [
                                      {"id": Tag(2, 264), "Count": Tag(1, 64), "Damage": Tag(2, 0), "Slot": Tag(1, 0)}]))})):
        if (x >> 4, z >> 4) == (cx, cz):
            tiles.append({"id": Tag(8, kind), "x": Tag(3, x), "y": Tag(3, y - LOWER), "z": Tag(3, z), **more})
            if kind == "Sign":
                beasts.append({"id": Tag(8, "customnpcs.CustomNpc"), "Name": Tag(8, "Le passeur"),
                               "Pos": Tag(9, (6, [x + .5, 69.0, z + 1.5]))})
    return Tag(10, {"Level": Tag(10, {
        "xPos": Tag(3, cx), "zPos": Tag(3, cz), "LastUpdate": Tag(4, 0), "TerrainPopulated": Tag(1, 1),
        "LightPopulated": Tag(1, 1), "V": Tag(1, 1), "InhabitedTime": Tag(4, 0), "Biomes": Tag(7, bytes(256)),
        "HeightMap": Tag(11, (0,) * 256), "Sections": Tag(9, (10, parts)), "Entities": Tag(9, (10, beasts)),
        "TileEntities": Tag(9, (10, tiles))})})


def reread(folder):
    """Les blocs écrits, dans le repère du vieux monde."""
    index = json.loads((folder / "ile.json").read_text())
    cells, written = {}, {}
    for i, k in index["carreaux"]:
        tile = outil.read_nbt(gzip.decompress((folder / f"ile_{i}_{k}.nbt").read_bytes()))
        palette = [outil.named(entry) for entry in tile["palette"][1]]
        for one in tile["blocks"][1]:
            x, y, z = one["pos"].value[1]
            at = (x + i * index["carreau"] + index["origine"][0], y + index["bas"],
                  z + k * index["carreau"] + index["origine"][1])
            cells[at] = palette[one["state"].value]
            if "nbt" in one:
                written[at] = one["nbt"]
    return index, cells, written


def main():
    server = pathlib.Path(sys.argv[1]).resolve()
    home = pathlib.Path(sys.argv[2] if len(sys.argv) > 2 else tempfile.mkdtemp(prefix="essai-import-"))
    build(home / "vieux")
    before = {path: path.read_bytes() for path in (home / "vieux").rglob("*") if path.is_file()}
    (home / "plan.json").write_text(json.dumps({
        "table": {"shipsmod:hull:3": "dark_oak_planks", "torch": "lantern"},
        "poses": [[MIDDLE[0] + 6, 69 - LOWER, MIDDLE[1] + 5, "spruce_fence"]],
        "naissance": [*MIDDLE[:1], 69, MIDDLE[1], 180], "pontons": [[MIDDLE[0] + 30, 62, MIDDLE[1], "east"]],
        "gens": [{"ou": [MIDDLE[0], 69, MIDDLE[1] + 1], "nom": "Le passeur"}],
        # Une droite coupe l'île : à l'ouest, elle doit descendre jusqu'à la mer.
        "contour": [[MIDDLE[0] + a, MIDDLE[1] + b] for a, b in ((-12, -60), (60, -60), (60, 60), (-12, 60))]}))
    seen = subprocess.run([sys.executable, SCRIPT, "regarder", home / "vieux"], capture_output=True, text=True, check=True).stdout
    print(seen)
    corners = [MIDDLE[0] - 50, MIDDLE[1] - 50, MIDDLE[0] + 50, MIDDLE[1] + 50]
    told = subprocess.run([sys.executable, SCRIPT, "importer", home / "vieux", *map(str, corners), "--serveur", server,
                           "--plan", home / "plan.json", "--sortie", home / "ile"], capture_output=True, text=True)
    print(told.stdout, told.stderr)
    told.check_returncode()
    index, cells, written = reread(home / "ile" / outil.FILES)
    x, z = MIDDLE
    failures = []

    def check(label, ok, detail=""):
        print("OK   " if ok else "ÉCHEC", label, detail if not ok else "")
        if not ok:
            failures.append(label)

    def at(u, y, v):
        name, props = cells.get((x + u, y, z + v), ("rien", ()))
        return name.removeprefix("minecraft:"), dict(props)

    check("« regarder » nomme le mod et le personnage", "shipsmod:hull" in seen and "Le passeur" in seen)
    check("le vieux monde n'a pas changé", all(path.read_bytes() == raw for path, raw in before.items()))
    check("l'herbe", at(10, ground(x + 10, z), 0)[0] == "grass_block", at(10, ground(x + 10, z), 0))
    check("la clôture se relie", at(2, 69, 0)[1].get("east") == at(2, 69, 0)[1].get("west") == "true", at(2, 69, 0))
    check("les escaliers gardent leur sens", at(0, 69, 3)[1].get("facing") == "east" and at(1, 69, 3)[1].get("facing") == "south",
          (at(0, 69, 3), at(1, 69, 3)))
    check("la planche de chêne noir", at(2, 69, 3)[0] == "dark_oak_planks", at(2, 69, 3))
    check("la porte a ses deux moitiés", [at(3, y, -4)[1].get("half") for y in (69, 70)] == ["lower", "upper"], at(3, 70, -4))
    check("le bloc de mod est traduit", at(5, 69, 5)[0] == "dark_oak_planks", at(5, 69, 5))
    check("celui que la table ignore est vide et annoncé", at(5, 69, 6)[0] == "rien" and "shipsmod:hull:7, 1 blocs" in told.stdout)
    check("la torche devient lanterne", at(1, 69, -4)[0] == "lantern", at(1, 69, -4))
    check("le coffre est là, et vide", at(0, 69, -4)[0] == "chest" and (x, 69, z - 4) not in written)
    check("le panneau garde son texte", "Conquest" in str(written.get((x, 69, z + 6))), written.get((x, 69, z + 6)))
    check("la cave reste sèche", at(0, 56, 0)[0] == "air", at(0, 56, 0))
    check("un bloc posé à la main se relie à son voisin", at(6, 69, 5)[1].get("west") == "true", at(6, 69, 5))
    peaks = {u: max((y for (a, y, b) in cells if (a, b) == (x + u, z)), default=0) for u in range(-30, 0)}
    check("au-delà du contour, la terre descend sans falaise", peaks[-10] > 64 and peaks[-29] <= 62, peaks)
    refused = subprocess.run([sys.executable, SCRIPT, "importer", home / "vieux", *map(str, corners), "--serveur", server,
                              "--sortie", outil.ROOT / "ile"], capture_output=True, text=True)
    check("l'île ne s'écrit pas dans le dépôt", refused.returncode and "public" in refused.stderr, refused.stderr)
    check("la mer n'est pas emportée", not any(name == "minecraft:water" for name, _ in cells.values()))
    check("le sable en l'air ne tombera pas", at(8, 75, 0)[0] == "sandstone", at(8, 75, 0))
    check("le large non plus", (x + 48, 40, z) not in cells and index["largeur"] <= 2 * (RADIUS + 16) + 1, index)
    edge = [max(y for a, y, b in cells if (a, b) == (x + u, z)) for u in range(28, 41, 2)]
    check("la côte descend jusqu'au fond, sans mur", all(0 <= a - b <= 10 for a, b in zip(edge, edge[1:])) and edge[-1] < 45, edge)
    ox, oz = index["origine"]
    check("l'index dit où l'on naît, qui est là et où accoster", index["naissance"] == [x - ox, 69, z - oz, 180]
          and index["gens"] == [{"ou": [x - ox, 69, z + 1 - oz], "nom": "Le passeur"}]
          and index["pontons"] == [[x + 30 - ox, 62, z - oz, "east"]], index)
    sys.exit(f"{len(failures)} échec(s)" if failures else 0)


if __name__ == "__main__":
    main()
