#!/usr/bin/env python3
"""Essai de la réputation, avec un vrai serveur et deux vrais clients.

    xvfb-run -a -s "-screen 0 1720x480x24" python3 scripts/essai_reputation.py forge/build/libs/waterline-forge-X.jar [dossier] --joueur

Les actes en mer (pirate vaincu, marchand pillé) sont vérifiés par essai_monde.py --mer.
"""
import gzip, http.server, os, re, shutil, signal, subprocess, sys, threading, time

import essai_serveur as essai
from essai_serveur import HOME, check

WINDOWS = {}


def log():
    return (HOME / "console.log").read_text(errors="replace")


def sole(*words):
    subprocess.run(["xdotool", *map(str, words)], check=False)


def key(name, wait=1.):
    sole("key", name)
    time.sleep(wait)


def last(name):
    """La dernière réputation écrite au journal pour ce joueur, avec son motif."""
    found = re.findall(rf"réputation : {name} ([+-]\d+) \((.+?)\), (-?\d+)", log())
    return (int(found[-1][0]), found[-1][1], int(found[-1][2])) if found else None


def counted(name):
    return len(re.findall(rf"réputation : {name} [+-]", log()))


def fell(rcon, victim, winner):
    rcon(f"damage {victim} 100 minecraft:player_attack by {winner}")
    time.sleep(3)
    rcon(f"tp Alix 0.5 200 4.5 180 0")
    rcon(f"tp Essai 0.5 200 0.5 0 0")
    time.sleep(1)


def screen(rcon, name):
    essai.sailor(rcon, "reputation")
    time.sleep(1.5)
    essai.picture(name)


def players(rcon):
    screen(rcon, "reputation-1-inconnu")
    key("Escape")
    check("un marin libre garde son nom tel quel", "Teleported Essai to" in rcon("tp Essai 0.5 200 0.5 0 0"))
    fell(rcon, "Alix", "Essai")
    check("attaquer un honnête marin coûte", last("Essai") == (-10, "Marin honnête attaqué", -10), last("Essai"))
    fell(rcon, "Alix", "Essai")
    check("la même victime ne compte qu'une fois", counted("Essai") == 1)
    fell(rcon, "Essai", "Alix")
    check("se défendre ne coûte rien", counted("Alix") == 0, last("Alix"))
    check("un opérateur corrige", "Forban" in rcon("naval reputation Essai -35"))
    check("le nom le dit", "Essai, forban" in rcon("tp Essai 0.5 200 0.5 0 0"))
    fell(rcon, "Essai", "Alix")
    check("vaincre un hors-la-loi rapporte", last("Alix") == (10, "Hors-la-loi vaincu", 10), last("Alix"))
    screen(rcon, "reputation-2-forban")
    key("Escape")
    rcon("naval reputation Alix -80")
    time.sleep(1.5)
    essai.picture("reputation-3-au-dessus-de-la-tete")
    rcon("naval reputation Alix 75")
    time.sleep(1.5)
    essai.picture("reputation-4-heros")
    key("e", 1.5)
    essai.picture("reputation-5-inventaire")
    key("Escape")
    key("Escape", 1.5)
    essai.picture("reputation-6-pause")
    key("Escape")


def cost(rcon, goods, count=8):
    """Ce que demande le port, sans payer : la bourse est vide."""
    said = essai.sailor(rcon, f"comptoir acheter {goods} {count}")
    found = re.search(r"Il faut (\d+) doublons", said)
    return int(found.group(1)) if found else said


