#!/usr/bin/env python3
"""Essai des marchés des îles, avec un vrai serveur et deux vrais clients.

    xvfb-run -a -s "-screen 0 1720x480x24" python3 scripts/essai_marches.py forge/build/libs/waterline-forge-X.jar [dossier] --joueur

Deux équipages, deux îles, deux marchés : on bâtit, on commerce avec le marchand, puis entre marins. Dossier neuf.
"""
import http.server, os, re, signal, subprocess, sys, threading, time

sys.argv.append("--bataille")  # un blocus d'une minute, quinze secondes au mât
import essai_serveur as essai
from essai_serveur import HOME, check

WINDOWS = {}
NOW = ["Essai"]
GOODS = {"sucre": "Sucre", "fer": "Fer", "rhum": "Rhum", "bois": "Bois d'œuvre", "etoffes": "Étoffes", "epices": "Épices"}
HOTBAR = 197  # hauteur de la barre d'inventaire, dans une fenêtre de six rangées


def sole(*words):
    subprocess.run(["xdotool", *map(str, words)], check=False)


def key(name, wait=.8):
    sole("key", name)
    time.sleep(wait)


def point(x, y):
    """Clique en coordonnées d'interface, dans la fenêtre du joueur en cours."""
    sole("mousemove", "--window", WINDOWS[NOW[0]], 2 * x, 2 * y)
    time.sleep(.3)
    sole("click", 1)
    time.sleep(.8)


def slot(index):
    """Une case du marché : six rangées, fenêtre de 854 × 480, échelle 2."""
    row, column = divmod(index, 9)
    point(141 + 18 * column, 35 + 18 * row)


def bag(column):
    """Une case de sa propre barre."""
    point(141 + 18 * column, 9 + HOTBAR + 8 - 9)


def turn(name):
    """Passe la souris à l'autre joueur : celui qui la quitte reste au menu de pause."""
    if NOW[0] != name:
        key("Escape")
        NOW[0] = name
        sole("windowfocus", "--sync", WINDOWS[name])
        time.sleep(.5)
        key("Escape")


def told(rcon, name, command):
    return rcon(f"execute as {name} at {name} run {command}")


def held(rcon, item, name="Essai"):
    found = re.search(r"(\d+) matching", rcon.quiet(f"clear {name} {item} 0"))
    return int(found.group(1)) if found else 0


def purse(rcon, name="Essai"):
    return held(rcon, "waterline:doubloon", name)


def pay(rcon, name, sum_):
    while sum_ > 0:
        rcon.quiet(f"give {name} waterline:doubloon {min(64, sum_)}")
        sum_ -= 64


def quotes(rcon, isle):
    """Ce que vend et achète un marché, lu dans « /ile marches »."""
    text = told(rcon, "Essai", "ile marches")
    part = text[text.index(isle):]
    sold, bought = (re.search(word + r" : (.*?)(?=Vend|Achète|Envie|  |\n|$)", part).group(1) for word in ("Vend", "Achète"))
    return tuple({title.strip(): int(price) for title, price in re.findall(r"([^\d,]+) (\d+)", side)} for side in (sold, bought))


def visit(rcon, name, x):
    """Se met devant le comptoir et ouvre le marché."""
    turn(name)
    rcon(f"tp {name} {x}.5 120 15.4 0 12")
    time.sleep(1.2)
    sole("click", 3)
    time.sleep(1.2)
    essai.picture(f"parler-{name}-{x}")
    key("Tab", .3)
    key("Return", 1.2)


def raise_market(rcon, name, x):
    turn(name)
    rcon(f"tp {name} {x}.5 120 13.5 0 40")
    time.sleep(1.2)
    rcon(f"item replace entity {name} weapon.mainhand with waterline:market_kit")
    time.sleep(.5)
    sole("click", 3)
    time.sleep(1.5)


def blocks(rcon, x, kind):
    """Combien de blocs de ce genre dans le marché bâti là. Lecture par une copie sur elle-même, sans rien changer."""
    return int(essai.number(r"(\d+)", rcon.quiet(f"clone {x - 8} 118 13 {x + 8} 128 26 {x - 8} 160 13 filtered {kind}")) or 0)


