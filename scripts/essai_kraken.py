"""Le kraken, combattu par un vrai client dans le monde Rise of Isles. Lancé par essai_monde.py --kraken."""
import re, subprocess, time

import essai_mer
import essai_serveur as essai
from essai_mer import log, place, until
from essai_serveur import check, number

HEAD, ARM = "@e[type=waterline:kraken,limit=1]", "@e[type=waterline:kraken_arm,sort=nearest,limit=1]"
SLAY = "damage @s 100 minecraft:player_attack by Essai"


def story():
    """Ce que dit le journal depuis que le dernier kraken est venu."""
    return log().split("le kraken suit")[-1]


def life(rcon, who):
    return number(r"data: (-?[\d.]+)f", rcon.quiet(f"data get entity {who} Health"))


def spot(rcon, who):
    return [float(v) for v in re.findall(r"(-?[\d.]+)d", rcon.quiet(f"data get entity {who} Pos"))]


def aboard(rcon, ship, mode="creative"):
    x, z = place(rcon, ship)
    rcon(f"gamemode {mode} Essai")
    rcon(f"tp Essai {x + 1.5} 66 {z + 1.5}")


def rouse(rcon, ship):
    aboard(rcon, ship)
    time.sleep(1)
    check("le kraken vient", essai_mer.order(rcon, "kraken"))
    check("un seul à la fois par navire", "pas ici" in rcon("naval evenement kraken Essai"))
    check("il annonce son assaut", until(lambda: "ASSAULT" in story(), 20, 1))


def assault(rcon, ship):
    check("trois tentacules pour un joueur seul", "Test passed, count: 3" in
          rcon("execute if entity @e[type=waterline:kraken_arm]"))
    rcon("effect give Essai minecraft:regeneration 2 9")
    aboard(rcon, ship, "survival")
    whole = life(rcon, "Essai")
    check("un tentacule s'abat sur qui ne bouge pas", until(lambda: life(rcon, "Essai") < whole, 40, .5))
    essai.picture("kraken-1-pont")
    aboard(rcon, ship)
    x, y, z = spot(rcon, ARM)
    mx, mz = place(rcon, ship)
    far = max(.1, ((x - mx) ** 2 + (z - mz) ** 2) ** .5)
    before = life(rcon, ARM)
    rcon("item replace entity Essai weapon.mainhand with minecraft:iron_sword")
    rcon("effect give Essai minecraft:slow_falling 20 0 true")
    rcon(f"execute anchored eyes run tp Essai {x + 2.9 * (mx - x) / far} 66 {z + 2.9 * (mz - z) / far} "
         f"facing {x} {y + 4} {z}")
    time.sleep(1)
    essai.click("1")
    after = life(rcon, ARM)
    check("un vrai coup de sabre le blesse", after is None or after < before, f"{before} puis {after}")


def breach(rcon, ship):
    rcon("gamemode spectator Essai")  # plus personne à frapper : il s'en prend à la coque
    check("il ouvre la coque", until(lambda: "ouvre la coque" in story(), 18, 1))
    aboard(rcon, ship)
    check("l'eau entre", until(lambda: essai.water(rcon.quiet(f"naval debug {ship}")) > 0, 20, 1))


def head(rcon, ship):
    whole = life(rcon, HEAD)
    rcon(f"execute as @e[type=waterline:kraken_arm] run {SLAY}")
    check("la tête sort quand tout est tranché", until(lambda: "HEAD" in story(), 10, .5))
    cut = life(rcon, HEAD)
    check("trancher blesse le corps", cut < whole, f"{whole} puis {cut}")
    time.sleep(2.5)
    x, y, z = spot(rcon, HEAD)
    mx, mz = place(rcon, ship)
    rcon("item replace entity Essai weapon.mainhand with minecraft:bow")
    rcon("item replace entity Essai weapon.offhand with minecraft:arrow 16")
    far = ((x - mx) ** 2 + (z - mz) ** 2) ** .5  # de son côté du pont : le mât arrêterait la flèche
    mx, mz = mx + 3.2 * (x - mx) / far, mz + 3.2 * (z - mz) / far
    rcon(f"execute anchored eyes run tp Essai {mx} 66 {mz} facing {x} {y + 13} {z}")
    time.sleep(1)
    subprocess.run(["xdotool", "mousedown", "3"], check=False)
    time.sleep(1.4)
    essai.picture("kraken-2-tete")
    subprocess.run(["xdotool", "mouseup", "3"], check=False)
    time.sleep(1.5)
    pierced = life(rcon, HEAD)
    check("une vraie flèche la touche", pierced < cut, f"{cut} puis {pierced}")
    rcon(f"execute as Essai run naval fire {mx} 70 {mz} {x} {y + 9} {z} 2")
    time.sleep(1.5)
    shot = life(rcon, HEAD)
    check("un boulet lui fait plus mal encore", pierced - shot > 15, f"{pierced} puis {shot}")
    check("elle replonge et l'assaut reprend", until(lambda: story().count("ASSAULT") == 2, 30, 1))


def victory(rcon):
    rcon("clear Essai")
    time.sleep(2)
    rcon(f"execute as @e[type=waterline:kraken_arm] run {SLAY}")
    until(lambda: story().count("HEAD") == 2, 10, .5)
    time.sleep(2.5)
    rcon(f"execute as {HEAD} run damage @s 2000 minecraft:player_attack by Essai")
    check("le kraken est vaincu", until(lambda: "a vaincu le kraken" in log(), 5, 1))
    check("la prime est versée", essai.held(rcon, "waterline:doubloon") >= 60)
    count = lambda item: number(r"count: (\d+)", rcon.quiet(
        f'execute if entity @e[type=item,nbt={{Item:{{id:"{item}"}}}}]')) or 0
    check("ses caisses remontent", count("waterline:crate") + essai.held(rcon, "waterline:crate") >= 3)
    essai.picture("kraken-3-victoire")
    check("il n'en reste rien", until(lambda: "Test failed" in
          rcon.quiet("execute if entity @e[type=waterline:kraken]"), 15, 1))


def flight(rcon, ship):
    """Le navire s'échappe, ou l'équipage : le kraken lâche tout, et le navire n'est plus retenu."""
    rouse(rcon, ship)
    rcon("naval evenement calme")
    check("on peut le renvoyer", until(lambda: "Test failed" in
          rcon.quiet("execute if entity @e[type=waterline:kraken_arm]"), 15, 1))


def trial(rcon):
    rcon("time set 2500")
    rcon("gamerule doDaylightCycle false")
    ship = essai_mer.aboard(rcon)
    rouse(rcon, ship)
    assault(rcon, ship)
    breach(rcon, ship)
    head(rcon, ship)
    victory(rcon)
    flight(rcon, ship)
