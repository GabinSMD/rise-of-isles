"""Les phares, avec deux vrais clients dans le monde Rise of Isles. Lancé par essai_monde.py --phares.

Un phare public se dresse, un équipage bâtit le sien, et chacun lit sur sa carte ce qu'il a le droit de lire, en retard.
"""
import math, os, re, signal, subprocess, time, zlib

import essai_serveur as essai
from essai_mer import log, order, until
from essai_serveur import HOME, check
from ports import etabli

DELAY = 24  # secondes, réglées avant le démarrage


def settings():
    folder = HOME / "world/serverconfig"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "waterline-phares.toml").write_text(f"[signalement]\ndelai = {DELAY / 60}\nmemoire = 4.0\n"
                                                 "[public]\nportee = 800\n")


def key(name, wait=1.):
    subprocess.run(["xdotool", "key", name], check=False)
    time.sleep(wait)


def told(rcon, command, name="Essai"):
    return rcon(f"execute as {name} at {name} run {command}")


def heard(name, words):
    """Vrai si ce texte est passé dans le chat de ce client."""
    return any("[CHAT]" in line and words in line for line in
               (HOME / f"client-{name}.log").read_text(errors="replace").splitlines())


def snap(rcon, name, x, y, z, tx, ty, tz, pose=8):
    rcon.quiet("gamemode spectator Essai")
    rcon.quiet(f"tp Essai {x:.0f} {y:.0f} {z:.0f} facing {tx:.0f} {ty:.0f} {tz:.0f}")
    time.sleep(pose)
    key("F1", .5)
    essai.picture(name)
    key("F1", .5)


def lamps(kind):
    return [(isle, *map(int, at)) for isle, *at in
            re.findall(rf"phare : {kind} sur « (.+?) » en (-?\d+), (-?\d+), (-?\d+)", log())]


def public(rcon, chart):
    """On longe les îles de la carte jusqu'à voir deux phares publics."""
    rcon.quiet("gamemode spectator Essai")
    planned = re.search(r"phares publics prévus : \[(.*?)\]", log()).group(1).split(", ")
    for isle in [i for i in chart["iles"] if i["id"] in planned]:
        port, reach = isle["port"], isle["rayon"] * .6
        rcon.quiet(f"tp Essai {(port['x'] + isle['x']) / 2:.0f} 130 {(port['z'] + isle['z']) / 2:.0f}")
        time.sleep(9)
        if isle["rayon"] > 110:
            for dx, dz in ((1, 1), (1, -1), (-1, -1), (-1, 1)):
                rcon.quiet(f"tp Essai {isle['x'] + dx * reach:.0f} 130 {isle['z'] + dz * reach:.0f}")
                time.sleep(6)
        if len(lamps("public")) >= 2:
            break
    found = lamps("public")
    check("des phares publics se dressent sur des îles sauvages", found, found)
    print("MESURE phares publics :", found, [l for l in log().splitlines() if "pas de phare public" in l])
    for n, (isle, x, y, z) in enumerate(found[:2]):
        place = next(i for i in chart["iles"] if i["id"] == isle)
        dx, dz = x - place["x"], z - place["z"]
        far = math.hypot(dx, dz) or 1
        snap(rcon, f"phare-1-public-{n + 1}", x + 34 * dx / far + 14 * dz / far, y + 9, z + 34 * dz / far - 14 * dx / far, x, y + 1, z)
        around = [rcon.quiet(f"data get block {x + a} {y + 25} {z + b} etoffe") for a, b in ((4, 0), (-4, 0), (0, 4), (0, -4))]
        check("l'étendard d'un phare public est gris", any("uni_gray" in one for one in around), around)
    return found


