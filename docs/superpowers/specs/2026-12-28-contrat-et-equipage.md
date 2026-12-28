# Un écran pour le contrat et l'équipage

**Date** : 2026-12-28 · **Version** : 0.17.0
**Demande** : que Contrat et Équipage, dans la pause et l'inventaire, ouvrent un écran au lieu de répondre dans
la discussion.

## Ce qui existait déjà

| Projet | Licence | Pourquoi il n'est pas repris |
|---|---|---|
| Open Parties and Claims | LGPL 3.0 | Remplacerait nos équipages, dont dépendent navires, îles et capitainerie |
| Bountiful | LGPL 3.0 | Un tableau de primes : le nôtre existe, et rien n'y suit un contrat en mer |

Lu sur leurs fiches, rien essayé en jeu.

## Choix

- **Le serveur rédige, l'écran affiche**, comme au port. Seul le cap se calcule côté client : la boussole
  suit le navire pendant qu'on lit.
- `/contrat` et `/equipage` ouvrent leur écran, comme `/couronne`. Le texte reste à `/contrat cap`.
- Les gestes de l'écran et de la commande passent par `Crews` et `Ports` : une seule règle pour les deux.
- **Pas de caisse commune** : les doublons montrés sont la bourse du joueur et ce qui attend aux mâts.
- Abandonner, quitter et débarquer demandent deux clics.
- Un écran d'équipage ouvert se met à jour quand un autre marin arrive ou part.
- Un geste par seconde au plus depuis l'écran : une commande est freinée par Minecraft, un bouton ne l'est pas.
- Même habillage que le reste (`Dress`), et une rangée d'onglets (`Tabs`) commune aux trois écrans.

Pas couvert : changer de capitaine, choisir son pavillon, voir plus de huit joueurs à inviter (la commande
le permet).
