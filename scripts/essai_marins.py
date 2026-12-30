"""Les marins engagés, avec un vrai client dans le monde Rise of Isles. Lancé par essai_monde.py --marins."""
import os, re, subprocess, time

import essai_mer
import essai_serveur as essai
from essai_mer import log, place, until
from essai_serveur import check, number

DUTIES = ("timonier", "gabier", "canonnier", "charpentier", "sabreur")


def key(*names, wait=1.):
    for name in names:
        subprocess.run(["xdotool", "key", name], check=False)
        time.sleep(.3)
    time.sleep(wait)


def roll(rcon):
    return rcon.quiet("execute as Essai run naval marins")


def said(what, since=0):
    return what in log()[since:]


def aboard(rcon, x, z, facing=180):
    """Un navire d'essai armé, au mouillage en pleine mer, et le joueur sur son pont."""
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 75 {z} {facing} 0")
    time.sleep(12)
    launched = until(lambda: re.search(r"navire gréé (\d+)", rcon(
        f"execute as Essai positioned {x} 63 {z} rotated {facing} 0 run naval testhull arme")), 40, 4)
    rcon("gamemode survival Essai")  # du mode spectateur au créatif, on resterait en vol
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x} 66 {z} {facing} 0")
    time.sleep(3)
    return int(launched.group(1))


def yard(rcon, ship):
    """L'origine de la coque dans son chantier : le coin de la quille, d'après la barre."""
    x, y, z = essai.sump(rcon(f"naval debug {ship}"))
    for dy in range(1, 8):
        for dx in range(-6, 7):
            for dz in range(-14, 15):
                if "passed" in rcon.quiet(f"execute if block {x + dx} {y + dy} {z + dz} waterline:helm"):
                    return x + dx - 4, y + dy - 4, z + dz - 10
    raise SystemExit("barre introuvable")


def stock(rcon, hull, **goods):
    x, y, z = hull
    rcon(f"setblock {x + 1} {y + 4} {z + 2} minecraft:barrel")
    for slot, (item, count) in enumerate(goods.items()):
        rcon(f"item replace block {x + 1} {y + 4} {z + 2} container.{slot} with {item.replace('__', ':')} {count}")


def hire(rcon):
    """À la taverne : on demande au tavernier, à la souris."""
    at = re.search(r"Port-Braise fondé en (-?\d+), (-?\d+), (-?\d+)", log())
    x, y, z = map(int, at.groups())
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} {y + 20} {z}")
    keeper = "@e[type=waterline:townsman,nbt={ForgeData:{waterline_metier:\"TAVERNIER\"}},limit=1,sort=nearest]"
    until(lambda: "entity data" in rcon.quiet(f"data get entity {keeper} Pos"), 40)
    # Sur une estrade au-dessus du quai : chez lui, un mur ou un tonneau se mettrait entre nous.
    rcon.quiet(f"fill {x - 3} {y + 29} {z - 3} {x + 3} {y + 29} {z + 3} minecraft:spruce_planks")
    rcon.quiet(f"tp {keeper} {x} {y + 30} {z}")
    rcon.quiet(f"effect give {keeper} minecraft:slowness 60 100 true")
    rcon("gamemode creative Essai")
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    rcon("item replace entity Essai inventory.5 with waterline:doubloon 64")
    rcon(f"tp Essai {x} {y + 30} {z + 2}")
    time.sleep(1)
    rcon(f"execute as Essai at Essai anchored eyes facing entity {keeper} eyes run tp Essai ~ ~ ~ ~ ~")
    time.sleep(2)
    essai.click()
    time.sleep(1.5)
    essai.picture("marins-1-taverne")
    key("Tab", "Return", wait=1.5)
    essai.picture("marins-2-metiers")
    key("Tab", "Return", wait=2)
    essai.picture("marins-3-candidat")
    key("Tab", "Return", wait=1.5)
    essai.picture("marins-4-engage")
    if "engage" in log():
        key("Escape")
    check("le tavernier engage un marin", " engage " in log())
    check("la prime est payée", essai.held(rcon, "waterline:doubloon") == 39, essai.held(rcon, "waterline:doubloon"))


def crew(rcon, ship):
    for duty in DUTIES[1:4]:
        check(f"un {duty} s'engage", "monte à bord" in rcon(f"execute as Essai run naval marin {duty}")
              or "attend" in roll(rcon))
    check("le cinquième est refusé", "déjà vos 4 marins" in rcon("execute as Essai run naval marin sabreur"))
    check("les quatre sont à bord", until(lambda: count(rcon) == 4, 15), roll(rcon))


def view(rcon, ship, name, east=9, up=6, south=11):
    """Une photo du pont, prise de l'arrière et d'un peu haut."""
    x, z = place(rcon, ship)
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x + east} {65 + up} {z + south} facing {x} 65 {z}")
    subprocess.run(["xdotool", "key", "F1"], check=False)
    time.sleep(1.5)
    essai.picture(name)
    subprocess.run(["xdotool", "key", "F1"], check=False)
    back(rcon, ship)


