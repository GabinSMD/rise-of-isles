# Un commerce qui change tout seul

**Date** : 2026-12-29 · **Version** : 0.20.0
**But** : qu'un joueur seul trouve toujours une bonne route à faire, sans corvée.

## Le manque

Le comptoir de la 0.5.0 avait trois marchandises, et ses prix ne bougeaient que par les échanges. Seul sur le
serveur, on retrouvait les mêmes prix chaque soir, sans savoir ce que payait le port d'en face.

## Ce qui existait déjà

| Projet | Licence | Pourquoi il n'est pas repris |
|---|---|---|
| Modern Shop, MiguelEconomy Max | MIT | Boutiques virtuelles : on y achète de partout, rien ne se transporte |
| Kroia Stockmarket | MIT | Une bourse d'ordres entre joueurs : vide quand on est seul |
| Shipping Bin, Farming for Blockheads | Tous droits réservés | Code non réutilisable |

Lu sur leurs fiches, rien essayé en jeu. Aucun ne fait porter le prix par une cargaison à bord d'un navire.

## Choix

- **Trois mouvements** : l'encombrement (déjà là), un cours qui ondule seul, et une nouvelle à la fois.
- **Une seule nouvelle**, pénurie ou arrivage, 45 minutes : le temps d'en profiter, et assez simple à retenir.
- **Rien à sauvegarder** : cours et nouvelles se calculent depuis la graine et l'heure du monde. Un redémarrage
  ne change aucun prix.
- **Aucun piège** : l'écran et `/comptoir cours` donnent le prix des deux ports. Avec les valeurs d'origine, quatre
  caisses achetées et vendues au même moment rapportent toujours. Huit d'une marchandise chère, pas toujours.
- **Mêler sa cale** : plus une marchandise est chère, plus son prix bouge à chaque caisse.
- Toujours deux ports, et un port n'achète jamais ce qu'il produit.

Pas couvert : un troisième port, la contrebande, des caisses d'aspect différent selon leur contenu.
