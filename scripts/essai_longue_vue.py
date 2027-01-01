"""La longue-vue, avec un vrai client dans le monde Rise of Isles. Lancé par essai_monde.py --longue-vue."""
import os, re, subprocess, time

import essai_marins
import essai_mer
import essai_serveur as essai
import essai_trafic
from essai_mer import place, until
from essai_serveur import check

X, Z = 700, 1100


def told(rcon):
    return rcon.quiet("execute as Essai run naval vue")


def eye(down):
    subprocess.run(["xdotool", "mousedown" if down else "mouseup", "3"], check=False)
    time.sleep(1.2)


def stand(rcon, ship, away, height=68):
    """Sur un pilotis à l'ouest du navire, l'œil à la longue-vue."""
    eye(False)
    x, z = place(rcon, ship)
    x, z = round(x - away), round(z)
    rcon(f"setblock {x} {height - 1} {z} minecraft:oak_planks")
    rcon(f"tp Essai {x + .5} {height} {z + .5}")
    time.sleep(2)
    aim(rcon, ship)
    eye(True)


def aim(rcon, ship, up=66.5):
    x, z = place(rcon, ship)
    rcon.quiet(f"execute as Essai at @s anchored eyes run tp @s ~ ~ ~ facing {x} {up} {z}")
    time.sleep(.6)


def reads(rcon, what, words, seconds=8):
    seen = until(lambda: all(re.search(word, told(rcon)) for word in words), seconds, .5)
    check(what, seen, told(rcon))


def armed(rcon):
    """Un navire armé, cinq caisses sur le pont et un marin à bord."""
    ship = essai_marins.aboard(rcon, X, Z)
    hull = x, y, z = essai_marins.yard(rcon, ship)
    for spot, (dx, dz) in enumerate(((2, 3), (3, 3), (5, 3), (6, 3), (2, 4))):
        rcon(f"setblock {x + dx} {y + 4} {z + dz} waterline:crate{{Marchandise:\"{'rhum' if spot < 3 else 'fer'}\"}}")
    essai.sailor(rcon, "equipage fonder Les Embruns")
    rcon("execute as Essai run naval marin gabier")
    time.sleep(4)
    return ship, hull


def reading(rcon, ship):
    stand(rcon, ship, 45)
    reads(rcon, "de près, on lit le pavillon, la cargaison et l'état",
          ["title=Les Embruns", "Cargaison, value=5 caisses", "Rhum, value=3", "Fer, value=2", "Canons, value=2",
           "À flot"])
    reads(rcon, "le marin resté à bord est compté", ["Équipage, value=1 marin"])
    essai.picture("vue-1-de-pres")

    at = place(rcon, ship)
    wall = f"{round(at[0]) - 25} 65 {round(at[1]) - 12} {round(at[0]) - 25} 90 {round(at[1]) + 12}"
    rcon(f"fill {wall} minecraft:stone")
    reads(rcon, "un rocher entre les deux cache le navire", ["rien en vue"])
    rcon(f"fill {wall} minecraft:air")
    reads(rcon, "le rocher ôté, il reparaît", ["title=Les Embruns"])
    rcon.quiet("execute as Essai at @s run tp @s ~ ~ ~ 90 0")
    reads(rcon, "ailleurs que sur le navire, rien", ["rien en vue"])
    eye(False)
    reads(rcon, "l'œil quitte la lunette, et plus rien ne se lit", ["pas à la lunette"])

    stand(rcon, ship, 100)
    reads(rcon, "à cent blocs, la cale se devine", ["Équipage", "Cale, value=légère", "Plus près : sa cargaison"])
    check("les marchandises restent au serveur", "Rhum" not in told(rcon), told(rcon))
    essai.picture("vue-2-a-cent-blocs")
    stand(rcon, ship, 145)
    reads(rcon, "plus loin, on ne voit que le pavillon et l'allure", ["title=Les Embruns", "Cap", "flooded=-1"])
    check("ni l'équipage ni l'état ne partent au client", not re.search("Équipage, |Flottaison", told(rcon)), told(rcon))
    essai.picture("vue-3-de-loin")


