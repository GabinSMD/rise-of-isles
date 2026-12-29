"""Le serpent de mer, l'équipage noyé, le grand crabe et la sirène, affrontés par un vrai client. Lancé par
essai_monde.py --monstres, ou --monstres=serpent,noyes,crabe,sirene pour n'en jouer que certains."""
import subprocess, time

import essai_mer
import essai_serveur as essai
from essai_kraken import aboard, life, spot
from essai_mer import log, place, until
from essai_serveur import check, number

SERPENT = "@e[type=waterline:sea_serpent,limit=1]"
CAPTAIN = "@e[type=waterline:drowned_captain,limit=1]"
SAILORS = "@e[type=waterline:drowned_sailor]"
CRAB = "@e[type=waterline:giant_crab,limit=1]"
SIREN = "@e[type=waterline:siren,limit=1,sort=nearest]"


def story(word):
    return log().split(word)[-1]


def strike(rcon, who, blow):
    rcon(f"execute as {who} run damage @s {blow} minecraft:player_attack by Essai")


def none(rcon, kind):
    return "Test failed" in rcon.quiet(f"execute if entity @e[type=waterline:{kind}]")


def crates(rcon):
    return (number(r"count: (\d+)", rcon.quiet('execute if entity @e[type=item,nbt={Item:{id:"waterline:crate"}}]')) or 0) \
        + essai.held(rcon, "waterline:crate")


def clean(rcon):
    rcon("naval evenement calme")
    for kind in ("item", "waterline:giant_crab", "waterline:shore_crab", "waterline:siren"):
        rcon(f"kill @e[type={kind}]")
    rcon("clear Essai")
    rcon("effect clear Essai")
    rcon("effect give Essai minecraft:instant_health 1 9")
    time.sleep(1)


def serpent(rcon, ship):
    clean(rcon)
    aboard(rcon, ship)
    time.sleep(1)
    check("le serpent vient", essai_mer.order(rcon, "serpent"))
    seen = lambda act: until(lambda: act in story("le serpent suit"), 25, .5)
    check("il tourne autour du navire", seen("CIRCLE"))
    rcon("effect give Essai minecraft:regeneration 3 9")
    aboard(rcon, ship, "survival")
    whole = life(rcon, "Essai")
    check("il prend son élan", seen("REAR"))
    check("puis bondit", seen("LEAP"))
    check("il mord qui ne bouge pas", until(lambda: life(rcon, "Essai") < whole, 6, .1))
    essai.picture("serpent-1-bond")
    aboard(rcon, ship)
    check("il passe de l'autre côté, puis se dresse", seen("TOWER"))
    until(lambda: spot(rcon, SERPENT)[1] > 70, 10, .5)
    time.sleep(1.5)
    x, y, z = spot(rcon, SERPENT)
    check("sa tête est bien au-dessus du pont", y > 70, f"y = {y}")
    before = life(rcon, SERPENT)
    mx, mz = place(rcon, ship)
    rcon(f"execute as Essai run naval fire {mx} 72 {mz} {x} {y} {z} 2")
    time.sleep(1.5)
    after = life(rcon, SERPENT)
    check("un boulet le blesse", after < before, f"{before} puis {after}")
    strike(rcon, SERPENT, 2000)
    check("le serpent est vaincu", until(lambda: "a vaincu le serpent de mer" in log(), 5, .5))
    check("la prime est versée", essai.held(rcon, "waterline:doubloon") >= 50)
    check("ses caisses remontent", crates(rcon) >= 3)
    check("il n'en reste rien", until(lambda: none(rcon, "sea_serpent"), 12, 1))


def haunting(rcon, ship):
    clean(rcon)
    rcon("time set 2500")
    aboard(rcon, ship)
    time.sleep(1)
    check("pas de noyés en plein jour", "pas ici" in rcon("naval evenement noyes Essai"))
    rcon("time set 18000")
    time.sleep(1)
    check("la nuit, ils viennent", essai_mer.order(rcon, "noyes"))
    check("ils montent à bord", until(lambda: "CREW" in story("l'équipage noyé suit"), 14, .5))
    check("trois pour un joueur seul", "count: 3" in rcon(f"execute if entity {SAILORS}"))
    rcon("effect give Essai minecraft:regeneration 3 9")
    aboard(rcon, ship, "survival")
    whole = life(rcon, "Essai")
    check("ils frappent", until(lambda: life(rcon, "Essai") < whole, 25, .25))
    essai.picture("noyes-1-abordage")
    aboard(rcon, ship)
    strike(rcon, SAILORS, 100)
    check("leur capitaine monte", until(lambda: "CAPTAIN" in story("l'équipage noyé suit"), 10, .5))
    rcon("effect give Essai minecraft:resistance 40 2")
    aboard(rcon, ship, "survival")
    until(lambda: life(rcon, "Essai") < whole, 25, .25)
    check("le capitaine frappe aussi", life(rcon, "Essai") < whole)
    essai.picture("noyes-2-capitaine")
    aboard(rcon, ship)
    strike(rcon, CAPTAIN, 60)
    check("blessé, il rappelle des hommes", until(lambda: not none(rcon, "drowned_sailor"), 6, .5))
    rcon("clear Essai")
    strike(rcon, CAPTAIN, 2000)
    check("le capitaine est vaincu", until(lambda: "a vaincu le capitaine noyé" in log(), 5, .5))
    check("la prime est versée", essai.held(rcon, "waterline:doubloon") >= 45)
    check("ses hommes s'effacent", until(lambda: none(rcon, "drowned_sailor"), 5, .5))
    rcon("time set 2500")


