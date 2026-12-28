"""Le fort San Galeto : l'étoile de pierre d'El Morro et de San Felipe, et une ville de toits par-dessus."""
from .corps import *
from .repaire import ROCK
from .villa import DARKRIM, OCHRE as LIME, TILE, style

CORAL = blend(("sandstone", 5), ("smooth_sandstone", 3), ("cut_sandstone", 2), salt=10)
EARTH = blend(("mud_bricks", 4), ("packed_mud", 3), ("dripstone_block", 2), ("sandstone", 1), salt=11)
OLD = worn(CORAL, EARTH, .42, 3, 11, .35)
PAVING = worn(blend(("cobblestone", 3), ("andesite", 2), ("gravel", 1), salt=12), "smooth_sandstone", .3, 2, 12)
fort_stone = worn(CORAL, blend(("mud_bricks", 3), ("packed_mud", 2), ("cut_sandstone", 2), ("sandstone", 3), salt=20), .4, 4, 19, .3)

N, H = 57, 11          # côté de la pièce, hauteur du rempart


def star():
    """Le contour du fort : un carré, et à chaque angle un bastion en fer de lance."""
    c, points = (N - 1) / 2, []
    for x, z in ((9, -17), (10, -22), (27, -27), (22, -10), (17, -9)):
        for turn in range(4):
            points.append((c + x, c + z))
            x, z = -z, x
    return sorted(points, key=lambda q: math.atan2(q[1] - c, q[0] - c))


