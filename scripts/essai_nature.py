#!/usr/bin/env python3
"""Essai de la nature des îles : arbres, rochers, criques et bêtes, sur un vrai serveur.

    python3 scripts/essai_nature.py forge/build/libs/waterline-forge-0.43.0.jar [dossier] [--joueur]

Sans joueur : un monde neuf a nos arbres et ses hardes. Avec --joueur, un client les photographie d'île en île.
INVITES=dossier ajoute les mods de ce dossier, Biomes O' Plenty par exemple.
VUES="x,y,z,vers_x,vers_y,vers_z,nom;…" remplace les points de vue, pour la graine GRAINE (2017).
"""
import http.server, os, re, subprocess, sys, threading, time

import essai_serveur as essai
from essai_serveur import HOME, PLAYER, check

SEED = os.environ.get("GRAINE", "2017")
# Une île par climat : sa végétation, son relief, un point de ses terres.
LANDS = (("jungle", 1041, 2220), ("savane", 2838, 1826), ("cerisiers", 1142, -1160), ("sapins", 544, -2108),
         ("desert", 1077, 3280), ("bocage", 1158, 38))


def count(rcon, what):
    found = re.search(r"count: (\d+)", rcon.quiet(f"execute if entity {what}"))
    return int(found.group(1)) if found else 0


def lands(rcon):
    beasts = 0
    for name, x, z in LANDS:
        rcon.quiet(f"forceload add {x - 110} {z - 110} {x + 110} {z + 110}")
        started = time.time()
        while "passed" not in rcon.quiet(f"execute if loaded {x + 110} 64 {z + 110}") and time.time() - started < 120:
            time.sleep(.5)
        rate = 196 / (time.time() - started)
        time.sleep(3)
        here = count(rcon, f"@e[type=!player,type=!item,x={x - 110},y=50,z={z - 110},dx=220,dy=200,dz=220]")
        beasts += here
        print(f"MESURE {name} : {rate:.0f} tronçons par seconde, {here} bêtes")
        check(f"{name} : génération assez rapide pour naviguer", rate > 8, f"{rate:.0f}/s")
        rcon.quiet("forceload remove all")
    check("les îles sont habitées", beasts > 40, beasts)
    # INVITES=dossier de mods : Biomes O' Plenty plante certaines îles, jamais les autres ; sans lui, aucune.
    invited = bool(os.environ.get("INVITES"))
    for name, x, z, expected in (("cerisiers", 1142, -1160, invited), ("jungle", 1041, 2220, False),
                                 ("Port-Braise", 0, 0, False)):
        rcon.quiet(f"forceload add {x} {z}")
        time.sleep(3)
        found = any("passed" in rcon.quiet(f"execute if biome {x + dx} 90 {z + dz} biomesoplenty:{biome}")
                    for dx in range(-14, 15, 7) for dz in range(-14, 15, 7)
                    for biome in ("mediterranean_forest", "lavender_field", "jacaranda_glade", "tropics", "rainforest",
                                  "aspen_glade", "field", "maple_woods"))
        check(f"{name} : biomes invités {'présents' if expected else 'absents'}", found == expected)
    rcon.quiet("forceload remove all")


def views(rcon):
    rcon("gamemode spectator Essai")
    rcon("gamerule doDaylightCycle false")
    rcon("gamerule doWeatherCycle false")
    subprocess.run(["xdotool", "key", "F1"], check=False)
    for view in os.environ["VUES"].split(";"):
        x, y, z, tx, ty, tz, name = view.split(",")
        rcon.quiet(f"tp Essai {x} {y} {z} facing {tx} {ty} {tz}")
        time.sleep(int(os.environ.get("POSE", "14")))
        essai.picture(f"nature-{name}")


def main():
    essai.install()
    properties = HOME / "server.properties"
    properties.write_text(properties.read_text()
                          .replace("level-type=minecraft\\:flat", f"level-type=waterline\\:archipel\nlevel-seed={SEED}")
                          .replace("spawn-animals=false", "spawn-animals=true")
                          + f"view-distance={os.environ.get('VUE', '10')}\n")
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                     daemon=True).start()
    server = essai.start()
    client = None
    try:
        rcon = essai.Rcon()
        if PLAYER:
            client = essai.join(rcon)
            views(rcon)
        else:
            lands(rcon)
        check("le serveur tourne toujours", server.poll() is None)
        log = (HOME / "console.log").read_text(errors="replace")
        check("aucun arbre ne déborde de ses tronçons", "far chunk" not in log and "Detected setBlock" not in log)
    finally:
        if client:
            os.killpg(client.pid, 15)
        server.communicate("stop\n", timeout=90)
    print(f"{len(essai.failures)} échec(s)")
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
