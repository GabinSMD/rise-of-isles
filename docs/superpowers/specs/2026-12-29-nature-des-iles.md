# La nature des îles : arbres, relief et bêtes

**Date** : 2026-12-29
**Vient de** : « Et pour la faune et la flore ? Génération avec des arbres, relief custom ? » Les chiffres
ci-dessous sont des choix de Claude, réglables avant la première saison.

## Ce qu'on obtient

- **Des arbres à nous**, à la place de ceux de Minecraft : cocotier penché avec ses noix, fromager à
  contreforts, baobab, dragonnier, vieux chêne, saule aux rideaux de feuilles, pin parasol, cyprès, sapin
  géant, pin couché par le vent. Chacun a ses racines, ses branches et un feuillage en plusieurs masses, et pousse
  autrement à chaque fois : du jeune plant au géant, un sur quinze, qui dépasse la forêt. Palétuviers, bambous, cerisiers et
  champignons géants de Minecraft restent.
- **Chaque île a ses arbres préférés** : deux îles du même climat ne se ressemblent pas.
- **Des bosquets, puis des clairières** : on passe d'une futaie serrée, où une essence domine, à un pré semé de
  buissons. Au sol, des taches de terre, de mousse ou de gravier, des troncs abattus et des amas de rochers.
- **Un relief qui se voit de la mer** : montagnes et volcans jusqu'à 200 blocs au-dessus de l'eau, falaises en
  grands gradins, pains de sucre dans la jungle, plateaux et dunes au désert. Les massifs sont creusés par leurs
  torrents : crêtes, ravins, et une pente qui vient mourir dans la plaine.
- **La forêt monte à mi-pente**, puis viennent la neige, la roche mêlée et les éboulis. Les plaines, les atolls et les marais restent bas.
- **Des rivières au niveau de la mer** au fond des vallées des îles de 200 blocs de rayon et plus : on les remonte
  en barque.
- **Quelques très grandes îles**, de 780 à 1 050 blocs de rayon : 2,5 à 3 km² de terre, des sommets à 200 blocs
  et de larges fleuves. Il y en a une par carré de 8 400 blocs, la plus proche entre 3 000 et 6 500 blocs du premier port.
- **Des côtes découpées** : des criques où cacher un navire léger (six blocs d'eau au plus), des pitons
  dressés dans la mer, des corniches sur les pentes.
- **Des rochers** : blocs moussus, arches, cheminées de fée dans les terres rouges, orgues de basalte au
  pied des volcans.
- **Deux espèces de bêtes par île**, toujours les mêmes, en plus de celles de Minecraft : on sait où aller
  chercher des chevaux. Avec Alex's Mobs, certaines sont les siennes (gazelles, gorilles, phoques) ; sans
  lui, une bête de Minecraft la remplace.

## Les règles que toute graine respecte

- **Un monde déjà créé ne change pas d'un bloc.** La `nature` du monde est écrite dans sa sauvegarde à sa
  création. Absente, elle vaut 0 : relief et arbres d'avant.
- Les îles qui restent sont à la même place, avec le même nom et le même port, quelle que soit la nature.
- Une très grande île prend la place de ses voisines trop proches (une île sur six disparaît). Celles qui restent ne
  bougent pas, et les deux premiers ports ne sont jamais touchés. Autour d'elle, la prochaine côte est à sept minutes au plus.
- Ni crique ni piton près d'un port ou dans son chenal. Pas de piton autour des deux premiers ports : la place
  est à l'île de départ.
- Autour d'un mât, 26 blocs sans arbre, puis de plus en plus : c'est là qu'on bâtit. Le nombre de parcelles
  promis par `ArchipelagoTest` tient toujours.
- Aucune grotte ne vide une crique ni une rivière.
- Rien ne dépasse le plafond du monde : le massif le plus haut vise 240 blocs au-dessus de la mer, et un arbre s'arrête au plafond.
- Une feuille sait à quelle distance est son bois : un arbre abattu se déplume comme un autre.

## Les choix qui comptent

- **Les formes sont dans `core.world.grove`**, sans Minecraft : elles se testent en une seconde. `Grove` dit
  quoi pousse où, `Heights` dit où la terre se soulève, `Erosion` la creuse,
  `Crags` taille les côtes et les rivières, `Wilds` pose les blocs, `Herds` lâche les bêtes.
- **Rien que des blocs de Minecraft** : le bois de ces arbres se coupe, se scie et sert aux navires.
- **Regions Unexplored** (MIT) a donné les proportions du palmier, du fromager, du baobab et du dragonnier.
  Le mod entier ne convenait pas : ses biomes se glissent dans le monde normal, pas dans notre archipel.
  Terralith ne permet pas la reprise.
- **Biomes O' Plenty est un invité facultatif**, choisi par Gabin « sur certaines îles ». S'il est installé quand le
  monde est créé, sa `nature` vaut 2 et environ une île sur trois reçoit ses biomes : érables, lavande, jacarandas,
  séquoias, tropiques. Les autres îles, les deux premiers ports, les côtes et les grottes ne changent pas. Sans lui, la
  `nature` vaut 1. Le choix est écrit dans la sauvegarde : ajouter le mod plus tard ne change pas un monde, et on ne
  peut plus le retirer d'un monde créé avec lui.
- **Son code est « tous droits réservés »** : aucun de ses fichiers n'est dans ce dépôt ni hébergé par nous. Le pack
  pointe vers Modrinth. Essayé avec Biomes O' Plenty 19.0.0.96, GlitchCore 0.0.1.1 et TerraBlender 3.0.1.11.
- **Realistic Terrain Generation** est le niveau visé, demandé par Gabin. Son code est en GPL-3.0, le nôtre en
  LGPL : aucune ligne n'est reprise, seulement des principes (bosquets d'une même famille, sous-bois fourni, sol
  par taches, vallées creusées). Il n'existe pas pour Minecraft 1.20.1.

## Essayer

```bash
python3 scripts/essai_nature.py forge/build/libs/waterline-forge-0.43.0.jar
INVITES=dossier-des-trois-mods python3 scripts/essai_nature.py forge/build/libs/waterline-forge-0.43.0.jar
```