def hoisted():
    """Les étendards des bâtiments déjà dans le monde, lus dans sa sauvegarde : (étoffe, x, y, z)."""
    found = []
    for region in (HOME / "world/region").glob("*.mca"):
        raw = region.read_bytes()
        for slot in range(0, 4096, 4) if len(raw) > 8192 else ():
            at = int.from_bytes(raw[slot:slot + 3], "big") * 4096
            if at:
                size = int.from_bytes(raw[at:at + 4], "big")
                chunk = zlib.decompress(raw[at + 5:at + 4 + size])
                if b"etoffe" in chunk:
                    found += [(one["etoffe"], one["x"], one["y"], one["z"])
                              for one in etabli.read_nbt(chunk)["block_entities"] if one.get("etoffe")]
    return found


def ports(rcon, chart):
    """Les étendards des deux villes : tavernes, fort et navires à quai."""
    for isle in chart["iles"][:2]:
        rcon.quiet("gamemode spectator Essai")
        rcon.quiet(f"tp Essai {isle['port']['x']} 110 {isle['port']['z']}")
        time.sleep(4)
    rcon("save-all flush")
    flags = hoisted()
    print("MESURE étendards des ports :", flags)
    check("les deux ports ont leurs étendards", {"crane", "espagne", "bourgogne", "marine"} <= {one[0] for one in flags}, flags)
    for n, (cloth, x, y, z) in enumerate(flags):
        port = min((isle["port"] for isle in chart["iles"][:2]), key=lambda p: math.hypot(p["x"] - x, p["z"] - z))
        dx, dz = port["x"] - x, port["z"] - z
        far = math.hypot(dx, dz) or 1
        snap(rcon, f"etendard-{n}-{cloth}", x + 24 * dx / far, y + 3, z + 24 * dz / far, x, y - 5, z)


def crew(rcon, chart, taken):
    """Les Embruns prennent une île sans phare et y bâtissent le leur."""
    isle = next(i for i in chart["iles"][2:] if i["id"] not in [lamp[0] for lamp in taken])
    port = isle["port"]
    rcon.quiet("gamemode creative Essai")
    rcon.quiet(f"tp Essai {port['x'] + .5} 66 {port['z'] + .5}")
    mast = until(lambda: re.search(re.escape(isle["nom"]) + r" est à prendre : mât en (-?\d+), (-?\d+), (-?\d+)", log()), 60)
    mx, my, mz = map(int, mast.groups())
    told(rcon, "equipage fonder Les Embruns")
    rcon.quiet(f"tp Essai {mx}.5 {my} {mz - 2}.5")
    time.sleep(1)
    check("sans tenir l'île, pas de phare", "n'est pas à votre équipage" in told(rcon, "ile phare"))
    told(rcon, "ile hisser")
    rcon.quiet("clear Essai")
    check("sans doublons, pas de phare", "coûte 150 doublons" in told(rcon, "ile phare"))
    rcon.quiet("give Essai waterline:doubloon 200")
    told(rcon, "ile phare")
    left = re.search(r"(\d+) matching", rcon.quiet("clear Essai waterline:doubloon 0"))
    check("le phare à monter coûte 150 doublons", left and left.group(1) == "50", left)
    # Un plat : l'essai porte sur le phare, pas sur la recherche d'une place.
    dx, dz = (1, 0) if abs(port["x"] - mx) < abs(port["z"] - mz) else (0, 1)
    x, z = mx + 24 * dx, mz + 24 * dz
    rcon.quiet(f"fill {x - 7} {my} {z - 7} {x + 7} {my + 30} {z + 7} minecraft:air")
    rcon.quiet(f"fill {x - 7} {my - 3} {z - 7} {x + 7} {my - 1} {z + 7} minecraft:grass_block")
    rcon.quiet("gamemode survival Essai")
    rcon.quiet(f"tp Essai {x}.5 {my} {z - 6}.5 0 35")
    time.sleep(2)
    rcon.quiet("item replace entity Essai weapon.mainhand with waterline:light_kit")
    time.sleep(.6)
    essai.click()
    built = until(lambda: lamps("d'équipage"), 8)
    check("le phare se monte d'un clic", built, built)
    _, x, y, z = built[0]
    flag = rcon.quiet(f"data get block {x} {my + 25} {z - 4} etoffe")
    check("son étendard est à la couleur de l'équipage", "uni_red" in flag, flag)  # le premier fondé est rouge
    banners = [rcon.quiet(f"execute if block {x + side} {my + 15} {z - 3} minecraft:red_wall_banner") for side in (-2, 2)]
    check("ses bannières aussi", all("passed" in one for one in banners), banners)
    check("un seul par île", "a déjà son phare" in told(rcon, "ile phare"))
    solid = f"execute if block {x} {my + 17} {z + 3} minecraft:spruce_planks"
    check("la galerie est à sa place", "passed" in rcon.quiet(solid))
    rcon.quiet(f"tp Essai {x + 2}.5 {my + 18} {z}.5 0 90")
    time.sleep(1.5)
    subprocess.run(["xdotool", "mousedown", "1", "sleep", "4", "mouseup", "1"], check=False)
    check("personne ne le casse", "passed" in rcon.quiet(f"execute if block {x + 2} {my + 17} {z} minecraft:spruce_planks"))
    snap(rcon, "phare-2-equipage", x + 24, my + 13, z - 26, x, my + 12, z)
    snap(rcon, "phare-2-de-pres", x + 13, my + 24, z - 15, x, my + 22, z - 2, 4)
    snap(rcon, "mat-d-ile", mx - 10, my + 4, mz - 12, mx, my + 4, mz)
    rcon.quiet("time set midnight")
    snap(rcon, "phare-3-nuit", x + 24, my + 13, z - 26, x, my + 12, z, 4)
    rcon.quiet("time set noon")
    return isle, x, my, z, (mx, my, mz)


