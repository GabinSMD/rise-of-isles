#!/usr/bin/env python3
"""Essai de l'île de départ sur un vrai serveur Forge, dans un monde Rise of Isles.

    python3 scripts/essai_depart.py forge/build/libs/waterline-forge-0.23.0.jar [dossier] --ile DOSSIER [--ouvert] [--joueur]

« --ile » est ce qu'a écrit scripts/importer_ile.py : ses fichiers sont ajoutés à une copie du jar.
Sans « --ouvert », le monde naît avec l'île. Avec, il s'ouvre d'abord sans elle, puis un opérateur la fait bâtir.
Avec « --joueur », un vrai client la photographie et essaie d'y casser un bloc.
"""
import json, os, pathlib, random, re, shutil, signal, subprocess, sys, tempfile, threading, time, http.server, zipfile

AT = sys.argv.index("--ile")
ISLE = pathlib.Path(sys.argv[AT + 1]).resolve()
del sys.argv[AT:AT + 2]
OPEN = "--ouvert" in sys.argv

import essai_serveur as essai
from essai_serveur import HOME, PLAYER, check
from essai_import import reread

FOLDER = "data/waterline/structures/depart/"


def fitted(jar):
    """Une copie du jar, avec l'île dedans."""
    copy = pathlib.Path(tempfile.mkdtemp(prefix="depart-")) / jar.name
    with zipfile.ZipFile(jar) as before, zipfile.ZipFile(copy, "w", zipfile.ZIP_DEFLATED) as after:
        for name in before.namelist():
            if not name.startswith(FOLDER):
                after.writestr(name, before.read(name))
        for path in sorted(ISLE.glob("ile*")):
            after.writestr(FOLDER + path.name, path.read_bytes())
    return copy


def passed(rcon, test):
    return "passed" in rcon.quiet(f"execute if {test}")


def console():
    return (HOME / "console.log").read_text(errors="replace")


def load(rcon, box):
    x1, z1, x2, z2 = box
    rcon.quiet(f"forceload add {x1 - 16} {z1 - 16} {x2 + 16} {z2 + 16}")
    for x, z in ((x1, z1), (x1, z2), (x2, z1), (x2, z2)):
        for _ in range(60):
            if passed(rcon, f"loaded {x} 64 {z}"):
                break
            time.sleep(1)


def whole(rcon, index, cells, x, z):
    """Un échantillon des blocs de l'île, là où ils doivent être ; ils ont gardé leur sens."""
    ox, oz = index["origine"]
    left, top = x - index["largeur"] // 2, z - index["profondeur"] // 2
    solid = [at for at in cells if cells[at][0] != "minecraft:air"]
    wrong = []
    for at in random.Random(1).sample(solid, min(400, len(solid))):
        name, props = cells[at]
        words = name + ("[" + ",".join(f"{k}={v}" for k, v in props) + "]" if props else "")
        place = f"{at[0] - ox + left} {at[1]} {at[2] - oz + top}"
        if not passed(rcon, f"block {place} {words}"):
            wrong.append((place, words))
    check("400 blocs de l'île à leur place, avec leur sens", not wrong, wrong[:5])
    dry = [at for at in cells if cells[at][0] == "minecraft:air" and at[1] <= 62]
    wet = [at for at in random.Random(2).sample(dry, min(100, len(dry)))
           if passed(rcon, f"block {at[0] - ox + left} {at[1]} {at[2] - oz + top} minecraft:water")]
    check("les cales et les caves restent sèches", not wet, wet[:5])
    low = [at for at in solid if at[1] == index["bas"]]
    floating = [at for at in random.Random(3).sample(low, min(40, len(low)))
                if passed(rcon, f"block {at[0] - ox + left} {at[1] - 1} {at[2] - oz + top} minecraft:water")]
    check("l'île repose sur le fond", not floating, floating[:5])
    return left, top


