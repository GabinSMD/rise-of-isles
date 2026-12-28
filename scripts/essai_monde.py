#!/usr/bin/env python3
"""Essai du monde Rise of Isles sur un vrai serveur Forge.

Crée un monde « waterline:archipel », puis vérifie par RCON ce qu'un joueur y trouverait : les deux
ports fondés, des îles à leur place, un chenal devant chaque quai, la carte rangée avec la
sauvegarde, et au large des îles de tous les climats. Mesure aussi le temps de génération.

    python3 scripts/essai_monde.py forge/build/libs/waterline-forge-0.10.0.jar [dossier] [--joueur] [--conquete]

Avec --joueur, un vrai client visite les îles, leurs mâts se dressent, et des captures sont posées dans le dossier.
Avec --conquete en plus, il les prend, les ravitaille par mer, et la couronne survit à un redémarrage.
"""
import http.server, json, os, re, signal, subprocess, sys, threading, time

import essai_serveur as essai
from essai_serveur import HOME, PLAYER, check

CONQUEST = "--conquete" in sys.argv
SEED = os.environ.get("GRAINE", "2017")


def passed(rcon, test):
    return "passed" in rcon.quiet(f"execute if {test}")


def load(rcon, x, z, reach):
    """Génère un carré autour d'un point et rend le nombre de tronçons par seconde."""
    started = time.time()
    rcon.quiet(f"forceload add {x - reach} {z - reach} {x + reach} {z + reach}")
    corners = [(x + a * reach, z + b * reach) for a in (-1, 1) for b in (-1, 1)]
    while not all(passed(rcon, f"loaded {a} 64 {b}") for a, b in corners):
        if time.time() - started > 180:
            check("génération en moins de trois minutes", False)
            break
        time.sleep(0.2)
    return (2 * reach // 16 + 1) ** 2 / (time.time() - started)


# À 3 blocs par seconde et 10 tronçons de vue, un navire en découvre 4 par seconde. On veut le double.
ENOUGH = 8


def overall(rates):
    """Le débit d'ensemble de carrés de même taille : l'un d'eux déjà prêt ne gonfle pas le résultat."""
    return len(rates) / sum(1 / rate for rate in rates) if rates else 0


def look(rcon, isles, homes):
    rates = []
    for isle in isles:
        port = isle["port"]
        rates.append(load(rcon, port["x"], port["z"], 48))
        x, y, z = port["x"], port["y"], port["z"]
        founded = isle["id"] in homes
        check(f"{isle['nom']} : {'un tableau' if founded else 'pas de tableau'}",
              passed(rcon, f"block {x} {y} {z} waterline:port_board") == founded)
        if founded:
            check(f"{isle['nom']} : un mât libre", free(rcon, masts()[isle["nom"]]))
        # Le quai est ferme, et rien n'a poussé à hauteur d'homme devant le tableau.
        check(f"{isle['nom']} : sol du port", not passed(rcon, f"block {x} {y - 1} {z} minecraft:air")
              and not passed(rcon, f"block {x} {y - 1} {z} minecraft:water"))
        sea = [(dx, dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))
               if passed(rcon, f"block {x + 12 * dx} 62 {z + 12 * dz} minecraft:water")
               and passed(rcon, f"block {x + 12 * dx} 55 {z + 12 * dz} minecraft:water")]
        check(f"{isle['nom']} : de l'eau profonde à quai", len(sea) >= 1, sea)
        rcon.quiet("forceload remove all")
    rate = overall(rates)
    print(f"MESURE génération : {rate:.0f} tronçons par seconde en tout, {min(rates):.0f} au pire")
    check("génération assez rapide pour naviguer", rate > ENOUGH, f"{rate:.0f}/s")


def masts():
    """Les mâts dressés jusqu'ici : nom de l'île, place."""
    log = (HOME / "console.log").read_text(errors="replace")
    return {name: at.replace(",", "") for name, at in re.findall(
        r"archipel : (.+) est à prendre : mât en (-?\d+, -?\d+, -?\d+)", log)}


def raised(name):
    """Attend le mât d'une île : il vient quand son terrain est chargé, plus tard sur une machine chargée."""
    start = time.time()
    while name not in masts() and time.time() - start < 60:
        time.sleep(1)
    print(f"MESURE mât de {name} : {time.time() - start:.0f} s après la pose")
    return name in masts()


def free(rcon, mast):
    return passed(rcon, f"block {mast} waterline:flag_mast[flag=none]")


def read_chart():
    folder = HOME / "world/carte"
    for _ in range(60):
        if (folder / "iles.json").exists():
            break
        time.sleep(1)
    check("la carte est rangée avec la sauvegarde", (folder / "carte.png").exists())
    return json.loads((folder / "iles.json").read_text())