def back(rcon, ship):
    """De nouveau sur le pont. Du mode spectateur au créatif, on resterait en vol : on passe par la survie."""
    rcon("gamemode survival Essai")
    x, z = place(rcon, ship)
    rcon(f"tp Essai {x} 65 {z + 2}")
    rcon("gamemode creative Essai")
    time.sleep(1)


def count(rcon):
    return int(number(r"count: (\d+)", rcon.quiet("execute if entity @e[type=waterline:shipmate]")) or 0)


def order(rcon, words):
    return rcon(f"execute as Essai run ordres {words}")


def stage(rcon, hull, side):
    x, y, z = hull
    return rcon.quiet(f"data get block {x + 4 + 3 * side} {y + 4} {z + 9} etape")


def works(rcon, ship, hull):
    """Au mouillage : la toile, les pièces, la coque."""
    x, y, z = hull
    sail = f"execute if block {x + 4} {y + 6} {z + 5} waterline:sail[hoisted={{}}]"
    order(rcon, "voiles toutes")
    check("le gabier hisse", until(lambda: "passed" in rcon.quiet(sail.format("true")), 15), roll(rcon))
    order(rcon, "voiles aucune")
    check("le gabier affale", until(lambda: "passed" in rcon.quiet(sail.format("false")), 15), roll(rcon))
    rcon(f"setblock {x + 4} {y + 5} {z + 5} waterline:sail[integrity=1,hoisted=false]")
    check("il recoud la toile", until(lambda: "passed" in rcon.quiet(
        f"execute if block {x + 4} {y + 5} {z + 5} waterline:sail[integrity=4]"), 40), roll(rcon))
    check("les deux pièces sont chargées", until(lambda: all("LOADED" in stage(rcon, hull, s) for s in (-1, 1)), 45),
          [stage(rcon, hull, s) for s in (-1, 1)])
    # Un boulet dans la muraille, juste sous l'eau.
    at = place(rcon, ship)
    rcon(f"naval fire {at[0] + 16} 64.2 {at[1] + 2} {at[0]} 63.2 {at[1] + 2} 3")
    time.sleep(1)
    whole = holes(rcon, hull)
    check("le boulet a percé la coque", whole > 0, whole)
    check("le charpentier bouche les trous", until(lambda: holes(rcon, hull) == 0, 60), (holes(rcon, hull), roll(rcon)))
    # Une longue voie d'eau sous la pompe, puis rebouchée : il reste à vider la cale. Les pompes du bord tiendraient un
    # trou seul, et videraient sans lui le peu qu'il laisse.
    # Le logement du gouvernail garde toujours son mètre cube : on compte ce qui entre en plus.
    def bilge():
        return essai.water(rcon.quiet(f"naval debug {ship}"))
    dry = bilge()
    leak = f"fill {x} {y + 1} {z + 5} {x} {y + 1} {z + 10} minecraft"
    rcon(f"{leak}:air")
    wet = until(lambda: bilge() > dry + 12, 60, .5)
    rcon(f"{leak}:oak_planks")
    check("l'eau est entrée", wet)
    check("le charpentier pompe", until(lambda: "pompe" in roll(rcon), 10, .5), roll(rcon))
    view(rcon, ship, "marins-6-pont", 7, 4, 8)
    check("la cale est sèche", until(lambda: bilge() < dry + .2, 60), (dry, rcon.quiet(f"naval debug {ship}")))


def holes(rcon, hull):
    x, y, z = hull
    gone = 0
    for side in (0, 8):
        for level in range(4):
            for along in range(13):
                gone += "passed" not in rcon.quiet(
                    f"execute if block {x + side} {y + level} {z + along} minecraft:oak_planks")
    return gone


def screens(rcon):
    key("o", wait=1.5)
    essai.picture("marins-7-ordres")
    key("Tab", "Return", wait=1.5)
    essai.picture("marins-8-cap")
    key("Escape")
    essai.sailor(rcon, "equipage")
    time.sleep(1.5)
    essai.picture("marins-9-equipage")
    essai.screen_click(442, 280)
    time.sleep(1)
    essai.picture("marins-9-marins")
    key("Escape")


