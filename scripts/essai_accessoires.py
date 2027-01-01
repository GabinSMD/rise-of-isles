"""Les accessoires de pirate : équipés par de vrais clics, portés, montrés, perdus à la mort, remis par le rang.
Lancé par essai_monde.py --accessoires. COURT=1 pour les images seulement, CHAMP=35 pour les
voir de près."""
import os, subprocess, time

import essai_mer
import essai_pieces
import essai_serveur as essai
from essai_pieces import held, key, look
from essai_serveur import check

ALL = ("foulard", "cache_oeil", "anneau_d_or", "collier_de_dents", "epaulette", "crochet", "pistolets", "jambe_de_bois",
       "tricorne", "monocle", "lanterne", "boulet_au_pied")
FIRST, SECOND = ALL[:8], (*ALL[8:10], "anneau_d_or", "collier_de_dents", "epaulette", "crochet", *ALL[10:])
# La case de l'onglet, à l'échelle 2 dans une fenêtre de 1280 sur 720 : l'écran fait 640 sur 360.
LEFT, TOP = (640 - 316) // 2, (360 - 216) // 2
PLACES = dict(tete=(8, 42), visage=(8, 76), oreille=(8, 110), cou=(8, 144), epaule=(101, 42), main=(101, 76),
              ceinture=(101, 110), jambe=(101, 144))


def worn(rcon):
    return rcon("data get entity Essai ForgeData.PlayerPersisted.waterline_parure")


def spot(x, y, shift=False):
    """Un clic dans l'écran, compté depuis son coin."""
    if shift:
        subprocess.run(["xdotool", "keydown", "shift"], check=False)
    essai.screen_click(LEFT + x + 8, TOP + y + 8)
    if shift:
        subprocess.run(["xdotool", "keyup", "shift"], check=False)


def wear(rcon, names):
    """Chacun tenu en main, puis un clic droit."""
    for name in names:
        rcon(f"item replace entity Essai weapon.mainhand with waterline:{name}")
        time.sleep(.3)
        essai.click()
        rcon("item replace entity Essai weapon.mainhand with air")


def turn(rcon, x, z, name):
    """De face, de trois quarts, de dos. La caméra suit la tête, le corps garde 45 degrés de retard sur elle."""
    key("F1", .5)
    for view, sides in (("dos", ((0, ""), (45, "-gauche"), (-45, "-droite"))),
                        ("face", ((0, ""), (45, "-gauche"), (-45, "-droite")))):
        key("F5", .3)
        for yaw, side in sides:
            rcon(f"tp Essai {x} 70 {z} 0 8")
            held("w", .25)
            rcon(f"tp Essai {x} 70 {z} {yaw} 8")
            time.sleep(1)
            essai.picture(f"{name}-{view}{side}")
    key("F5", .3)
    key("F1", .5)


