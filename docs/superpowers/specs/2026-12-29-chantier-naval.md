# Le chantier naval

**Date** : 2026-12-29 · **Version** : 0.36.0
**But** : acheter le plan d'un navire après l'avoir vu en 3D, puis le faire construire, sans miner ni poser un bloc.

## Le manque

Pour avoir un navire, il fallait le bâtir soi-même ou le prendre aux pirates. Un nouveau venu n'avait qu'un canot.

## Ce qui existait déjà

| Projet | Licence | Ce qu'on en fait |
|---|---|---|
| [Valkyrien Pirates](https://modrinth.com/mod/valkyrien-pirates) | MIT | Ses coques servent de base aux quatre navires, avec nos voiles, notre barre et nos canons |
| [Simple Schematics](https://github.com/WillTDA/SimpleSchematics), Forgematica, Litematica | diverses | Des plans fantômes à remplir à la main. Aucun ne vend ni ne met à l'eau |

Lu sur leurs fiches, rien essayé en jeu. La maquette 3D de l'écran est celle des livrées (`ShipModel`).

## Règles

- **Le plan s'achète une fois**, pour toujours, même si la bourse ou le navire se perd. Il est à un joueur, pas à son
  équipage.
- **Chaque construction se paie**, canons compris. Jamais moins cher que ces canons au comptoir : sinon on achèterait des
  navires pour les démonter.
- **On ne paie que si le navire est à l'eau.** Sans place libre, sans plan ou sans doublons, rien ne bouge.
- **Un navire neuf à la fois** : le précédent doit avoir quitté le port, pour ne pas boucher le quai.
- Le navire mouille à la place libre la plus proche du tableau, étrave au large si possible. La baie de Port-Braise est
  petite : un grand navire mouille à une centaine de blocs. Le port le garde jusqu'à ce qu'on lève l'ancre, même là.
- Rien n'est écrasé : ni ponton, ni navire, ni nageur.
- L'île de départ n'a pas de chantier : les navires n'y accostent pas.
- Tout se paie en doublons gagnés en jeu.

| Plan | Taille | Canons | Plan | Construction |
|---|---|---|---|---|
| Pinasse | 21 blocs | 0 | 30 | 20 |
| Cotre | 50 blocs | 6 | 150 | 300 |
| Brick | 45 blocs | 0 | 250 | 150 |
| Trois-mâts | 47 blocs | 20 | 800 | 1000 |

Le vaisseau pirate n'est pas à vendre : il se prend à l'abordage.

## Technique

- `Blueprint` (cœur) porte noms, prix, tirant d'eau et gouvernail ; `Slipway` range les places autour du tableau.
- `Shipwright.launch`, déjà utilisé pour les pirates et les marchands, met à l'eau.
- Les blocs du plan ne passent pas par le réseau : le client les lit dans le mod.
- Plans : `scripts/batir_navires.py` écrit `structures/chantier/`. Essai : `essai_monde.py --joueur --chantier`. Réglages : `waterline-chantier.toml`.

Pas couvert : vendre le plan de son propre navire à d'autres joueurs, choisir sa place à quai, chasser un navire neuf que son maître ne vient jamais chercher.
