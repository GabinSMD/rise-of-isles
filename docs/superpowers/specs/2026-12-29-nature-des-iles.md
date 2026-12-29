# La nature des îles : arbres, relief et bêtes

**Date** : 2026-12-29
**Vient de** : « Et pour la faune et la flore ? Génération avec des arbres, relief custom ? » Les chiffres
ci-dessous sont des choix de Claude, réglables avant la première saison.

## Ce qu'on obtient

- **Des arbres à nous**, à la place de ceux de Minecraft : cocotier penché avec ses noix, fromager à
  contreforts, baobab, dragonnier, vieux chêne, saule aux rideaux de feuilles, pin parasol, cyprès, sapin
  géant, pin couché par le vent. Chacun pousse autrement à chaque fois. Palétuviers, bambous, cerisiers et
  champignons géants de Minecraft restent.
- **Chaque île a ses arbres préférés** : deux îles du même climat ne se ressemblent pas.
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
- Les îles restent à la même place, avec le même nom et le même port, quelle que soit la nature.
- Ni crique ni piton près d'un port ou dans son chenal. Pas de piton autour des deux premiers ports : la place
  est à l'île de départ.
- Autour d'un mât, 26 blocs sans arbre, puis de plus en plus : c'est là qu'on bâtit. Le nombre de parcelles
  promis par `ArchipelagoTest` tient toujours.
- Aucune grotte ne vide une crique.
- Une feuille sait à quelle distance est son bois : un arbre abattu se déplume comme un autre.

## Les choix qui comptent

- **Les formes sont dans `core.world.grove`**, sans Minecraft : elles se testent en une seconde. `Grove` dit
  quoi pousse où, `Crags` taille les côtes, `Wilds` pose les blocs, `Herds` lâche les bêtes.
- **Rien que des blocs de Minecraft** : le bois de ces arbres se coupe, se scie et sert aux navires.
- **Regions Unexplored** (MIT) a donné les proportions du palmier, du fromager, du baobab et du dragonnier.
  Le mod entier ne convenait pas : ses biomes se glissent dans le monde normal, pas dans notre archipel.
  Biomes O' Plenty et Terralith ne permettent pas la reprise.

## Essayer

```bash
python3 scripts/essai_nature.py forge/build/libs/waterline-forge-0.38.0.jar
```
