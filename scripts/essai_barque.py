#!/usr/bin/env python3
"""Essai de la rade, de la barque et du passeur sur un vrai serveur Forge, avec un vrai client.

    python3 scripts/essai_barque.py forge/build/libs/waterline-forge-<version>.jar [dossier] --joueur

L'île de départ est ici une île inventée, en « C », avec une baie et un ponton : la vraie n'est pas dans ce dépôt.
Il faut un écran (Xvfb), xdotool et ImageMagick.
"""
import http.server, json, math, os, re, signal, subprocess, sys, threading, time
from contextlib import contextmanager

import essai_serveur as essai
from essai_mer import log, place, until
from essai_serveur import HOME, check, click, picture
from ports.etabli import DATA_VERSION, state, write_nbt

TILE = 48
WIDE, DEEP, LOW, HIGH = 96, 80, 54, 76
PONTOON = 41  # le rang du ponton, qui sort vers l'est


def cells():
    """Une île ronde et basse, une baie à l'ouest, un ponton à l'est. Rend {(x, y, z): bloc}."""
    found = {}
    for x in range(WIDE):
        for z in range(DEEP):
            away = math.hypot((x - 40) / 40, (z - 40) / 40)
            bay = abs(z - 40) < 9 - (x - 18) * .15 and x < 40
            if away > 1 or bay:
                continue
            top = 62 + round(9 * max(0, 1 - away) ** .8 + math.sin(x * .4) * math.cos(z * .3) * .7)
            top = max(62, top)
            for y in range(LOW, top + 1):
                found[x, y, z] = "stone" if y < top - 2 else "sand" if top < 64 else "grass_block" if y == top else "dirt"
    for x in range(76, 95):
        for z in range(PONTOON - 2, PONTOON + 2):
            found[x, 63, z] = "spruce_planks"
            if x % 6 == 4 and z in (PONTOON - 2, PONTOON + 1):
                for y in range(LOW, 63):
                    found[x, y, z] = "stripped_spruce_log"
                found[x, 64, z] = "spruce_fence"
                found[x, 65, z] = "lantern"
    return found


