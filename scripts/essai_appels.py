"""Les appels lancés à tout le serveur, joués par un vrai client. Lancé par essai_monde.py --appels."""
import math, re, subprocess, time

import essai_longue_vue
import essai_mer
import essai_serveur as essai
from essai_mer import log, order, until
from essai_serveur import HOME, check


def settings(slow=False):
    """À écrire avant le démarrage : les délais du jeu, en plus court."""
    folder = HOME / "world/serverconfig"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "waterline-mer.toml").write_text(
        "[evenements]\nminutesDesEpaves = 1\n[appels]\nsecondesEntreCoffres = 12\nminutesParCercle = 1\n"
        "longueurDeCourse = 170\nminutesDeCourse = 4\nrouteDuGalion = 900\n" f"vitesseDuGalion = {12 if slow else 30}\n")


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
        lambda: re.search(r"appel : la mer a repris sa place", log()), 100, 5))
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


# Le bord droit de la fenêtre de dialogue, où ses réponses s'alignent.
RIGHT = 399


def castaway(rcon):
    check("un naufragé est annoncé", order(rcon, "rescape"))
    x, z, radius, *_ = called("rescape")
    check("lui aussi se cherche", radius > 100)
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x + 40} 72 {z + 30} facing {x} 66 {z}")
    check("il attend sur son radeau", until(lambda: "attend sur son radeau" in log(), 60))
    time.sleep(12)
    look(rcon, x + 22, 69, z + 17, (x, 67, z), "course-1-radeau")
    rcon("gamemode creative Essai")
    rcon("clear Essai")
    rcon(f"tp Essai {x + .5} 63.1 {z - .4} 0 5")
    time.sleep(2)
    essai.click()
    time.sleep(1)
    essai.picture("course-2-naufrage")
    essai.screen_click(RIGHT - 105, 223)
    time.sleep(2)
    essai.picture("course-3-choix")
    essai.screen_click(RIGHT - 170, 223)
    time.sleep(2)
    check("il donne sa bourse", essai.held(rcon, "waterline:doubloon") == 50, essai.held(rcon, "waterline:doubloon"))
    check("tout le monde l'apprend, et l'appel finit", "a secouru" in log()
          and "Naufragé" not in rcon("execute as Essai run mer"))
    check("il a quitté son radeau", "passed" not in rcon.quiet("execute if entity @e[tag=waterline_rescape]"))


def fair(rcon):
    def prices():
        return {name: (int(a), int(b)) for name, a, b in re.findall(
            r"([A-ZÉ][\w' œé]+?) (\d+) → (\d+)", rcon("execute as Essai run comptoir cours"))}
    before = prices()
    check("une foire est annoncée", order(rcon, "foire"))
    port, goods = re.search(r"Foire à ([\w-]+) : ([\w' œé]+?), payée", rcon("execute as Essai run comptoir cours")).groups()
    after = prices()
    name = next(n for n in after if n.lower() == goods)
    lift = after[name][1] / before[name][1]
    check("une seule marchandise se paie le double", 1.85 < lift < 2.15 and all(
        abs(after[n][1] - before[n][1]) <= 2 for n in after if n != name), f"{name} à {port} : {before[name]} puis {after[name]}")
    check("/mer dit où", "Grande foire" in rcon("execute as Essai run mer"))
    chart("course-4-foire", 5)
    x, z, *_ = called("foire")
    rcon("gamemode spectator Essai")
    rcon("time set 13500")
    rcon(f"tp Essai {x + 45} 80 {z + 45} facing {x} 85 {z}")
    time.sleep(14)
    key("F1", 1)
    for n in range(3):
        essai.picture(f"course-5-feux-{n}")
        time.sleep(3)
    key("F1", 1)
    rcon("time set 1000")
    rcon("naval evenement calme")
    check("la foire finie, les prix reviennent", abs(prices()[name][1] - before[name][1]) <= 2)