def building(rcon):
    check("sans île, pas de marché", "n'est pas à votre équipage" in told(rcon, "Essai", "ile marche"))
    for name, crew in (("Essai", "Embruns"), ("Alix", "Cendreux")):
        told(rcon, name, f"equipage fonder Les {crew}")
        check(f"{name} tient son île", "flotte" in told(rcon, name, "ile hisser"))
    rcon("clear Essai")
    check("sans doublons, pas de marché", "coûte 100 doublons" in told(rcon, "Essai", "ile marche"))
    pay(rcon, "Essai", 150)
    told(rcon, "Essai", "ile marche")
    check("le marché à monter coûte 100 doublons", purse(rcon) == 50 and held(rcon, "waterline:market_kit") == 1, purse(rcon))
    rcon("clear Essai waterline:market_kit")
    rcon("tp Essai 500.5 120 4.5 0 60")
    raise_market(rcon, "Essai", 500)
    check("il se monte d'un clic", blocks(rcon, 500, "minecraft:red_wool") > 20)
    check("l'objet est consommé", held(rcon, "waterline:market_kit") == 0)
    check("un seul par île", "a déjà son marché" in told(rcon, "Essai", "ile marche"))
    raise_market(rcon, "Alix", 900)
    check("la toile prend la couleur de l'équipage", blocks(rcon, 900, "minecraft:blue_wool") > 20
          and blocks(rcon, 900, "minecraft:red_wool") == 0)
    turn("Essai")
    rcon("tp Essai 507.5 121 7.5 25 8")
    time.sleep(2.5)
    essai.picture("marche-1-dehors")
    before = blocks(rcon, 500, "minecraft:barrel")
    rcon("tp Essai 500.5 120 15.4 45 45")
    time.sleep(1)
    sole("mousedown", 1)
    time.sleep(4)
    sole("mouseup", 1)
    check("personne ne le casse", blocks(rcon, 500, "minecraft:barrel") == before)


def merchant(rcon):
    sold, bought = quotes(rcon, "Le Croc")
    check("il vend deux marchandises et achète les quatre autres", len(sold) == 2 and len(bought) == 4, (sold, bought))
    want = next(iter(bought))
    ident = next(k for k, v in GOODS.items() if v == want)
    rcon("clear Alix")
    rcon(f'give Alix waterline:crate{{BlockEntityTag:{{Marchandise:"{ident}"}}}} 10')
    visit(rcon, "Alix", 500)
    essai.picture("marche-2-marchand")
    order = [name for name in GOODS.values() if name in bought]
    slot(29 + 2 * order.index(want))
    gain = purse(rcon, "Alix")
    check("il achète les caisses d'un visiteur", held(rcon, "waterline:crate", "Alix") == 0 and gain > 0, gain)
    check("dix caisses rapportent moins que dix fois la première", 5 * bought[want] <= gain < 10 * bought[want], (gain, bought[want]))
    essai.picture("marche-3-vendu")
    slot(12)
    check("il vend les siennes", held(rcon, "waterline:crate", "Alix") == 4 and purse(rcon, "Alix") < gain,
          (gain, purse(rcon, "Alix")))
    slot(29 + 2 * order.index(want))
    check("il ne rachète pas ce qu'il vend", held(rcon, "waterline:crate", "Alix") == 4)
    slot(49)
    essai.picture("marche-4-cours")
    key("Escape")
    check("le prix baisse après une vente", quotes(rcon, "Le Croc")[1][want] < bought[want])
    return want, ident


def cargo(rcon, ident):
    """Un navire au mouillage se décharge sans porter les caisses."""
    turn("Essai")
    rcon("tp Essai 500.5 120 -40.5 180 30")
    time.sleep(3)
    ship = re.search(r"navire gréé (\d+)", told(rcon, "Essai", "naval testhull rigged")).group(1)
    time.sleep(10)
    x, y, z = essai.sump(rcon(f"naval debug {ship}"))
    for i in range(5):
        rcon(f'setblock {x + i} {y + 3} {z} waterline:crate{{Marchandise:"{ident}"}}')
    before = purse(rcon)
    visit(rcon, "Essai", 500)
    essai.picture("marche-5-a-bord")
    for column in (29, 31, 33, 35):
        slot(column)
    key("Escape")
    check("les caisses du navire se vendent du comptoir", purse(rcon) > before, (before, purse(rcon)))
    rcon(f"naval scuttle {ship}")