def guarded(rcon, index, cells, left, top):
    """Un joueur ordinaire frappe le plus haut bloc plein qui a de l'air au-dessus."""
    ox, oz = index["origine"]
    at = max((a for a in cells if cells[a][0].endswith(("planks", "log", "stone", "grass_block", "dirt"))
              and (a[0], a[1] + 1, a[2]) not in cells and (a[0], a[1] + 2, a[2]) not in cells), key=lambda a: a[1])
    x, y, z = at[0] - ox + left, at[1], at[2] - oz + top
    rcon("deop Essai")
    rcon("gamemode survival Essai")
    rcon("item replace entity Essai weapon.mainhand with minecraft:netherite_axe{Enchantments:[{id:efficiency,lvl:5}]}")
    rcon(f"tp Essai {x}.5 {y + 1} {z}.5 0 90")
    time.sleep(3)
    subprocess.run(["xdotool", "mousedown", "1", "sleep", "4", "mouseup", "1"], check=False)
    time.sleep(1)
    essai.picture("depart-casser")
    check("un joueur ne peut rien y casser", passed(rcon, f"block {x} {y} {z} {cells[at][0]}"), (x, y, z))


def photograph(rcon, index, x, z):
    rcon("gamemode spectator Essai")
    subprocess.run(["xdotool", "key", "F1"], check=False)
    far = max(index["largeur"], index["profondeur"]) * .8 + 15
    for n, (dx, dz, y) in enumerate(((far, far * .3, 85), (-far * .7, -far * .7, 100), (far * .2, -far, 66))):
        rcon.quiet(f"tp Essai {x + dx:.0f} {y} {z + dz:.0f} facing {x} 72 {z}")
        time.sleep(12)
        essai.picture(f"depart-{n + 1}")
    subprocess.run(["xdotool", "key", "F1"], check=False)


def start(jar):
    for old in (HOME / "mods").glob("waterline-forge-*.jar"):
        old.unlink()
    shutil.copy(jar, HOME / "mods")
    return essai.start(), essai.Rcon()


def main():
    index, cells, _ = reread(ISLE)
    jar = fitted(essai.JAR)
    essai.install()
    settings = HOME / "server.properties"
    settings.write_text(settings.read_text().replace(
        "level-type=minecraft\\:flat", f"level-type=waterline\\:archipel\nlevel-seed={os.environ.get('GRAINE', '2017')}"))
    if PLAYER:
        threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                         daemon=True).start()
    server = client = None
    try:
        built = r"L'île de départ est bâtie en (-?\d+), (-?\d+)"
        if OPEN:
            server, rcon = start(essai.JAR)
            check("sans ses fichiers, rien n'est bâti", "ne contient pas d'île de départ" in rcon("naval depart batir confirmer"))
            server.communicate("stop\n", timeout=90)
            server, rcon = start(jar)
            check("un monde ouvert n'est pas touché tout seul", not re.search(built, console()))
            x, z = map(int, os.environ.get("PLACE", "586 -69").split())
            rcon(f"forceload add {x} {z}")
            for _ in range(60):
                if passed(rcon, f"loaded {x} 64 {z}"):
                    break
                time.sleep(1)
            rcon(f"setblock {x} 63 {z} minecraft:oak_planks")
            check("une construction de joueur l'arrête", "est prise" in rcon("naval depart batir confirmer"))
            rcon(f"setblock {x} 63 {z} minecraft:air")
            found = re.search(built, rcon("naval depart batir confirmer"))
        else:
            server, rcon = start(jar)
            for _ in range(120):  # les villes et l'île se bâtissent après le « Done » du serveur
                if found := re.search(built, console()):
                    break
                time.sleep(1)
        check("l'île est bâtie", bool(found))
        if not found:
            return
        x, z = map(int, found.groups())
        print("MESURE " + re.search(r"île bâtie en \d+ ms", console()).group(0))
        box = (x - index["largeur"] // 2, z - index["profondeur"] // 2, x + index["largeur"] // 2, z + index["profondeur"] // 2)
        load(rcon, box)
        left, top = whole(rcon, index, cells, x, z)
        rcon("save-all flush")
        server.communicate("stop\n", timeout=90)
        server, rcon = start(jar)
        check("après un redémarrage, elle n'est pas bâtie deux fois", "déjà bâtie" in rcon("naval depart batir confirmer"))
        load(rcon, box)
        whole(rcon, index, cells, x, z)
        if PLAYER:
            client = essai.join(rcon)
            photograph(rcon, index, x, z)
            guarded(rcon, index, cells, left, top)
        check("le serveur tourne toujours", server.poll() is None)
    finally:
        if client:
            os.killpg(client.pid, signal.SIGTERM)
        if server and server.poll() is None:
            server.communicate("stop\n", timeout=90)
        print("\n".join(["--- erreurs du journal"] + [line for line in console().splitlines()
                                                     if "ERROR" in line or "aterline" in line and "xception" in line][-20:]))
        print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {f}" for f in essai.failures))
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
