"""Le rang de saison : gagner, monter, hisser un pavillon, porter un singe, changer de saison.
Voir essai_serveur.py --rang."""
import re, subprocess, time

import essai_serveur as essai
from essai_serveur import HOME, check

# Les lignes de l'écran, dans l'ordre.
ROWS = ("pavillon", "anneau", "singe", "singe-en-cage", "galonne", "sang", "lanterne", "flibustier", "pistolets", "manteau", "nuit",
        "tricorne", "legende", "or", "fantome", "epaulette", "roi")
SEEN = 11           # au-delà, la molette


def log():
    return (HOME / "console.log").read_text(errors="replace")


def key(name, wait=1.):
    subprocess.run(["xdotool", "key", name], check=False)
    time.sleep(wait)


def screen(rcon, name):
    essai.sailor(rcon, "rang")
    time.sleep(2)
    essai.picture(name)


def rung(row):
    """Clique un échelon, après avoir fait défiler la liste jusqu'à lui."""
    subprocess.run(["xdotool", "mousemove", "310", "240"], check=False)
    for button in ("4",) * len(ROWS) + ("5",) * max(0, row - SEEN + 1):
        subprocess.run(["xdotool", "click", button], check=False)
    time.sleep(.5)
    essai.screen_click(155, 85 + 11 * min(row, SEEN - 1))


def flags(rcon):
    return essai.held(rcon, "waterline:great_flag")


