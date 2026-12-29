#!/usr/bin/env python3
"""Essai des avis de recherche et du marché noir, avec un vrai serveur et deux vrais clients.

    xvfb-run -a -s "-screen 0 1720x480x24" python3 scripts/essai_taverne.py forge/build/libs/waterline-forge-X.jar [dossier] --joueur

Le tavernier et le receleur sont posés à la main dans un monde plat : aucun fichier de l'île n'est nécessaire.
"""
import gzip, http.server, os, re, signal, subprocess, sys, threading, time

import essai_serveur as essai
from essai_serveur import HOME, check

WINDOWS = {}


def inventory(rcon, name="Essai"):
    return rcon.quiet(f"data get entity {name} Inventory")


def purse(rcon):
    return essai.held(rcon, "waterline:doubloon")


def sole(*words):
    subprocess.run(["xdotool", *map(str, words)], check=False)


def focus():
    sole("windowfocus", "--sync", WINDOWS["Essai"])


def slot(index):
    """Clique une case d'un coffre de trois rangées, fenêtre de 854 × 480, échelle 2."""
    row, column = divmod(index, 9)
    sole("mousemove", "--window", WINDOWS["Essai"], 2 * (125 + 16 + 18 * column), 2 * (36 + 26 + 18 * row))
    time.sleep(.4)
    sole("click", 1)
    time.sleep(1)


def shut():
    sole("key", "Escape")
    time.sleep(.8)


def visit(rcon, x):
    """Se met devant celui qui se tient en x, lui parle, et ouvre son étal."""
    rcon(f"tp Essai {x}.5 200 2.5 180 10")
    time.sleep(1.5)
    focus()
    sole("click", 3)
    time.sleep(1.5)
    essai.picture(f"parler-{x}")
    sole("key", "Tab")  # sa première réponse mène à l'étal
    sole("key", "Return")
    time.sleep(1.5)


def saved():
    file = HOME / "world/data/waterline_taverne.dat"
    return gzip.decompress(file.read_bytes()) if file.exists() else b""


def bounty(rcon):
    """La prime écrite dans la sauvegarde, zéro s'il n'y en a pas."""
    rcon("save-all flush")
    time.sleep(1)
    found = re.search(rb"\x03\x00\x05prime(....)", saved(), re.S)
    return int.from_bytes(found.group(1), "big") if found else 0


def tavern(rcon):
    rcon("give Essai waterline:doubloon 64")
    rcon("give Essai waterline:doubloon 56")
    visit(rcon, 0)
    essai.picture("taverne-1-vide")
    slot(22)
    essai.picture("taverne-2-visages")
    slot(0)
    essai.picture("taverne-3-mise")
    slot(12)
    essai.picture("taverne-4-avis")
    shut()
    check("miser coûte la mise", purse(rcon) == 70, purse(rcon))
    check("l'avis porte cette prime", bounty(rcon) == 50, bounty(rcon))
    check("tout le monde l'apprend", "50 doublons pour la tête de Alix" in (HOME / "console.log").read_text(errors="replace"))

    rcon("damage Alix 100 minecraft:player_attack by Essai")
    time.sleep(3)
    check("qui la fait tomber tient l'avis barré", "waterline_prime: 50" in inventory(rcon), inventory(rcon)[-300:])
    check("l'avis est décroché", bounty(rcon) == 0)
    rcon("damage Alix 100 minecraft:player_attack by Essai")
    time.sleep(3)
    check("la même tête ne se paie qu'une fois", inventory(rcon).count("waterline_prime") == 1)
    visit(rcon, 0)
    shut()
    check("le tavernier reprend l'avis et paie", purse(rcon) == 120 and "waterline_prime" not in inventory(rcon), purse(rcon))


