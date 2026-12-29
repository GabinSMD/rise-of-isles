"""Les appels lancés à tout le serveur, joués par un vrai client. Lancé par essai_monde.py --appels."""
import re, subprocess, time

import essai_mer
import essai_serveur as essai
from essai_mer import log, order, until
from essai_serveur import HOME, check


def settings():
    """À écrire avant le démarrage : les délais du jeu, en plus court."""
    folder = HOME / "world/serverconfig"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "waterline-mer.toml").write_text(
        "[evenements]\nminutesDesEpaves = 1\n[appels]\nsecondesEntreCoffres = 12\nminutesParCercle = 1\n")


def key(name, pause=2):
    subprocess.run(["xdotool", "key", name], check=False)
    time.sleep(pause)


def called(kind):
    """Ce que dit le journal du dernier appel : l'endroit, le rayon du cercle et son centre."""
    found = re.findall(rf"appel : « {kind} » en (-?\d+), (-?\d+), cercle de (\d+) blocs en (-?\d+), (-?\d+) \((\d+) ms\)", log())
    return [int(n) for n in found[-1]]


def chart(name, clicks=2):
    key("n", 3)
    window = subprocess.run("xdotool search --name Minecraft | tail -1", shell=True, capture_output=True, text=True).stdout.strip()
    subprocess.run(["xdotool", "mousemove", "--window", window, "420", "240"], check=False)
    for _ in range(clicks):
        essai.click("5")
    time.sleep(6)
    essai.picture(name)
    for _ in range(clicks):
        essai.click("4")
    key("n")


def look(rcon, x, y, z, at, name, pause=10):
    rcon(f"tp Essai {x} {y} {z} facing {at[0]} {at[1]} {at[2]}")
    time.sleep(pause)
    key("F1", 1)
    essai.picture(name)
    key("F1", 1)


def reach(rcon, chest):
    x, y, z = chest
    rcon(f"execute anchored eyes run tp Essai {x + .5} {y + 1.05} {z + .5} facing {x + .5} {y + .5} {z + .5}")
    time.sleep(1.5)
    essai.click()
    time.sleep(1.5)


def wreck(rcon):
    check("une épave est annoncée", order(rcon, "epave"))
    x, z, radius, cx, cz, spent = called("epave")
    away = ((x - essai_mer.SEA[0]) ** 2 + (z - essai_mer.SEA[1]) ** 2) ** .5
    check("ni trop près, ni trop loin", 340 < away < 1110, f"{away:.0f} blocs")
    check("elle est dans le cercle, sans en être le centre", 0 < ((x - cx) ** 2 + (z - cz) ** 2) ** .5 < radius)
    check("l'endroit se choisit sans figer le jeu", spent < 300, f"{spent} ms")
    check("un seul appel à la fois", "événement lancé" not in rcon("naval evenement cargaison Essai"))
    check("/mer en parle", "Épave au trésor" in rcon("execute as Essai run mer"))
    chart("appel-1-carte")
    check("le cercle se resserre", until(lambda: "se resserre" in log(), 80))
    chart("appel-2-carte-resserree")

    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x + 45} 75 {z + 30} facing {x} 62 {z}")
    posed = until(lambda: re.search(r"appel : épave posée en .*?, coffres en \[(.*)\]", log()), 60)
    check("l'épave attend là", posed)
    chests = re.findall(r"(-?\d+), (-?\d+), (-?\d+)", posed[1])
    chests = [tuple(map(int, chest)) for chest in chests]
    check("elle a trois coffres", len(chests) == 3, chests)
    check("son mât dépasse de l'eau", any("passed" in rcon.quiet(
        f"execute unless block {x + dx} 64 {z + dz} air") for dx in range(-5, 6) for dz in range(-14, 15)))
    look(rcon, x + 24, 68, z + 20, (x, 63, z), "appel-3-mat")
    rcon("effect give Essai night_vision infinite 0 true")
    look(rcon, x + 15, 57, z + 13, (x, 52, z), "appel-4-sous-l-eau")
    rcon("effect clear Essai")

    rcon("gamemode creative Essai")
    rcon("clear Essai")
    rcon(f"execute as Essai run item replace entity Essai weapon.mainhand with minecraft:air")
    reach(rcon, chests[0])
    check("le premier coffre s'ouvre et prévient tout le monde", "a trouvé l'épave" in log())
    essai.picture("appel-5-coffre")
    key("Escape", 1)
    chart("appel-6-carte-exacte")
    drowned = rcon("execute if entity @e[type=minecraft:drowned]")
    check("des noyés surgissent", essai.number(r"count: (\d+)", drowned) >= 2, drowned)
    time.sleep(13)
    reach(rcon, chests[1])
    key("Escape", 1)
    check("le deuxième s'ouvre après l'attente", "Encore 1." in log())
    reach(rcon, chests[2])  # refusé : aucun coffre à refermer
    check("le même équipage attend avant le suivant", "le dernier coffre" not in log())
    x3, y3, z3 = chests[2]
    time.sleep(13)
    reach(rcon, chests[2])
    essai.picture("appel-7-dernier-coffre")
    key("Escape", 1)
    check("le dernier coffre finit l'appel", "le dernier coffre" in log()
          and "Épave au trésor" not in rcon("execute as Essai run mer"))
    inside = rcon(f"data get block {x3} {y3} {z3} Items")
    check("il a le plus gros butin", inside.count("doubloon") >= 3 and "crate" in inside, inside[:80])
    return chests[2]