def beach(rcon, ship):
    """Un banc de grès au large, pour n'avoir besoin d'aucune île."""
    x, z = place(rcon, ship)
    x, z = int(x) + 60, int(z) + 60
    rcon("gamemode creative Essai")
    rcon(f"tp Essai {x} 90 {z}")
    time.sleep(2)
    rcon(f"fill {x - 14} 66 {z - 14} {x + 14} 67 {z + 14} minecraft:sandstone")
    return x, z


def gap(rcon):
    """Du grand crabe au joueur, qu'il fait reculer à chaque coup."""
    (x, _, z), (px, _, pz) = spot(rcon, CRAB), spot(rcon, "Essai")
    return ((x - px) ** 2 + (z - pz) ** 2) ** .5


def crab(rcon, ship):
    clean(rcon)
    x, z = beach(rcon, ship)
    rcon(f"tp Essai {x} 68 {z + 6}")
    rcon(f"summon waterline:giant_crab {x} 68 {z}")
    rcon("effect give Essai minecraft:resistance 60 2")
    rcon("gamemode survival Essai")
    whole = life(rcon, "Essai")
    check("le grand crabe attaque", until(lambda: life(rcon, "Essai") < whole, 15, .25))
    essai.picture("crabe-1")
    rcon(f"tp Essai {x + 11} 68 {z}")
    check("il rejoint qui s'éloigne", until(lambda: gap(rcon) < 5, 25, .5))
    rcon("gamemode creative Essai")
    whole = life(rcon, CRAB)
    strike(rcon, CRAB, 80)
    check("blessé, il se ferme et appelle les petits", until(lambda: not none(rcon, "shore_crab"), 3, .5))
    first = life(rcon, CRAB)
    time.sleep(.6)
    strike(rcon, CRAB, 10)
    shut = life(rcon, CRAB)
    check("fermé, il encaisse mieux", 0 < first - shut < 4, f"{whole}, {first} puis {shut}")
    time.sleep(4)
    rcon("clear Essai")
    for _ in range(4):
        strike(rcon, CRAB, 2000)
        time.sleep(1)
    check("le grand crabe est vaincu", until(lambda: "a vaincu le grand crabe" in log(), 5, .5))
    check("la prime est versée", essai.held(rcon, "waterline:doubloon") >= 40)


def siren(rcon, ship):
    clean(rcon)
    x, z = beach(rcon, ship)
    rcon(f"setblock {x} 67 {z + 14} minecraft:water")
    rcon(f"summon waterline:siren {x} 60 {z + 20}")
    rcon(f"tp Essai {x} 68 {z + 12}")
    time.sleep(6)
    y = spot(rcon, SIREN)[1]
    check("la sirène monte à la surface", 61 < y < 63.5, f"y = {y}")
    rcon("gamemode survival Essai")
    rcon("item replace entity Essai weapon.mainhand with waterline:doubloon 40")
    rcon("effect give Essai minecraft:slow_falling 20 0 true")
    sx, sy, sz = spot(rcon, SIREN)
    rcon(f"execute anchored eyes run tp Essai {sx} {sy + 1.2} {sz - 2} facing {sx} {sy + 1.3} {sz}")
    time.sleep(.6)
    essai.click("3")
    time.sleep(1)
    check("elle vend une carte au trésor", essai.held(rcon, "minecraft:filled_map") == 1)
    check("contre 25 doublons", essai.held(rcon, "waterline:doubloon") == 15)
    check("puis elle plonge", until(lambda: none(rcon, "siren"), 6, .5))
    rcon(f"summon waterline:siren {x} 60 {z + 20}")
    rcon(f"tp Essai {x} 68 {z + 13}")
    time.sleep(3)
    rcon(f"tp {SIREN} {x} 62 {z + 17}")
    strike(rcon, SIREN, 2)
    check("frappée, elle crie", "nausea" in rcon.quiet("data get entity Essai ActiveEffects") or
          "Id: 9" in rcon.quiet("data get entity Essai ActiveEffects"))
    check("et s'enfuit", until(lambda: none(rcon, "siren"), 6, .5))


PARTS = {"serpent": serpent, "noyes": haunting, "crabe": crab, "sirene": siren}


def trial(rcon, ship=None, parts=PARTS):
    rcon("time set 2500")
    rcon("gamerule doDaylightCycle false")
    rcon("difficulty easy")
    ship = ship or essai_mer.aboard(rcon)
    for part in parts:
        PARTS[part](rcon, ship)
