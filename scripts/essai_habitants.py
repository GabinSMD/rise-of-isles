#!/usr/bin/env python3
"""Essai des habitants et de leur conversation, avec un vrai serveur et un vrai client.

    xvfb-run -a -s "-screen 0 1280x720x24" python3 scripts/essai_habitants.py forge/build/libs/waterline-forge-X.jar [dossier] --joueur

Dans un monde plat : des villageois d'une version d'avant changent d'habits, on parle, on répond, on s'éloigne. Les quinze
tenues sont prises en photo. ECHELLE=3 agrandit l'interface, pour des captures à montrer.
"""
import http.server, os, re, signal, subprocess, sys, threading, time

import essai_serveur as essai
from essai_serveur import HOME, check

TRADES = ("pirate", "corsaire", "capitaine", "matelot", "marchand", "tavernier", "forgeron", "pecheur", "charpentier",
          "paysan", "garde", "alchimiste", "vagabond", "notable", "contrebandier")
MASTER = '@e[tag=waterline_habitant,limit=1]'


def key(*names, wait=.8):
    for name in names:
        subprocess.run(["xdotool", "key", name], check=False)
        time.sleep(.25)
    time.sleep(wait)


def numbers(rcon, of, field):
    return [float(v) for v in re.findall(r"-?\d+\.?\d*(?=[df])", rcon.quiet(f"data get entity {of} {field}").partition("data:")[2])]


def look(rcon, x, y, z, at):
    """Se place, et regarde quelqu'un dans les yeux."""
    rcon.quiet(f"tp Essai {x} {y} {z}")
    time.sleep(.6)
    rcon.quiet(f"execute as Essai at Essai anchored eyes facing entity {at} eyes run tp Essai ~ ~ ~ ~ ~")
    time.sleep(.6)


def settle(rcon):
    """Les gens tels que les posait la version d'avant : des villageois, avec nos étiquettes."""
    rcon.quiet("fill -12 199 -12 40 199 12 minecraft:spruce_planks")
    rcon.quiet("fill -12 199 -9 40 204 -9 minecraft:stripped_spruce_wood")
    rcon.quiet("fill -10 200 1 -3 201 8 minecraft:barrier outline")  # qu'elle ne tombe pas de l'estrade
    rcon.quiet("fill -9 200 2 -4 201 7 minecraft:air")
    for i, trade in enumerate(TRADES):
        for row, name in enumerate(("Marin", "Voisine", "Vieux")):
            rcon.quiet(f'summon minecraft:villager {2 * i}.5 200 {-7 + 3 * row}.5 {{NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,'
                       f'Tags:["waterline_ilien","rang{row}"],CustomName:\'"{name}{i}, {"vieux " if row == 2 else ""}{trade}"\'}}')
    rcon.quiet('summon minecraft:villager -6.5 200 4.5 {Invulnerable:1b,PersistenceRequired:1b,Tags:["waterline_habitant"],'
               'VillagerData:{profession:"minecraft:cartographer",level:2,type:"minecraft:plains"},'
               'CustomName:\'"Aliénor, capitainerie"\',ForgeData:{waterline_metier:"MAITRE_DU_PORT",waterline_port:"braise",'
               'waterline_foyer:' + str(-7 << 38 | 4 << 12 | 200) + 'L}}')


def clothes(rcon):
    left = len(re.findall("entity data", rcon.quiet("execute as @e[type=villager] run data get entity @s Pos")))
    check("plus un seul villageois", left == 0, left)
    looks = {i: rcon.quiet(f'data get entity @e[type=waterline:townsman,name="Marin{i}, {t}",limit=1] Allure') for i, t in enumerate(TRADES)}
    print(looks)
    check("chacun a l'habit de son métier", all(re.search('"[a-z]+_[hf][0-3]"', v) for v in looks.values())
          and "forgeron" in looks[6] and "garde" in looks[10] and "savant" in looks[11], looks)
    check("elle n'a rien oublié", "capitaine_f0" in rcon.quiet(f"data get entity {MASTER} Allure")
          and "MAITRE_DU_PORT" in rcon.quiet(f"data get entity {MASTER} ForgeData"))
    check("personne n'est né deux fois", rcon.quiet("execute if entity @e[type=waterline:townsman]").strip().endswith(str(3 * len(TRADES) + 1)),
          rcon.quiet("execute if entity @e[type=waterline:townsman]"))