def ports(rcon):
    rcon("setblock 300 119 0 minecraft:stone")
    rcon("tp Essai 300.5 120 0.5 180 30")
    time.sleep(5)
    rcon("execute positioned 300 120 0 run naval testhull ports")
    time.sleep(8)
    rcon("clear Essai waterline:doubloon")
    galet, braise = "tp Essai 300.5 120 -115.5 180 10", "tp Essai 308.5 120 0.0 0 25"
    prices = {}
    for score in (0, -35, -80, 75):
        rcon(f"naval reputation Essai {score}")
        for place, goods in ((braise, "sucre"), (galet, "bois")):
            rcon(place)
            time.sleep(1.5)
            prices[score, goods] = cost(rcon, goods)
    base = {goods: prices[0, goods] for goods in ("sucre", "bois")}
    check("le repaire fait 5 % au forban", prices[-35, "sucre"] == -(-base["sucre"] * 95 // 100), prices)
    check("et 10 % à la terreur", prices[-80, "sucre"] == -(-base["sucre"] * 90 // 100))
    check("Fort-Galet fait 10 % au héros", prices[75, "bois"] == -(-base["bois"] * 90 // 100))
    check("aucun port ne fait payer plus cher", prices[-80, "bois"] == base["bois"] and prices[75, "sucre"] == base["sucre"])

    rcon("naval reputation Essai -35")
    rcon(braise)
    time.sleep(1.5)
    check("pas de grâce au repaire", "Fort-Galet" in essai.sailor(rcon, "reputation grace"))
    rcon(galet)
    time.sleep(1.5)
    check("ni sans doublons", "Il faut 280" in essai.sailor(rcon, "reputation grace"))
    for _ in range(5):
        rcon("give Essai waterline:doubloon 60")
    screen(rcon, "reputation-7-grace")
    sole("mousemove", "--window", WINDOWS["Essai"], 638, 434)
    time.sleep(.5)
    sole("click", 1)
    time.sleep(1.5)
    essai.picture("reputation-8-gracie")
    check("la grâce s'achète d'un clic", essai.held(rcon, "waterline:doubloon") == 20
          and "achète sa grâce, 280 doublons" in log(), essai.held(rcon, "waterline:doubloon"))
    key("Escape")
    check("le nom est lavé", "forban" not in rcon("tp Essai 300.5 120 -115.5 180 10"))
    check("plus rien à gracier", "Personne" in essai.sailor(rcon, "reputation grace"))


def main():
    essai.install()
    shutil.rmtree(HOME / "world", ignore_errors=True)  # les noms d'un essai passé fausseraient celui-ci
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                     daemon=True).start()
    clients, server = [], None
    try:
        server = essai.start()
        rcon = essai.Rcon()
        rcon("forceload add 0 0")
        rcon("fill -6 199 -6 6 199 10 minecraft:oak_planks")
        rcon("gamerule doImmediateRespawn true")
        rcon("gamerule keepInventory true")
        rcon("gamerule doDaylightCycle false")
        rcon("time set noon")
        for name in ("Essai", "Alix"):
            clients.append(essai.join(rcon, name))
            seen = subprocess.run(["xdotool", "search", "--name", "Minecraft"], capture_output=True, text=True).stdout.split()
            WINDOWS[name] = next(w for w in reversed(seen) if w not in WINDOWS.values())
            sole("windowmove", WINDOWS[name], 0 if name == "Essai" else 860, 0)
            rcon(f"gamemode survival {name}")
        rcon("tp Alix 0.5 200 4.5 180 0")
        rcon("tp Essai 0.5 200 0.5 0 0")
        # Alix ouvre son menu de pause : sans cela, sa fenêtre garderait la souris.
        sole("windowfocus", "--sync", WINDOWS["Alix"])
        key("Escape")
        sole("windowfocus", "--sync", WINDOWS["Essai"])
        sole("mousemove", "--window", WINDOWS["Essai"], 427, 240)
        players(rcon)
        ports(rcon)
        rcon("naval reputation Alix -80")
        server.communicate("stop\n", timeout=90)
        server = essai.start()
        check("après un redémarrage, le nom reste", saved() == -80, saved())
        check("le serveur tourne toujours", server.poll() is None)
    finally:
        for client in clients:
            if client.poll() is None:
                os.killpg(client.pid, signal.SIGTERM)
        if server and server.poll() is None:
            server.communicate("stop\n", timeout=90)
        print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {f}" for f in essai.failures))
    sys.exit(bool(essai.failures))


def saved():
    """La plus basse réputation écrite dans la sauvegarde."""
    data = gzip.decompress((HOME / "world/data/waterline_reputation.dat").read_bytes())
    return min(int.from_bytes(raw, "big", signed=True) for raw in re.findall(rb"\x03\x00\x05score(....)", data, re.S))


if __name__ == "__main__":
    main()