def trial(rcon):
    short = os.environ.get("COURT")
    x, z = essai_mer.SEA[0] + 80.5, essai_mer.SEA[1] + .5
    bx, bz = int(x), int(z)
    rcon("gamemode creative Essai")
    rcon("weather clear")
    rcon(f"tp Essai {x} 75 {z} 0 0")
    time.sleep(8)
    rcon(f"fill {bx - 9} 69 {bz - 9} {bx + 9} 69 {bz + 9} minecraft:spruce_planks")
    rcon(f"tp Essai {x} 70 {z} 0 0")
    essai_pieces.widen()
    rcon("gamemode survival Essai")
    rcon("effect give Essai minecraft:resistance infinite 4 true")

    # L'onglet : chaque objet va à sa place par un clic avec Maj, et pas ailleurs.
    rcon("clear Essai")
    for name in FIRST:
        rcon(f"give Essai waterline:{name}")
    essai.sailor(rcon, "parure")
    time.sleep(2)
    essai.picture("parure-1-vide")
    for n in range(len(FIRST)):
        spot(144 + 18 * n, 166, shift=True)
    time.sleep(1)
    essai.picture("parure-2-pleine")
    saved = worn(rcon)
    for name in FIRST:
        check(f"{name} est porté", f"waterline:{name}" in saved)
    spot(*PLACES["visage"])
    spot(*PLACES["jambe"])
    check("un cache-œil ne va pas à la jambe", "jambe_de_bois" in worn(rcon) and "cache_oeil" not in worn(rcon))
    spot(*PLACES["visage"])
    check("il revient à sa place", "cache_oeil" in worn(rcon))
    # D'un onglet à l'autre, puis retour : rien ne se perd.
    essai.screen_click(LEFT + 215, TOP + 10)
    time.sleep(1.5)
    essai.picture("parure-3-autre-onglet")
    key("Escape")
    check("rien ne s'est perdu entre les onglets", all(name in worn(rcon) for name in FIRST))

    turn(rcon, x, z, "porte-1")
    wear(rcon, SECOND[:2] + SECOND[6:])
    check("un clic droit échange", all(name in worn(rcon) for name in SECOND) and "foulard" not in worn(rcon), worn(rcon))
    turn(rcon, x, z, "porte-2")
    for slot, piece in (("head", "helmet"), ("chest", "chestplate"), ("legs", "leggings"), ("feet", "boots")):
        rcon(f"item replace entity Essai armor.{slot} with minecraft:iron_{piece}")
    turn(rcon, x, z, "porte-3-armure")
    for slot in ("head", "chest", "legs", "feet"):
        rcon(f"item replace entity Essai armor.{slot} with air")
    wear(rcon, ("jambe_de_bois", "cache_oeil"))
    key("F1", .5)
    held("w", .8)
    key("F5", .3)
    subprocess.run(["xdotool", "keydown", "w"], check=False)
    time.sleep(.7)
    essai.picture("porte-4-marche")
    subprocess.run(["xdotool", "keyup", "w"], check=False)
    key("F5", .3)
    key("F5", .3)
    key("F1", .5)
    if short:
        return

    # Le rang : un objet se remet une fois, puis c'est au joueur d'y veiller.
    rcon(f"tp Essai {x} 70 {z} 0 0")
    rcon("clear Essai")
    check("pas avant le rang", "pas gagné" in essai.sailor(rcon, "rang prendre tricorne"))
    rcon("naval experience Essai 3300")
    time.sleep(6)
    check("le rang remet un objet", "sac" in essai.sailor(rcon, "rang prendre epaulette")
          and essai.held(rcon, "waterline:epaulette") == 1)
    check("il porte le nom de qui l'a gagné", "Saison 1 · Essai" in rcon("data get entity Essai Inventory"))
    rcon("clear Essai")
    check("perdu, il ne se redonne pas", "Déjà remis" in essai.sailor(rcon, "rang prendre epaulette")
          and essai.held(rcon, "waterline:epaulette") == 0)
    time.sleep(1)
    essai.sailor(rcon, "rang")
    time.sleep(2)
    essai.picture("rang-objet")
    for row, name in ((1, "anneau"), (5, "lanterne"), (7, "pistolets"), (10, "tricorne")):
        top = (360 - (28 + 173 + 6 + 20)) // 2
        subprocess.run(["xdotool", "mousemove", str((LEFT + 100) * 2), str((top + 100) * 2)], check=False)
        for button in ("4",) * 8 + ("5",) * max(0, row - 9):
            subprocess.run(["xdotool", "click", button], check=False)
        time.sleep(.5)
        essai.screen_click(LEFT + 100, top + 28 + 46 + 11 * (row - max(0, row - 9)) + 5)
        time.sleep(.7)
        essai.picture(f"rang-objet-{name}")
    key("Escape")

    # Mourir : tout tombe avec le sac, une seule fois, sauf si le monde garde les sacs.
    wear(rcon, ("foulard", "crochet"))
    rcon("gamerule keepInventory true")
    rcon("effect clear Essai")
    rcon("kill Essai")
    time.sleep(2)
    respawn(rcon)
    check("gardés quand le monde garde les sacs", "foulard" in worn(rcon) and "crochet" in worn(rcon), worn(rcon))
    rcon("gamerule keepInventory false")
    rcon(f"tp Essai {x} 70 {z} 0 0")
    time.sleep(4)
    before = worn(rcon).count("waterline:")
    essai.sailor(rcon, "parure")
    time.sleep(1)
    rcon("kill Essai")
    time.sleep(1.5)
    fallen = sum("1" in rcon(f"execute if entity @e[type=item,nbt={{Item:{{id:\"waterline:{name}\"}}}}]") for name in ALL)
    check("à la mort, chacun tombe une fois", before > 3 and fallen == before, f"{before} portés, {fallen} au sol")
    respawn(rcon)
    check("et on n'en porte plus", "waterline:" not in worn(rcon), worn(rcon))
    time.sleep(1)
    essai.picture("apres-la-mort")


def respawn(rcon):
    """Le bouton « Réapparaître »."""
    time.sleep(2)
    essai.picture("mort")
    essai.screen_click(320, 360 // 4 + 82)
    time.sleep(4)