def between_sailors(rcon):
    rcon("clear Alix")
    pay(rcon, "Alix", 100)
    rcon("item replace entity Alix hotbar.3 with minecraft:diamond 8")
    visit(rcon, "Alix", 500)
    bag(3)
    essai.picture("marche-6-reglage")
    slot(15)
    slot(15)
    slot(15)
    slot(30)
    essai.picture("marche-7-lots")
    check("le lot quitte son sac", held(rcon, "minecraft:diamond", "Alix") == 0)
    key("Escape")
    rcon("clear Essai")
    pay(rcon, "Essai", 100)
    visit(rcon, "Essai", 500)
    slot(46)
    essai.picture("marche-8-acheter")
    slot(0)
    check("un autre l'achète", held(rcon, "minecraft:diamond") == 8 and purse(rcon) == 60, purse(rcon))
    rcon("item replace entity Essai hotbar.4 with minecraft:honeycomb 5")
    bag(4)
    slot(32)
    check("une commande se paie d'avance", purse(rcon) == 50, purse(rcon))
    slot(53)
    check("la caisse revient à l'équipage", purse(rcon) > 50, purse(rcon))
    slot(47)
    essai.picture("marche-9-commandes")
    key("Escape")
    rcon("item replace entity Alix hotbar.5 with minecraft:honeycomb 5")
    visit(rcon, "Alix", 500)
    slot(47)
    slot(0)
    check("on la livre, et l'on est payé", held(rcon, "minecraft:honeycomb", "Alix") == 0 and purse(rcon, "Alix") == 110,
          purse(rcon, "Alix"))
    slot(51)
    essai.picture("marche-10-affaires")
    slot(4)
    check("la vente se retire, part de l'île déduite", purse(rcon, "Alix") == 148, purse(rcon, "Alix"))
    # Un lot qui reste, pour le redémarrage et le démontage.
    rcon("item replace entity Alix hotbar.3 with minecraft:emerald 7")
    bag(3)
    slot(30)
    check("un second lot est posé", held(rcon, "minecraft:emerald", "Alix") == 0)
    key("Escape")


def health(rcon):
    return float(essai.number(r"([\d.]+)f", rcon.quiet("data get entity Alix Health")) or 0)


def truce(rcon):
    rcon("tp Alix 500.5 120 13.5")
    rcon("effect give Alix minecraft:instant_health 1 10 true")
    time.sleep(1.5)
    full = health(rcon)
    rcon("damage Alix 4 minecraft:player_attack by Essai")
    check("devant un marché, on ne se blesse pas", health(rcon) == full, health(rcon))
    rcon("tp Essai 500.5 120 -40.5")
    rcon("tp Alix 503.5 120 -40.5")
    time.sleep(1.5)
    rcon("damage Alix 4 minecraft:player_attack by Essai")
    check("plus loin, si", health(rcon) < full, health(rcon))


def conquest(rcon):
    """Les Cendreux prennent Le Croc : le marché ferme, puis change de couleur."""
    rcon("tp Essai 500.5 120 -40.5")
    rcon("tp Alix 508.5 120 -40.5 180 30")
    time.sleep(3)
    ship = re.search(r"navire gréé (\d+)", told(rcon, "Alix", "naval testhull rigged")).group(1)
    time.sleep(8)
    rcon("tp Alix 502.5 120 0.5")
    time.sleep(1)
    check("le blocus commence", "Blocus commencé" in told(rcon, "Alix", "ile hisser"))
    check("on ne démonte pas pendant un siège", "Pas pendant un siège" in told(rcon, "Essai", "ile marche demonter"))
    time.sleep(65)
    rcon("naval bataille le-croc")
    time.sleep(5)
    check("pendant la bataille, le marché ferme", "Le Croc," not in told(rcon, "Essai", "ile marches"))
    time.sleep(35)
    check("l'île change de main", "Le Croc prise par Les Cendreux" in (HOME / "console.log").read_text(errors="replace"))
    time.sleep(6)
    check("le marché reste, à la couleur du vainqueur", blocks(rcon, 500, "minecraft:blue_wool") > 20
          and blocks(rcon, 500, "minecraft:red_wool") == 0)
    check("et il rouvre", "Le Croc," in told(rcon, "Essai", "ile marches"))
    rcon(f"naval scuttle {ship}")


