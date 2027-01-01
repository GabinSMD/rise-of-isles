# Petites configurations : ce qui pèse, mesuré

Banc : un serveur Forge 1.20.1 et un vrai client avec les 31 mods du pack, monde « archipel », mêmes lieux, mêmes
caméras, 8 s par lieu, fenêtre de 640 × 360. **L'image y est calculée par le processeur, sans carte graphique** : les écarts entre
deux réglages comptent, pas les images par seconde elles-mêmes. Aucun vrai petit ordinateur n'a été essayé.

## Côté joueur, sur deux cœurs seulement

| | Réglages d'origine, 4 Go | Léger, 2 Go |
|---|---|---|
| Ville de départ | 12,1 images/s | 17,4 (+44 %) |
| Port | 12,6 | 23,1 (+83 %) |
| Forêt | 10,2 | 19,1 (+87 %) |
| Cinq navires en mer | 19,7 | 37,0 (+88 %) |
| Mémoire prise à la machine | 2,8 à 3,0 Go | 2,2 à 2,6 Go |

- Le décor fait l'essentiel du coût. L'eau, les voiles et les habitants de notre mod comptent peu.
- Le jeu occupe environ 550 Mo de mémoire utile : 2 Go suffisent, et le ramasse-miettes ne se voit pas.
- À six tronçons de vue, un navire disparaît à 90 blocs. Léger reste donc à huit, sinon le combat serait perdu d'avance.
- Le serveur du banc montre dix tronçons. S'il n'en montre que huit, le gain de Léger est plus petit.
- EntityCulling, ImmediatelyFast et BadOptimizations ensemble : aucun gain mesuré, 600 Mo de plus. Pas retenus.

## Côté serveur, sur deux cœurs, un joueur

Durée d'un tour de jeu ; au-delà de 50 ms, tout le monde ralentit.

| | Simulation à 10 | Simulation à 6 | À 6, avec ServerCore |
|---|---|---|---|
| Ville | 6,3 ms | 5,3 | 5,2 |
| Port | 10,8 | 9,6 | 9,8 |
| Forêt | 13,9 | 9,2 | 10,0 |
| Cinq navires | 10,3 | 9,5 | 8,5 |
| En route, mer neuve | 13,8 | 13,1 | 10,6 |

- Nos propres règles (navires, îles, contrats, mer) prennent moins de 1 % du tour. Nos habitants, environ 11 %.
- Ne pas descendre `simulation-distance` ni `view-distance` sous 8 : un pirate apparaît à 60 blocs au moins, et plus loin
  que la physique il ne bougerait pas (`Shipwright.offing`).
- ServerCore : gain trop petit et irrégulier pour un mod de plus.
- Pas mesuré : plusieurs joueurs. Chacun, loin des autres, ajoute son propre morceau de monde ; un essai à plusieurs avec
  `vigie mesurer` reste nécessaire avant de choisir une machine.