def hull(rcon, x, z):
    """Le joueur sur un navire d'essai mouillé là, la mer chargée."""
    rcon.quiet("gamemode spectator Essai")
    rcon.quiet(f"tp Essai {x} 75 {z} 90 0")
    time.sleep(12)
    launched = rcon(f"execute as Essai positioned {x} 63 {z} rotated 90 0 run naval testhull mouillage")
    ship = int(re.search(r"navire gréé (\d+)", launched).group(1))
    time.sleep(3)
    rcon.quiet("gamemode creative Essai")
    rcon.quiet(f"tp Essai {x} 66 {z} 90 0")
    time.sleep(2)
    return ship


def chart_of(name, steps=0, wait=5):
    """La carte, éloignée d'autant de crans, sans rien sous la souris."""
    key("n", wait)
    window = subprocess.run("xdotool search --name Minecraft | tail -1", shell=True, capture_output=True, text=True).stdout.strip()
    subprocess.run(["xdotool", "mousemove", "--window", window, "420", "240"], check=False)
    for _ in range(abs(steps)):
        essai.click("5" if steps > 0 else "4")
    subprocess.run(["xdotool", "mousemove", "--window", window, "300", "40"], check=False)
    time.sleep(3)
    essai.picture(name)
    key("n")


def seen_by_all(rcon, chart):
    """Devant un port, tout le monde finit par savoir où l'on était."""
    isle = chart["iles"][0]
    port = isle["port"]
    dx, dz = port["x"] - isle["x"], port["z"] - isle["z"]
    far = math.hypot(dx, dz)
    spot = lambda d: (round(port["x"] + d * dx / far), round(port["z"] + d * dz / far))
    ship = hull(rcon, *spot(75))
    noticed = until(lambda: heard("Essai", "vous a vus"), 25)
    check("celui qu'un phare voit le sait tout de suite", noticed)
    check("et personne d'autre avant le délai", "aucun navire signalé" in told(rcon, "ile phares"))
    # Un marchand peut passer au même moment : on ne lit que la ligne du petit navire.
    news = until(lambda: next((l for l in told(rcon, "ile phares").splitlines() if "Petit navire" in l), ""), DELAY + 15)
    check("puis tout le monde l'apprend", news, news)
    age = re.search(r"vu il y a (\d+) s", news or "")
    check("toujours avec le retard", age and int(age.group(1)) >= DELAY, news)
    check("de près, le pavillon se reconnaît", "« Les Embruns »" in (news or ""), news)
    chart_of("phare-4-carte-publique", -1)
    return ship


