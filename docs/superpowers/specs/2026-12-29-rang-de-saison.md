# Le rang de saison

**Date** : 2026-12-29 · **Version** : 0.24.0, pièces en 3D en 0.25.0
**But** : que chaque sortie en mer rapporte quelque chose qu'on garde, seul ou en équipage, sans avantage au combat.

## Ce qui existait déjà

Aucun mod de rang ou de passe de saison trouvé pour Forge 1.20.1. Pour le familier :

| Projet | Licence | Pourquoi il n'est pas repris |
|---|---|---|
| Practical Pets | LGPL-3.0 | De vrais animaux avec équipement : plus que de la décoration, et une charge pour le serveur |
| Fowl Play | Tous droits réservés | Code non réutilisable |
| Perch, CosmeticsLite | Non confirmée | Sans licence claire, on n'y touche pas |

Lu sur leurs fiches, rien essayé en jeu. GeckoLib (MIT) écarté aussi : les modèles du jeu suffisent, sans dépendance de plus.

En 0.24.0, les pièces étaient des bannières et des perroquets du jeu, repeints. Depuis la 0.25.0, elles sont sculptées pour ce
serveur, par `scripts/modeler_recompenses.py`, `scripts/coudre_pavillons.py` et `scripts/dorer_perroquet.py`.

## L'échelle

| Rang | Expérience | Donne |
|---|---|---|
| Mousse | 0 | |
| Matelot | 100 | Grand pavillon |
| Gabier | 300 | Singe de gabier, singe en cage |
| Bosco | 650 | Pavillon galonné, livrée sang et or |
| Lieutenant | 1200 | Tenue de flibustier |
| Capitaine | 2000 | Manteau de capitaine, livrée nuit d'encre |
| Légende | 3200 | Pavillon de légende, perroquet d'or, livrée fantôme |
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
- **Un pavillon est un vrai objet** : il se pose, flotte au vent sur un navire, se vole. Aucune recette n'en donne, et l'enclume
  ne le renomme pas. Perdu, il se redemande. Celui d'un navire pirate ne tombe pas : personne ne l'a gagné.
- **La tenue ne cache pas l'armure** : son métal prend la couleur de la vraie, pour qu'un adversaire la lise.
- **Le manteau ne se vend pas** : les règles de Minecraft interdisent la vente de capes sur un serveur.
- **Les familiers ne sont pas des animaux** : chaque client les dessine. Ils ne gênent pas un tir et ne coûtent rien au serveur.

## Limites

- Six dessins, puis on recommence ; numéros dessinés jusqu'à XII. Au-delà, le nom seul porte la saison.
- Pas de figures de proue ni de titres à choisir.

## Les voiles (0.25.0)

Chaque voile est dessinée comme une seule toile gonflée, tendue sur ses blocs. Les blocs restent : collisions, poussée, usure et
réparation ne changent pas. Les grandes voiles noires portent un crâne. Hissée, la toile
se déroule de la vergue en deux secondes et demie ; affalée, elle s'y enroule. Un clic manœuvre toute la vergue. [Valkyrien Sails](https://modrinth.com/mod/valkyrien-sails)
(LGPL-3.0) existe, mais apporte sa propre navigation ; lu sur sa fiche, pas essayé.

## Les livrées de navire (0.35.0)

Une livrée repeint les bois et les voiles d'un navire. Chaque client la dessine : les blocs, leur poids, leur dureté et la vitesse
ne changent pas, et un navire sans livrée ne coûte rien de plus.

- **Une par navire**, choisie à bord, par celui qui en est le maître ou par son équipage. L'écran du rang montre le navire
  où l'on se tient, en trois dimensions ; à terre, un marchand. « En grand » le fait tourner à la souris.
- **Elle reste au navire.** Pris par un autre, il la garde jusqu'à ce que son nouveau maître la retire. Une prise se voit.
- **Tous les bois comptent**, ceux des autres mods aussi : sombres pour la coque, clairs pour le bordage, puis rondins, barrières et
  trappes, puis mâts et vergues. Pierre, métal, verre et laine restent tels quels.
- **Cinq couleurs et de l'or.** Les flancs changent selon la hauteur : trois rangs de coque, une bande, une frise dorée, sur six
  blocs. Un bord libre porte un filet d'or, un mât des bagues, une voile des galons. Ce qu'on foule est un pont, en bois.
- **Une livrée sombre ne porte pas de crâne** : on ne la confond pas avec un pirate de la mer.
- Dessins faits par `scripts/peindre_livrees.py`. Essai : `COURT=livrees essai_monde.py --joueur --pieces`.

## Sur le site et Discord (0.24.1)

- **Site** : sur la page des équipages, les dix meilleurs marins de la saison ; sur celle d'un équipage, le rang de chacun.
- **Discord** : `/capitaine` donne le rang, et la Gazette annonce chaque Légende. Pas les autres rangs : trop fréquent.
- Pas de rôle Discord par rang : six rôles de plus à tenir à jour pour une décoration.
