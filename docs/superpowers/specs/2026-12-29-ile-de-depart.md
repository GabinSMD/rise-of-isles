# L'île de départ

**Date** : 2026-12-29 · **Version** : 0.26.0
**But** : reprendre l'île de départ d'un ancien monde, en faire le lieu où l'on naît et où tout le monde passe.

L'île appartient à ses auteurs et n'est pas publiée. Ce dépôt ne contient que l'outil et le code qui l'accueille.

## Ce qu'on obtient

- **Un outil d'import** (`scripts/importer_ile.py`). `regarder` dit ce que contient un vieux monde : ses mods, ses
  constructions, ses personnages. `importer` en découpe un rectangle et l'écrit en structures 1.20.1.
- **Une île posée en pleine mer**, au plus près du milieu entre Port-Braise et Fort-Galet. Dans un monde neuf, elle naît
  avec lui. Dans un monde ouvert, un opérateur la demande : `/naval depart batir confirmer`.
- **Une île à personne** : on n'y casse et n'y pose rien, le canon et le feu n'y mordent pas, et elle ne se prend pas.
- **Le lieu où l'on naît**, et où l'on revient sans lit. Quelqu'un y accueille le nouveau venu et mène au tableau.
- **Un relais** : son tableau donne des contrats, son comptoir équipe et montre les cours. On livre et on commerce
  dans les vrais ports, sinon la traversée ne servirait à rien. Son courrier part pour Port-Braise.
- **La stèle des rois**, à côté du tableau, comme dans les ports.
- **Ses habitants**, qui flânent autour de leur place (0.64.0). Ils ne pensent pas comme des villageois : quelques pas,
  une pause, un regard au passant. Sans joueur à moins de 44 blocs, ils dorment debout et ne coûtent rien.
  `rayon`, dans l'index, règle jusqu'où chacun s'éloigne : 7 blocs d'ordinaire, 2 pour qui tient un étal ou accueille.
  On s'arrête de marcher quand un joueur s'approche ou parle.
- **Sans paquet de données dans le monde, rien ne change** : on naît sur le ponton de Port-Braise.

## Le paquet de données

L'outil l'écrit, celui qui tient le serveur le pose dans `world/datapacks/`. Jamais dans le jar, ni ici : l'outil refuse
d'écrire dans ce dépôt. Il contient les blocs en carreaux et un index, `ile.json`, qui dit aussi où l'on naît
(`naissance`), où est le tableau (`tableau`), qui habite là (`gens`) et où accoster (`pontons`).

## Les choix qui comptent

- **Minecraft convertit lui-même ses blocs.** Son serveur 1.20.1 ouvre une copie du vieux monde et la remet à jour :
  portes, clôtures et escaliers retrouvent leur sens. Amulet (éditeur libre) a été regardé : il lui faut un monde
  d'arrivée tout prêt, et sa documentation ne dit rien des blocs de mods.
- **Les blocs de vieux mods passent par une table**, écrite à la main. Ce qu'elle ignore est laissé vide et compté. La
  même table rajeunit : une torche devient une lanterne. Le plan pose aussi des blocs à une place précise.
- **Un contour détache l'île** quand le vieux monde continuait : au-delà, la terre descend en plage.
- **Un talus descend jusqu'à nos fonds**, bien plus bas que ceux d'un vieux monde : sinon l'île finirait en mur noyé.
- **Rien ne sort du vieux monde sans être voulu** : ni coffres pleins, ni bêtes. Les personnages se disent dans le plan. Les panneaux gardent
  leur texte.
- **Les hauteurs de mer s'alignent** : l'outil devine celle du vieux monde.
- **Le générateur ne change pas.** L'île est une construction, pas une île d'`Archipelago` : les autres ne bougent pas,
  et le monde ouvert reste bon. Elle peut faire 500 blocs de large (vérifié sur 28 graines), sans barrer un chenal.
- **Les navires sans joueur la contournent** une fois qu'elle est bâtie.

## Au centre exact

Dans ce monde, Port-Braise tient les coordonnées 0, 0 et l'île se pose à côté. Pour un monde neuf, on peut décaler toute
la carte d'un même pas : l'île tombe en 0, 0, un port de chaque côté. Les nombres du générateur ne changent pas, mais un
monde ouvert ne peut pas le faire. À décider avant de créer le monde de l'ouverture.

## Ce qui reste

- Son dessin sur la carte : elle n'y est qu'un nom.
- Les quêtes de l'ancien monde, une fois relues avec leurs auteurs.

## Essais

`scripts/essai_import.py server.jar` fabrique un petit monde 1.7.10, l'importe et vérifie chaque sorte de bloc.
`scripts/essai_depart.py` pose une île importée sur un vrai serveur, dans un monde neuf ou déjà ouvert ; avec
`--joueur`, un vrai client y naît, y meurt, y prend un courrier et essaie d'y casser un bloc.
