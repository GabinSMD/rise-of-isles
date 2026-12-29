#!/usr/bin/env python3
"""Les cinq plantes à récolter et les trois plats : images, modèles, butins, recettes, et où elles poussent.
Tout est peint ici : rien ne vient de Minecraft, d'un autre mod, d'un film ni d'un jeu.

    python3 scripts/semer_plantes.py

Les identifiants et les prix sont dans `Harvest`, la repousse dans `WildPlantBlock`.
"""
import json, pathlib, random

from PIL import Image

RES = pathlib.Path(__file__).resolve().parents[1] / "forge/src/main/resources"
ASSETS, DATA = RES / "assets/waterline", RES / "data/waterline"

# Le nom en jeu, et le tirage d'une touffe : une chance sur `rare` par tronçon, `tries` pieds au plus.
PLANTS = {
    "ananas": dict(fr="Ananas", en="Pineapple", rare=5, tries=14,
                   where=["#minecraft:is_jungle"]),
    "piment": dict(fr="Piment", en="Chili Pepper", rare=8, tries=16,
                   where=["#minecraft:is_savanna", "minecraft:sparse_jungle", "minecraft:wooded_badlands"]),
    "tabac": dict(fr="Tabac", en="Tobacco", rare=12, tries=18,
                  where=["minecraft:plains", "minecraft:sunflower_plains", "minecraft:savanna", "minecraft:forest",
                         "minecraft:flower_forest", "minecraft:meadow"]),
    "indigo": dict(fr="Indigo", en="Indigo", rare=9, tries=16,
                   where=["minecraft:swamp", "minecraft:mangrove_swamp", "minecraft:flower_forest",
                          "minecraft:birch_forest", "minecraft:old_growth_birch_forest", "minecraft:dark_forest",
                          "minecraft:cherry_grove"]),
    "cochleaire": dict(fr="Cochléaire", en="Scurvygrass", rare=9, tries=20,
                       where=["#minecraft:is_taiga", "minecraft:windswept_hills", "minecraft:windswept_forest",
                              "minecraft:windswept_gravelly_hills", "minecraft:stony_shore", "minecraft:snowy_beach",
                              "minecraft:snowy_plains"]),
}
MEALS = {"ragout_du_boucanier": ("Ragoût du boucanier", "Buccaneer's Stew"),
         "salade_du_gabier": ("Salade du gabier", "Topman's Salad"),
         "punch_des_iles": ("Punch des îles", "Island Punch")}

INKS = {
    "k": 0x2A1B12, "G": 0x1F4A22, "g": 0x2F6B2E, "l": 0x4C9140, "L": 0x79B955, "y": 0xF6D25A, "o": 0xE39A2B,
    "O": 0xB4661B, "r": 0xC4251D, "R": 0xEE4B34, "d": 0x7E1414, "w": 0xF7F4E6, "p": 0xE79AB4, "P": 0xC2607F,
    "b": 0x3E3C9C, "B": 0x6A68D2, "v": 0x2A2562, "t": 0x8C6A3A, "T": 0xB9914F, "n": 0x5C4224, "s": 0xDCEBF0,
    "S": 0xA9C7D1, "m": 0x8E4527, "M": 0xBC6A3C, "a": 0xF4A63C, "h": 0xFFE9A0,
}


def rgb(value):
    return (value >> 16 & 255, value >> 8 & 255, value & 255, 255)


def write(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent=2, ensure_ascii=False) + "\n", encoding="utf8")


class Leaf:
    """Une image de 16 pixels, la terre en bas."""

    def __init__(self, seed=0):
        self.image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.dice = random.Random(seed)

    def dot(self, x, y, ink):
        """y compte depuis le sol."""
        x, y = int(x), 15 - int(y)
        if 0 <= x < 16 and 0 <= y < 16:
            self.image.putpixel((x, y), rgb(INKS[ink]))

    def blob(self, x, y, wide, tall, inks):
        """Une feuille ronde : sombre dessous, claire dessus."""
        for i in range(wide):
            for j in range(tall):
                if wide > 2 and tall > 2 and i in (0, wide - 1) and j in (0, tall - 1):
                    continue
                k = j / max(1, tall - 1) + (i - j) % 2 * .15
                self.dot(x + i, y + j, inks[min(len(inks) - 1, int(k * len(inks)))])

    def save(self, where, name):
        folder = ASSETS / "textures" / where
        folder.mkdir(parents=True, exist_ok=True)
        self.image.save(folder / f"{name}.png", optimize=True)