def smugglers(rcon):
    rcon("time set 6000")
    rcon('give Essai waterline:crate{BlockEntityTag:{Marchandise:"rhum"}} 20')
    visit(rcon, 4)
    essai.picture("marche-1-jour")
    check("le jour, rien ne s'échange", purse(rcon) == 120 and essai.held(rcon, "waterline:crate") == 20)
    shut()  # sa réponse reste à l'écran
    rcon("gamerule doDaylightCycle false")
    rcon("time set 18000")
    visit(rcon, 4)
    essai.picture("marche-2-nuit")
    slot(18)
    essai.picture("marche-3-recel")
    gain = purse(rcon) - 120
    left = essai.held(rcon, "waterline:crate")
    check("il prend seize caisses par nuit, moins cher qu'au port", left == 4 and 16 <= gain < 16 * 26, (left, gain))
    slot(18)
    check("la dix-septième attend la nuit suivante", purse(rcon) == 120 + gain, purse(rcon))
    rcon("give Essai waterline:doubloon 64")
    before = purse(rcon)
    slot(2)
    essai.picture("marche-4-achat")
    check("une rareté s'achète", purse(rcon) < before and "Marché noir" in inventory(rcon), (before, purse(rcon)))
    rich = purse(rcon)
    sole("keydown", "shift")
    slot(3)
    sole("keyup", "shift")
    check("rien ne se prend sans payer", purse(rcon) == rich)
    shut()


def crew(rcon):
    rcon("execute as Essai run equipage fonder Embruns")
    rcon("execute as Essai run equipage inviter Alix")
    rcon("execute as Alix run equipage rejoindre Embruns")
    kept = bounty(rcon)
    rcon("damage Alix 100 minecraft:player_attack by Essai")
    time.sleep(3)
    check("son propre équipage ne touche rien", kept == 20 and bounty(rcon) == 20 and "waterline_prime" not in inventory(rcon),
          (kept, bounty(rcon)))


def main():
    essai.install()
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                     daemon=True).start()
    clients, server = [], None
    try:
        server = essai.start()
        rcon = essai.Rcon()
        for x, trade, name in ((0, "taverne", "Le tavernier"), (4, "marche-noir", "Le receleur")):
            rcon(f"forceload add {x} 0")
            rcon(f"fill {x - 1} 199 -1 {x + 1} 199 4 minecraft:oak_planks")
            rcon(f'summon minecraft:villager {x}.5 200 0.5 {{NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:["waterline_ilien"],'
                 f'CustomName:\'"{name}"\',ForgeData:{{waterline_commerce:"{trade}"}}}}')
        rcon("gamerule doImmediateRespawn true")
        rcon("gamerule keepInventory true")
        for name in ("Essai", "Alix"):
            clients.append(essai.join(rcon, name))
            seen = subprocess.run(["xdotool", "search", "--name", "Minecraft"], capture_output=True, text=True).stdout.split()
            WINDOWS[name] = next(w for w in reversed(seen) if w not in WINDOWS.values())
            sole("windowmove", WINDOWS[name], 0 if name == "Essai" else 860, 0)
            rcon(f"gamemode survival {name}")
        # Alix ouvre son menu de pause : sans cela, sa fenêtre garderait la souris.
        sole("windowfocus", "--sync", WINDOWS["Alix"])
        sole("key", "Escape")
        time.sleep(1)
        focus()
        sole("mousemove", "--window", WINDOWS["Essai"], 427, 240)
        rcon("clear Essai")
        tavern(rcon)
        smugglers(rcon)
        rcon("time set 6000")
        visit(rcon, 0)
        slot(22)
        slot(0)
        slot(10)
        shut()
        crew(rcon)
        server.communicate("stop\n", timeout=90)
        server = essai.start()
        rcon = essai.Rcon()
        rcon("time set 18000")
        check("après un redémarrage, l'avis est toujours là", bounty(rcon) == 20, bounty(rcon))
        check("le serveur tourne toujours", server.poll() is None)
    finally:
        for client in clients:
            os.killpg(client.pid, signal.SIGTERM)
        if server and server.poll() is None:
            server.communicate("stop\n", timeout=90)
        print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {f}" for f in essai.failures))
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
