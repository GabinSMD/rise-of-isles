# Protéger une île, et revenir en arrière

**Date** : 2026-12-28 · **Version** : 0.10.0
**Demande** : une protection « au bloc, pas au chunk », et de quoi remettre une île comme avant, « par
exemple suite à un assaut qui a détruit des bâtiments mais qui n'avait pas été validé ».

## Ce qui existait déjà

| Projet | Licence | Pourquoi il n'est pas repris |
|---|---|---|
| YAWP | AGPL 3.0 | Protège bien au bloc, mais par zones tracées à la main : il ignore qui tient l'île et quand on s'y bat. Code incompatible avec la LGPL de Waterline |
| PrismProtect | GPL 3.0 | Journal et retour en arrière sous Forge 1.20.1, mais par rayon et par durée, sans lien avec un assaut. Même souci de licence |
| Ledger | LGPL 3.0 | Le plus proche, mais Fabric seulement, en Kotlin, avec une base de données |
| GriefLogger | Apache 2.0 | Journal sans retour en arrière |
| Open Parties and Claims | LGPL 3.0 | Par tronçon, ce qu'on ne veut pas |

Lu sur leurs fiches et leur code, rien essayé en jeu. On garde l'idée commune à Ledger et PrismProtect,
noter l'ancien état de chaque bloc et le reposer, sans en copier de code.

## Protéger : `mc.isle.IsleGuard`

- **La limite est le cercle des eaux de l'île**, calculé pour chaque bloc.
- **Île tenue** : à son équipage. **Île libre** : à tous. **Opérateur** : jamais arrêté.
- **La bataille ouvre une brèche**, pas le blocus ni l'attente du rendez-vous : les deux camps cassent ce
  qui dépasse du sol, à la main, à la poudre et au canon, et vident les coffres.
- **Le sol ne se creuse pas** pour l'assaillant. C'est le générateur qui dit où il finit
  (`Archipelago.inGround`). Dans un monde d'un autre type, tout passe pour bâti. Conséquence : un coffre
  enterré est hors d'atteinte. À revoir si tout le monde s'enterre.
- **Cadres, tableaux et présentoirs** restent protégés même en bataille : ce ne sont pas des blocs, on ne
  saurait pas les rendre. Ils tombent quand même si leur mur tombe.
- **Les quais** restent l'affaire de `HavenGuard`, et les navires ne sont pas des îles.
- **On ne lance pas un navire avec les murs d'un autre**, et on n'en rend pas un au monde dans ses eaux.

Pas couvert : le feu, l'eau et les pistons partis de l'extérieur de la limite. Le journal les note.

## Revenir en arrière : `mc.isle.IsleJournal` et `IsleRestorer`

- Le mixin de `LevelChunk` voit **tout** changement de bloc, avant qu'il ait lieu : un coffre est noté
  plein. Un coffre qu'on ouvre est noté aussi, puisque le vider ne change pas le bloc.
- Remettre à l'heure T, c'est reposer la **première** note de chaque bloc après T. Une note par bloc et
  par tranche de cinq minutes suffit donc ; une bataille ouvre une tranche neuve, pour l'exactitude.
- **Annuler un assaut** couvre du début à la fin de la bataille, changements des défenseurs compris. Ce qui a été
  bâti ailleurs depuis ne bouge pas. L'île revient à son tenant, sauf si un tiers l'a prise depuis.
- **Un retour en arrière est noté comme le reste** : on peut le défaire.
- **Lancer un navire n'est pas un dégât** et n'est pas noté, sinon annuler le bâtirait en double.
- Fichiers dans `<monde>/waterline/journal/<île>/`, en ajout seul, gardés quatorze jours.

Pas couvert : le butin reste dans les poches, donc un coffre rendu plein peut exister deux fois ; un coffre
vidé par la commande `/setblock` ou `/fill` est noté vide, car elle le vide avant de le remplacer ; les
créatures, et les objets posés au sol, ne reviennent pas.

## À trancher en jouant

Qui annule : aujourd'hui un opérateur, à la main. Un assaut repoussé garde ses dégâts. Réglages
`ilesProtegees`, `canonsSurBatiments` et `joursDeJournal` dans `serverconfig/waterline-server.toml`.