def depths():
    """Pour chaque case du sol, sa distance au bord du fort ; négative dehors."""
    pts = star()
    found = {}
    for x in range(N):
        for z in range(N):
            near, inside = 1e9, False
            for (ax, az), (bx, bz) in zip(pts, pts[1:] + pts[:1]):
                t = max(0, min(1, ((x - ax) * (bx - ax) + (z - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2)))
                near = min(near, ((x - ax - t * (bx - ax)) ** 2 + (z - az - t * (bz - az)) ** 2) ** .5)
                if (az > z) != (bz > z) and x < (bx - ax) * (z - az) / (bz - az) + ax:
                    inside = not inside
            found[x, z] = near if inside else -near
    return found


def fort():
    """
    Le fort San Galeto : murailles en talus, quatre bastions et leurs tours, casernes sur la cour,
    châtelet, et un donjon à hourds qui domine la rade.
    On le dessine porte en x = 0, puis on le retourne : comme partout, la porte finit du côté x.
    """
    p = Piece(N, 80, N, air=False)
    far = depths()
    c = N // 2
    batter = .28
    for (x, z), d in far.items():
        if d < -1.5:
            continue
        for y in range(1, 40):
            p.set(x, y, z, "air")
        if d < 0:
            continue
        court = abs(x - c) <= 9 and abs(z - c) <= 9
        paint(p, x, 0, z, PAVING if court else fort_stone)
        if court:
            continue
        for y in range(1, H + 1):
            if d >= y * batter:
                paint(p, x, y, z, PAVING if y == H else fort_stone)
        rim = d - H * batter
        if 0 <= rim < 1.05:                            # le parapet, percé d'embrasures
            slot = (x + z) % 5 == 0 if abs(x - c) > 13 and abs(z - c) > 13 else (z if abs(x - c) > abs(z - c) else x) % 5 == 0
            paint(p, x, H, z, "smooth_sandstone")
            p.set(x, H + 1, z, CORAL(x, 1, z))
            p.set(x, H + 2, z, "smooth_sandstone_slab[type=bottom]" if slot else CORAL(x, 2, z))
        elif -1.05 <= rim < 0:                         # le cordon, qui souligne le haut du talus
            p.set(x, H - 1, z, "smooth_sandstone")
    # Le tour de la cour : un mur d'arches, et le chemin de ronde au-dessus.
    for x, z, side in edge(c - 10, c + 10, c - 10, c + 10):
        dx, dz = FACES[side]
        at = (z if side in ("east", "west") else x) - c
        if at % 4 != 2 and abs(at) < 9:
            for deep in range(3):
                for y in range(1, 6 if at % 4 == 0 else 5):
                    p.set(x + dx * deep, y, z + dz * deep, "air")
                p.set(x + dx * deep, 0, z + dz * deep, PAVING(x + deep, 0, z))
            if at % 4 != 0:
                face = ("north" if at % 4 == 3 else "south") if side in ("east", "west") else ("west" if at % 4 == 3 else "east")
                p.set(x, 5, z, f"smooth_sandstone_stairs[facing={face},half=top]")
        if abs(at) > 2:
            p.set(x, H + 1, z, "sandstone_wall")
    for at in (-8, 0, 8):
        for x, z in ((c + at, c - 11), (c + at, c + 11), (c + 11, c + at)):
            lantern(p, x, 5, z)
    # La porte, son passage voûté, ses piliers et son pont.
    for x in range(0, c - 9):
        for z in range(c - 2, c + 3):
            for y in range(1, 6 if abs(z - c) < 2 else 5):
                p.set(x, y, z, "air")
            if far[x, z] >= -1.5 or x > 5:
                p.set(x, 0, z, PAVING(x, 0, z))
    gate = min(x for x in range(N) if far[x, c] >= 1)
    for x in range(0, gate + 1):
        for z in range(c - 2, c + 3):
            p.set(x, 0, z, "dark_oak_planks")
        p.set(x, 1, c - 3, "dark_oak_fence"), p.set(x, 1, c + 3, "dark_oak_fence")
        p.set(x, 0, c - 3, "dark_oak_log[axis=x]"), p.set(x, 0, c + 3, "dark_oak_log[axis=x]")
    for z in range(c - 5, c + 6):
        off = abs(z - c)
        high = H + 5 if off < 2 else H + 4 if off < 4 else H + 2
        for y in range(1, high + 1):
            if off > 2 or y > 5 or (y == 5 and off == 2):
                paint(p, gate + 1, y, z, CORAL if off != 3 else "cut_sandstone")
                paint(p, gate + 2, y, z, CORAL)
        p.set(gate + 1, high + 1, z, "smooth_sandstone_slab[type=bottom]")
        p.set(gate, 7, z, "smooth_sandstone_slab[type=top]")
    for z, face in ((c - 2, "north"), (c + 2, "south")):
        p.set(gate + 1, 4, z, f"smooth_sandstone_stairs[facing={face},half=top]")
    p.set(gate, 9, c, "chiseled_sandstone"), p.set(gate, 10, c, "cut_sandstone")
    p.set(gate, 9, c - 1, "red_wall_banner[facing=west]"), p.set(gate, 9, c + 1, "yellow_wall_banner[facing=west]")
    for z in (c - 4, c + 4):
        p.set(gate, 4, z, "smooth_sandstone_slab[type=top]"), p.set(gate, 5, z, "lantern")
    for z in (c - 1, c, c + 1):
        p.set(gate + 4, 5, z, "iron_bars")
        p.set(gate + 4, 4, z, "iron_bars")
    # L'artillerie, et ses boulets.
    for z in range(2, N - 2):
        for x in range(N - 1, c, -1):
            d = far[x, z] - H * batter
            if 1.05 <= d < 2.05 and x > c + 8 and has(p, x + 1, H + 2, z) and z % 5 == 0:
                p.set(x + 1, H + 2, z, "air"), p.set(x + 1, H + 1, z, "smooth_sandstone_slab[type=bottom]")
                p.set(x, H + 1, z, "waterline:cannon[facing=east]")
                soft(p, x - 2, H + 1, z + 1, "barrel[facing=up]")
                break
    # Une rampe monte au rempart.
    for i in range(H):
        for z in (c + 10, c + 11):
            x = c - 6 + i
            for y in range(1, i + 1):
                paint(p, x, y, z, fort_stone)
            p.set(x, i + 1, z, "sandstone_stairs[facing=east]")
            for y in range(i + 2, max(H, i + 4) + 1):
                p.set(x, y, z, "air")
    heights(p, far, c, gate)
    p.dweller(c - 6, 1, c, "canonnier")
    p.dweller(c - 5, 1, c + 3, "matelot")
    return p.about()


def heights(p, far, c, gate):
    """Ce qui dépasse de la muraille : les tours des bastions, le châtelet, les hourds, les casernes, le donjon."""
    s = style(LIME)
    s.stone, s.steps = fort_stone, "sandstone"
    # une tour ronde à la pointe de chaque bastion
    batter = H * .28
    for n, (sx, sz) in enumerate(((-1, -1), (-1, 1), (1, -1), (1, 1))):
        tip = max((q for q, d in far.items() if d >= batter + 3 and (q[0] - c) * sx > 0 and (q[1] - c) * sz > 0),
                  key=lambda q: (q[0] - c) * sx + (q[1] - c) * sz)
        top = H + 7 + 2 * (n % 3)
        turret(p, *tip, 2.9, top, s, 9, (H + 3,), H - 6)
        inward = tip[0] - sx * 3, tip[1] - sz * 3
        for up in (1, 2):                                     # la porte, du côté du rempart
            for a, b in ((tip[0] - sx * 3, tip[1]), (tip[0] - sx * 2, tip[1])):
                p.set(a, H + up, b, "air")
        soft(p, *(inward[0], H + 1, inward[1]), "barrel[facing=up]")
    # des hourds de bois couverts, sur les deux courtines de côté
    for z, side in ((8, -1), (N - 9, 1)):
        rim = next(q for q in (range(0, c) if side < 0 else range(N - 1, c, -1)) if far[c, q] >= batter)
        a, b = sorted((rim - side * 4, rim + side))
        for x in range(c - 8, c + 9):
            for w in range(a, b + 1):
                p.fill(x, H + 1, w, x, H + 5, w, "air")
                p.set(x, H, w, "dark_oak_planks")
            if (x - c) % 4 == 0:
                for w in (a, b):
                    p.fill(x, H + 1, w, x, H + 4, w, "dark_oak_log[axis=y]")
                p.set(x, H - 1, b if side > 0 else a, f"dark_oak_stairs[facing={'north' if side > 0 else 'south'},half=top]")
            outer = b if side > 0 else a
            p.set(x, H + 1, outer, "spruce_planks")
            if (x - c) % 4 in (1, 3):
                p.set(x, H + 2, outer, "spruce_planks"), p.set(x, H + 3, outer, "spruce_trapdoor[facing=%s,open=true,half=bottom]" % ("south" if side > 0 else "north"))
        roofs = Roofs()
        roofs.gable(c - 10, c + 10, a - 1, b + 1, H + 5, "x", bell(1.5, 1), 0, 0)
        roofs.lay(p, TILE, "dark_oak_planks", DARKRIM, "spruce_planks")
    # le châtelet : deux tours rondes et une chambre de guet entre elles
    for z in (c - 7, c + 7):
        turret(p, gate + 3, z, 3.6, H + 9, s, 11, (3, 8, H + 3))
    room = Mass(gate + 1, gate + 7, c - 4, c + 4, 0, (4,), jetty=1, roof="z", ends=(False, False), over=1, salt=2, ground=False,
                dormers=(("west", c),))
    room.levels = [((gate + 1, gate + 7, c - 4, c + 4), 0, 0), ((gate, gate + 7, c - 5, c + 5), H + 1, H + 4)]
    room.top = H + 5
    keep = {at: cell for at, cell in p.cells.items() if at[1] <= H - 1}
    raise_mass(p, room, s), cover(p, [room], s)
    p.cells.update(keep)
    for z in (c - 7, c + 7):                                  # les tours repassent devant la chambre
        turret(p, gate + 3, z, 3.6, H + 9, s, 11, (3, 8, H + 3))
    # les casernes, adossées au rempart de part et d'autre de la cour
    for z1, z2, salt in ((c - 9, c - 5, 1), (c + 5, c + 9, 4)):
        side = "south" if z1 < c else "north"
        lodge = Mass(c - 9, c - 1, z1, z2, 4, (4, 3), jetty=0, roof="x", over=1, salt=salt, dormers=((side, c - 5),))
        build(p, [lodge], s)
        wall = z2 if side == "south" else z1
        p.door(c - 5, 1, wall, "dark_oak", OPPOSITE[side])
        Face(p, side, wall).put(c - 5, 4, 1, "dark_oak_stairs[facing=%s,half=top]" % OPPOSITE[side])
        p.bed(c - 7, 1, z1 + 1 if side == "south" else z2 - 1, "red", "west")
        glow(p, lodge, 5)
    # le donjon : cinq niveaux, les derniers en bois et en surplomb
    tower = Mass(c + 1, c + 9, c - 4, c + 4, 7, (6, 6, 4, 4), jetty=1, stone=2, roof="spire", over=1, salt=3)
    build(p, [tower], s)
    turret(p, c + 1, c + 5, 2.6, 33, s, 10, (4, 10, 16, 22, 28))
    p.door(c + 1, 1, c, "dark_oak", "east"), glow(p, tower, 5)
    for u in (c - 1, c + 1):
        p.fill(c, 1, u, c, 4, u, CORAL), p.set(c - 1, 3, u, "lantern"), p.set(c - 1, 2, u, "sandstone_wall")
    balcony(p, Face(p, "west", c + 1), c - 3, c + 1, 15, s, 2, True)
    # le pavillon à la croix de Bourgogne, sur la tourelle
    pole = 45
    p.fill(c + 1, pole - 2, c + 5, c + 1, pole + 11, c + 5, "stripped_spruce_log[axis=y]")
    for row in range(7):
        for col in range(1, 11):
            cross = abs(row - (col - 1) * 6 / 9) < .8 or abs(row - (6 - (col - 1) * 6 / 9)) < .8
            p.set(c + 1, pole + 11 - row, c + 5 + col, "red_wool" if cross else "white_wool")
    # des rochers au pied des murs
    for n, (x, z) in enumerate(((3, 18), (4, 40), (52, 20), (53, 38), (20, 53), (38, 4))):
        crag(p, x, z, 4 + n % 2, 4.4, 3.5 + n % 3, ROCK, 60 + n)