def steer(rcon, ship):
    """Une vraie traversée : le timonier évite les terres et mouille devant le port."""
    port = [int(v) for v in re.search(r"Fort-Galet fondé en (-?\d+), (-?\d+), (-?\d+)", log()).groups()]
    start = place(rcon, ship)
    steer.seen = len(client_log())
    while "timoni" not in roll(rcon):
        if "déjà vos" in rcon("execute as Essai run naval marin timonier"):
            rcon("kill @e[type=waterline:shipmate,limit=1]")
        time.sleep(3)
    away = ((start[0] - port[0]) ** 2 + (start[1] - port[2]) ** 2) ** .5
    check("le timonier prend le cap", "Cap sur Fort-Galet" in order(rcon, "cap galet"))
    time.sleep(20)
    essai.picture("marins-10-en-route")
    print("MESURE", roll(rcon), rcon.quiet(f"naval debug {ship}"))
    begin = time.time()
    done = until(lambda: "Ancre mouillée" in client_log()[steer.seen:], 400 + away / 2, 5)
    last = place(rcon, ship)
    left = ((last[0] - port[0]) ** 2 + (last[1] - port[2]) ** 2) ** .5
    print(f"MESURE traversée : {away:.0f} blocs en {time.time() - begin + 20:.0f} s, arrêt à {left:.0f} du tableau")
    check("il mouille devant le port", done and left < 75, f"{left:.0f}, {roll(rcon)}")
    essai.picture("marins-11-arrivee")


steer.seen = 0


def client_log():
    return (essai.HOME / "client-Essai.log").read_text(errors="replace")


def fight(rcon, ship, hull):
    """Un pirate attaque : la pièce tire toute seule, et le navire tient."""
    check("un pirate prend la mer", essai_mer.order(rcon, "pirate"))
    foe = essai_mer.voyagers(rcon)[-1]
    order(rcon, "droit")
    whole = until(lambda: essai.mass(rcon, foe), 20)
    fired = until(lambda: "FOUL" in stage(rcon, hull, -1) + stage(rcon, hull, 1), 120, 1)
    check("les canonniers tirent sur le pirate", fired, roll(rcon))
    essai.picture("marins-12-combat")
    check("et le touchent", until(lambda: essai.mass(rcon, foe) != whole, 90, 3), (whole, essai.mass(rcon, foe)))
    order(rcon, "feu cessez")
    return foe


def sword(rcon, foe):
    before = count(rcon)  # les boulets en ont peut-être déjà pris
    victim = "@e[type=waterline:shipmate,limit=1,sort=random]"
    rcon(f"kill {victim}")
    check("un marin mort ne revient pas", until(lambda: count(rcon) == before - 1, 5) and "est perdu" in log())
    rcon("execute as Essai run naval marin sabreur")
    check("un sabreur prend sa place", until(lambda: "sabreu" in roll(rcon) and count(rcon) == before, 10), roll(rcon))
    rcon("gamemode survival Essai")
    rcon("effect give Essai minecraft:resistance 120 4 true")
    sailors = len(essai_mer.spots(rcon))
    rcon(f"execute at {essai_mer.SAILOR} run tp Essai ~ ~0.3 ~")
    check("il suit à l'abordage", until(lambda: "abordage" in roll(rcon) or "se bat" in roll(rcon), 15, 1), roll(rcon))
    time.sleep(3)
    essai.picture("marins-13-abordage")
    check("il abat des pirates", until(lambda: len(essai_mer.spots(rcon)) < sailors, 60), (sailors, len(essai_mer.spots(rcon))))


def trial(rcon):
    """PARTIES=route n'essaie que la traversée ; travaux, combat et taverne de même. Par défaut, tout."""
    parts = os.environ.get("PARTIES", "taverne,travaux,combat,route").split(",")
    subprocess.run("xdotool search --name Minecraft | tail -1 | xargs -I{} sh -c "
                   "'xdotool windowmove {} 0 0; xdotool windowsize {} 1280 720'", shell=True, check=False)
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    rcon("difficulty easy")
    if "taverne" in parts:
        hire(rcon)
    else:
        rcon("execute as Essai run naval marin timonier")
    ship = aboard(rcon, *essai_mer.SEA)
    hull = yard(rcon, ship)
    stock(rcon, hull, minecraft__oak_planks=64, minecraft__white_wool=32, waterline__powder_charge=16, waterline__round_shot=16)
    helm(rcon, ship)
    check("il monte à bord quand on prend la barre", until(lambda: count(rcon) == 1, 15), roll(rcon))
    rcon("ride Essai dismount")
    time.sleep(1)
    crew(rcon, ship)
    if "travaux" in parts:
        works(rcon, ship, hull)
        screens(rcon)
    if "combat" in parts:
        sword(rcon, fight(rcon, ship, hull))
        rcon("naval evenement calme")
        back(rcon, ship)
    if "route" in parts:
        steer(rcon, ship)


def helm(rcon, ship):
    """Un vrai clic droit sur la barre, l'étrave au nord."""
    x, z = place(rcon, ship)
    rcon(f"execute anchored eyes run tp Essai {x} 64.6 {z + 5.4} facing {x} 65 {z + 4}")
    time.sleep(1)
    essai.click()
    time.sleep(1.5)
