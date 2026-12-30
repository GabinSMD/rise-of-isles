"""L'étal du charpentier de marine : un comptoir sous une voile rayée, ses plans au mur, et un petit navire sur le toit
pour qu'on le reconnaisse du ponton. Il se pose sur un sol qui existe déjà : la couche 0 est la première au-dessus."""
from .etabli import Piece, blend

COLOURS = {
    "braise": ("red", "spruce", "dark_oak"),
    "galet": ("blue", "oak", "dark_oak"),
    "depart": ("yellow", "spruce", "oak"),
}
WHITE, BLUE = 0, 11


def plan(p, x, y, z, mast):
    """Un plan épinglé au mur : une coque, un mât et sa vergue, à la craie sur fond bleu."""
    p.set(x, y, z, "blue_wall_banner[facing=east]")
    p.data[x, y, z] = {"id": "minecraft:banner", "Patterns": [
        {"Pattern": one, "Color": colour} for one, colour in
        ((("cs", WHITE), ("ms", WHITE), ("bs", WHITE), ("bo", BLUE)) if mast else
         (("mr", WHITE), ("cs", BLUE), ("bs", WHITE), ("bo", BLUE)))]}


def ship(p, x, y, z, wood):
    """La maquette : un petit cotre, long de cinq blocs, voiles dessus. Il se lit de profil, donc du quai."""
    p.set(x, y, z, f"{wood}_stairs[facing=south,half=top]"), p.set(x, y, z + 4, f"{wood}_stairs[facing=north,half=top]")
    p.fill(x, y, z + 1, x, y, z + 3, f"{wood}_planks")
    p.set(x, y + 1, z, f"{wood}_slab[type=bottom]"), p.set(x, y + 1, z + 4, f"{wood}_slab[type=bottom]")
    p.fill(x, y + 1, z + 2, x, y + 4, z + 2, "spruce_fence")
    p.set(x, y + 1, z + 1, "quartz_stairs[facing=south,half=bottom]")                     # le foc
    p.set(x, y + 1, z + 3, f"{wood}_trapdoor[facing=north,half=bottom,open=false]")
    p.set(x, y + 2, z + 1, "quartz_stairs[facing=south,half=bottom]")
    p.set(x, y + 2, z + 3, "quartz_block"), p.set(x, y + 2, z + 4, "quartz_stairs[facing=north,half=bottom]")  # la grand-voile
    p.set(x, y + 3, z + 3, "quartz_stairs[facing=north,half=bottom]")


def stall(place):
    """Six de profondeur, neuf de large, la façade vers l'est."""
    colour, light, dark = COLOURS[place]
    p = Piece(6, 12, 9, air=False)
    for z in (1, 7):
        p.fill(0, 0, z, 0, 4, z, f"{dark}_log[axis=y]"), p.fill(4, 0, z, 4, 3, z, f"stripped_{light}_log[axis=y]")
        p.fill(1, 0, z, 3, 0, z, f"{light}_fence")
    # Le fond : des planches, une plinthe, les plans.
    p.fill(0, 0, 2, 0, 0, 6, f"{dark}_planks"), p.fill(0, 1, 2, 0, 4, 6, f"{light}_planks")
    plan(p, 1, 3, 2, True), plan(p, 1, 3, 4, False), plan(p, 1, 3, 6, True)
    p.set(1, 0, 2, "barrel[facing=up]"), p.set(1, 0, 3, "cartography_table"), p.set(1, 0, 6, "chest[facing=east]")
    p.set(1, 1, 2, f"potted_{'fern' if place != 'galet' else 'dead_bush'}")
    # Le comptoir, et de quoi tailler une membrure.
    for z in range(2, 7):
        p.set(4, 0, z, f"{dark}_stairs[facing=west,half=top]" if z % 2 else f"stripped_{light}_log[axis=z]")
    p.set(4, 1, 2, "stonecutter[facing=east]"), p.set(4, 1, 6, "lantern[hanging=false]")
    p.set(4, 1, 5, f"{light}_pressure_plate[powered=false]")
    # La voile : rapiécée, tendue sur ses perches, plus basse devant et sur les côtés, avec une frange.
    patched = blend(("white_wool", 6), ("light_gray_wool", 2), salt=5)
    for z in range(9):
        side = z in (0, 8)
        for x in range(6):
            if side and x == 5:
                continue
            high = 4 if side or x > 3 else 5
            p.set(x, high, z, f"{colour}_wool" if z % 2 else patched(x, high, z))
        if z % 2 == 0 and not side and z != 4:
            p.set(5, 3, z, f"{dark}_trapdoor[facing=east,half=top,open=true]")
    for z in (1, 7):
        p.fill(1, 4, z, 3, 4, z, f"stripped_{light}_log[axis=x]")
    p.set(5, 3, 4, f"{dark}_hanging_sign[rotation=12,attached=false]")
    words = ['""', '{"text":"NAVIRES"}', '{"text":"à vendre"}', '""']
    side = {"messages": words, "color": "white"}
    p.data[5, 3, 4] = {"id": "minecraft:hanging_sign", "is_waxed": 1, "front_text": side, "back_text": side}
    ship(p, 2, 6, 2, dark)
    # De part et d'autre : du bois d'œuvre et des barils.
    p.fill(1, 0, 8, 3, 0, 8, "stripped_oak_log[axis=x]"), p.fill(1, 1, 8, 2, 1, 8, "stripped_spruce_log[axis=x]")
    p.set(1, 0, 0, "barrel[facing=up]"), p.set(1, 1, 0, "barrel[facing=south]"), p.set(2, 0, 0, "barrel[facing=east]")
    p.dweller(3, 0, 4, "vendeur")
    return p