def foundering(rcon, ship, hull):
    x, y, z = hull
    stand(rcon, ship, 45)
    reads(rcon, "avant le combat, il est à flot", ["À flot"])
    rcon("execute as @e[type=waterline:shipmate] run kill @s")  # personne pour reboucher
    states = []

    def follow():
        low, high = re.search(r"coque monde y (-?[\d.,]+)→(-?[\d.,]+)", rcon.quiet(f"naval debug {ship}")).groups()
        aim(rcon, ship, sum(float(v.replace(",", ".")) for v in (low, high)) / 2)
        states.append(told(rcon))
        return states[-1]
    check("coque saine, aucun trou", "Trous" not in follow(), states[-1])
    for dz in (4, 7):
        rcon(f"setblock {x} {y + 1} {z + dz} minecraft:air")
    check("deux trous se comptent", until(lambda: re.search(r"Trous, value=2", follow()), 15, .5), states[-1])
    for dz in range(3, 12, 2):
        for dx in (0, 8):
            rcon(f"setblock {x + dx} {y + 1} {z + dz} minecraft:air")
    check("criblé, on lit à quelle vitesse il coule",
          until(lambda: re.search(r"Trous, value=\d+.*L'eau monte, value=\d+ %/min.*Sombre dans, value=", follow()), 30, .5), states[-1])
    started, left = time.time(), re.search(r"Sombre dans, value=([^,]+)", states[-1])
    check("il prend l'eau", until(lambda: "Prend l'eau" in follow(), 40, .5), states[-1])
    essai.picture("vue-4-prend-l-eau")
    check("et sombre", until(lambda: "Sombre, " in follow(), 200, .5), states[-1])
    print(f"MESURE annoncé : {left and left.group(1)}, vrai : {time.time() - started:.0f} s")
    rcon(f"fill {x} {y + 1} {z + 2} {x} {y + 2} {z + 11} minecraft:air")
    rcon(f"fill {x + 8} {y + 1} {z + 2} {x + 8} {y + 2} {z + 11} minecraft:air")
    check("éventré, il sombre encore", until(lambda: "Sombre, " in follow(), 60, .5), states[-1])
    essai.picture("vue-5-sombre")
    check("et finit en épave", until(lambda: "Épave" in follow(), 60, .5), states[-1])
    print("MESURE états lus :", list(dict.fromkeys(re.findall(r"Flottaison, value=([^,]+)", " ".join(states)))),
          list(dict.fromkeys(re.findall(r"flooded=(\d+)", " ".join(states)))))


def pirate(rcon):
    essai_mer.aboard(rcon)
    rcon("item replace entity Essai weapon.mainhand with minecraft:spyglass")
    patrol = essai_trafic.bring(rcon, "marine")

    def royal():
        aim(rcon, patrol, 73)
        return re.search(r"kind=Marine royale.*marins.*Canons, value=[1-9]", told(rcon))
    eye(True)
    check("une frégate royale se reconnaît", patrol and until(royal, 60, 0), told(rcon))
    essai.picture("vue-8-marine")
    eye(False)
    check("un pirate prend la mer", essai_mer.order(rcon, "pirate"))
    foe = essai_mer.voyagers(rcon)[-1]
    eye(True)

    def seen():
        aim(rcon, foe, 73)
        return re.search(r"kind=Pirate.*Prime, value=40.*marins.*Canons, value=[1-9]", told(rcon))
    check("un pirate se reconnaît, avec sa prime, ses marins et ses canons", until(seen, 90, 0), told(rcon))
    aim(rcon, foe, 73)
    essai.picture("vue-6-pirate")


def lift(rcon, pitch):
    """À la vraie souris : assis, un tp ferait lâcher la barre."""
    for _ in range(12):
        now = float(re.search(r"\[[^,]+, (-?[\d.]+)f\]", rcon.quiet("data get entity Essai Rotation")).group(1))
        if abs(now - pitch) < 1:
            break
        pixels = round((pitch - now) / .15)
        subprocess.run(["xdotool", "mousemove_relative", "--", "0", str(max(-120, min(120, pixels)))], check=False)
        time.sleep(.4)


def helm(rcon, Pilot):
    """Assis à la barre, le regard suit le pont : il suffit de lever les yeux de la roue vers le navire droit devant."""
    x, z = X + 400, Z
    rcon("gamemode spectator Essai")
    rcon(f"tp Essai {x} 80 {z} 90 0")
    time.sleep(12)
    ships = [until(lambda: re.search(r"navire gréé (\d+)", rcon(
        f"execute as Essai positioned {at} 63 {z} rotated 90 0 run naval testhull mouillage")), 40, 4).group(1)
        for at in (x, x - 60)]
    time.sleep(8)
    rcon("gamemode survival Essai")
    rcon("gamemode creative Essai")
    rcon("item replace entity Essai weapon.mainhand with minecraft:air")
    pilot = Pilot(rcon, ships[0])
    pilot.touch(Pilot.HELM, 0, 1.6)
    time.sleep(1)
    check("un clic assoit à la barre", "has the following" in rcon("data get entity Essai RootVehicle"))
    rcon("item replace entity Essai weapon.mainhand with minecraft:spyglass")
    lift(rcon, 2)
    eye(True)
    reads(rcon, "de la barre, on lit le navire droit devant", ["kind=Sans pavillon|kind=Mené par Essai", "distance=[56]"])
    essai.picture("vue-7-de-la-barre")
    eye(False)
    rcon("ride Essai dismount")


def trial(rcon, Pilot):
    """PARTIES=lecture, naufrage, barre ou pirate n'en joue qu'une partie."""
    parts = os.environ.get("PARTIES", "lecture,naufrage,barre,pirate").split(",")
    rcon("time set 1000")
    rcon("gamerule doDaylightCycle false")
    rcon("weather clear")
    subprocess.run("xdotool search --name Minecraft | tail -1 | xargs -I{} sh -c "
                   "'xdotool windowmove {} 0 0; xdotool windowsize {} 1280 720'", shell=True, check=False)
    try:
        if "lecture" in parts or "naufrage" in parts:
            ship, hull = armed(rcon)
            rcon("item replace entity Essai weapon.mainhand with minecraft:spyglass")
            if "lecture" in parts:
                reading(rcon, ship)
            if "naufrage" in parts:
                foundering(rcon, ship, hull)
            eye(False)
        if "barre" in parts:
            helm(rcon, Pilot)
        if "pirate" in parts:
            pirate(rcon)
    finally:
        eye(False)