def race(rcon, Pilot, bearing):
    rcon(f"tp Essai {essai_mer.SEA[0]} 75 {essai_mer.SEA[1]}")
    time.sleep(5)
    rcon("gamemode creative Essai")
    rcon("clear Essai")
    check("une course est annoncée", order(rcon, "course"))
    x, z, *_ = called("course")
    chart("course-6-carte", 0)
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x + 25} 72 {z + 18} facing {x} 66 {z}")
    found = until(lambda: re.search(r"départ de la course en .*?, arrivée en (-?\d+), (-?\d+)", log()), 60)
    check("la bouée de départ est à l'eau", found)
    goal = tuple(map(int, found.groups()))
    time.sleep(6)
    look(rcon, x + 14, 68, z + 12, (x + 1, 66, z), "course-7-bouee")
    way = bearing(goal[0] - x, goal[1] - z)
    quarter = round(way / 90) % 4  # il part dans l'axe le plus proche, à côté de la bouée
    dx, dz = ((0, -1), (1, 0), (0, 1), (-1, 0))[quarter]
    sx, sz = x + 9 * -dz + 4 * dx, z + 9 * dx + 4 * dz
    launched = rcon(f"execute as Essai positioned {sx} 63 {sz} rotated {quarter * 90 - 180} 0 run naval testhull mouillage")
    ship = re.search(r"navire gréé (\d+)", launched).group(1)
    time.sleep(8)
    pilot = Pilot(rcon, ship)
    rcon("gamemode creative Essai")
    pilot.touch(Pilot.YARD, 1.9, 0)
    pilot.touch(Pilot.HELM, 0, 1.6)
    started, shot = time.time(), False
    while time.time() - started < 200 and "la tête de la course" not in log():
        pilot.read()
        pilot.steer(bearing(goal[0] - pilot.x, goal[1] - pilot.z))
        if not shot and math.dist((pilot.x, pilot.z), goal) < 75:
            essai.picture("course-8-en-course")
            shot = True
        time.sleep(.6)
    done = re.search(r"Essai prend la tête de la course en ([^.]*)", log())
    check("un vrai navire finit la course", done, done and done[1])
    essai.picture("course-9-arrivee")
    check("l'arrivée paie, une fois", essai.held(rcon, "waterline:doubloon") == 15, essai.held(rcon, "waterline:doubloon"))
    check("le temps à battre est affiché", "À battre" in rcon("execute as Essai run mer"))
    rcon("ride Essai dismount")
    check("au bout du temps, le prix est remis", until(lambda: "gagne la course en" in log(), 200, 4)
          and essai.held(rcon, "waterline:doubloon") == 95, essai.held(rcon, "waterline:doubloon"))


def peaceful(rcon, Pilot, bearing):
    """Le naufragé, la foire et la course."""
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {essai_mer.SEA[0]} 75 {essai_mer.SEA[1]} 90 0")
    time.sleep(8)
    rcon("gamemode creative Essai")
    castaway(rcon)
    fair(rcon)
    race(rcon, Pilot, bearing)


def night(rcon):
    """Le vaisseau fantôme."""
    rcon("gamerule doDaylightCycle false")
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {essai_mer.SEA[0]} 75 {essai_mer.SEA[1]} 90 0")
    time.sleep(8)
    ghost(rcon)


def ghost(rcon):
    """La nuit seulement, et le navire n'est à prendre qu'après son capitaine."""
    rcon("time set 6000")
    check("en plein jour, aucun fantôme", "événement lancé" not in rcon("naval evenement fantome Essai"))
    rcon("time set 13500")
    rcon("gamemode creative Essai")
    rcon("clear Essai")
    check("à la nuit, il est annoncé", order(rcon, "fantome"))
    x, z, *_ = called("fantome")
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x + 55} 74 {z + 38} facing {x} 70 {z}")
    adrift = until(lambda: re.search(r"vaisseau fantôme \(navire (\d+)\)", log()), 60)
    check("il sort de la brume", adrift)
    ship = int(adrift[1])
    time.sleep(10)
    look(rcon, x + 34, 71, z + 24, (x, 70, z), "fantome-1-nuit")
    dead = "@e[type=waterline:drowned_sailor]"
    check("personne de vivant, personne ne se lève", "count" not in rcon.quiet(f"execute if entity {dead}"))
    rcon("gamemode creative Essai")
    at = essai_mer.place(rcon, ship)
    rcon(f"tp Essai {at[0]} 78 {at[1]}")
    risen = until(lambda: essai.number(r"count: (\d+)", rcon.quiet(f"execute if entity {dead}")), 20)
    check("son équipage se lève", risen == 4, risen)
    check("l'endroit exact est donné à tous", "a réveillé l'équipage" in log())
    time.sleep(3)
    rcon(f"execute at @e[type=waterline:drowned_sailor,limit=1] run tp Essai ~3 ~3 ~3 facing entity {dead[:-1]},limit=1]")
    time.sleep(2)
    essai.picture("fantome-2-equipage")
    rcon(f"execute as {dead} run damage @s 100 minecraft:player_attack by Essai")
    captain = "@e[type=waterline:drowned_captain,limit=1]"
    check("puis son capitaine", until(lambda: "passed" in rcon.quiet(f"execute if entity {captain}"), 20))
    rcon(f"execute at {captain} run tp Essai ~4 ~2 ~3 facing entity {captain}")
    time.sleep(2)
    essai.picture("fantome-3-capitaine")
    rcon(f"execute as {captain} run damage @s 1000 minecraft:player_attack by Essai")
    time.sleep(2)
    paid = essai.held(rcon, "waterline:doubloon")
    check("le capitaine vaincu, la prime est payée", 60 <= paid < 75 and "vaincu le capitaine" in log(), paid)
    check("l'appel est fini, le navire reste", "Vaisseau fantôme" not in rcon("execute as Essai run mer")
          and str(ship) in rcon.quiet(f"naval debug {ship}"))
    rcon(f"tp Essai {essai_mer.SEA[0]} 90 {essai_mer.SEA[1]}")
    time.sleep(6)
    check("un second fantôme", order(rcon, "fantome"))
    rcon("time set 23500")
    check("au jour, il est reparti", until(lambda: "retourné à la brume" in log(), 15))
    rcon("time set 1000")