def drawn(rows):
    one = Leaf()
    assert len(rows) == 16 and all(len(row) == 16 for row in rows), [len(row) for row in rows]
    for y, row in enumerate(rows):
        for x, ink in enumerate(row):
            if ink != ".":
                one.dot(x, 15 - y, ink)
    return one


# ------------------------------------------------------------------ en terre

def ananas(age):
    """Une rosette de feuilles en épée ; le fruit est un vrai cube, dans le modèle."""
    leaf = Leaf(age)
    reach = (5, 7, 8, 8)[age]
    for side in (-1, 1):
        for i, rise in enumerate((.35, .8, 1.5)):
            for step in range(reach):
                x = 7.5 + side * (step + .5) * (1 - .22 * i)
                y = min(15, rise * step - .035 * step * step * (i + 1))
                leaf.dot(x, y, "Ggl"[min(2, step * 3 // reach)] if i else "Gg"[step % 2])
                leaf.dot(x, y + 1, "glL"[min(2, step * 3 // reach)])
    return leaf


def bush(age, dice_seed):
    """Un petit buisson touffu et sa tige."""
    leaf = Leaf(dice_seed + age)
    tall, wide = (4, 7, 10, 11)[age], (3, 5, 6, 7)[age]
    for y in range(tall):
        leaf.dot(7 + (y // 4) % 2, y, "n")
    for _ in range((5, 12, 22, 26)[age]):
        y = leaf.dice.randrange(max(1, tall // 4), tall)
        spread = wide * (1 - abs(y / tall - .55) * .7)
        x = 7.5 + leaf.dice.uniform(-spread, spread)
        leaf.blob(x - 1, y, 3, 2, "Ggl" if y < tall * .6 else "glL")
    return leaf


def piment(age):
    leaf = bush(age, 20)
    if age >= 2:
        body, tip = ("R", "r") if age == 3 else ("L", "l")
        for x, y in ((3, 7), (6, 4), (9, 8), (12, 6), (7, 10), (11, 3), (4, 3)):
            leaf.dot(x, y, "G")
            for i in range(1, 4):
                leaf.dot(x, y - i, body if i < 3 else tip)
            leaf.dot(x + 1, y - 1, tip)
    return leaf


def tabac(age):
    """De larges feuilles étagées le long d'une tige, et des fleurs roses en haut."""
    leaf = Leaf(40)
    tall = (4, 8, 12, 13)[age]
    for y in range(tall):
        leaf.dot(7, y, "g")
        leaf.dot(8, y, "l")
    for floor in range(0, tall - 2, 3):
        long = max(2, min(7, 3 + age + (tall - floor) // 4))
        for side in (-1, 1):
            for step in range(long):
                x = 7.5 + side * (step + 1)
                rise = floor + (2 if side > 0 else 1) + step * .55 - (step > long - 3) * (step - long + 3) * .9
                thick = 3 if 0 < step < long - 2 else 2 if step < long - 1 else 1
                for j in range(thick):
                    leaf.dot(x, rise + j, ("G" if j == 0 else "L" if step % 3 == 1 and j == 1 else "l") if thick > 1 else "g")
    if age == 3:
        for x, y in ((5, 13), (7, 14), (10, 13), (8, 12), (6, 11), (11, 11)):
            leaf.dot(x, y, "w")
            leaf.dot(x, y + 1, "p")
            leaf.dot(x + 1, y, "p")
            leaf.dot(x, y - 1, "P")
    return leaf


def indigo(age):
    """De fines tiges à petites feuilles en paires, coiffées de grappes bleues."""
    leaf = Leaf(60)
    tall = (4, 8, 11, 12)[age]
    for root, lean in ((7, -.42), (8, .42), (7, -.12), (8, .18))[: 2 + (age > 0) * 2]:
        top = tall if abs(lean) < .3 else max(3, tall - 3)
        for y in range(top):
            x = root + lean * y
            leaf.dot(x, y, "G")
            if y % 2 == 1:
                for side in (-1, 1):
                    leaf.dot(x + side, y, "g")
                    leaf.dot(x + 2 * side, y + (y % 4 == 1), "l" if y < top * .6 else "L")
        if age >= 2:
            for i in range(3 + age - 1):
                x, y = root + lean * (top - 1) + (i % 2), top - 1 + i
                leaf.dot(x, y, "b" if age == 3 else "l")
                leaf.dot(x - 1, y, "B" if age == 3 else "L")
                if age == 3 and i < 3:
                    leaf.dot(x + 1, y, "v")
    return leaf


def cochleaire(age):
    """Un coussin de feuilles rondes comme des cuillers, et des fleurs blanches à quatre pétales."""
    leaf = Leaf(80 + age)
    tall, wide = (3, 4, 6, 6)[age], (4, 6, 7, 7)[age]
    for _ in range((6, 12, 20, 20)[age]):
        x, y = 7.5 + leaf.dice.uniform(-wide, wide - 1), leaf.dice.randrange(tall)
        leaf.blob(x - 1, y, 3, 3, "GlL")
    if age == 3:
        for x, y in ((3, 9), (7, 10), (11, 9), (5, 7), (13, 7), (9, 7)):
            for stem in range(5, y):
                leaf.dot(x, stem, "l")
            for i, j in ((-1, 0), (1, 0), (0, 1), (0, -1)):
                leaf.dot(x + i, y + j, "w")
            leaf.dot(x, y, "y")
    return leaf


# ------------------------------------------------------------------ en main

ICONS = {
    "ananas": ["....g..L..g.....", ".....g.l.g..L...", "...L.lglgl.l....", "....llgGgll.....", ".....lGgGl......",
               "....oyoOyoO.....", "...oyhoyyOoO....", "...yOyyOyyOo....", "...hyoOyoyyO....", "...yOyyOyyoO....",
               "...oyoOyoOyO....", "...yOyyOyyOo....", "...oyoOyoyoO....", "....OyyOoOO.....", ".....OoOOO......",
               "................"],
    "piment": ["...........gl...", "..........gL....", ".........Ggl....", "........GgglG...", ".......dRRrrr...",
               "......dRwRRrr...", ".....drRwRrrd...", ".....rRRRrrrd...", "....drRRrrrd....", "...drRRrrrd.....",
               "...rRRrrrd......", "..drRrrdd.......", "..rRrrd.........", ".drrdd..........", ".rdd............",
               "................"],
    "tabac": ["................", "...........llL..", ".........llLLLl.", ".......lLLlLlLl.", "......lLlLLlLLl.",
              ".....lLLLlLLlLg.", "....lLlLlLLLlg..", "....lLLlLLlLLg..", "...lLLlLLlLlg...", "...lLlLLLlLg....",
              "...glLLlLlg.....", "...glLlLgg......", "...Glggg........", "..TG............", ".Tt.............",
              "................"],
    "indigo": ["......B.........", ".....bBb...B....", "..B..Bbv..bBb...", ".bBb.bBb..Bbv...", ".Bbv..bv..bBb...",
               ".bBb.lgl...bv...", "..bv..g.L..gl...", "..gl.lgl..lg....", ".L.g..g.l.g.L...", "..lgl.gl.gl.....",
               "...g.lg.g.......", "...lg.ggl.......", "....TTTTt.......", "....tTTtt.......", "....g.g.g.......",
               "................"],
    "cochleaire": ["....w...........", "...wyw...w......", "....w...wyw.....", "....l.w..w..LL..", "..LLlwyw.l.LLll.",
                   ".LLlllwl.lLLlLl.", ".Lllll.l.lLllll.", ".llllg.lgl.lllg.", "..lgg.LLLLl.gg..", "...g.LLllLll....",
                   "....gLlllllgg...", ".....llllg.g....", "......lgg.g.....", ".......TTt......", ".......gg.......",
                   "................"],
    "ragout_du_boucanier": ["................", "......s..s......", ".....s..s.......", "......s..s......", "................",
                            "....mRMmmMlm....", "..mMmmRMmmmMRm..", ".nMmMMmaamMmmMn.", ".tnRmmMmaamRmnt.", ".TtnnnnnnnnnntT.",
                            ".nTTTTTTTTTTTtn.", "..tTTTTTTTTTtt..", "..ntTTTTTTTttn..", "...nttttttttn...", ".....nnnnnn.....",
                            "................"],
    "salade_du_gabier": ["................", "................", "......LL..w.....", "....lLLlLwyw....", "...LLlyylLwLl...",
                         "..LlLyhylLlLLl..", ".nLlwLyylGLyyln.", ".tnwywlLlLyhynt.", ".TtnwnnnnnnnntT.", ".nTTTTTTTTTTTtn.",
                         "..tTTTTTTTTTtt..", "..ntTTTTTTTttn..", "...nttttttttn...", ".....nnnnnn.....", "................",
                         "................"],
    "punch_des_iles": [".........R......", "........R..yy...", ".......R..yhoy..", "...sssRssSohyo..", "...swhyyyyyoy...",
                       "...syhyaaayS....", "...syhyaaaaS....", "...syhaaaaaS....", "...syaaaaRaS....", "...saaaaRRaS....",
                       "...saaRRRRRS....", "...sRRrRrrrS....", "...SRrrrrrrS....", "....SrrrrrS.....", ".....SSSSS......",
                       "................"],
}


def fruit():
    """L'écorce de l'ananas, pour le cube du modèle."""
    one = Leaf()
    for y in range(16):
        for x in range(16):
            u, v = (x + y) % 4, (x - y) % 4
            one.dot(x, y, "O" if u == 0 or v == 0 else "h" if u == 2 and v == 2 else "y" if (u + v) % 2 else "o")
    return one


# ------------------------------------------------------------------ les modèles

def cross(low, high, texture, x0=.8, x1=15.2):
    """Deux plans en croix, comme les fleurs du jeu."""
    uv = [0, 16 - (high - low), 16, 16] if texture != "#crown" else [3, 0, 13, 5]
    turn = {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}
    face = {"uv": uv, "texture": texture}
    return [{"from": [x0, low, 8], "to": [x1, high, 8], "rotation": turn, "shade": False,
             "faces": {"north": face, "south": face}},
            {"from": [8, low, x0], "to": [8, high, x1], "rotation": turn, "shade": False,
             "faces": {"west": face, "east": face}}]


def models(name):
    for age in range(4):
        texture = f"waterline:block/{name}_{age}"
        if name != "ananas":
            model = {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout", "textures": {"cross": texture}}
        else:
            parts = cross(0, 16, "#leaf")
            if age >= 2:  # le fruit, puis sa couronne
                half, base, top = (3, 5, 13) if age == 3 else (2, 4, 9)
                side = {"uv": [0, 0, 2 * half, top - base], "texture": "#fruit"}
                parts.append({"from": [8 - half, base, 8 - half], "to": [8 + half, top, 8 + half], "faces": {
                    **{way: side for way in ("north", "south", "east", "west")},
                    "up": {"uv": [0, 0, 2 * half, 2 * half], "texture": "#fruit"},
                    "down": {"uv": [0, 0, 2 * half, 2 * half], "texture": "#fruit"}}})
                parts += cross(top, top + (4 if age == 3 else 3), "#crown", 4, 12)
            model = {"render_type": "minecraft:cutout", "ambientocclusion": False, "elements": parts,
                     "textures": {"leaf": texture, "particle": texture, "fruit": "waterline:block/ananas_fruit",
                                  "crown": "waterline:item/ananas"}}
        write(ASSETS / f"models/block/{name}_{age}.json", model)
    write(ASSETS / f"blockstates/{name}.json",
          {"variants": {f"age={age}": {"model": f"waterline:block/{name}_{age}"} for age in range(4)}})


# ------------------------------------------------------------------ butins, recettes, terrains

def loot(name):
    item = {"type": "minecraft:item", "name": f"waterline:{name}"}
    ripe = {"condition": "minecraft:block_state_property", "block": f"waterline:{name}", "properties": {"age": "3"}}
    write(DATA / f"loot_tables/blocks/{name}.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [item]},
        {"rolls": 1, "conditions": [ripe], "entries": [
            {**item, "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]}]},
    ], "functions": [{"function": "minecraft:explosion_decay"}]})


def recipes():
    def mix(name, ingredients):
        write(DATA / f"recipes/{name}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
              "ingredients": ingredients, "result": {"item": f"waterline:{name}"}})
    item = lambda name: {"item": name}
    plats = ("beef", "porkchop", "mutton", "chicken", "rabbit", "cod", "salmon")
    mix("ragout_du_boucanier", [item("minecraft:bowl"), [item(f"minecraft:cooked_{one}") for one in plats],
                                item("waterline:piment"), item("minecraft:baked_potato")])
    mix("salade_du_gabier", [item("minecraft:bowl"), item("waterline:cochleaire"), item("waterline:cochleaire"),
                             item("waterline:ananas")])
    mix("punch_des_iles", [item("minecraft:glass_bottle"), item("waterline:ananas"), item("minecraft:sugar")])
    write(DATA / "loot_tables/entities/giant_tortoise.json", {"type": "minecraft:entity", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:scute", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 0, "max": 2}}]}]}]})


def grounds(name, plant):
    states = [{"data": {"Name": f"waterline:{name}", "Properties": {"age": str(age)}}, "weight": weight}
              for age, weight in ((1, 1), (2, 2), (3, 5))]
    write(DATA / f"worldgen/configured_feature/{name}.json", {"type": "minecraft:random_patch", "config": {
        "tries": plant["tries"], "xz_spread": 4, "y_spread": 2, "feature": {
            "feature": {"type": "minecraft:simple_block", "config": {
                "to_place": {"type": "minecraft:weighted_state_provider", "entries": states}}},
            "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {
                "type": "minecraft:all_of", "predicates": [
                    {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                    {"type": "minecraft:would_survive", "state": states[0]["data"]}]}}]}}})
    write(DATA / f"worldgen/placed_feature/{name}.json", {"feature": f"waterline:{name}", "placement": [
        {"type": "minecraft:rarity_filter", "chance": plant["rare"]}, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"}, {"type": "minecraft:biome"}]})
    # Une liste qui mêle étiquettes et biomes n'est admise que dans une étiquette : la nôtre.
    write(DATA / f"tags/worldgen/biome/pousse_{name}.json", {"values": plant["where"]})
    write(DATA / f"forge/biome_modifier/{name}.json", {"type": "forge:add_features",
          "biomes": f"#waterline:pousse_{name}", "features": f"waterline:{name}", "step": "vegetal_decoration"})


def names():
    for language, pick in (("fr_fr", "fr"), ("en_us", "en")):
        path = ASSETS / f"lang/{language}.json"
        words = json.loads(path.read_text(encoding="utf8"))
        for name, plant in PLANTS.items():
            words[f"block.waterline.{name}"] = words[f"item.waterline.{name}"] = plant[pick]
        for name, titles in MEALS.items():
            words[f"item.waterline.{name}"] = titles[pick == "en"]
        words["entity.waterline.giant_tortoise"] = "Tortue géante" if pick == "fr" else "Giant Tortoise"
        words["entity.waterline.humpback_whale"] = "Baleine à bosse" if pick == "fr" else "Humpback Whale"
        write(path, words)


if __name__ == "__main__":
    for name, plant in PLANTS.items():
        for age in range(4):
            globals()[name](age).save("block", f"{name}_{age}")
        models(name)
        loot(name)
        grounds(name, plant)
        write(ASSETS.parents[1] / f"data/forge/tags/items/crops/{name}.json", {"values": [f"waterline:{name}"]})
    fruit().save("block", "ananas_fruit")
    for name, rows in ICONS.items():
        drawn(rows).save("item", name)
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated",
              "textures": {"layer0": f"waterline:item/{name}"}})
    recipes()
    names()