def crowd(rcon):
    key("F1", wait=.2)
    for shot, x in enumerate((4, 14, 24)):
        rcon.quiet(f"tp Essai {x}.5 201.2 3.5 180 14")
        time.sleep(2.5)
        essai.picture(f"habitants-foule-{shot}")
    key("F1", wait=.2)


def talking(rcon):
    rcon.quiet(f"effect give {MASTER} minecraft:slowness 3 100 true")  # le temps de l'aborder, elle se promène
    time.sleep(.5)
    x, _, z = numbers(rcon, MASTER, "Pos")
    look(rcon, x, 200, z + 2 if z < 5 else z - 2, MASTER)
    essai.click()
    time.sleep(1.5)
    essai.picture("habitants-parler-1")
    a = numbers(rcon, MASTER, "Pos")
    time.sleep(5)
    b = numbers(rcon, MASTER, "Pos")
    check("elle s'arrête pour écouter", abs(a[0] - b[0]) + abs(a[2] - b[2]) < .3, (a, b))
    me = numbers(rcon, "Essai", "Pos")
    time.sleep(.5)
    subprocess.run(["xdotool", "keydown", "w"], check=False)
    time.sleep(1)
    subprocess.run(["xdotool", "keyup", "w"], check=False)
    check("la fenêtre est bien là : on ne marche pas", me == numbers(rcon, "Essai", "Pos"))
    key("Tab", "Return", wait=1.5)
    essai.picture("habitants-parler-2")
    key("Tab", "Tab", "Return", wait=1.5)
    essai.picture("habitants-parler-3")
    rcon.quiet("tp Essai 20 200 4")
    time.sleep(2)
    subprocess.run(["xdotool", "keydown", "w"], check=False)
    time.sleep(1)
    subprocess.run(["xdotool", "keyup", "w"], check=False)
    time.sleep(.5)
    now = numbers(rcon, "Essai", "Pos")
    check("s'éloigner ferme la fenêtre", abs(now[0] - 20) + abs(now[2] - 4) > .5, now)


def idle(rcon):
    for i, row in ((0, 1), (1, 1), (14, 1)):
        at = f'@e[tag=rang{row},sort=nearest,limit=1]'
        rcon.quiet(f"tp Essai {2 * i}.5 200 -1.5")
        time.sleep(.5)
        look(rcon, 2 * i + .5, 200, -1.6, at)
        essai.click()
        time.sleep(1.5)
        essai.picture(f"habitants-seul-{i}")
        key("Escape")


def main():
    essai.install()
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                     daemon=True).start()
    client = server = None
    try:
        server = essai.start()
        rcon = essai.Rcon()
        rcon.quiet("forceload add -16 -16 47 15")
        settle(rcon)
        time.sleep(2)
        clothes(rcon)
        client = essai.join(rcon)
        subprocess.run("xdotool search --name Minecraft | tail -1 | xargs -I{} sh -c "
                       "'xdotool windowmove {} 0 0; xdotool windowsize {} 1280 720'", shell=True, check=False)
        rcon.quiet("gamemode creative Essai")
        talking(rcon)
        idle(rcon)
        crowd(rcon)
        check("le client n'a pas planté", client.poll() is None)
        check("le serveur tourne toujours", server.poll() is None)
        rcon.quiet("save-all flush")
        rcon.quiet("forceload remove all")
    finally:
        if client:
            os.killpg(client.pid, signal.SIGTERM)
        if server and server.poll() is None:
            server.communicate("stop\n", timeout=90)
        print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {f}" for f in essai.failures))
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
