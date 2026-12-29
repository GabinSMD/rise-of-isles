# L'île de départ

**Date** : 2026-12-29
**But** : reprendre l'île de départ d'un ancien monde, la poser au centre de la carte et l'habiller des blocs récents.

L'ancien monde n'est pas encore retrouvé. Ceci prépare tout ce qui ne dépend pas de lui.

## Ce qu'on obtient

- **Un outil d'import** (`scripts/importer_ile.py`). `regarder` dit ce que contient un vieux monde : ses mods, ses
  constructions, ses personnages. `importer` en découpe un rectangle et l'écrit en structures 1.20.1.
- **Une île posée en pleine mer**, au plus près du milieu entre Port-Braise et Fort-Galet. Dans un monde neuf, elle naît
  avec lui. Dans un monde ouvert, un opérateur la demande : `/naval depart batir confirmer`.
- **Une île à personne** : on n'y casse et n'y pose rien, le canon n'y mord pas, et elle ne se prend pas.
- **Sans fichiers d'île dans le jar, rien ne change.**

## Les choix qui comptent

- **Minecraft convertit lui-même ses blocs.** Son serveur 1.20.1 ouvre une copie du vieux monde et la remet à jour :
  portes, clôtures et escaliers retrouvent leur sens. Amulet (éditeur libre) a été regardé : il lui faut un monde
  d'arrivée tout prêt, et sa documentation ne dit rien des blocs de mods.
- **Les blocs de vieux mods passent par une table**, écrite à la main. Ce qu'elle ignore est laissé vide et compté. La
  même table rajeunit : une torche devient une lanterne.
- **Rien ne sort du vieux monde sans être voulu** : ni coffres pleins, ni bêtes, ni personnages. Les panneaux gardent
  leur texte.
- **Les hauteurs de mer s'alignent** : l'outil devine celle du vieux monde.
- **Le générateur ne change pas.** L'île est une construction, pas une île d'`Archipelago` : les autres ne bougent pas,
  et le monde ouvert reste bon. Elle peut faire 500 blocs de large (vérifié sur 28 graines), sans barrer un chenal.
- **Les navires sans joueur la contournent** une fois qu'elle est bâtie.

## Ce qui attend l'ancien monde

- Le découpage, la table de ses mods, et les blocs récents à y mettre.
- L'arrivée des nouveaux joueurs : elle reste sur le ponton de Port-Braise, où commence le guide.
- Son nom et son dessin sur la carte.
- Qui a bâti l'île, et le droit de la publier ici.

## Essais

`scripts/essai_import.py server.jar` fabrique un petit monde 1.7.10, l'importe et vérifie chaque sorte de bloc.
`scripts/essai_depart.py` pose une île importée sur un vrai serveur, dans un monde neuf ou déjà ouvert.
