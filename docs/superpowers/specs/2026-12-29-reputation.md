# La réputation

**Date** : 2026-12-29 · **Version** : 0.50.0

Les actes d'un marin lui font un nom, et la mer y répond. Le rang de saison dit combien on a navigué ; la réputation dit comment.

## Une seule jauge

De −100 à +100, une par joueur. Elle ne s'efface ni avec le temps ni avec la saison : seuls des actes la changent.

| Points | Nom |
|---|---|
| −100 à −60 | Terreur des mers |
| −59 à −20 | Forban |
| −19 à +19 | Marin libre |
| +20 à +59 | Corsaire |
| +60 à +100 | Héros de la Marine |

## Ce qui la change

| Acte | Points |
|---|---|
| Vaincre un navire de la Marine | −18 |
| Piller un marchand | −12 |
| Vaincre un marin honnête | −10 |
| Vendre au receleur | −3, une fois par 20 minutes |
| Vaincre un pirate, ou un joueur forban | +10 |
| Vaincre un monstre marin | +6 |
| Honorer un contrat | +3 |
| Commercer | +2, une fois par 10 minutes |

- Les petits actes (contrat, commerce, recel) ne mènent pas au-delà de ±40 : on ne devient ni héros ni terreur sans combattre.
- La même victime ne compte qu'une fois par vingt heures, pour qu'un complice ne serve pas d'échelle.
- Se défendre ne coûte rien. Deux équipages qui se disputent une île non plus, ni deux hors-la-loi entre eux.
- Un navire vaincu compte pour les compagnons présents. Le reste ne compte que pour son auteur.

## Ce que la mer répond

| | Port-Braise | Fort-Galet | Pirates en mer |
|---|---|---|---|
| Terreur des mers | prix 10 % meilleurs | normal | aucun |
| Forban | prix 5 % meilleurs | normal | moitié moins |
| Marin libre | normal | normal | normal |
| Corsaire | normal | prix 5 % meilleurs | normal |
| Héros de la Marine | normal | prix 10 % meilleurs | normal |

- **Jamais de punition sur les prix** : un port froid garde ses prix ordinaires. Chaque camp a son avantage, aucun n'est une corvée.
- Les pirates évités laissent leur place aux convois : un forban a toujours une proie.
- Vaincre un forban est un exploit : l'avantage d'être craint a son prix.
- La Marine royale chasse en mer forbans et terreurs : [le trafic en mer](2026-12-30-trafic-en-mer.md).
- Le nom suit celui du joueur, dans la discussion et au-dessus de sa tête : « Morvan, capitaine forban ».
- **La grâce** s'achète à Fort-Galet, 8 doublons par point, et ramène à zéro. On peut donc toujours changer de vie.

## En jeu

Onglet « Renom », menu pause, ou `/reputation` : la jauge, les derniers actes, ce que le nom change. `/reputation grace` paie la grâce.
Un opérateur corrige avec `/naval reputation <joueur> <points>`.

## Réglages

`serverconfig/waterline-reputation.toml` : `active`, `vitesse`, `gesteDuPort`, `prixDeLaGrace`, `apresLeNom`.

## Choix techniques

- Les règles pures sont dans `core/repute`, avec leurs tests. L'état est dans la sauvegarde du monde.
- `Reputation.of(joueur)` et `Reputation.aboard(monde, navire)` donnent le nom à qui en a besoin ; `Voyager.act()` dit ce que vaut un navire vaincu.
- Mods libres regardés : [REP](https://modrinth.com/mod/rep) partage un score entre tous les joueurs,
  [Village Diplomacy](https://www.curseforge.com/minecraft/mc-mods/village-diplomacy) est tous droits réservés et parle de villages,
  [Factions Proper](https://modrinth.com/mod/factions-proper) interdit l'usage commercial. Rien n'en est repris.

## Essais

- `ReputeTest`, sans Minecraft.
- `scripts/essai_reputation.py … --joueur` : un serveur et deux vrais clients qui s'affrontent, commercent et achètent une grâce.
- `scripts/essai_monde.py … --joueur --mer` : un pirate vaincu et un marchand pillé.

## Pas là, et pourquoi

| Absent | Raison |
|---|---|
| Une réputation d'équipage | Chacun répond de ses actes, et un équipage peut mêler les deux |