def trial(rcon):
    rcon("time set noon")
    rcon("weather clear")
    rcon("fill -12 119 -12 12 119 12 minecraft:smooth_stone")
    rcon("tp Essai 0.5 120 0.5 0 0")
    screen(rcon, "rang-1-mousse")
    key("Escape")
    check("rien n'est donné d'avance", "pas gagné" in essai.sailor(rcon, "rang prendre pavillon"))
    check("ni un nom inventé", "Aucune pièce" in essai.sailor(rcon, "rang prendre tresor"))

    # Un vrai gain, par un vrai geste : prendre une île libre.
    rcon("fill 34 119 -6 46 119 12 minecraft:smooth_stone")
    rcon("execute positioned 40 120 6 run naval ile essai Île d'essai")
    essai.sailor(rcon, "equipage fonder Les Embruns")
    rcon("tp Essai 40.5 120 3.5 0 0")
    time.sleep(1)
    essai.sailor(rcon, "ile hisser")
    time.sleep(2)
    essai.picture("rang-2-gain")
    check("une île prise rapporte", "Essai gagne 30 (Île prise), 30 en saison 1" in log())
    check("un Mousse n'affiche pas son rang", "mousse" not in rcon("tp Essai 0.5 120 0.5 0 0"))

    check("un opérateur en donne", "Matelot" in rcon("naval experience Essai 70"))
    check("le rang suit le nom", "Essai, matelot" in rcon("tp Essai 0.5 120 0.5 0 0"))
    time.sleep(1)
    essai.picture("rang-3-matelot")
    essai.sailor(rcon, "rang prendre pavillon")
    check("le pavillon est là", flags(rcon) == 1, flags(rcon))
    check("une seule fois sur soi", "déjà" in essai.sailor(rcon, "rang prendre pavillon"))
    check("le singe attend son rang", "pas gagné" in essai.sailor(rcon, "rang porter singe"))

    rcon("naval experience Essai 3200")
    check("une Légende est annoncée à tous", "Essai est une Légende de la saison 1" in log())
    # Le singe en cage : remis une seule fois, et la cage s'ouvre sur un vrai familier.
    cage = lambda: essai.held(rcon, "waterline:cage_singe")
    essai.sailor(rcon, "rang prendre singe-en-cage")
    check("le singe en cage est remis", cage() == 1, cage())
    check("une seule fois par saison", "Déjà remis" in essai.sailor(rcon, "rang prendre singe-en-cage") and cage() == 1)
    given = essai.sailor(rcon, "data get entity Essai Inventory")
    check("la cage porte le nom de qui l'a gagnée", "Saison 1 · Essai" in given, given[:300])
    rcon("gamemode survival Essai")  # en créatif, un objet employé reste en main
    key("2", .5)
    rcon("tp Essai 0.5 120 0.5 0 -20")
    time.sleep(1)
    essai.click()
    time.sleep(1)
    check("la cage s'ouvre sur un vrai singe", "passed" in rcon("execute if entity @e[type=waterline:familiar]")
          and cage() == 0 and essai.held(rcon, "waterline:cage_vide") == 1)
    essai.sailor(rcon, "familier renvoyer")
    rcon("clear Essai waterline:cage_vide")
    rcon("clear Essai waterline:sifflet")
    rcon("gamemode creative Essai")
    key("1", .5)
    for flag in ("pavillon-galonne", "pavillon-legende"):
        essai.sailor(rcon, f"rang prendre {flag}")
    check("trois pavillons sur soi", flags(rcon) == 3, flags(rcon))
    check("pas celui du roi", "pas gagné" in essai.sailor(rcon, "rang prendre pavillon-roi"))
    screen(rcon, "rang-4-legende")
    # Chaque échelon, montré en grand : la fenêtre fait 427 sur 240 à cette échelle.
    for row, name in enumerate(ROWS):
        rung(row)
        time.sleep(.5)
        essai.picture(f"rang-5-{row}-{name}")
    rung(ROWS.index("flibustier"))
    essai.screen_click(323, 223)
    time.sleep(2)
    essai.picture("rang-6-porte")
    key("Escape")
    rcon("gamemode survival Essai")  # les onglets ne sont pas sur l'inventaire du mode créatif
    key("e", 2)
    essai.picture("rang-7-inventaire")
    key("Escape")
    rcon("gamemode creative Essai")
    key("Escape", 2)
    essai.picture("rang-7-pause")
    key("Escape")

    # De dos, puis de face : la tenue se voit, et les pavillons flottent.
    legend = essai.sailor(rcon, "data get entity Essai Inventory")
    check("il porte le nom de qui l'a gagné", "saison 1 · Essai" in legend, legend[:200])
    # Le joueur les pose lui-même : c'est le pavillon tenu qui se transmet au bloc.
    for n in range(3):
        x = -4 + 2 * n
        key(str(n + 1), .5)
        rcon(f"tp Essai {x + .5} 120 5.5 0 40")
        time.sleep(1)
        essai.click()
        time.sleep(1)
    placed = [x for x in range(-6, 7) for z in range(4, 10) for y in (120, 121)
              if "great_flag" in rcon.quiet(f"data get block {x} {y} {z}")]
    check("les pavillons se posent", len(placed) >= 3, placed)
    rcon("tp Essai -0.5 120.5 2.5 0 5")
    time.sleep(2)
    essai.picture("rang-8-pavillons")
    key("F5", 2)
    essai.picture("rang-9-de-dos")
    key("F5", 2)
    essai.picture("rang-10-de-face")
    key("F5")

    # La saison finit : le roi a son pavillon, chacun garde ses pièces et repart Mousse.
    rcon("naval couronner")
    time.sleep(3)
    check("le rang repart de zéro", "légende" not in rcon("tp Essai 0.5 120 0.5 0 0"))
    had = flags(rcon)
    essai.sailor(rcon, "rang prendre pavillon-roi")
    check("le roi a son pavillon", flags(rcon) == had + 1)
    check("les pièces d'avant restent", "déjà" in essai.sailor(rcon, "rang prendre pavillon-legende 1")
          or flags(rcon) >= 2)
    check("rien de la saison neuve", "pas gagné" in essai.sailor(rcon, "rang prendre pavillon 2"))
    screen(rcon, "rang-11-saison-2")
    key("Escape")
    time.sleep(12)  # un rapport doit partir pendant que la saison 2 est ouverte
    rcon("naval decouronner")
    check("découronné, le roi perd son pavillon", "pas gagné" in essai.sailor(rcon, "rang prendre pavillon-roi 1"))
    check("et la Légende revient", "légende" in rcon("tp Essai 0.5 120 0.5 0 0"))

    # Ce que le site et Discord en savent, au prochain rapport.
    time.sleep(12)
    cards = [c["rang"] for c in essai.Harbour.told("capitaines") if c["nom"] == "Essai"]
    check("sa fiche porte son rang", cards[-1]["titre"] == "Légende" and cards[-1]["saison"] == 1
          and cards[-1]["suivant"] is None, cards[-1])
    check("la saison finie y était rangée", any(c["saison"] == 2 and c["titre"] == "Mousse" and c["passees"]
          == [{"saison": 1, "titre": "Légende", "roi": True}] for c in cards), cards)
    check("sa Légende est racontée une fois",
          [e["genre"] for e in essai.Harbour.told("evenements")].count("legende") == 1)
    check("aucun motif inconnu", not re.search(r"wl_\w+.*(missing|unknown)", log(), re.I))
