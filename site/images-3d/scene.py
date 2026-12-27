"""Images de présentation : navires et îles en blocs, éclairés avec Blender (Cycles).

    python scene.py <flotte|port|naufrage|cale> <sortie.png> [largeur] [hauteur] [échantillons]
    python scene.py <flotte|flotte-tel> <dossier> <largeur> <hauteur> <échantillons> <images> [première]

Avec un nombre d'images, la mer avance et les navires tanguent : 12 images par seconde, houle de 6 secondes
(72 images), plus 12 images à fondre sur les premières pour que le film boucle. Voir film.sh.

Textures dessinées ici, aucune ressource de Minecraft.
"""
import math, sys
import bpy, numpy as np
from mathutils import Vector

VUE, SORTIE = sys.argv[1], sys.argv[2]
LARG, HAUT, ECH = (int(a) if a else d for a, d in zip((sys.argv[3:] + [''] * 3)[:3], (960, 450, 24)))
IMAGES, PREMIERE = (int(a) if a else 0 for a in (sys.argv[6:] + [''] * 2)[:2])
rng = np.random.default_rng(7)

bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene

# ---------------------------------------------------------------- matières
PAL = {  # nom : couleur de base, motif
    'coque': ((.17, .085, .042), 'planche'), 'bois': ((.40, .235, .115), 'planche'),
    'clair': ((.56, .37, .19), 'planche'), 'mat': ((.27, .155, .075), 'tronc'),
    'voile': ((.86, .80, .68), 'laine'), 'rouge': ((.50, .045, .03), 'laine'),
    'noir': ((.035, .035, .045), 'laine'), 'or': ((.75, .47, .10), 'laine'),
    'carene': ((.33, .06, .035), 'planche'),
    'herbe': ((.15, .27, .06), 'grain'), 'terre': ((.25, .15, .085), 'grain'),
    'sable': ((.66, .54, .34), 'grain'), 'pierre': ((.27, .27, .275), 'pierre'),
    'feuille': ((.075, .19, .045), 'feuille'), 'chaux': ((.72, .66, .55), 'grain'),
    'tuile': ((.42, .13, .065), 'planche'), 'ombre': ((.02, .015, .012), 'grain'),
}

def texture(nom, base, motif):
    n = 16; v = rng.normal(1, .07, (n, n))
    if motif == 'planche':
        v = np.repeat(rng.normal(1, .05, (n, 8)), 2, 1) + rng.normal(0, .04, (n, n))
        for r in range(4): v[r * 4] *= .55; v[r * 4 + 1:r * 4 + 4] *= rng.normal(1, .07); v[r * 4:r * 4 + 4, (r * 7 + 3) % 16] *= .6
    elif motif == 'tronc': v = np.repeat(rng.normal(1, .16, (1, n)), n, 0) + rng.normal(0, .05, (n, n))
    elif motif == 'laine': v = 1 + .05 * np.sin(np.add.outer(np.arange(n), np.arange(n)) * math.pi / 2) + rng.normal(0, .025, (n, n))
    elif motif == 'pierre':
        v = np.kron(rng.normal(1, .13, (4, 4)), np.ones((4, 4))) + rng.normal(0, .05, (n, n)); v[::4] *= .72; v[:, ::8] *= .75
    elif motif == 'feuille': v = rng.choice([.45, .8, 1.1, 1.45], (n, n))
    elif motif == 'grain': v = np.kron(rng.normal(1, .1, (8, 8)), np.ones((2, 2))) + rng.normal(0, .07, (n, n))
    rgb = np.clip(np.multiply.outer(v, base), 0, 1)
    srgb = np.where(rgb <= .0031308, rgb * 12.92, 1.055 * rgb ** (1 / 2.4) - .055)
    img = bpy.data.images.new(nom, n, n)
    img.pixels = np.dstack([srgb, np.ones((n, n))]).ravel().tolist(); img.pack()
    return img