def gold(rcon):
    """Le galion et sa frégate font route, s'effacent et reviennent avec leurs pertes, puis l'or se partage."""
    def crew(ship):
        return essai.number(r"count: (\d+)", rcon.quiet(
            "execute if entity @e[type=waterline:sailor,nbt={Navire:%dL}]" % ship)) or 0

    def met(what):
        return [int(n) for n in re.findall(rf"appel : {what} \(navire (\d+)\)", log())]

    def kill(ship, many):
        rcon("execute as @e[type=waterline:sailor,nbt={Navire:%dL},limit=%d] run damage @s 100 "
             "minecraft:player_attack by Essai" % (ship, many))
        time.sleep(2)

    rcon("gamemode spectator Essai")
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    rcon("gamerule doWeatherCycle false")
    rcon("clear Essai")
    rcon(f"tp Essai {essai_mer.SEA[0]} 75 {essai_mer.SEA[1]} 90 0")
    time.sleep(8)
    rcon("gamemode creative Essai")  # un spectateur ne compte pas parmi les marins
    check("un galion est annoncé", order(rcon, "galion"))
    rcon("gamemode spectator Essai")
    x, z, radius, cx, cz, spent = called("galion")
    check("sa route se choisit sans figer le jeu", spent < 400, f"{spent} ms")
    check("la carte a un cercle, et sa destination", radius == 160 and "Destination du galion" in rcon("execute as Essai run mer"))
    chart("galion-1-carte")
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x} 80 {z}")
    check("il se bâtit à l'approche", until(lambda: met("galion"), 90, 1))
    ship = met("galion")[-1]
    start = essai_mer.place(rcon, ship)
    rcon(f"tp Essai {start[0] + 55} 80 {start[1]}")
    check("il avait fait route sans que personne le voie", math.hypot(start[0] - x, start[1] - z) > 20,
          f"{math.hypot(start[0] - x, start[1] - z):.0f} blocs")
    check("sa frégate est là", until(lambda: met("la frégate du galion"), 60, 1))
    frigate = met("la frégate du galion")[-1]
    check("quatre gardes, et deux pour un joueur", crew(ship) == 6, crew(ship))
    at = essai_mer.place(rcon, ship)
    rcon(f"tp Essai {at[0] + 50} 80 {at[1]}")
    check("on l'a vu, tous le savent", until(lambda: "en vue. L'endroit exact" in log(), 10, 1))
    rcon("item replace entity Essai weapon.mainhand with minecraft:spyglass")
    essai_longue_vue.stand(rcon, ship, 45)
    seen = until(lambda: essai_longue_vue.aim(rcon, ship) or re.search(
        r"title=[^,]+, kind=Galion d'or.*Équipage, value=6 marins", essai_longue_vue.told(rcon)), 10, .5)
    check("la longue-vue le nomme et compte ses gardes", seen, essai_longue_vue.told(rcon))
    essai.picture("galion-7-longue-vue")
    essai_longue_vue.eye(False)
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    rcon("gamemode spectator Essai")
    first = essai_mer.place(rcon, ship)
    for i in range(4):
        at = essai_mer.place(rcon, ship)
        rcon(f"tp Essai {at[0] + 48} 82 {at[1] + 30} facing {at[0]} 68 {at[1]}")
        time.sleep(5)
    there, guard = essai_mer.place(rcon, ship), essai_mer.place(rcon, frigate)
    check("il fait route", math.hypot(there[0] - first[0], there[1] - first[1]) > 25,
          f"{math.hypot(there[0] - first[0], there[1] - first[1]):.0f} blocs")
    apart = math.hypot(there[0] - guard[0], there[1] - guard[1])
    check("sa frégate reste à son côté", 25 < apart < 85, f"{apart:.0f} blocs")
    for one in ship, frigate:
        check("il se tient droit", abs(essai.number(r"gîte (-?[\d.,]+)", rcon.quiet(f"naval debug {one}"))) < 8)
    look(rcon, there[0] + 40, 80, there[1] + 34, (there[0], 70, there[1]), "galion-2-route", 2)
    there = essai_mer.place(rcon, ship)
    look(rcon, there[0] - 40, 84, there[1] + 30, (there[0], 70, there[1]), "galion-3-escorte", 2)
    chart("galion-4-carte-vue")

    check("ses gardes tiennent leur poste", crew(ship) == 6, crew(ship))
    kill(ship, 2)
    check("s'y attaquer, c'est être recherché", "Essai est recherché" in log())
    check("deux gardes de moins", until(lambda: crew(ship) == 4, 8, 1), crew(ship))
    at = essai_mer.place(rcon, ship)
    rcon(f"tp Essai {at[0] + 1500} 90 {at[1]}")
    check("hors de vue, il s'efface", until(lambda: log().count("disparaît à l'horizon") >= 2, 40))
    for i in range(20):  # il a pu avancer d'un peu plus que la vue
        rcon(f"tp Essai {at[0] + 60 * math.sin(i)} 80 {at[1] + 60 * math.cos(i)}")
        if until(lambda: len(met("galion")) == 2, 6, 1):
            break
    check("il revient, là où il en est", len(met("galion")) == 2)
    ship = met("galion")[-1]
    time.sleep(3)
    check("avec les gardes qui lui restaient", until(lambda: crew(ship) == 4, 8, 1), crew(ship))
    rcon("gamemode creative Essai")
    rcon("clear Essai")
    at = essai_mer.place(rcon, ship)
    rcon(f"tp Essai {at[0] + 20} 90 {at[1]}")
    kill(ship, 9)
    until(lambda: "a pris l'or de" in log(), 15, 1)
    paid = essai.held(rcon, "waterline:doubloon")
    check("vaincu, il paie sa part à qui l'a attaqué", paid == 70 and "a pris l'or de" in log(), paid)
    check("l'appel est fini, le navire reste", "Galion" not in rcon("execute as Essai run mer")
          and str(ship) in rcon.quiet(f"naval debug {ship}"))

    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {essai_mer.SEA[0]} 90 {essai_mer.SEA[1]}")
    time.sleep(6)
    rcon("gamemode creative Essai")
    check("un second galion", order(rcon, "galion"))
    rcon("gamemode spectator Essai")
    # Il passe au large de tous, sans personne pour l'arrêter.
    rcon(f"tp Essai {essai_mer.SEA[0] + 6000} 90 {essai_mer.SEA[1]}")
    check("au bout de sa route, il est au port", until(lambda: "est au port, et son or à l'abri" in log(), 400, 5))


