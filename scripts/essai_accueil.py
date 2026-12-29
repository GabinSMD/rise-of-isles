"""Un nouveau venu : les règles à l'écran, les gens du port, et la première paie. Voir essai_monde.py --accueil."""
import re, subprocess, time

import essai_serveur as essai
from essai_serveur import HOME, check


def log():
    return (HOME / "console.log").read_text(errors="replace")


def key(name, wait=1.):
    subprocess.run(["xdotool", "key", name], check=False)
    time.sleep(wait)


def state(rcon, field):
    """Ce que la sauvegarde du monde sait du joueur."""
    import gzip
    rcon.quiet("save-all flush")
    time.sleep(1)
    raw = gzip.decompress((HOME / "world/data/waterline_accueil.dat").read_bytes())
    at = raw.find(field.encode())
    return raw[at + len(field):at + len(field) + 8]


def done(rcon, field):
    return state(rcon, field)[:1] == b"\x01"


def place(rcon, port):
    found = re.search(port + r" fondé en (-?\d+), (-?\d+), (-?\d+)", log())
    return [int(v) for v in found.groups()]


def beside(rcon, x, y, z):
    """La face du tableau : celle où l'on tient debout, à deux pas."""
    for dx, dz in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        if all("passed" in rcon.quiet(f"execute if block {x + n * dx} {y + up} {z + n * dz} minecraft:air")
               for n in (1, 2) for up in (0, 1)):
            return dx, dz
    return 0, 1


def at_board(rcon, port):
    x, y, z = place(rcon, port)
    dx, dz = beside(rcon, x, y, z)
    rcon.quiet(f"tp Essai {x + .5 + 1.8 * dx} {y} {z + .5 + 1.8 * dz}")
    time.sleep(8)  # le temps que le port arrive, si l'on vient de loin
    rcon.quiet(f"execute anchored eyes run tp Essai {x + .5 + 1.8 * dx} {y} {z + .5 + 1.8 * dz} "
               f"facing {x + .5} {y + .6} {z + .5}")
    time.sleep(1)
    essai.click()
    time.sleep(1)


def trial(rcon):
    rcon("gamemode survival Essai")
    essai.picture("accueil-1-regles")
    check("rien n'est accepté d'avance", "acceptées par Essai" not in log())
    key("Escape")
    time.sleep(1)
    essai.picture("accueil-2-echap")
    # Le chat ne s'ouvre pas non plus : l'écran est toujours là.
    before = log().count("<Essai>")
    key("t")
    subprocess.run(["xdotool", "type", "bonjour"], check=False)
    key("Return", 2)
    check("on ne passe pas à côté des règles", log().count("<Essai>") == before)

    for _ in range(3):  # Quitter, seul, guidé : le bouton descend quand les règles s'allongent
        key("Tab", .5)
    key("Return", 3)
    check("le dernier bouton les accepte", "acceptées par Essai" in log())
    essai.picture("accueil-3-allez-voir")
    check("le guide attend qu'on parle à quelqu'un", not done(rcon, "talked"))

    # Aliénor, là où elle se trouve vraiment.
    host = '@e[type=waterline:townsman,name="Aliénor, capitainerie",limit=1]'
    for _ in range(5):  # elle se promène : on la rejoint, comme le ferait un joueur
        rcon(f"execute as Essai at {host} run tp Essai ^ ^ ^1.6")
        time.sleep(1)
        rcon(f"execute as Essai at Essai anchored eyes facing entity {host} eyes run tp Essai ~ ~ ~ ~ ~")
        time.sleep(.3)
        essai.click()
        time.sleep(1)
        if done(rcon, "talked"):
            break
        key("Escape")  # quelqu'un d'autre passait devant elle
    essai.picture("accueil-4-alienor")
    key("Escape")
    check("Aliénor lui répond et le guide avance", done(rcon, "talked"))

    at_board(rcon, "Port-Braise")
    essai.picture("accueil-5-tableau")
    essai.screen_click(112, 171)
    time.sleep(2)
    check("le courrier est pris au tableau", essai.held(rcon, "waterline:letter") == 3,
          essai.held(rcon, "waterline:letter"))
    key("Escape", 2)
    essai.picture("accueil-6-canot")
    check("pas encore de canot", not done(rcon, "afloat"))
    essai.sailor(rcon, "comptoir prendre canot")
    time.sleep(2)
    check("le canot fait avancer le guide", done(rcon, "afloat"))
    essai.picture("accueil-7-carte")
    key("n", 4)
    essai.picture("accueil-8-carte-ouverte")
    key("n", 2)
    check("la carte aussi", done(rcon, "chart"))
    essai.picture("accueil-9-en-route")

    essai.sailor(rcon, "contrat abandonner")
    time.sleep(2)
    essai.picture("accueil-10-abandon")
    essai.sailor(rcon, "contrat accepter courrier")
    essai.sailor(rcon, "guide ranger")
    time.sleep(2)
    essai.picture("accueil-11-range")
    essai.sailor(rcon, "guide reprendre")

    at_board(rcon, "Fort-Galet")
    essai.picture("accueil-12-fort-galet")
    key("Escape")
    check("rien d'offert avant la livraison", essai.held(rcon, "waterline:doubloon") == 0)
    essai.sailor(rcon, "contrat livrer")
    time.sleep(3)
    essai.picture("accueil-13-paye")
    check("la première paie clôt le guide", "premiers pas terminés par Essai" in log())
    purse = essai.held(rcon, "waterline:doubloon")
    time.sleep(3)
    check("la prime ne tombe qu'une fois", essai.held(rcon, "waterline:doubloon") == purse
          and log().count("premiers pas terminés") == 1, purse)
    essai.sailor(rcon, "guide")
    time.sleep(2)
    essai.picture("accueil-14-relire")
    key("Escape")

