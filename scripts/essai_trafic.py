"""Le trafic de tous les jours : marchands, patrouilles de la Marine royale. Lancé par essai_monde.py --trafic.

Une ou plusieurs parties seulement : TRAFIC=voir,secours,chasse,nom,charge."""
import math, os, re, time

import essai_mer
import essai_serveur as essai
from essai_mer import log, place, until, voyagers
from essai_serveur import check

hull = None
PARTS = os.environ.get("TRAFIC", "voir,secours,chasse,nom,charge").split(",")


def passages(rcon):
    """Ce que dit /naval trafic : {nom: (genre, x, z, navire ou None)}."""
    found = re.findall(r"(marchand|marine) « ([^»]+) » : [^\n]*?, (-?\d+) (-?\d+)(?:, navire (\d+))?(?=marchand|marine|\n|$)",
                       rcon.quiet("naval trafic"))
    return {name: (kind, int(x), int(z), int(ship) if ship else None) for kind, name, x, z, ship in found}


def bring(rcon, kind):
    """Fait passer un navire près du joueur, et rend son numéro."""
    known = len(voyagers(rcon))
    came = until(lambda: "passe" in rcon.quiet(f"execute as Essai at @s run naval trafic {kind}"), 60, 3)
    check(f"un navire passe : {kind}", came)
    return voyagers(rcon)[known:][-1] if came else None


def gone(a, b):
    return math.hypot(a[0] - b[0], a[1] - b[1])


def heel(debug):
    return abs(essai.number(r"gîte (-?[\d.,]+)", debug))


def shoot(rcon, ship, name, side=34, up=16, turn=.5):
    """Une photo depuis le large, par son travers."""
    at, cap = essai_mer.pose(rcon, ship)
    x = at[0] + side * math.sin(cap + math.pi * turn)
    z = at[1] - side * math.cos(cap + math.pi * turn)
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x:.1f} {63 + up} {z:.1f} facing {at[0]:.1f} {63 + up * .8:.1f} {at[1]:.1f}")
    time.sleep(2.5)
    essai.picture(name)


def ticking(rcon):
    """Le temps moyen d'un tour de jeu, en millisecondes."""
    return float(re.search(r"Overall.*?([\d.]+) ms", rcon.quiet("forge tps").replace("\n", " ")).group(1))


def see(rcon):
    before = passages(rcon)
    check("la mer est peuplée", len(before) >= 12, len(before))
    time.sleep(10)
    after = passages(rcon)
    moved = [gone(before[n][1:3], after[n][1:3]) for n in before if n in after and before[n][3] is None]
    check("loin des joueurs, ils avancent sur la carte", sum(far > 10 for far in moved) >= 5,
          [round(far) for far in moved])
    for kind in "marine", "marchand":
        ship = bring(rcon, kind)
        if ship is None:
            continue
        start = place(rcon, ship)
        time.sleep(15)
        there = place(rcon, ship)
        check(f"{kind} : il fait route", gone(start, there) > 15, f"{gone(start, there):.0f} blocs en 15 s")
        state = rcon.quiet(f"naval debug {ship}")
        print(state[:900], flush=True)
        check(f"{kind} : il se tient droit", heel(state) < 8, heel(state))
        check(f"{kind} : il flotte", f"navire {ship}" in rcon.quiet("naval trafic") and "a sombré" not in log())
        shoot(rcon, ship, f"trafic-{kind}")
        shoot(rcon, ship, f"trafic-{kind}-avant", 40, 14, .15)
        shoot(rcon, ship, f"trafic-{kind}-pont", 13, 14, .6)
    ships = [ship for *_, ship in passages(rcon).values() if ship]
    rcon("tp Essai 2600 90 2600")
    check("hors de vue, il redevient un point sur la carte",
          until(lambda: not any(f"navire {s}" in rcon.quiet("naval trafic") for s in ships), 20), ships)


def aboard(rcon):
    """Le joueur sur un navire neuf, le précédent retiré."""
    global hull
    if hull:
        rcon(f"naval scuttle {hull}")
    hull = essai_mer.aboard(rcon)
    return hull


def wreck_all(rcon):
    """Le joueur s'éloigne : la mer autour de lui redevient libre."""
    rcon("gamemode spectator Essai")
    rcon("tp Essai -2600 90 2600")
    time.sleep(6)