def trial(rcon):
    chart = read_chart()
    check("la graine du monde est celle de la carte", chart["graine"] == re.search(
        r"\[(-?\d+)\]", rcon("seed")).group(1))
    check("au moins douze îles sur la carte", len(chart["iles"]) >= 12, len(chart["iles"]))
    check("chaque île a son nom", len({isle["nom"] for isle in chart["iles"]}) == len(chart["iles"]))
    log = (HOME / "console.log").read_text(errors="replace")
    check("deux ports fondés", len(re.findall(r"archipel : (Port-Braise|Fort-Galet) fondé", log)) == 2)
    # Les plus proches du départ : les autres sont faites pareil, et l'essai reste court.
    isles = chart["iles"][:12]
    raised = masts()
    homes = {isle["id"]: isle for isle in isles if isle["nom"] in raised}
    check("les îles des deux ports sont à prendre aussi", len(raised) == 2 and len(homes) == 2, raised)
    look(rcon, isles, homes)
    return isles, homes, roam(rcon, chart["rayon"])


def sail(rcon, isles, homes, wild):
    visit(rcon, isles, homes)
    for name, (x, z) in wild.items():
        photograph(rcon, name, x, z, -60, 60, 125)


# Des climats de partout, des glaces aux terres rouges.
FAR = ("mushroom_fields", "ice_spikes", "jagged_peaks", "swamp", "eroded_badlands", "meadow", "frozen_ocean")


def roam(rcon, radius):
    """Prend le large : les îles continuent, et leur terrain se génère."""
    found, rates = {}, []
    for name in FAR:
        started = time.time()
        answer = rcon(f"execute positioned {radius + 1500} 64 0 run locate biome minecraft:{name}")
        spot = re.search(r"\[(-?\d+), (-?\d+), (-?\d+)\]", answer)
        check(f"au large : {name}", bool(spot), answer)
        if spot:
            x, z = int(spot.group(1)), int(spot.group(3))
            print(f"MESURE recherche de {name} : {time.time() - started:.0f} s")
            # Le premier carré prépare aussi ses abords : le suivant dit ce que vit un navire qui avance.
            load(rcon, x, z, 48)
            rates.append(load(rcon, x + 112, z, 48))
            # Minecraft brouille les limites de quelques blocs, et la recherche s'arrête à la première.
            check(f"{name} : le bon climat", any(
                passed(rcon, f"biome {x + dx} 64 {z + dz} minecraft:{name}")
                for dx in (-4, 0, 4) for dz in (-4, 0, 4)))
            rcon.quiet("forceload remove all")
            found[name] = (x, z)
    rate = overall(rates)
    check("au large : génération assez rapide pour naviguer", rate > ENOUGH, f"{rate:.0f}/s")
    return found


def photograph(rcon, name, x, z, dx, dz, y):
    rcon.quiet(f"tp Essai {x + dx} {y} {z + dz} facing {x} 70 {z}")
    time.sleep(int(os.environ.get("POSE", "12")))
    essai.picture(f"monde-{name}")


def visit(rcon, isles, homes):
    here = rcon("data get entity Essai Pos")
    at = [float(v) for v in re.findall(r"(-?[\d.]+)d", here)]
    check("le joueur apparaît sur un quai", any(
        abs(at[0] - isle["port"]["x"]) < 30 and abs(at[2] - isle["port"]["z"]) < 30 for isle in homes.values()), here)
    essai.picture("monde-0-arrivee")
    rcon("gamemode spectator Essai")
    subprocess.run(["xdotool", "key", "F1"], check=False)
    for isle in isles:
        # Du large, un peu de côté : le port, puis les terres derrière lui.
        port = isle["port"]
        dx, dz = port["x"] - isle["x"], port["z"] - isle["z"]
        far = (dx * dx + dz * dz) ** 0.5
        ux, uz = dx / far, dz / far
        x, z = port["x"] + 90 * ux - 60 * uz, port["z"] + 90 * uz + 60 * ux
        rcon.quiet(f"tp Essai {x:.0f} 118 {z:.0f} facing {port['x'] - 60 * ux:.0f} 66 {port['z'] - 60 * uz:.0f}")
        time.sleep(int(os.environ.get("POSE", "12")))
        essai.picture(f"monde-{isle['id']}")
        check(f"{isle['nom']} : son mât se dresse quand on arrive",
              raised(isle["nom"]) and free(rcon, masts()[isle["nom"]]))