def isle():
    """L'île d'essai, rangée comme un paquet de données du monde."""
    pack = HOME / "world/datapacks/ile-essai"
    folder = pack / "data/waterline/structures/depart"
    folder.mkdir(parents=True, exist_ok=True)
    (pack / "pack.mcmeta").write_text(json.dumps({"pack": {"pack_format": 15, "description": "île d'essai"}}))
    tiles = {}
    for (x, y, z), block in sorted(cells().items(), key=lambda one: (one[0][1], one[0][0], one[0][2])):
        tiles.setdefault((x // TILE, z // TILE), []).append(([x % TILE, y - LOW, z % TILE], state(block)))
    for (i, k), blocks in tiles.items():
        palette = {}
        placed = [{"pos": at, "state": palette.setdefault(kind, len(palette))} for at, kind in blocks]
        names = [{"Name": n, **({"Properties": dict(p)} if p else {})} for n, p in palette]
        (folder / f"ile_{i}_{k}.nbt").write_bytes(write_nbt({
            "DataVersion": DATA_VERSION, "size": [min(TILE, WIDE - i * TILE), HIGH - LOW + 1, min(TILE, DEEP - k * TILE)],
            "entities": [], "blocks": placed, "palette": names}))
    (folder / "ile.json").write_text(json.dumps({"largeur": WIDE, "profondeur": DEEP, "bas": LOW, "haut": HIGH,
        "carreau": TILE, "carreaux": sorted(map(list, tiles)), "origine": [0, 0],
        "pontons": [[88, 63, PONTOON, "east"]]}))


@contextmanager
def held(name):
    subprocess.run(["xdotool", "keydown", name], check=False)
    time.sleep(.3)
    try:
        yield
    finally:
        subprocess.run(["xdotool", "keyup", name], check=False)


def key(name, seconds=.12):
    with held(name):
        time.sleep(seconds)


def numbers(rcon, of, field):
    return [float(v) for v in re.findall(r"-?\d+\.?\d*(?=[df])", rcon.quiet(f"data get entity {of} {field}").partition("data:")[2])]


# Celles qui attendent aux pontons ne comptent pas.
BARQUE = "@e[type=waterline:barque,nbt=!{attend:1b},limit=1,sort=nearest]"


def widen():
    """La fenêtre sur tout l'écran : les captures sont faites pour être montrées."""
    subprocess.run("xdotool search --name Minecraft | tail -1 | xargs -I{} sh -c "
                   "'xdotool windowmove {} 0 0; xdotool windowsize {} 1280 720'", shell=True, check=False)
    time.sleep(2)


def open_world():
    essai.install()
    settings = HOME / "server.properties"
    settings.write_text(settings.read_text().replace(
        "level-type=minecraft\\:flat", "level-type=waterline\\:archipel\nlevel-seed=2017"))
    isle()
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                     daemon=True).start()
    server = essai.start()
    rcon = essai.Rcon()
    found = until(lambda: re.search(r"L'île de départ est bâtie en (-?\d+), (-?\d+)", log()), 120)
    check("l'île d'essai est bâtie", bool(found))
    return server, rcon, tuple(map(int, found.groups()))


def afloat(rcon):
    return "passed" in rcon.quiet(f"execute if entity {BARQUE}")


def seated(rcon):
    return "waterline:barque" in rcon.quiet("data get entity Essai RootVehicle.Entity.id")


def mooring(rcon, west, north):
    """Un navire dans la rade : l'ancre, la barque, le retour à bord."""
    x, z = west + 146, north + 30
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 75 {z} 90 20")
    time.sleep(8)
    ship = re.search(r"navire gréé (\d+)", rcon(
        f"execute as Essai positioned {x} 63 {z} rotated 0 0 run naval testhull mouillage")).group(1)
    time.sleep(3)
    rcon("gamemode creative Essai")
    deck = f"tp Essai {x + .5} 66.2 {z + 3.7} 0 28"  # devant l'ancre, un peu au-dessus du pont : la houle le soulève
    rcon(deck)
    time.sleep(3)
    with held("shift"):
        click()
    check("en route, pas de barque", not afloat(rcon))
    rcon(deck)
    time.sleep(1.5)
    click()
    with held("shift"):
        click()
        check("à l'ancre, la barque est à l'eau", until(lambda: afloat(rcon), 5, .5))
        time.sleep(1.5)
        check("la touche encore enfoncée ne fait pas redescendre", seated(rcon))
    time.sleep(1)
    check("le joueur est aux rames", seated(rcon))
    picture("barque-1-au-bord")
    key("F5")
    with held("w"):
        time.sleep(3)
        picture("barque-2-rames")
        a = numbers(rcon, "Essai", "Pos")
        time.sleep(2)
        pace = math.dist(a, numbers(rcon, "Essai", "Pos")) / 2
    check("seul, elle avance à l'allure d'une barque", 3 < pace < 9, f"{pace:.1f} blocs par seconde")
    key("F5")
    key("F5")
    key("shift", .3)
    check("on en descend", until(lambda: not seated(rcon), 3, .5))
    time.sleep(5)
    check("loin du navire, elle attend", afloat(rcon))
    rcon(deck)
    time.sleep(1.5)
    with held("shift"):
        click()
    time.sleep(1)
    check("une seule barque par navire", len(re.findall("entity data", rcon.quiet(
        "execute as @e[type=waterline:barque,nbt=!{attend:1b}] run data get entity @s Pos"))) == 1)
    key("shift", .3)
    check("vide le long du bord, elle est hissée", until(lambda: not afloat(rcon), 10, 1))
    return ship


def ferry(rcon, west, north):
    """Le passeur : une barque prêtée, et la traversée."""
    rcon(f"tp Essai {west + 85.5} 64 {north + PONTOON + .5} -90 5")
    there = "execute positioned {} 64 {} if entity @e[type=waterline:townsman,tag=waterline_passeur,distance=..4]"
    check("un passeur tient le ponton de l'île", until(
        lambda: "passed" in rcon.quiet(there.format(west + 88, north + PONTOON)), 30))
    time.sleep(2)
    click()
    time.sleep(1.5)  # abordé de dos, il se retourne
    picture("barque-3-passeur")
    for one in ("Tab", "Tab", "Return"):  # sa deuxième réponse : l'autre rive
        key(one)
    time.sleep(6)
    check("il mène à Port-Braise", abs(numbers(rcon, "Essai", "Pos")[0] - west) > 100)
    check("il est aussi à Port-Braise", until(lambda: "passed" in rcon.quiet(
        "execute at Essai if entity @e[type=waterline:townsman,tag=waterline_passeur,distance=..4]"), 30))
    rcon("give Essai waterline:crate")
    before = numbers(rcon, "Essai", "Pos")
    rcon("execute as Essai run barque traverser")
    time.sleep(1)
    check("pas de marchandises dans sa barque", math.dist(before, numbers(rcon, "Essai", "Pos")) < 5)
    rcon("clear Essai")
    rcon("execute as Essai run barque traverser")
    time.sleep(4)
    check("et ramène à l'île", math.dist(numbers(rcon, "Essai", "Pos"), (west + 88, 64, north + PONTOON)) < 6)
    rcon("execute as Essai run barque emprunter")
    time.sleep(1.5)
    check("il prête une barque", seated(rcon))
    key("F5")
    time.sleep(.5)
    picture("barque-4-ponton")
    key("F5")
    key("F5")
    key("shift", .3)


def shoals(rcon, west, north):
    """Un navire libre trop près du rivage est ramené au large ; à l'ancre, il ne bouge pas."""
    x, z = west + 40, north + 93
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 90 {z + 12} 180 60")
    time.sleep(5)
    ship = re.search(r"navire gréé (\d+)", rcon(
        f"execute as Essai positioned {x} 63 {z} rotated 90 0 run naval testhull mouillage")).group(1)
    was = place(rcon, ship)
    now = until(lambda: (at := place(rcon, ship))[1] - was[1] > 14 and at, 60)
    check("le courant ramène le navire au large", bool(now), f"{was} puis {place(rcon, ship)}")
    picture("barque-5-courant")
    time.sleep(12)
    late = place(rcon, ship)
    time.sleep(4)
    check("puis il le lâche", math.dist(late, place(rcon, ship)) < 4, f"{late} puis {place(rcon, ship)}")


def main():
    client = None
    server, rcon, (x, z) = open_world()
    try:
        client = essai.join(rcon)
        widen()
        rcon("time set 3000")
        rcon("gamerule doDaylightCycle false")
        rcon("weather clear")
        west, north = x - WIDE // 2, z - DEEP // 2
        ship = mooring(rcon, west, north)
        still = place(rcon, ship)
        ferry(rcon, west, north)
        shoals(rcon, west, north)
        check("le navire à l'ancre n'a pas bougé", math.dist(still, place(rcon, ship)) < .5)
        check("le serveur tourne toujours", server.poll() is None)
    finally:
        if client:
            os.killpg(client.pid, signal.SIGTERM)
        if server.poll() is None:
            server.communicate("stop\n", timeout=90)
    faults = [line for line in log().splitlines() if "aterline" in line and "xception" in line]
    check("aucune exception du mod", not faults, faults[:3])
    print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {one}" for one in essai.failures))
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
