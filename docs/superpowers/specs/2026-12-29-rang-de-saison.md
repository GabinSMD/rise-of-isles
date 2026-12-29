# Le rang de saison

**Date** : 2026-12-29 · **Version** : 0.24.0
**But** : que chaque sortie en mer rapporte quelque chose qu'on garde, seul ou en équipage, sans avantage au combat.

## Ce qui existait déjà

Aucun mod de rang ou de passe de saison trouvé pour Forge 1.20.1. Pour le familier :

| Projet | Licence | Pourquoi il n'est pas repris |
|---|---|---|
| Practical Pets | LGPL-3.0 | De vrais animaux avec équipement : plus que de la décoration, et une charge pour le serveur |
| Fowl Play | Tous droits réservés | Code non réutilisable |
| Perch, CosmeticsLite | Non confirmée | Sans licence claire, on n'y touche pas |

Lu sur leurs fiches, rien essayé en jeu. Repris de Minecraft : le perroquet d'épaule et les bannières.

## L'échelle

| Rang | Expérience | Donne |
|---|---|---|
| Mousse | 0 | |
| Matelot | 100 | Pavillon de saison |
| Gabier | 300 | Perroquet |
| Bosco | 650 | Pavillon galonné |
| Lieutenant | 1200 | Perroquet à bandana |
| Capitaine | 2000 | Pavillon aux sabres |
| Légende | 3200 | Pavillon de légende, perroquet d'or |
| Équipage du roi | | Pavillon du roi |

Calculé pour quatre heures par semaine : Légende en huit semaines. **C'est une estimation**, à corriger avec `vitesse`.

## Ce qui rapporte

| Fait | Points |
|---|---|
| Courrier, épave, cargaison | 25, 30, 45 |
| Vente au comptoir | 4 par caisse, 40 au plus |
| Trésor, marchand pillé, pirate vaincu | 40, 35, 60 |
| Navire de joueur coulé | 50, une fois par jour |
| Île libre prise | 30 |
| Bataille gagnée, île défendue | 120 |

## Choix

- **Décoration seulement.** Un ancien ne part pas devant un nouveau.
- **Varier paie.** Chaque fait déjà présent parmi les cinq derniers retire 15 %, jamais plus de 60 %. Oublié après
  20 heures. Aucune mission du jour.
- **À plusieurs, chacun gagne autant** : l'équipage présent partage un pirate, un trésor ou une île.
- **Le rang repart de zéro, les pièces restent.** Chacune porte son numéro de saison et ne se regagne plus.
  Le meilleur rang est gardé à part : changer les barèmes ne reprend rien.
- **Le numéro de saison est celui de la conquête.** Pendant la trêve, l'expérience compte pour la suivante.
- **Un pavillon est une vraie bannière** : il se pose, flotte sur un navire, se vole. Ni le métier à tisser, ni
  l'établi, ni l'enclume ne le copient ou ne le renomment. Perdu, il se redemande.
- **Le perroquet n'est pas un animal** : un dessin sur l'épaule. Il ne gêne pas un tir et ne coûte rien au serveur.

## Limites

- Six dessins, puis on recommence ; numéros dessinés jusqu'à XII. Au-delà, le nom seul porte la saison.
- Pas de voiles, de figures de proue ni de titres à choisir.

## Sur le site et Discord (0.24.1)

- **Site** : sur la page des équipages, les dix meilleurs marins de la saison ; sur celle d'un équipage, le rang de chacun.
- **Discord** : `/capitaine` donne le rang, et la Gazette annonce chaque Légende. Pas les autres rangs : trop fréquent.
- Pas de rôle Discord par rang : six rôles de plus à tenir à jour pour une décoration.
