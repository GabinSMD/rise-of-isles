# La rade et la barque

**Date** : 2026-12-29 · **Version** : 0.27.0
**But** : les navires mouillent en pleine mer, et l'on gagne l'île de départ à la rame. L'île reste un lieu neutre, où tout le monde passe.

## Ce qui existait déjà

| Projet | Licence | Ce qu'on en a fait |
|---|---|---|
| [Aleki's Nifty Ships](https://gitlab.com/alekiponi1/alekiships) | MIT | A une barque à rames, mais avec ses propres navires et des bateaux faits de plusieurs entités. Pas installé. Idée reprise : la disposition des places |
| Seamless Rowing | Tous droits réservés | Code non réutilisable |
| Le canot de Minecraft | | Repris : touches, flottaison et réseau. La barque en hérite |

Lu dans leur code ou sur leurs fiches, rien essayé en jeu. Le modèle et la texture sont à nous : `scripts/modeler_barque.py`.

## Les eaux de l'île

Mesurées depuis la vraie terre, baies comprises, et relevées quand l'île se bâtit.

| Zone | Largeur | Règle |
|---|---|---|
| Hauts-fonds | 24 blocs | Les navires n'y restent pas : un courant les ramène au large, par l'entrée d'une baie si besoin. Les barques passent |
| Rade | 90 blocs de plus | On y jette l'ancre. Ni canon, ni événement de mer |

Un navire à l'ancre dans la rade est protégé comme à quai : il ne bouge pas, on ne le casse pas, et seul son équipage s'en sert.
Touché depuis moins de trente secondes, on ne peut pas y jeter l'ancre : la rade ne sert pas à fuir un combat.

## La barque

- Accroupi, un clic sur l'ancre, mains vides : elle est à l'eau, et l'on est aux rames.
- Cinq places. À deux, elle va plus vite.
- Une seule par navire. En demander une autre rappelle la première.
- Vide le long du bord, elle est hissée au bout de trois secondes. Rien à ranger, rien à fabriquer.
- Réservée à l'équipage et à qui monte avec lui. Elle ne coule pas dans la rade.

## Le passeur

Un par ponton de l'île, et un à Port-Braise. Il prête une barque, ou mène de l'autre côté quand on n'a pas de navire.
Il refuse les caisses, les lettres, et qui vient de se battre : le commerce reste une affaire de navires.

**Une barque attend toujours à chaque ponton** (0.61.0), sous le nom « Barque libre ». On monte dedans d'un clic, sans rien
demander à personne ; une autre la remplace. Elle ne s'efface pas tant que personne n'y est monté, et revient au ponton
si elle dérive. Pour la trouver : `/barque` montre une flèche pendant cinq minutes, les habitants savent répondre « Où
prendre une barque ? », et l'étape du canot, sur l'île, mène au ponton. Une quête qui se fait par l'eau aussi.

L'index de l'île peut donner ses pontons : `"pontons": [[dx, y, dz, "east"], …]`, depuis le coin nord-ouest, tournés vers le large.
Sinon, un opérateur les place avec `/naval passeur poser`.

## Réglages

`serverconfig/waterline-mouillage.toml`, dans le dossier du monde, serveur arrêté.

| Clé | Défaut |
|---|---|
| `rade.hautsFonds`, `rade.largeur` | 24, 90 blocs |
| `barques.places` | 5 |
| `barques.secondesDuPret` | 90 |
| `passeur.traverse` | `true` |

## Essai

`scripts/essai_barque.py`, sur un vrai serveur et un vrai client, avec une île inventée.
