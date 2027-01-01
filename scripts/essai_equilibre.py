"""La marche et le naufrage des navires. Lancé par essai_monde.py --joueur --equilibre[=marche,charge,trous,salves,duel].

Tous les navires d'une partie naviguent en même temps, chacun dans son couloir de mer. Le joueur ne fait que les suivre
en spectateur : loin de lui, Valkyrien Skies fige les navires. VUE=16 au moins, sinon les derniers couloirs s'arrêtent."""
import json, math, os, random, re, time

import essai_serveur as essai
from essai_mer import log, order, until, voyagers
from essai_serveur import HOME, check, number

PARTS = ("marche", "charge", "trous", "salves", "duel")
FLEETS = (("pinasse", "cotre", "brick", "trois_mats", "pirate"), ("yole", "sloop", "corvette", "fregate", "galion"))
OPEN = [0, 0]  # le milieu de la mer d'essai, trouvé sur la carte
LANE = 40


def offing():
    """La mer libre la plus proche du départ : aucune île à moins de 420 blocs de son milieu."""
    chart = json.loads((HOME / "world/carte/iles.json").read_text())
    spots = [(x, z) for x in range(-2000, 2001, 50) for z in range(-2000, 2001, 50)
             if all(math.hypot(isle["x"] - x, isle["z"] - z) > isle["rayon"] + 420 for isle in chart["iles"])]
    return min(spots, key=lambda at: math.hypot(*at))


def lane(i):
    return OPEN[0] - 80 + LANE * i


def sea(rcon, long):
    """Garde en mémoire la mer des couloirs, sur « long » blocs vers le nord."""
    west, east = lane(0) - 48, lane(5) + 48
    for z in range(0, long, 128):
        south = OPEN[1] + 130 - z
        rcon.quiet(f"forceload add {west} {south - 127} {east} {south}")
        while "passed" not in rcon.quiet(f"execute if loaded {east} 64 {south - 127}"):
            time.sleep(.5)


class Ship:
    def __init__(self, rcon, plan, i, back=100):
        self.rcon, self.plan, self.x, self.z = rcon, plan, lane(i), OPEN[1] + back
        for _ in range(60):
            answer = rcon.quiet(f"execute positioned {self.x} 63 {self.z} rotated 180 0 run naval banc lancer {plan}")
            found = re.search(r"navire (\d+) lancé, chantier " + r"(-?\d+) ?" * 6, answer)
            if found:
                break
            time.sleep(1)
        else:
            raise SystemExit(f"{plan} : pas lancé, {answer}")
        self.id = found.group(1)
        self.yard = tuple(map(int, found.groups()[1:]))
        west, _, north, east, _, south = self.yard
        rcon.quiet(f"forceload add {west} {north} {east} {south}")
        self.length = max(east - west, south - north) + 1
        self.track = []

    def bench(self, order, value):
        for _ in range(20):
            answer = self.rcon.quiet(f"naval banc {order} {self.id} {value}")
            if "pas encore" not in answer:
                break
            time.sleep(.5)
        return answer.strip()

    def read(self):
        text = self.rcon.quiet(f"naval debug {self.id}")
        now = self.rcon.quiet("time query gametime")
        self.text, self.t = text, number(r"is (\d+)", now) / 20
        self.speed = number(r"marche : erre (-?[\d.,]+)", text)
        self.cap = number(r"cap (\d+)°", text)
        self.heel = number(r"gîte ([\d.,]+)", text)
        self.mass = number(r"sur ([\d.,]+) kg", text)
        self.water = essai.water(text)
        self.holds = "/".join(share for size, share in re.findall(r"— (\d+) m³, eau [\d.]+ m³ \((\d+) %", text) if int(size) >= 8)
        self.under = number(r"coque monde y (-?[\d.,]+)", text)
        self.capacity = sum(int(v) for v in re.findall(r"— (\d+) m³", text) if int(v) >= 8)
        at = re.search(r"· à (-?[\d.]+), (-?[\d.]+)", text)
        self.at = tuple(map(float, at.groups())) if at else None
        if self.speed is not None and self.at:
            self.track.append((self.t, self.speed, self.cap, self.at, self.water))
        return self

    def furl(self):
        """Toile ferlée : il reste sur place."""
        west, low, north, east, high, south = self.yard
        for y in range(low, high + 1, 16):
            self.rcon.quiet(f"fill {west} {y} {north} {east} {min(high, y + 15)} {south} "
                            "waterline:sail[hoisted=false] replace waterline:sail")

    def sunk(self):
        return f"naufrage du navire {self.id} " in log()

    def gone(self):
        self.rcon.quiet(f"naval scuttle {self.id}")