def matiere(nom, base, motif):
    m = bpy.data.materials.new(nom); m.use_nodes = True
    N, K = m.node_tree.nodes, m.node_tree.links; b = N['Principled BSDF']
    t = N.new('ShaderNodeTexImage'); t.image = texture(nom, base, motif); t.interpolation = 'Closest'
    a = N.new('ShaderNodeAttribute'); a.attribute_name = 'teinte'
    x = N.new('ShaderNodeMix'); x.data_type = 'RGBA'; x.blend_type = 'MULTIPLY'; x.inputs['Factor'].default_value = 1
    K.new(t.outputs['Color'], x.inputs[6]); K.new(a.outputs['Color'], x.inputs[7]); K.new(x.outputs[2], b.inputs['Base Color'])
    b.inputs['Roughness'].default_value = .78
    if motif in ('planche', 'pierre', 'tronc'):
        u = N.new('ShaderNodeBump'); u.inputs['Strength'].default_value = .35; u.inputs['Distance'].default_value = .06
        K.new(t.outputs['Color'], u.inputs['Height']); K.new(u.outputs['Normal'], b.inputs['Normal'])
    if nom in ('voile', 'rouge', 'noir') and motif == 'laine':  # la toile laisse passer un peu de jour
        s = N.new('ShaderNodeBsdfTranslucent'); K.new(x.outputs[2], s.inputs['Color'])
        g = N.new('ShaderNodeMixShader'); g.inputs[0].default_value = .45
        K.new(b.outputs[0], g.inputs[1]); K.new(s.outputs[0], g.inputs[2]); K.new(g.outputs[0], N['Material Output'].inputs[0])
    return m

def lumiere(nom, coul, force):
    m = bpy.data.materials.new(nom); m.use_nodes = True; N = m.node_tree.nodes; N.clear()
    e = N.new('ShaderNodeEmission'); e.inputs[0].default_value = (*coul, 1); e.inputs[1].default_value = force
    o = N.new('ShaderNodeOutputMaterial'); m.node_tree.links.new(e.outputs[0], o.inputs[0]); return m

MAT = {k: matiere(k, *v) for k, v in PAL.items()}
MAT['feu'] = lumiere('feu', (1, .34, .06), 13)
MAT['vitre'] = lumiere('vitre', (1, .40, .09), 3.2)

# ---------------------------------------------------------------- blocs -> maillage
FACES = [((1, 0, 0), [(1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)]), ((-1, 0, 0), [(0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)]),
         ((0, 1, 0), [(1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1)]), ((0, -1, 0), [(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)]),
         ((0, 0, 1), [(0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)]), ((0, 0, -1), [(0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0)])]

def maillage(nom, B):
    noms = sorted(set(B.values())); V, M, T = [], [], []
    for (x, y, z), t in B.items():
        k = noms.index(t); g = 1 + rng.normal(0, .07)
        for (dx, dy, dz), q in FACES:
            if (x + dx, y + dy, z + dz) in B: continue
            V.append([(x + a, y + b, z + c) for a, b, c in q]); M.append(k); T.append(g)
    V = np.array(V, 'f'); n = len(V)
    me = bpy.data.meshes.new(nom); me.vertices.add(n * 4); me.vertices.foreach_set('co', V.ravel())
    me.loops.add(n * 4); me.loops.foreach_set('vertex_index', np.arange(n * 4))
    me.polygons.add(n); me.polygons.foreach_set('loop_start', np.arange(n) * 4); me.polygons.foreach_set('material_index', M)
    me.uv_layers.new().data.foreach_set('uv', np.tile([0, 0, 1, 0, 1, 1, 0, 1], n).astype('f'))
    c = me.color_attributes.new('teinte', 'FLOAT_COLOR', 'POINT')
    c.data.foreach_set('color', np.repeat(np.column_stack([T, T, T, np.ones(n)]), 4, 0).astype('f').ravel())
    for t in noms: me.materials.append(MAT[t])
    me.update(); me.validate(); return me

