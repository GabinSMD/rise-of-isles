# Les coffres de bord

**Date** : 2026-12-30 · **Version** : 0.51.0
**But** : poser à bord des rangements communs et personnels, selon la taille du navire et le rôle dans l'équipage.

## Ce qui existait déjà

| Projet | Licence | Pourquoi pas |
|---|---|---|
| [SimpleLocks](https://modrinth.com/mod/simplelocks) | MIT | Verrouille un coffre pour un joueur. Ne connaît ni équipage, ni navire, ni limite |
| [Assorted Storage](https://modrinth.com/mod/assorted-storage) | LGPL 3.0 | Casiers et coffres de l'Ender à clé. Une bibliothèque de plus, et les mêmes manques |
| [Locks Reforged](https://modrinth.com/mod/locks-reforged) | non commerciale | Écarté par sa licence |

Lu sur leurs fiches, rien essayé en jeu. Le mod a déjà les équipages, les maîtres de navire et les écrans : il restait peu à écrire.

## Règles

Deux coffres, qui ne se posent qu'à bord d'un navire à soi. Ils se fabriquent, ou s'achètent au comptoir (6 et 12 doublons).

- **Coffre d'équipage** : 54 places, pour tous les marins du bord.
- **Coffre de marin** : un par marin et par navire. Lui seul l'ouvre.

**La taille du navire** dit combien il en porte. Elle se compte en blocs, pour qu'une cale pleine ne fasse pas grandir le navire.

| Navire | Blocs | Coffres d'équipage | Coffres de marin |
|---|---|---|---|
| Yole | moins de 300 | 1 | 2 |
| Pinasse | 300 | 2 | 3 |
| Sloop, cotre, corvette | 1000 | 3 | 5 |
| Brick, trois-mâts | 2000 | 5 | 8 |
| Frégate, galion | 4000 | 8 | 8 |

**Le rôle dans l'équipage** dit qui pose, et la place de chacun. Le capitaine nomme deux quartiers-maîtres au plus, depuis l'écran
de l'équipage ou par `/equipage nommer`. Seul, on est son propre capitaine. Le rang de saison ne change rien : aucun avantage.

| Rôle | Son coffre | Coffres d'équipage |
|---|---|---|
| Capitaine | 27 places | pose, retire, ouvre |
| Quartier-maître | 18 places | pose, retire, ouvre |
| Matelot | 9 places | ouvre |

## Pillé, pris ou coulé

- **Le coffre d'équipage est un butin.** Un étranger en mer force la serrure : dix secondes devant, et l'équipage est prévenu. Une carte sous le viseur, au style du cadran du vent, montre où il en est. Le coffre
  reste ensuite ouvert à tous cinq minutes. Navire pris : il est au nouvel équipage. Coulé : il est à qui plonge le chercher. Un boulet
  qui le touche répand ce qu'il contient.
- **Le coffre de marin ne se pille pas.** Ses affaires sont gardées par le monde, pas par le bloc. Navire pris ou coulé, on les retrouve
  en posant un coffre sur le suivant.
- Pour que ce ne soit pas une cachette : pas de caisses de marchandises, et rien n'y entre dans les trente secondes qui suivent un boulet reçu.
- Les caisses ne vont pas non plus au coffre d'équipage : elles pèsent dans la cale et se volent.
- Redevenu matelot, on garde ce qu'on avait rangé : on peut le reprendre, pas en remettre.
- Au port, personne ne touche au navire d'un autre, coffres compris. À terre, un coffre d'équipage s'ouvre comme un coffre ordinaire, et un
  coffre de marin reste fermé.

## Technique

- `core.stow` : `HullClass` (tailles), `Lock` (serrure). `core.crew.Role` : les trois rôles.
- `mc.stow` : `Stowage` décide, `StowMenu` montre l'écran de coffre du jeu avec nos règles, `LockerLedger` garde les affaires des marins
  (`data/waterline_coffres.dat`).
- Le coffre d'équipage est un vrai contenant : les marins engagés y prennent boulets, gargousses, planches et laine. Aucun entonnoir n'y accède.
- Modèles et images : `scripts/modeler_coffres.py`. Réglages : `serverconfig/waterline-coffres.toml`. Protocole 25.
- Essai : `scripts/essai_monde.py <jar> <dossier> --joueur --coffres`, un serveur et deux vrais clients.

Pas couvert : les coffres ordinaires de Minecraft, qui restent libres à bord, sans serrure ni limite.