def conquer(rcon, isles):
    """Six îles découvertes et prises une à une ; les deux dernières se ravitaillent sur place."""
    essai.sailor(rcon, "equipage fonder Les Embruns")
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    for n, isle in enumerate(isles):
        name, port = isle["nom"], isle["port"]
        rcon(f"tp Essai {port['x'] + .5} 66 {port['z'] + .5}")
        if not raised(name):
            check(f"{name} : son mât se dresse", False)
            continue
        foot(rcon, name)
        check(f"{name} est prise", "flotte" in essai.sailor(rcon, "ile hisser"))
        check(f"{name} : le mât porte le pavillon", not free(rcon, masts()[name]))
        owed = max(0, n - 3) and n
        if not owed:
            check(f"{name} : rien à livrer", "tout ce qu'il lui faut" in essai.sailor(rcon, "ile ravitailler"))
            continue
        ship = anchor(rcon, isle, owed)
        foot(rcon, name)
        check(f"{name} : {owed} caisses livrées depuis un navire au large",
              f"{owed} caisse(s) livrée(s). Tout y est" in essai.sailor(rcon, "ile ravitailler"))
        rcon(f"naval scuttle {ship}")
    essai.sailor(rcon, "couronne")
    time.sleep(2)
    essai.picture("conquete-couronne")
    subprocess.run(["xdotool", "key", "Escape"], check=False)
    time.sleep(12)  # le temps d'un rapport
    held = {i["nom"] for i in essai.Harbour.told("iles") if i["equipage"]}
    check("les autres outils voient les six îles tenues", held == {i["nom"] for i in isles}, held)


def foot(rcon, name):
    x, y, z = map(int, masts()[name].split())
    rcon(f"tp Essai {x}.5 {y} {z - 2}.5 0 20")
    time.sleep(2)


def anchor(rcon, isle, crates):
    """Un navire mouille au large du port, ses caisses en cale."""
    port = isle["port"]
    dx, dz = port["x"] - isle["x"], port["z"] - isle["z"]
    far = (dx * dx + dz * dz) ** 0.5
    x, z = round(port["x"] + 130 * dx / far), round(port["z"] + 130 * dz / far)
    rcon(f"tp Essai {x} 90 {z}")
    time.sleep(15)
    launched = rcon(f"execute as Essai positioned {x} 64 {z} run naval testhull rigged")
    ship = re.search(r"navire gréé (\d+)", launched).group(1)
    time.sleep(12)
    x, y, z = essai.sump(rcon(f"naval debug {ship}"))
    for i in range(crates):
        rcon(f"setblock {x + i % 5} {y + 3} {z + i // 5} waterline:crate{{Marchandise:\"sucre\"}}")
    return ship


def main():
    essai.install()
    properties = HOME / "server.properties"
    properties.write_text(properties.read_text()
                          .replace("level-type=minecraft\\:flat", f"level-type=waterline\\:archipel\nlevel-seed={SEED}")
                          .replace("generate-structures=false", "generate-structures=true")
                          + f"view-distance={os.environ.get('VUE', '10')}\n")
    if CONQUEST:
        threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                         daemon=True).start()
    client = None
    log = open(HOME / "console.log", "w")
    server = subprocess.Popen(["bash", "run.sh", "nogui"], cwd=HOME, stdout=log,
                              stderr=subprocess.STDOUT, stdin=subprocess.PIPE, text=True)
    try:
        started = time.time()
        while "Done (" not in (HOME / "console.log").read_text(errors="replace"):
            if server.poll() is not None or time.time() - started > 300:
                sys.exit("le serveur n'a pas démarré :\n"
                         + (HOME / "console.log").read_text(errors="replace")[-4000:])
            time.sleep(1)
        time.sleep(2)
        rcon = essai.Rcon()
        if CONQUEST:
            isles = read_chart()["iles"][:6]
            client = essai.join(rcon)
            conquer(rcon, isles)
            os.killpg(client.pid, signal.SIGTERM)
            client = None
            server.communicate("stop\n", timeout=90)
            server = essai.start()
            essai.Rcon()("naval couronner")
            check("après un redémarrage, le roi a bien ses six îles", "Couronne de la saison 1 : Les Embruns, avec 6 îles"
                  in (HOME / "console.log").read_text(errors="replace"))
        else:
            found = trial(rcon)
        if PLAYER and not CONQUEST:
            # Le joueur vient après : chercher un climat au loin fige le serveur, et il serait déconnecté.
            client = essai.join(rcon)
            sail(rcon, *found)
        check("le serveur tourne toujours", server.poll() is None)
    finally:
        if client:
            os.killpg(client.pid, signal.SIGTERM)
        if server.poll() is None:
            server.communicate("stop\n", timeout=90)
        text = (HOME / "console.log").read_text(errors="replace")
        errors = [l for l in text.splitlines() if "ERROR" in l or "aterline" in l and "xception" in l]
        print("\n".join(["--- erreurs du journal"] + errors[-30:] + ["--- fin du journal"]))
    print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {f}" for f in essai.failures))
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