# ---------------------------------------------------------------- le navire
def navire(voile='voile', pavillon='rouge', L=62, W=8):
    B, cordes = {}, []
    def quille(t): return -7 + 6 * max(0, (t - .86) / .14) ** 2 + 3 * max(0, (.08 - t) / .08) ** 2
    def pont(x): return 5 + round(2.2 * abs(x / L - .45) ** 2 * 4)
    def demi(x, z):
        t = x / L; k = quille(t)
        if z < k: return -1
        f = min(1, .80 + t * 1.6) if t < .125 else 1 if t < .58 else max(0, 1 - ((t - .58) / .44) ** 2.2)
        c = min(1, ((z - k + .6) / 7.5)) ** .5
        return W * f * c - (max(0, z - 4) * .16 if t < .8 else -max(0, z - 1) * .10) - .15
    def haut(x):
        t = x / L; h = pont(x) + 1
        if t < .30: h += 4
        if t < .15: h += 4
        if t > .82: h += 3
        return h
    def plein(x, y, z): return 0 <= x < L and z <= haut(x) and abs(y) <= demi(x, z)
    for x in range(L):
        for z in range(-8, 24):
            for y in range(-W - 2, W + 3):
                if not plein(x, y, z): continue
                bord = not all(plein(x + a, y + b, z + c) for a, b, c in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0))) or z == haut(x) and False
                if bord or (z <= quille(x / L) + 1):
                    r = z - pont(x)
                    t = 'carene' if z < 0 else 'or' if r == -4 else 'clair' if r in (0, 5) else 'coque' if r < 0 else 'bois'
                    if r == -2 and x % 5 in (1, 2) and .14 < x / L < .80: t = 'ombre'
                    B[x, y, z] = t
                elif z == pont(x) - 0 or (x / L < .30 and z == pont(x) + 4) or (x / L < .15 and z == pont(x) + 8) or (x / L > .82 and z == pont(x) + 3): B[x, y, z] = 'bois'
    # galerie de poupe : fenêtres éclairées et lanternes
    p0 = pont(0)
    for z in (p0 - 2, p0 + 2, p0 + 6):
        for y in range(-5, 6):
            if (0, y, z) in B: B[0, y, z] = 'vitre' if y % 3 else 'or'
        for y in range(-W, W + 1):
            if (0, y, z - 2) in B and (-1, y, z - 2) not in B and abs(y) < 7: B[-1, y, z - 2] = 'clair'
    for x in range(2, 18, 3):
        for s in (1, -1):
            for y in range(W + 2, 0, -1):
                if (x, s * y, pont(x) + 2) in B: B[x, s * y, pont(x) + 2] = 'vitre'; break
    for y in (-5, 0, 5):
        B[0, y, haut(0) + 1] = 'mat'; B[0, y, haut(0) + 2] = 'feu'
    # beaupré
    for i in range(20):
        x, z = L - 5 + i, haut(L - 1) - 1 + i // 2; B[x, 0, z] = 'mat'; B[x, 0, z + 1] = 'mat'
    zb = haut(L - 1) + 8
    # mâts et voiles carrées, gonflées vers l'avant
    def voilure(x0, z0, l, h, creux, bas=0):
        for y in range(-l - 1, l + 2): B[x0 + 1, y, z0 + 1] = 'mat'
        for k in range(h):
            v = (k + .5) / h; demi_l = l - (1 if k in (0,) else 0) + round(bas * v)
            for y in range(-demi_l, demi_l + 1):
                u = y / (demi_l + .5); d = creux * (1 - u * u * .75) * math.sin(math.pi * min(1, v * .80 + .12)); xs = x0 + 2 + round(d)
                if k == h - 1 and abs(u) < .55: continue
                B.setdefault((xs, y, z0 - k), voile)
                d2 = creux * (1 - u * u * .75) * math.sin(math.pi * min(1, (v + 1 / h) * .80 + .12))
                for q in range(min(xs, x0 + 2 + round(d2)), max(xs, x0 + 2 + round(d2))): B.setdefault((q, y, z0 - k), voile)
    for x0, sommet, etages in ((13, 44, ((39, 5, 8, 3, 1), (28, 7, 11, 4, 1))),
                               (30, 58, ((53, 5, 8, 3, 1), (43, 8, 13, 5, 1), (27, 11, 14, 6, 0))),
                               (47, 50, ((46, 5, 8, 3, 1), (36, 7, 12, 5, 1), (22, 9, 11, 5, 0)))):
        for z in range(0, sommet):
            B[x0, 0, z] = 'mat'
            if z < sommet * .55: B[x0 - 1, 0, z] = 'mat'; B[x0, 1, z] = 'mat'; B[x0 - 1, 1, z] = 'mat'
        for z0, l, h, c, b in etages: voilure(x0, z0, l, h, c, b)
        zh = etages[-1][0] + 3 if len(etages) == 3 else etages[-1][0] + 3
        for a in range(-2, 3):
            for b in range(-2, 3):
                B.setdefault((x0 + a, b, zh), 'bois')
                if max(abs(a), abs(b)) == 2: B.setdefault((x0 + a, b, zh + 1), 'clair')
        for i in range(9):  # flamme en tête de mât
            for k in range(3 if i < 6 else 1): B[x0 - 1 - i, round(math.sin(i * .7)), sommet - 1 - k - i // 5] = pavillon
        for s in (1, -1):
            for k in range(-3, 4): cordes.append(((x0, 0, zh), (x0 + k * 1.3 - 1, s * (W + .3), pont(x0) + 1)))
            cordes.append(((x0, 0, sommet - 3), (x0 - 9, s * (W - .5), pont(x0) + 2)))
    for a, b in (((47, 0, 48), (L + 13, 0, zb)), ((47, 0, 38), (L + 4, 0, zb - 4)), ((30, 0, 56), (47, 0, 38)), ((13, 0, 42), (30, 0, 30)), ((47, 0, 49), (30, 0, 57)), ((13, 0, 43), (0, 0, 18))): cordes.append((a, b))
    return maillage('navire', B), cordes

def cordage(cordes):
    cu = bpy.data.curves.new('cordes', 'CURVE'); cu.dimensions = '3D'; cu.bevel_depth = .07; cu.bevel_resolution = 1
    for a, b in cordes:
        s = cu.splines.new('POLY'); s.points.add(1); s.points[0].co = (*a, 1); s.points[1].co = (*b, 1)
    m = bpy.data.materials.new('corde'); m.use_nodes = True; m.node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value = (.10, .065, .04, 1)
    cu.materials.append(m); return cu

def poser(data, lieu, cap=0, gite=0, tangage=0, parent=None):
    o = bpy.data.objects.new('o', data); sc.collection.objects.link(o)
    o.location = lieu; o.rotation_euler = (math.radians(gite), math.radians(tangage), math.radians(cap)); o.parent = parent; return o

def flotte_navire(lieu, cap, voile='voile', pavillon='rouge', gite=0, tangage=0, lampe=True):
    me, co = navire(voile, pavillon); o = poser(me, lieu, cap, gite, tangage); poser(cordage(co), (.5, .5, .5), parent=o)
    if lampe:
        for p in ((-4, 0, 21), (8, 0, 14), (38, 0, 11)):
            l = bpy.data.lights.new('l', 'POINT'); l.energy = 2600; l.color = (1, .52, .2); l.shadow_soft_size = .6
            poser(l, p, parent=o)
    return o

# ---------------------------------------------------------------- l'île
def bruit(x, y, g):
    r = np.random.default_rng(g); s = 0
    for k in range(5):
        a, b, p = r.uniform(-1, 1), r.uniform(-1, 1), r.uniform(0, 6.3); f = .045 * 1.7 ** k
        s += math.sin((x * a + y * b) * f * 2.2 + p) / 1.5 ** k
    return s / 2.2

def ile(R=70, mont=34, graine=3, village=True, arbres=90):
    B, H = {}, {}
    for x in range(-R - 8, R + 9):
        for y in range(-R - 8, R + 9):
            d = math.hypot(x, y * 1.25) / R + bruit(x, y, graine) * .16
            if d > 1.08: continue
            h = -3 + 6 * max(0, 1.08 - d) ** .6 * 1.9
            h += mont * max(0, 1 - math.hypot(x + 14, y - 18) / (R * .62)) ** 1.5 * (1 + bruit(x * 2, y * 2, graine + 1) * .35)
            H[x, y] = int(h)
    plat = {}
    if village:  # le port s'étage face au large, côté -y
        for (x, y), h in H.items():
            if -34 < x < 42 and -50 < y < -14 and h > 0: H[x, y] = max(2, min(h, 3 + (y + 50) // 9)); plat[x, y] = 1
    for (x, y), h in H.items():
        bas = min([H.get((x + a, y + b), -4) for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))] + [h]) - 1
        for z in range(max(-4, bas), h + 1):
            t = 'sable' if h <= 3 and (x, y) not in plat else 'pierre' if h - bas > 4 or h > mont * .75 and bruit(x * 3, y * 3, 9) > -.2 else 'herbe' if z == h else 'terre'
            if z < 1 and t == 'herbe': t = 'sable'
            B[x, y, z] = t
    libres = [p for p, h in H.items() if h > 3]; rng.shuffle(libres); pose = []
    if village:
        for x0, y0 in ((-28, -40), (-16, -42), (-4, -40), (9, -42), (22, -40), (33, -36), (-24, -28), (-11, -29), (3, -27), (17, -28), (29, -24), (-4, -18), (12, -17)):
            if (x0, y0) not in H: continue
            z0 = H[x0, y0]; w, p, h = rng.integers(3, 5), 3, int(rng.integers(4, 8)); mur = rng.choice(['chaux', 'chaux', 'bois', 'pierre'])
            pose.append((x0, y0))
            for x in range(-w, w + 1):
                for y in range(-p, p + 1):
                    for z in range(-3, h):
                        if abs(x) == w or abs(y) == p:
                            coin = abs(x) == w and abs(y) == p
                            t = 'mat' if coin else 'vitre' if z % 3 == 2 and z > 0 and (x + y) % 3 == 0 and rng.random() < .75 else mur
                            B[x0 + x, y0 + y, z0 + 1 + z] = t
                for k in range(p + 2):
                    for s in (1, -1): B[x0 + x, y0 + s * (p + 1 - k), z0 + 1 + h + k] = 'tuile'
                    if abs(x) == w:
                        for y in range(-(p - k), p - k + 1): B[x0 + x, y0 + y, z0 + 1 + h + k] = mur
        for x0 in (-22, 2, 26):  # pontons
            for y in range(-84, -44):
                for x in range(-2, 3): B[x0 + x, y, 2] = 'bois'
                if y % 6 == 0:
                    for x in (-2, 2):
                        for z in range(-5, 4): B[x0 + x, y, z] = 'mat'
                if y % 12 == 0: B[x0 + 2, y, 4] = 'mat'; B[x0 + 2, y, 5] = 'feu'
            for _ in range(9):
                x, y = int(rng.integers(-1, 2)), int(rng.integers(-80, -50))
                B[x0 + x, y, 3] = 'clair'
        for z in range(0, 26):  # phare
            r = 4 if z < 3 else 3
            for x in range(-r, r + 1):
                for y in range(-r, r + 1):
                    if x * x + y * y <= r * r + 1: B[47 + x, -34 + y, z + 2] = 'rouge' if z % 8 in (4, 5, 6) else 'chaux'
        for x in range(-2, 3):
            for y in range(-2, 3):
                for z in (28, 29, 30): B[47 + x, -34 + y, z] = 'feu' if max(abs(x), abs(y)) < 2 else 'noir' if abs(x) == abs(y) == 2 else 'vitre'
                B[47 + x, -34 + y, 31] = 'tuile'
        pose.append((47, -34))
    n = 0
    for x0, y0 in libres:
        if n >= arbres: break
        if any(abs(x0 - a) < 8 and abs(y0 - b) < 7 for a, b in pose if (a, b) not in plat or True) and (x0, y0) in plat: continue
        if any((x0 - a) ** 2 + (y0 - b) ** 2 < 14 for a, b in pose): continue
        z0 = H[x0, y0]
        if z0 > mont * .7: continue
        pose.append((x0, y0)); n += 1; h = int(rng.integers(5, 9))
        for z in range(h): B[x0, y0, z0 + 1 + z] = 'mat'
        for x in range(-3, 4):
            for y in range(-3, 4):
                for z in range(-2, 3):
                    if x * x + y * y + z * z * 2 < 11 + rng.random() * 3: B.setdefault((x0 + x, y0 + y, z0 + h + z), 'feuille')
    return maillage('ile', B)

# ---------------------------------------------------------------- mer, ciel, caméra
def mer(vague=1.1, taille=150, n=5, graine=2):
    me = bpy.data.meshes.new('mer'); o = bpy.data.objects.new('mer', me); sc.collection.objects.link(o)
    m = o.modifiers.new('m', 'OCEAN'); m.geometry_mode = 'GENERATE'; m.repeat_x = m.repeat_y = n
    m.resolution = m.viewport_resolution = 13; m.spatial_size = taille; m.wave_scale = vague; m.choppiness = 1.1; m.wind_velocity = 14; m.random_seed = graine
    m.wave_alignment = .3
    w = bpy.data.materials.new('eau'); w.use_nodes = True; N, K = w.node_tree.nodes, w.node_tree.links; b = N['Principled BSDF']
    b.inputs['Base Color'].default_value = (.004, .040, .052, 1); b.inputs['Roughness'].default_value = .07; b.inputs['IOR'].default_value = 1.33
    no = N.new('ShaderNodeTexNoise'); no.inputs['Scale'].default_value = .9; no.inputs['Detail'].default_value = 6
    c = N.new('ShaderNodeTexCoord'); K.new(c.outputs['Object'], no.inputs['Vector'])
    u = N.new('ShaderNodeBump'); u.inputs['Strength'].default_value = .30; u.inputs['Distance'].default_value = .5
    K.new(no.outputs['Fac'], u.inputs['Height']); K.new(u.outputs['Normal'], b.inputs['Normal'])
    me.materials.append(w)
    bpy.context.view_layer.update()  # l'océan généré part d'un coin : on le recentre, puis une nappe plate file à l'horizon
    e = o.evaluated_get(bpy.context.evaluated_depsgraph_get()); q = [Vector(v) for v in e.bound_box]
    o.location = (-sum(v.x for v in q) / 8, -sum(v.y for v in q) / 8, 0)
    pl = bpy.data.meshes.new('nappe'); z, i, R = -.6, taille * n / 2 - 4, 6000
    pl.from_pydata([(a * i, b * i, z) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))] + [(a * R, b * R, z) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], [], [(0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)])
    pl.materials.append(w); poser(pl, (0, 0, 0)); return o

