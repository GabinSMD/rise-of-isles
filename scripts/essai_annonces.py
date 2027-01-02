"""Ce que le jeu écrit par-dessus le monde, sur nos cartes : ligne du bas, grands titres, vie des monstres, discussion.
Voir essai_serveur.py --annonces. Les captures sont à regarder : le journal ne dit pas si c'est lisible."""
import time

import essai_serveur as essai
from essai_serveur import HOME, check

LONG = "Trop peu d'eau : le courant vous ramène au large. Jetez l'ancre et finissez en barque."
COLOURS = ("white", "gray", "dark_gray", "gold", "yellow", "red", "green", "aqua", "dark_aqua", "blue", "light_purple")


def title(rcon, words, below, colour="gold"):
    rcon("title Essai times 5 80 10")
    rcon(f'title Essai subtitle {{"text":"{below}","color":"gray"}}')
    rcon(f'title Essai title {{"text":"{words}","color":"{colour}"}}')
    time.sleep(1.5)


def trial(rcon):
    rcon("fill -12 119 -12 12 119 12 minecraft:smooth_stone")
    rcon("tp Essai 0.5 120 0.5 0 0")
    rcon("gamemode survival Essai")
    rcon("give Essai minecraft:bread 3")
    time.sleep(4)

    rcon('title Essai actionbar "Ancre levée."')
    time.sleep(.8)
    essai.picture("annonces-1-courte")
    rcon("give Essai minecraft:iron_chestplate")
    rcon("item replace entity Essai armor.chest with minecraft:iron_chestplate")
    rcon(f'title Essai actionbar "{LONG}"')
    time.sleep(.8)
    essai.picture("annonces-2-longue")

    title(rcon, "La rade", "Eaux neutres : jetez l'ancre ici")
    essai.picture("annonces-3-titre")
    title(rcon, "Les Compagnons de la Brume", "Roi des mers, saison 2")
    essai.picture("annonces-4-titre-long")
    title(rcon, "Avertissement", "Insultes répétées envers un autre équipage, malgré un premier rappel de l'équipe", "red")
    essai.picture("annonces-5-avertissement")
    rcon("title Essai clear")

    for number, (name, colour, value) in enumerate((("Le Kraken", "red", 70), ("Le Serpent de mer", "green", 35))):
        rcon(f'bossbar add essai:{number} "{name}"')
        rcon(f"bossbar set essai:{number} color {colour}")
        rcon(f"bossbar set essai:{number} value {value}")
        rcon(f"bossbar set essai:{number} players Essai")
    for colour in COLOURS:
        rcon(f'tellraw Essai {{"text":"{colour} : le kraken lâche prise, et redescend.","color":"{colour}"}}')
    time.sleep(1.5)
    essai.picture("annonces-6-monstres-et-discussion")
    for number in range(2):
        rcon(f"bossbar remove essai:{number}")
    rcon("gamemode creative Essai")
    text = (HOME / "client-Essai.log").read_text(errors="replace")
    check("aucune erreur d'affichage", "Rendering overlay" not in text and "Reported exception" not in text)
