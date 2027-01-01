# La longue-vue

**Date** : 2026-12-29 · **Version** : 0.53.0
**But** : savoir à qui l'on a affaire avant de s'approcher. Choisir une proie, reconnaître un ami, fuir à temps.

## Ce qui existait déjà

Aucun mod libre trouvé pour Forge 1.20.1 ne lit un navire de Valkyrien Skies à la longue-vue. On garde donc l'objet de
Minecraft, sans rien ajouter à apprendre : on vise, la fiche vient.

## Règles

- **Plus on est près, plus on en sait** : le pavillon jusqu'à 320 blocs, le pont à 130, la cargaison à 64. Un pirate se
  bat à 38 blocs : lire une cale expose donc à ses canons.
- **Le contenu des coffres ne se lit jamais**, seulement leur nombre. Aucun joueur n'est nommé, sauf le maître du navire,
  que son naufrage annoncerait de toute façon.
- **Le relief cache.** Une crique reste une cachette.
- Un modérateur en observation discrète n'est pas compté.
- L'objet se vend 8 doublons au comptoir : ni cuivre ni améthyste à chercher.

| Flottaison | Quand |
|---|---|
| À flot | Moins de 3 % des cales sous l'eau |
| Prend l'eau | De 3 à 25 % |
| Cales noyées | De 25 à 60 % |
| Sombre | Au-delà, ou quand la mer passe par-dessus toutes les cales |
| Épave | Le naufrage est annoncé |

**Trous et vitesse de naufrage** (à moins de 64 blocs, à la demande de Gabin) : trous ouverts, part des cales que l'eau
gagne en une minute, pompes du bord comprises, et temps avant « Sombre ». Une coque saine n'en dit rien. Le débit est celui
que le naufrage appliquera vraiment (`FloodModel`), prolongé tel quel : réparer, pomper à la main ou recevoir un boulet
change la réponse aussitôt. Mesuré sur un navire de neuf trous : annoncé 2 min 30, vrai 2 min 50.

## Technique

- Tout se passe dans `Lookout`, côté serveur. Il sait déjà qui a l'œil à la lunette et où il regarde : le client ne demande
  rien, et ne reçoit que ce que la distance permet (`SightView`). Un client modifié n'apprend donc rien de plus.
- Rien n'est lu tant que personne ne vise. Ni la visée ni la lecture ne font charger de morceau de monde.
- Un navire hors de la vue du serveur (10 tronçons, 160 blocs) n'est pas toujours chargé : les 320 blocs sont un plafond.
- `Sighting` (cœur) porte distances, états et visée. `/naval vue` rend ce que lit le joueur, pour l'essai.
- Essai : `essai_monde.py --joueur --longue-vue`.

Pas couvert : la nuit et la tempête ne gênent pas la vue, un faux pavillon ne se hisse pas.