def follow(fleet):
    """Le spectateur au milieu d'eux."""
    seen = [one.at for one in fleet if one.at] or [OPEN]
    x, z = (sum(axis) / len(seen) for axis in zip(*seen))
    fleet[0].rcon.quiet(f"tp Essai {x:.1f} 110 {z:.1f} 0 90")


def cruise(fleet, seconds, every=1.):
    start = fleet[0].read().t
    while fleet[0].t - start < seconds:
        time.sleep(every)
        for one in fleet:
            one.read()
        follow(fleet)


def rows(title, lines):
    print(f"\n== {title}")
    for line in lines:
        print("   " + " | ".join(str(v) for v in line), flush=True)
    with open(HOME / "equilibre.jsonl", "a") as out:
        out.write(json.dumps([title, lines], ensure_ascii=False) + "\n")


def sail(rcon, title, plans, load=None, holes=0, turn=True):
    """Départ arrêté, tout droit, puis barre à la butée."""
    fleet = [Ship(rcon, plan, i) for i, plan in enumerate(plans)]
    for one in fleet:
        one.said = one.bench("caisses", load[one.plan]) if load else ""
    cruise(fleet, 40)
    out = [("navire", "tonnes", "vitesse", "s pour 80 %", "gîte", "tirant", "caisses")]
    for one in fleet:
        top = sum(p[1] for p in one.track[-6:]) / 6
        start = one.track[0][0]
        quick = next((p[0] - start for p in one.track if p[1] >= .8 * top), 99)
        out.append([one.plan, round(one.mass / 1000), round(top, 2), round(quick, 1), one.heel,
                    round(63 - one.under, 1), one.said])
    if turn:
        for one in fleet:
            one.bench("barre", 45)
            one.track = []
        cruise(fleet, 14)  # au-delà, leurs ronds se croisent
        out[0] += ("°/s", "vitesse en virage")
        for one, line in zip(fleet, out[1:]):
            tail = [p for p in one.track if p[0] - one.track[0][0] > 5]
            spun = sum((b[2] - a[2] + 540) % 360 - 180 for a, b in zip(tail, tail[1:]))
            line += [round(spun / (tail[-1][0] - tail[0][0]), 1), round(sum(p[1] for p in tail) / len(tail), 2)]
    rows(title, out)
    for one in fleet:
        one.gone()
    return out


def harbour(rcon, plans, trials, apart=65):
    """Tous les navires, pour tous les essais, au même moment : une rangée par essai, toile ferlée."""
    fleet = []
    for row in range(len(trials)):
        for i, plan in enumerate(plans):
            one = Ship(rcon, plan, i, apart * ((len(trials) - 1) / 2 - row))
            one.trial, one.shots, one.wet, one.end = trials[row], 0, None, None
            one.furl()
            fleet.append(one)
    rcon.quiet(f"tp Essai {OPEN[0]} 110 {OPEN[1]} 0 90")
    time.sleep(12)
    return fleet


def perish(rcon, title, fleet, patience, act):
    """Le temps jusqu'au naufrage annoncé, sans personne pour réparer."""
    for one in fleet:
        one.began = one.read().t
        act(one)
    while any(one.end is None for one in fleet) and fleet[-1].t - fleet[-1].began < patience:
        for one in fleet:
            if one.end is None:
                one.read()
                if one.wet is None and one.water > one.capacity / 3:
                    one.wet = round(one.t - one.began)
                if one.sunk():
                    one.end = round(one.t - one.began)
                elif one.at:
                    act(one)
        fleet[-1].read()
        time.sleep(.5)
    rows(title, [("essai", "navire", "m³ de cale", "s à cale au tiers", "s pour couler", "eau", "gîte", "bordées", "% par cale")] + [
        (one.trial[0], one.plan, one.capacity, one.wet, one.end, round(one.water), one.heel, one.shots, one.holds) for one in fleet])
    for one in fleet:
        one.gone()


def broadside(ship, guns, error, charges):
    """Une bordée tirée de l'ouest à 24 blocs, pointée à la flottaison comme le font les canonniers du jeu."""
    x, z = ship.at
    for gun in range(guns):
        off, turn = math.radians(error) * math.sqrt(random.random()), random.uniform(0, 2 * math.pi)
        y, along, reach = 62.7 + 1.5 * random.random(), 2. * (gun - (guns - 1) / 2), 24
        aim = z + random.uniform(-.3, .3) * ship.length
        ship.rcon.quiet(f"naval fire {x - reach:.2f} 66 {z + along:.2f} {x:.2f} "
                        f"{y + reach * off * math.sin(turn):.2f} {aim + reach * off * math.cos(turn):.2f} {charges}")