def sink(rcon):
    """Au canon : la frégate riposte, puis le galion coule et paie."""
    def fire(ship, high, far):
        """Un boulet dans la coque, tiré de tout près par le joueur."""
        x, z = essai_mer.place(rcon, ship)
        rcon(f"execute as Essai run naval fire {x + far} {high} {z} {x - far / 4} 61 {z} 3")

    rcon("gamemode creative Essai")
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    rcon("gamerule doWeatherCycle false")
    rcon("clear Essai")
    rcon(f"tp Essai {essai_mer.SEA[0]} 75 {essai_mer.SEA[1]} 90 0")
    time.sleep(6)
    check("un galion est annoncé", order(rcon, "galion"))
    # Le joueur l'attend sur son propre navire, là d'où il part.
    x, z, *_ = called("galion")
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 75 {z} 90 0")
    time.sleep(8)
    launched = rcon(f"execute as Essai positioned {x} 63 {z} rotated 90 0 run naval testhull mouillage")
    ours = int(re.search(r"navire gréé (\d+)", launched)[1])
    time.sleep(2)
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x} 66 {z} 90 0")
    met = until(lambda: re.search(r"appel : galion \(navire (\d+)\)", log()), 90, 1)
    check("il se bâtit à l'approche", met)
    guard = until(lambda: re.search(r"appel : la frégate du galion \(navire (\d+)\)", log()), 30, 1)
    check("sa frégate est là", guard)
    ship, frigate = int(met[1]), int(guard[1])
    time.sleep(10)
    check("la frégate laisse passer un honnête marin", f"(navire {frigate}) chasse" not in log())
    whole = essai.mass(rcon, ours)
    for _ in range(3):  # il avance : un coup peut passer à côté
        fire(ship, 66, 14)
        if until(lambda: "Essai est recherché" in log(), 6, 1):
            break
    check("un boulet au but, et l'on est recherché", until(lambda: "Essai est recherché" in log(), 15, 1))
    check("sa frégate vient sur nous", until(lambda: f"(navire {frigate}) chasse le navire {ours}" in log(), 30, 1))
    rcon("clear Essai")
    rcon("gamemode spectator Essai")
    at = essai_mer.place(rcon, ship)
    rcon(f"tp Essai {at[0] + 38} 78 {at[1] + 20} facing {at[0]} 66 {at[1]}")
    # Ses cales sont étanches et mettent au moins cent secondes à se remplir : couler un grand navire à la main est le
    # sujet de essai_equilibre. Ici, le banc perce ses deux cales. Plus de huit blocs ôtés à la main feraient d'une cale un
    # dehors, pas une cale noyée : seuls les boulets laissent une voie d'eau.
    print(rcon.quiet(f"naval banc trous {ship} 14").strip()[:80], flush=True)
    began = time.time()
    while "a coulé le galion" not in log() and time.time() - began < 240:
        time.sleep(5)
        state = rcon.quiet(f"naval debug {ship}")
        now = re.search(r"· à (-?[\d.]+), (-?[\d.]+)", state)
        if now:  # hors de vue, il se replierait sur sa route
            x1, z1 = map(float, now.groups())
            rcon.quiet(f"tp Essai {x1 + 38} 78 {z1 + 20} facing {x1} 66 {z1}")
        if 60 < time.time() - began < 66:
            print(f"MESURE après une minute, {essai.water(state):.0f} m³ d'eau à bord", flush=True)
            essai.picture("galion-6-coule")
    check("il coule, et c'est crédité au joueur", "a coulé le galion" in log(), f"{time.time() - began:.0f} s")
    time.sleep(2)
    paid = essai.held(rcon, "waterline:doubloon")
    check("coulé, il paie la même part", paid == 70 and "a pris l'or de" in log(), paid)
    afloat = rcon.quiet("execute if entity @e[type=item,nbt={Item:{id:\"waterline:crate\"}}]")
    check("ses caisses remontent", (essai.number(r"count: (\d+)", afloat) or 0) >= 4, afloat)
    check("l'appel est fini", "Galion" not in rcon("execute as Essai run mer"))

    # L'or est pris, mais la frégate n'en a pas fini avec le pillard.
    # Suivre le galion nous a menés loin : un autre navire à nous, près d'elle.
    x, z = round(x1 + 45), round(z1)
    launched = rcon(f"execute as Essai positioned {x} 63 {z} rotated 90 0 run naval testhull mouillage")
    ours = int(re.search(r"navire gréé (\d+)", launched)[1])
    time.sleep(3)
    whole = essai.mass(rcon, ours)
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x} 66 {z} 90 0")
    # En virant, elle peut sortir de la vue : elle revient alors sous un autre numéro, l'étrave sur nous.
    check("elle tire après la sommation", until(lambda: re.search(r"frégate royale « [^»]+ » \(navire \d+\) ouvre le feu", log()), 170))
    essai.picture("galion-5-combat")
    check("ses boulets portent", until(lambda: essai.mass(rcon, ours) != whole, 150, 3))