def rescue(rcon):
    wreck_all(rcon)
    aboard(rcon)
    check("un pirate attaque", essai_mer.order(rcon, "pirate"))
    pirate = voyagers(rcon)[-1]
    bring(rcon, "marine")
    # Une patrouille de passage peut le voir avant celle qu'on vient d'appeler.
    chase = until(lambda: re.search(rf"\(navire (\d+)\) chasse le navire {pirate}\b", log()), 30)
    check("la Marine se porte contre lui", chase)
    frigate = chase and chase.group(1)
    check("elle ouvre le feu", until(lambda: f"(navire {frigate}) ouvre le feu" in log(), 120))
    check("le joueur n'est pas recherché", "est recherché" not in log())
    whole = essai.mass(rcon, pirate)
    time.sleep(5)
    shoot(rcon, frigate, "trafic-combat", 60, 26, .8)
    check("le pirate encaisse", until(lambda: essai.mass(rcon, pirate) != whole, 90, 5))


def hunt(rcon):
    wreck_all(rcon)
    ours = aboard(rcon)
    frigate = bring(rcon, "marine")
    time.sleep(8)
    check("elle laisse passer un honnête marin", f"(navire {frigate}) chasse" not in log())
    bring(rcon, "marchand")
    rcon("execute as @e[type=waterline:sailor,limit=1,sort=furthest] run damage @s 1 minecraft:player_attack by Essai")
    rcon("execute at Essai as @e[type=waterline:sailor,limit=1,sort=nearest] run damage @s 100 "
         "minecraft:player_attack by Essai")
    check("tuer un matelot fait de lui un homme recherché", until(lambda: "Essai est recherché" in log(), 10))
    check("la frégate le prend en chasse", until(lambda: f"(navire {frigate}) chasse le navire {ours}" in log(), 60))
    # Elle peut faire demi-tour dans la brume : elle revient alors sous un autre numéro.
    check("une frégate tire après la sommation", until(
        lambda: re.search(r"frégate royale « [^»]+ » \(navire \d+\) ouvre le feu", log()), 150))
    said = re.findall(r"^\[(\d+):(\d+):(\d+)\].*(?:est recherché|frégate royale .* ouvre le feu)", log(), re.M)
    first, last = (sum(int(v) * k for v, k in zip(at, (3600, 60, 1))) for at in (said[0], said[-1]))
    print(f"MESURE premier coup de canon {(last - first) % 86400} s après le crime", flush=True)
    whole = essai.mass(rcon, ours)
    check("ses boulets portent", until(lambda: essai.mass(rcon, ours) != whole, 60, 5))
    essai.picture("trafic-chasse")


def name(rcon):
    """Un forban est chassé sans avoir rien fait de neuf."""
    wreck_all(rcon)
    ours = aboard(rcon)
    rcon("naval reputation Essai 0")
    frigate = bring(rcon, "marine")
    time.sleep(8)
    check("elle laisse passer un marin libre", f"(navire {frigate}) chasse" not in log())
    rcon("naval reputation Essai -40")
    check("elle chasse un forban", until(lambda: f"(navire {frigate}) chasse le navire {ours}" in log(), 30))
    rcon("naval reputation Essai 0")


def load(rcon):
    wreck_all(rcon)
    time.sleep(20)
    alone = ticking(rcon)
    aboard(rcon)
    time.sleep(30)
    still = ticking(rcon)
    for kind in "marine", "marchand", "marchand", "marine":
        bring(rcon, kind)
    time.sleep(25)  # la mesure est une moyenne de cinq secondes
    crowded = [ticking(rcon)]
    time.sleep(6)
    crowded.append(ticking(rcon))
    print(f"MESURE tour de jeu : {alone:.1f} ms au large, {still:.1f} ms à bord, {crowded} ms avec quatre navires", flush=True)
    check("quatre navires en vue laissent le serveur à l'heure", max(crowded) < 50, crowded)


def trial(rcon):
    rcon("gamemode creative Essai")
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    rcon("gamerule doWeatherCycle false")
    if "voir" in PARTS:
        aboard(rcon)
        see(rcon)
    if "secours" in PARTS:
        rescue(rcon)
    if "chasse" in PARTS:
        hunt(rcon)
    if "nom" in PARTS:
        name(rcon)
    if "charge" in PARTS:
        load(rcon)