def seen_by_crew(rcon, isle, x, z):
    """Un pirate passe au large du phare de l'équipage."""
    dx, dz = isle["port"]["x"] - isle["x"], isle["port"]["z"] - isle["z"]
    far = math.hypot(dx, dz)
    # Assez loin des côtes pour qu'un pirate ait la place.
    sx, sz = round(isle["port"]["x"] + 190 * dx / far), round(isle["port"]["z"] + 190 * dz / far)
    hull(rcon, sx, sz)
    check("un pirate passe", order(rcon, "pirate"))
    told_crew = until(lambda: heard("Essai", "Pirate, vu il y a"), DELAY + 50)
    check("l'équipage l'apprend de son phare", told_crew)
    line = [l for l in told(rcon, "ile phares").splitlines() if "Pirate" in l]
    check("il le retrouve dans la liste", line, line)
    rcon.quiet("gamemode spectator Essai")
    chart_of("phare-5-carte-equipage", -2)
    chart_of("phare-6-portees", 2)
    return line


def not_by_others(rcon, others):
    """Un autre joueur n'a que les phares publics."""
    rival = essai.join(rcon, "Rival")
    others.append(rival)
    mine, his = told(rcon, "ile phares"), told(rcon, "ile phares", "Rival")
    check("un autre ne lit pas le phare d'un équipage", "Pirate" in mine and "Pirate" not in his, (mine, his))
    check("mais il lit les phares publics", "vu il y a" in his, his)
    os.killpg(rival.pid, signal.SIGTERM)


def strike(rcon, x, y, z):
    rcon.quiet("gamemode creative Essai")
    rcon.quiet(f"tp Essai {x}.5 {y} {z - 8}.5")
    time.sleep(3)
    check("l'équipage le démonte", "démonté" in told(rcon, "ile phare demonter"))
    time.sleep(1)
    gone = rcon.quiet(f"execute if blocks {x - 5} {y} {z - 5} {x + 5} {y + 27} {z + 5} {x - 5} 220 {z - 5} all")
    check("il n'en reste rien", "passed" in gone.lower(), gone)


def trial(rcon, chart, others):
    """PHARES=carte ne joue que les navires signalés, sans les phares publics des îles ni le rival ; PHARES=etendards, que les pavillons."""
    rcon("time set noon")
    rcon("gamerule doDaylightCycle false")
    rcon("gamerule doWeatherCycle false")
    started = time.time()
    short = os.environ.get("PHARES") == "carte"
    if os.environ.get("PHARES") == "etendards":
        ports(rcon, chart)
        _, x, y, z, _ = crew(rcon, chart, [])
        return strike(rcon, x, y, z)
    found = [] if short else public(rcon, chart)
    isle, x, y, z, mast = crew(rcon, chart, found)
    seen_by_all(rcon, chart)
    seen_by_crew(rcon, isle, x, z)
    if not short:
        not_by_others(rcon, others)
    strike(rcon, x, y, z)
    home = chart["iles"][1]  # Fort-Galet
    snap(rcon, "phare-8-fort-galet", home["port"]["x"] + 20, 100, home["port"]["z"] + 45, home["port"]["x"], 80, home["port"]["z"] - 30, 20)
    rcon.quiet("gamemode creative Essai")
    rcon.quiet("tp Essai {}.5 {} {}.5".format(mast[0], mast[1], mast[2] - 2))
    time.sleep(1)
    told(rcon, "couronne")
    time.sleep(3)
    essai.picture("phare-7-mat")
    print(f"MESURE essai des phares : {time.time() - started:.0f} s")
