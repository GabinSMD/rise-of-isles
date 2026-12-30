"""Le vent, vu et senti par un vrai client à la barre d'un trois-mâts. Lancé par essai_monde.py --vent."""
import math, re, subprocess, time

import essai_chantier as yard
import essai_serveur as essai
from essai_mer import log, until
from essai_serveur import check, number


def push(rcon, boat):
    """La poussée des voiles, en pour cent de ce qu'elles donnent sans vent."""
    boat.read()
    return number(r"toile à (\d+) %", boat.debug)


def blow(rcon, boat, off, force=1.0):
    """Tient le vent : 0, il est dans le dos du navire ; 180, il vient de face."""
    boat.read()
    rcon(f"naval vent {round(boat.cap + 180 + off) % 360} {force}")
    time.sleep(4)


def outside(rcon, boat, name, along=-30, aside=26, up=11):
    """Une photo du navire, prise du large."""
    rcon.quiet("ride Essai dismount")
    rcon.quiet("gamemode spectator Essai")
    boat.read()
    a = math.radians(boat.cap)
    x = boat.x + along * math.sin(a) + aside * math.cos(a)
    z = boat.z - along * math.cos(a) + aside * math.sin(a)
    rcon.quiet(f"tp Essai {x} {63 + up} {z} facing {boat.x + 8 * math.sin(a)} 74 {boat.z - 8 * math.cos(a)}")
    subprocess.run(["xdotool", "key", "F1"], check=False)
    time.sleep(2.5)
    essai.picture(name)
    subprocess.run(["xdotool", "key", "F1"], check=False)


def sit(rcon, boat, name="trois_mats"):
    rcon.quiet("gamemode survival Essai")
    rcon.quiet("gamemode creative Essai")
    for _ in range(4):
        boat.reach(yard.FLEET[name][2], 1.4)
        if "has the following" in rcon.quiet("data get entity Essai RootVehicle"):
            # Assis, le regard est sur la roue : on le lève vers les voiles.
            subprocess.run(["xdotool", "mousemove_relative", "--", "0", "-280"], check=False)
            return True
    return False


def trial(rcon):
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    port = until(lambda: re.search(r"Port-Braise fondé en (-?\d+), (-?\d+), (-?\d+)", log()), 60)
    yard.quay(rcon, tuple(map(int, port.groups())))
    rcon.quiet("give Essai waterline:doubloon 1800")
    essai.sailor(rcon, "chantier acheter trois_mats")
    essai.sailor(rcon, "chantier construire trois_mats")
    time.sleep(4)
    rcon.quiet("clear Essai")
    _, _, _, anchor, middle = yard.FLEET["trois_mats"]
    boat = yard.Helm(rcon, yard.ship(), middle)
    boat.reach(anchor, 1.7)
    check("on prend la barre", sit(rcon, boat))
    check("/mer dit le vent", "brise" in rcon("execute as Essai run mer"))

    blow(rcon, boat, 0)
    check("dans le dos, il pousse", 125 <= push(rcon, boat) <= 131, push(rcon, boat))
    essai.picture("vent-1-dans-le-dos")
    blow(rcon, boat, 90)
    check("de côté, il ne freine pas", 99 <= push(rcon, boat) <= 106, push(rcon, boat))
    essai.picture("vent-2-de-cote")
    blow(rcon, boat, 180)
    time.sleep(3)
    check("de face, il ne freine pas", push(rcon, boat) == 100, push(rcon, boat))
    check("et l'on avance", boat.speed > 1.5, (boat.speed, boat.x, boat.z))
    essai.picture("vent-3-de-face")
    blow(rcon, boat, 40)
    outside(rcon, boat, "vent-4-beau-temps", -6, 38, 7)

    rcon("naval vent libre")
    check("une tempête s'annonce", "événement lancé" in rcon("naval evenement tempete Essai"))
    time.sleep(22)
    halfway = push(rcon, boat)
    check("le vent se lève avant elle", 105 < halfway < 175, halfway)
    until(lambda: "La tempête est sur nous" in essai_client(), 60, 1)
    check("on reprend la barre", sit(rcon, boat))
    time.sleep(6)
    check("elle pousse comme avant, au moins", push(rcon, boat) >= 140, push(rcon, boat))
    seen = {rcon.quiet("naval vent") for _ in range(8) if not time.sleep(1.5)}
    check("et le vent saute", len(seen) > 5, seen)
    essai.picture("vent-5-tempete-a-la-barre")
    outside(rcon, boat, "vent-6-tempete", 40, 14, 5)
    rcon("naval evenement calme")
    time.sleep(3)
    check("puis tout se calme", push(rcon, boat) < 131, push(rcon, boat))


def essai_client():
    return (essai.HOME / "client-Essai.log").read_text(errors="replace")