def holed(rcon, fleet):
    def act(one):
        if not one.shots:
            one.shots = 1
            one.bench("trous", one.trial[1])

    perish(rcon, "trous d'un bloc sous la flottaison",
           harbour(rcon, fleet, [("1 trou", 1), ("3 trous", 3), ("8 trous", 8)]), 300, act)


def shelled(rcon, fleet):
    def act(one):
        _, guns, error, charges, every, most = one.trial
        if one.shots < most and one.t - one.began >= one.shots * every:
            one.shots += 1
            broadside(one, guns, error, charges)

    trials = [("une bordée de dix", 10, 3, 2, 15, 1), ("pirate, trois pièces", 3, 3.5, 1, 15.5, 99),
              ("trois-mâts, dix pièces", 10, 3, 2, 15, 99)]
    if "galion" not in fleet:
        perish(rcon, "sous les boulets", harbour(rcon, fleet, trials), 420, act)
        return
    # Trop longs pour trois rangées à portée du joueur.
    perish(rcon, "sous les boulets", harbour(rcon, fleet, trials[1:], 90), 420, act)
    perish(rcon, "une bordée", harbour(rcon, fleet, trials[:1], 0), 300, act)


def duel(rcon, plan="cotre", guns=int(os.environ.get("RIPOSTE", "3"))):
    """Le vrai pirate, son pilote et ses canonniers, contre un navire arrêté qui rend coup pour coup. RIPOSTE=0 : il subit."""
    mine = Ship(rcon, plan, 2, 0)
    mine.furl()
    rcon.quiet("gamemode creative Essai")
    until(lambda: mine.read().at, 30, 1)
    x, z = mine.at
    rcon.quiet(f"tp Essai {x} 69 {z} 90 0")
    time.sleep(5)
    came = order(rcon, "pirate") or order(rcon, "pirate")  # la mer alentour peut tarder à se charger
    check("un pirate vient au combat", came, came or rcon.quiet("naval evenement pirate Essai"))
    if not came:
        return
    foe = Ship.__new__(Ship)
    foe.rcon, foe.plan, foe.id, foe.track, foe.at, foe.length = rcon, "pirate", str(voyagers(rcon)[-1]), [], None, 0
    until(lambda: f"(navire {foe.id}) ouvre le feu" in log(), 120, 1)
    fleet = [mine, foe]
    for one in fleet:
        one.end, one.shots, one.most, one.began = None, 0, 0, one.read().t
    while all(one.end is None for one in fleet) and foe.t - foe.began < 600:
        x, z = mine.read().at
        rcon.quiet(f"tp Essai {x} 69 {z}")
        if foe.read().at and foe.t - foe.began >= foe.shots * 15.5 and math.dist(mine.at, foe.at) < 60:
            foe.shots += 1
            broadside(foe, guns, 3.5, 1)
        for one in fleet:
            one.most = max(one.most, round(one.water))
            if one.sunk():
                one.end = round(one.t - one.began)
        time.sleep(1)
    rows("duel, sans réparer", [("navire", "s pour couler", "eau au plus", "bordées reçues de nous", "% par cale")] + [
        (one.plan, one.end, one.most, one.shots, one.holds) for one in fleet])
    rcon.quiet("gamemode spectator Essai")
    for one in fleet:
        one.gone()


def trial(rcon, parts):
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    rcon("naval vent 90 0.5")
    until((HOME / "world/carte/iles.json").exists, 60)
    OPEN[:] = offing()
    print("mer d'essai :", OPEN)
    rcon.quiet("gamemode spectator Essai")
    rcon.quiet(f"tp Essai {OPEN[0]} 110 {OPEN[1] + 60} 0 90")
    sea(rcon, 512 if "marche" in parts else 256)
    # Cinq navires à la fois : plus loin du joueur, Valkyrien Skies les fige. ESCADRE=0 ou 1 n'en mesure que cinq.
    # FLOTTE=yole,pinasse ne mesure que ceux-là.
    fleets = [os.environ["FLOTTE"].split(",")] if "FLOTTE" in os.environ else FLEETS
    for fleet in [fleets[int(os.environ["ESCADRE"])]] if "ESCADRE" in os.environ else fleets:
        if "marche" in parts:
            sail(rcon, "à vide", fleet)
        if "charge" in parts:
            sail(rcon, "cales pleines", fleet, dict.fromkeys(fleet, 2000), turn=False)
        if "trous" in parts:
            holed(rcon, fleet)
        if "salves" in parts:
            shelled(rcon, fleet)
    if "duel" in parts:
        duel(rcon)