def chart(rcon):
    turn("Essai")
    rcon("tp Essai 503.5 120 0.3 0 35")
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    key("n", 3)
    essai.picture("marche-11-carte")
    key("Escape")
    rcon("tp Alix 900.5 120 0.3 0 35")
    turn("Alix")
    rcon("item replace entity Alix weapon.mainhand with minecraft:air")
    time.sleep(1)
    sole("click", 3)
    time.sleep(1.5)
    essai.picture("marche-12-au-mat")
    key("Escape")


def striking(rcon):
    rcon("tp Essai 503.5 120 10.5 0 10")
    rcon("tp Alix 500.5 120 10.5 0 10")
    time.sleep(1)
    check("un visiteur ne démonte rien", "n'est pas à votre équipage" in told(rcon, "Essai", "ile marche demonter")
          and blocks(rcon, 500, "minecraft:blue_wool") > 20)
    check("l'équipage le démonte", "démonté" in told(rcon, "Alix", "ile marche demonter"))
    time.sleep(1)
    check("il n'en reste rien", blocks(rcon, 500, "minecraft:blue_wool") + blocks(rcon, 500, "minecraft:barrel") == 0)
    check("il se remonte", held(rcon, "waterline:market_kit", "Alix") == 1)
    dropped = rcon("execute if entity @e[type=item,x=500,y=120,z=20,distance=..20]")
    check("rien ne traîne par terre", "passed" not in dropped, dropped)
    visit(rcon, "Alix", 900)
    slot(51)
    slot(4)
    check("le lot invendu se retire dans un autre marché", held(rcon, "minecraft:emerald", "Alix") == 7)
    key("Escape")


def crews(rcon, clients):
    """Les deux joueurs entrent en jeu. Alix attend au menu de pause."""
    NOW[0] = "Essai"
    for name, x in (("Essai", 500), ("Alix", 900)):
        clients.append(essai.join(rcon, name))
        seen = subprocess.run(["xdotool", "search", "--name", "Minecraft"], capture_output=True, text=True).stdout.split()
        WINDOWS[name] = next(w for w in reversed(seen) if w not in WINDOWS.values())
        sole("windowmove", WINDOWS[name], 0 if name == "Essai" else 860, 0)
        rcon(f"gamemode survival {name}")
        rcon(f"tp {name} {x}.5 120 0.5 0 20")
    sole("windowfocus", "--sync", WINDOWS["Alix"])
    key("Escape")
    sole("windowfocus", "--sync", WINDOWS["Essai"])
    time.sleep(1)


def main():
    essai.install()
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8788), essai.Harbour).serve_forever,
                     daemon=True).start()
    clients, server = [], None
    try:
        server = essai.start()
        rcon = essai.Rcon()
        for x, ident, name in ((500, "le-croc", "Le Croc"), (900, "sel", "L'Île au Sel")):
            rcon(f"forceload add {x - 24} -60 {x + 24} 40")
            for low, high in ((-45, -30), (-5, 30)):
                rcon(f"fill {x - 20} 119 {low} {x + 20} 119 {high} minecraft:{'stone' if low < -5 else 'grass_block'}")
            rcon(f"execute positioned {x} 120 2 run naval ile {ident} {name}")
        rcon("gamerule doImmediateRespawn true")
        rcon("gamerule doDaylightCycle false")
        crews(rcon, clients)
        building(rcon)
        _, ident = merchant(rcon)
        cargo(rcon, ident)
        between_sailors(rcon)
        truce(rcon)
        chart(rcon)
        conquest(rcon)
        for client in clients:
            os.killpg(client.pid, signal.SIGTERM)
        clients.clear()
        WINDOWS.clear()
        server.communicate("stop\n", timeout=90)
        server = essai.start()
        rcon = essai.Rcon()
        crews(rcon, clients)
        check("après un redémarrage, le marché est toujours là", blocks(rcon, 500, "minecraft:blue_wool") > 20
              and "Le Croc," in told(rcon, "Essai", "ile marches"))
        striking(rcon)
        errors = [line for line in (HOME / "console.log").read_text(errors="replace").splitlines()
                  if "/ERROR]" in line and "waterline" in line.lower()]
        check("aucune erreur du mod", not errors, errors[:3])
    finally:
        for client in clients:
            os.killpg(client.pid, signal.SIGTERM)
        if server and server.poll() is None:
            server.communicate("stop\n", timeout=90)
        print(f"{len(essai.failures)} échec(s)" + "".join(f"\n - {f}" for f in essai.failures))
    sys.exit(bool(essai.failures))


if __name__ == "__main__":
    main()
