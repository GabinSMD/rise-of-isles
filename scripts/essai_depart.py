#!/usr/bin/env python3
"""Essai de l'île de départ sur un vrai serveur Forge, dans un monde Rise of Isles.

    python3 scripts/essai_depart.py forge/build/libs/waterline-forge-0.33.0.jar [dossier] --ile DOSSIER [--ouvert] [--joueur]

« --ile » est le paquet de données qu'a écrit scripts/importer_ile.py : il se pose dans le dossier du monde.
Sans « --ouvert », le monde naît avec l'île. Avec, il s'ouvre d'abord sans elle, puis un opérateur la fait bâtir.
Avec « --joueur », un vrai client la photographie et essaie d'y casser un bloc.
"""
import json, os, pathlib, random, re, shutil, signal, subprocess, sys, tempfile, threading, time, http.server

AT = sys.argv.index("--ile")
ISLE = pathlib.Path(sys.argv[AT + 1]).resolve()
del sys.argv[AT:AT + 2]
OPEN = "--ouvert" in sys.argv

import essai_serveur as essai
from essai_serveur import HOME, PLAYER, check
from essai_import import reread
from importer_ile import FILES

def lay():
    """Pose le paquet de données dans le monde, comme le ferait celui qui tient le serveur."""
    shutil.copytree(ISLE, HOME / "world/datapacks/ile-de-depart", dirs_exist_ok=True)


def passed(rcon, test):
    return "passed" in rcon.quiet(f"execute if {test}")


def console():
    return (HOME / "console.log").read_text(errors="replace")


def load(rcon, box):
    x1, z1, x2, z2 = box
    # Minecraft refuse plus de 256 tronçons d'un coup, et un bloc pas chargé passerait pour faux.
    strips = [(x, z) for x in range(x1 - 16, x2 + 17, 240) for z in range(z1 - 16, z2 + 17, 240)]
    for x, z in strips:
        rcon.quiet(f"forceload add {x} {z} {min(x + 239, x2 + 16)} {min(z + 239, z2 + 16)}")
    for x, z in strips:
        for at in ((x, z), (min(x + 239, x2 + 16), min(z + 239, z2 + 16))):
            for _ in range(60):
                if passed(rcon, f"loaded {at[0]} 64 {at[1]}"):
                    break
                time.sleep(1)


def whole(rcon, index, cells, x, z):
    """Un échantillon des blocs de l'île, là où ils doivent être ; ils ont gardé leur sens."""
    ox, oz = index["origine"]
    left, top = x - index["largeur"] // 2, z - index["profondeur"] // 2
    solid = [at for at in cells if cells[at][0] not in ("minecraft:air", "minecraft:structure_void")]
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
    low = [at for at in cells if cells[at][0] == "minecraft:structure_void"]
    floating = [at for at in random.Random(3).sample(low, min(40, len(low)))
                if any(passed(rcon, f"block {at[0] - ox + left} {at[1] - down} {at[2] - oz + top} minecraft:{kind}")
                       for down in (0, 1, 3) for kind in ("water", "structure_void"))]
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
    rcon("item replace entity Essai weapon.mainhand with minecraft:lava_bucket")
    time.sleep(1)
    subprocess.run(["xdotool", "click", "3"], check=False)
    time.sleep(1)
    check("ni y vider un seau de lave", passed(rcon, f"block {x} {y + 1} {z} minecraft:air"), (x, y + 1, z))
    check("un joueur ne peut rien y casser", passed(rcon, f"block {x} {y} {z} {cells[at][0]}"), (x, y, z))


def peopled(rcon, index, left, top):
    """Ce qui n'est pas des blocs : le tableau et les gens."""
    if "tableau" in index:
        x, y, z, facing = index["tableau"]
        check("le tableau est posé", passed(rcon, f"block {left + x} {y} {top + z} waterline:port_board[facing={facing}]"))
    if "gens" in index:
        said = rcon.quiet("execute if entity @e[tag=waterline_ilien]")
        check("tous les habitants sont là, une seule fois", f"count: {len(index['gens'])}" in said, said)


def born(rcon, index, left, top):
    """On naît sur l'île, on y revient, et son tableau sert un nouveau venu sans remplacer les vrais ports."""
    if "naissance" not in index:
        return
    x, y, z, _ = index["naissance"]
    here = f"entity @a[name=Essai,x={left + x},y={y},z={top + z},distance=..4]"
    check("un nouveau venu naît sur l'île", passed(rcon, here), rcon.quiet("data get entity Essai Pos"))
    rcon("gamerule doImmediateRespawn true")
    rcon("tp Essai 0 200 0")
    time.sleep(3)
    rcon("kill Essai")
    time.sleep(8)
    check("sans lit, il y revient", passed(rcon, here), rcon.quiet("data get entity Essai Pos"))
    if "tableau" in index:
        x, y, z, _ = index["tableau"]
        rcon(f"tp Essai {left + x}.5 {y} {top + z + 1}.5 180 0")
        time.sleep(1)
        rcon("execute as Essai run contrat accepter courrier")
        check("il y prend un courrier pour Port-Braise", "waterline:letter" in rcon.quiet("data get entity Essai Inventory"))
        rcon("execute as Essai run contrat livrer")
        check("il ne le livre pas sur place", "waterline:letter" in rcon.quiet("data get entity Essai Inventory"))


def chat(rcon):
    """Parler à celui qui accueille : la fenêtre, puis son tableau."""
    host = '@e[type=waterline:townsman,nbt={ForgeData:{waterline_accueil:1b}},limit=1]'
    rcon.quiet(f"execute as Essai at {host} rotated as {host} run tp Essai ^ ^ ^1.8")
    time.sleep(1)
    rcon.quiet(f"execute as Essai at Essai anchored eyes facing entity {host} eyes run tp Essai ~ ~ ~ ~ ~")
    time.sleep(1)
    essai.click()
    time.sleep(1)
    essai.picture("depart-parler")
    for one in ("Tab", "Return"):
        subprocess.run(["xdotool", "key", one], check=False)
        time.sleep(.5)
    essai.picture("depart-tableau")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    time.sleep(1)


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
    index, cells, _ = reread(ISLE / FILES)
    jar = essai.JAR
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
            server, rcon = start(jar)
            check("sans ses fichiers, rien n'est bâti", "son paquet de données manque" in rcon("naval depart batir confirmer"))
            server.communicate("stop\n", timeout=90)
            lay()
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
            rcon(f"setblock {x} 30 {z} minecraft:chest")
            check("un coffre de joueur au fond l'arrête aussi", "est prise" in rcon("naval depart batir confirmer"))
            # Celui d'une épave, que personne n'a ouvert, est à la mer : l'île peut le recouvrir.
            rcon(f'data merge block {x} 30 {z} {{LootTable:"minecraft:chests/shipwreck_supply"}}')
            found = re.search(built, rcon("naval depart batir confirmer"))
        else:
            lay()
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
        peopled(rcon, index, left, top)
        if PLAYER:
            client = essai.join(rcon)
            born(rcon, index, left, top)
            chat(rcon)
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