def ciel(haut, tour, force=.10, soleil=1.0):
    w = bpy.data.worlds.new('ciel'); sc.world = w; w.use_nodes = True; N, K = w.node_tree.nodes, w.node_tree.links
    s = N.new('ShaderNodeTexSky')
    try: s.sky_type = 'MULTIPLE_SCATTERING'
    except TypeError: s.sky_type = 'NISHITA'
    s.sun_elevation = math.radians(haut); s.sun_rotation = math.radians(tour); s.sun_intensity = soleil; s.sun_size = math.radians(1.4)
    for a, v in (('aerosol_density', 2.2), ('dust_density', 2.2), ('air_density', 1.3)):
        if hasattr(s, a): setattr(s, a, v)
    K.new(s.outputs[0], N['Background'].inputs[0]); N['Background'].inputs[1].default_value = force

def camera(ou, vers, focale):
    c = bpy.data.cameras.new('c'); c.lens = focale; c.clip_end = 5000; o = poser(c, ou); sc.camera = o
    o.rotation_euler = (Vector(vers) - Vector(ou)).to_track_quat('-Z', 'Y').to_euler(); return c

def cale():
    """L'intérieur d'une cale percée : la mer entre par la brèche, la cloison du fond tient."""
    B = {}
    for x in range(-13, 14):
        for y in range(0, 24):
            for z in range(-1, 12):
                mur = 11 - (2 if z < 2 else 1 if z < 4 else 0)
                if z in (-1, 11) or abs(x) >= mur or y == 23:
                    t = 'coque' if abs(x) >= mur else 'bois'
                    if y == 23 and abs(x) < mur: t = 'clair' if z in (3, 8) else 'bois'
                    if z == 11 and y % 5 == 2: t = 'mat'
                    B[x, y, z] = t
                elif y % 5 == 2 and (abs(x) == mur - 1 or z == 10): B[x, y, z] = 'mat'
    for y, z in ((9, 5), (10, 5), (9, 6), (10, 6), (11, 6), (10, 7), (8, 6), (11, 5), (9, 4), (10, 4)):
        for x in range(-13, -8): B.pop((x, y, z), None)
    for x0, y0, z0, c in ((5, 15, 0, 3), (5, 15, 3, 3), (1, 18, 0, 3), (6, 9, 0, 3), (-6, 18, 0, 3), (-6, 18, 3, 2), (2, 10, 1, 2)):
        for x in range(c):
            for y in range(c):
                for z in range(c):
                    b = sum(v in (0, c - 1) for v in (x, y, z)); B[x0 + x, y0 + y, z0 + z] = 'mat' if b >= 2 else 'clair'
    for x, y in ((0, 12), (-7, 7), (7, 20)): B[x, y, 9] = 'feu'; B[x, y, 10] = 'noir'
    poser(maillage('cale', B), (0, 0, 0))
    for x, y in ((0, 12), (-7, 7), (7, 20)):
        l = bpy.data.lights.new('l', 'POINT'); l.energy = 420; l.color = (1, .5, .2); l.shadow_soft_size = .4; poser(l, (x + .5, y + .5, 8.4))
    a = bpy.data.lights.new('jour', 'AREA'); a.energy = 9000; a.color = (.72, .88, 1); a.size = 5; o = poser(a, (-22, 9.5, 11)); o.rotation_euler = (Vector((0, 11, 2)) - Vector(o.location)).to_track_quat('-Z', 'Y').to_euler()
    m = mer(.22, 30, 2); m.location.z += 3.0; m.location.y += 12
    # la nappe d'eau qui tombe de la brèche
    e = bpy.data.materials.new('chute'); e.use_nodes = True; b = e.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = (.55, .80, .82, 1); b.inputs['Roughness'].default_value = .15; b.inputs['Transmission Weight'].default_value = .55
    J = {}
    for y in range(8, 12):
        for k in range(12):
            if rng.random() < .93: J[k // 3, y * 2 + k % 2, 8 - round((k / 4.2) ** 2 * .9)] = 1
    V, F = [], []
    for (x, y, z) in J:
        n = len(V); V += [(-10.6 + x * 1.0 + a, y / 2 + b_ * .5, z * .52 + c - .1) for a, b_, c in ((0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0), (0, 0, .5), (1, 0, .5), (1, 1, .5), (0, 1, .5))]
        F += [tuple(n + q for q in f) for f in ((0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7))]
    me = bpy.data.meshes.new('chute'); me.from_pydata(V, [], F); me.materials.append(e); poser(me, (0, 0, 0))

expo = 0
if VUE.startswith('flotte'):
    ciel(5, 48, .15); eau = mer(1.5)
    bateaux = [flotte_navire((60, 40, 0), 222, gite=3, tangage=-2),
               flotte_navire((-95, 560, 0), 214, 'rouge', 'noir', gite=3), flotte_navire((38, 700, 0), 222, 'voile', 'or', gite=3)]
    poser(ile(70, 60, 5, False, 120), (-420, 700, 0), 20); poser(ile(60, 40, 8, False, 60), (330, 560, 0), 60)
    if VUE == 'flotte': camera((-6, -92, 7), (6, 30, 27), 27)
    else: camera((18, -100, 6), (52, 30, 44), 25)
elif VUE == 'port':
    ciel(3.5, 60, .16); mer(.35)
    poser(ile(), (0, 0, 0)); flotte_navire((-44, -62, 0), 104); flotte_navire((66, -58, 0), 68, 'voile', 'or')
    poser(ile(70, 60, 5, False, 80), (-240, 300, 0), 20)
    camera((-24, -178, 36), (4, -30, 15), 31)
elif VUE == 'naufrage':
    ciel(9, 140, .10); mer(2.6, graine=5)
    flotte_navire((14, 0, -5), 196, 'voile', 'rouge', gite=-24, tangage=9, lampe=False)
    flotte_navire((-100, 190, 0), -28, 'noir', 'noir', gite=-3)
    camera((-34, -112, 10), (-22, 0, 21), 27); expo = .1
elif VUE == 'cale':
    ciel(30, -90, .05); cale(); camera((5.5, 1.2, 6.6), (-3.2, 13, 3.6), 19); expo = .45
sc.view_settings.view_transform = 'AgX'
try: sc.view_settings.look = 'AgX - Medium High Contrast'
except TypeError: pass
sc.view_settings.exposure = expo
r = sc.render; r.engine = 'CYCLES'; r.resolution_x, r.resolution_y = LARG, HAUT; r.image_settings.file_format = 'PNG'
cy = sc.cycles; cy.samples = ECH; cy.use_denoising = True; cy.max_bounces = 5; cy.sample_clamp_indirect = 4; cy.adaptive_threshold = .03; cy.caustics_reflective = False
if not IMAGES:
    r.filepath = SORTIE; bpy.ops.render.render(write_still=True)
else:
    r.use_persistent_data = True; repos = [(b, b.location.copy(), b.rotation_euler.copy()) for b in bateaux]
    for i in range(PREMIERE, IMAGES):
        t = i / 12; eau.modifiers['m'].time = 1 + t
        for k, (b, l, a) in enumerate(repos):
            q = 2 * math.pi * t / 6 + k * 2.1
            b.location.z = l.z + .7 * math.sin(q + .8)
            b.rotation_euler.x = a.x + math.radians(1.6) * math.sin(q); b.rotation_euler.y = a.y + math.radians(1.1) * math.sin(q + 1.7)
        r.filepath = f'{SORTIE}/{i:03}.png'; bpy.ops.render.render(write_still=True)