def cleared(rcon, chest):
    """Tout le monde parti, le fond redevient ce qu'il était."""
    x, y, z = chest
    rcon(f"forceload add {x - 40} {z - 40} {x + 40} {z + 40}")
    check("l'épave s'efface une fois seule", until(
        lambda: re.search(r"appel : l'épave en .* a disparu", log()), 100, 5))
    check("il n'en reste rien", all("passed" in rcon.quiet(f"execute unless block {x + dx} {y + dy} {z + dz} {what}")
        for dx in (-3, 0, 3) for dy in (0, 3) for dz in (-6, 0, 6)
        for what in ("#minecraft:planks", "minecraft:chest", "#minecraft:logs")))
    rcon("forceload remove all")


def derelict(rcon):
    check("une cargaison abandonnée est annoncée", order(rcon, "cargaison"))
    x, z, *_ = called("cargaison")
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x + 50} 75 {z + 35} facing {x} 66 {z}")
    adrift = until(lambda: re.search(r"appel : .*\(navire (\d+)\) dérive en (-?\d+), (-?\d+)", log()), 60)
    check("le navire est là", adrift)
    ship = int(adrift[1])
    time.sleep(4)
    at = essai_mer.place(rcon, ship)
    look(rcon, at[0] + 34, 72, at[1] + 26, (at[0], 67, at[1]), "appel-8-cargaison")
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {at[0]} 74 {at[1]}")
    check("y monter prévient tout le monde", until(lambda: "est monté à bord" in log(), 25))
    time.sleep(2)
    essai.picture("appel-9-a-bord")
    rcon("tp Essai ~ 90 ~")
    rcon(f"naval scuttle {ship}")
    check("le navire parti, l'appel finit", until(
        lambda: "abandonnée" not in rcon.quiet("execute as Essai run mer"), 20))


def trial(rcon):
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {essai_mer.SEA[0]} 75 {essai_mer.SEA[1]} 90 0")
    time.sleep(8)
    rcon("gamemode creative Essai")  # un spectateur ne compte pas parmi les marins
    chest = wreck(rcon)
    rcon(f"tp Essai {essai_mer.SEA[0]} 90 {essai_mer.SEA[1]}")
    cleared(rcon, chest)
    derelict(rcon)
