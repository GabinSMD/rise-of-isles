# Faune et flore des îles

Demande : peupler les îles d'animaux et de plantes à récolter, dans le style en cubes du kraken.

## Ce qui existe déjà, et qu'on ne refait pas

- Le jeu : perroquets, dauphins, tortues de mer. Ses dauphins ne suivent que les barques du jeu.
- Alex's Mobs (LGPL), dans notre pack : mouettes, toucans, singes capucins, gorilles, orques, cachalots.
- Farmer's Delight, dans notre pack : légumes sauvages. Supplementaries : lin sauvage.

Projets regardés et écartés. Tous droits réservés : Whaleborne, Hybrid Aquatic, Spawn, Critters and Companions. Licence
particulière : Naturalist, Pineapple Delight. Libres mais sans rapport ou pas pour Forge 1.20.1 : Tortoises (une tortue
qui porte des coffres), Tropics, Expanded Delight. Aucun n'a de baleine qui suive un navire Valkyrien Skies.

## Les bêtes de passage (`mc/nature/Passage`)

Toutes les dix secondes, autour de chaque joueur, le jeu complète le compte. Une bête de passage s'efface quand il n'y a
plus personne à 112 blocs, sauf si elle est apprivoisée, nommée, nourrie ou en laisse. Rien ne dépend de la création du
monde : une partie déjà commencée les reçoit aussi.

| Bête | Où | Combien |
|---|---|---|
| Mouettes (Alex's Mobs) | à moins de 110 blocs d'un tableau de port | 7 |
| Perroquets | idem | 4 |
| Singes capucins (Alex's Mobs) | en jungle, hors des ports | 4 |
| Tortue géante | jungle, savane et plage | 2 |
| Dauphins | un banc de 4 rejoint un navire en route | 25 % par minute |
| Baleine à bosse | suit un navire en route, au large | 8 % par minute, 4 minutes |

Sans Alex's Mobs, il n'y a ni mouette ni singe, et rien ne casse. L'île de départ est laissée tranquille.

**Tortue géante.** 40 points de vie. Frappée, ou si quelqu'un court près d'elle, elle rentre dans sa carapace et ne
prend plus qu'un cinquième des coups. Elle suit qui tient un ananas, une pastèque, un cactus ou une herbe marine, et
fait des petits. Les plus vieilles portent de la mousse.
Dans un monde neuf, elle compte aussi parmi les espèces qui peuvent être chez elles sur une île de jungle ou de savane
(`Herds`).

**Baleine.** Elle nage le long du bord, souffle, plonge, puis saute. Elle garde toujours 17 blocs entre elle et la coque,
ne blesse personne, ne casse rien, et s'en va si on la frappe ou si le fond remonte. Elle n'est pas sauvegardée.

## Les plantes (`core/nature/Harvest`, `mc/nature/WildPlantBlock`)

Mûre, une plante se cueille d'un clic droit et repousse seule. On peut la replanter ailleurs.

| Plante | Où | Manque à | Prix du lot de 8 |
|---|---|---|---|
| Ananas | jungles | Fort-Galet | 4 doublons |
| Piment | savanes, jungle claire | Fort-Galet | 5 |
| Indigo | marais, forêts claires et sombres, cerisaies | Fort-Galet | 6 |
| Tabac | prairies, savane, forêts | Port-Braise | 5 |
| Cochléaire | taïgas, côtes froides et rocheuses | Port-Braise | 4 |

L'autre port paie moitié moins. Un marchand donne au plus 30 doublons par jour de jeu à chacun : la cueillette aide à
démarrer, elle ne remplace pas la cargaison.

Elles poussent par les modificateurs de biome de Forge, donc sans toucher au générateur, et aussi dans les terres encore
jamais vues d'un monde déjà commencé.

**Trois plats.** Ragoût du boucanier (viande ou poisson, piment, pomme de terre). Salade du gabier (cochléaire, ananas) :
elle guérit poison, faim, faiblesse et nausée, comme la cochléaire soignait du scorbut. Punch des îles (ananas, sucre).

## Réglages et essai

`serverconfig/waterline-nature.toml`. Un compte à zéro coupe la bête.
`/naval escorte dauphins|baleine [joueur]` appelle une escorte autour d'un navire en route (niveau 2).
Images et données : `scripts/peindre_faune.py`, `scripts/semer_plantes.py`.
Essai : `MODS=<dossier d'Alex's Mobs et Citadel> python3 scripts/essai_monde.py <jar> <dossier> --joueur --faune`.
