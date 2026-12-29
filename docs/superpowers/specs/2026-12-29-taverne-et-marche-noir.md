# La taverne et le marché noir

**Date** : 2026-12-29 · **Version** : 0.29.0

Deux raisons de revenir sur l'île de départ : y mettre une tête à prix, et y revendre la nuit ce qu'on ne veut pas expliquer.

## Les avis de recherche

- On parle au tavernier. Il montre les têtes recherchées, leur prime et l'île près de laquelle on les a vues.
- On mise 20, 50, 100 ou 250 doublons sur un joueur connecté, ou sur une tête déjà affichée. Les mises s'ajoutent. Tout le serveur l'apprend, sauf le nom de qui a misé.
- Qui fait tomber cette tête au large reçoit un « avis barré ». Il vaut la prime à qui le rapporte à la taverne : en chemin, il se vole.
- On ne mise ni sur soi ni sur son équipage, et une tête prise par son équipage ne vaut rien. Rien ne tombe dans un port ni sur l'île de départ, où les joueurs ne peuvent pas se blesser.
- Aucun doublon ne se crée : la prime est l'argent de ceux qui ont misé. S'entendre avec un complice ne rapporte donc jamais plus que ce que d'autres ont payé.

## Le marché noir

- Ouvert de la tombée de la nuit à l'aube.
- Le receleur prend les caisses de marchandises qu'on porte sur soi, sans navire à quai. Il donne 60 % du prix d'achat du moment : acheter pour receler perd toujours. Seize caisses par joueur et par nuit.
- Cinq raretés par nuit, les mêmes pour tous, en trois exemplaires. Seulement de la décoration : rien ne sert au combat, ni n'appelle un monstre.

## Où ils se tiennent

Le paquet de données de l'île le dit : un habitant (`gens`) dont `commerce` vaut `taverne` ou `marche-noir` ouvre l'étal quand on lui parle. Sans paquet, rien ne change.

## Réglages

`serverconfig/waterline-taverne.toml` : prime la plus haute, part du receleur, caisses par nuit, prix et nombre des raretés.

## Choix techniques

- L'étal est la fenêtre d'un coffre de Minecraft, dont chaque objet est un bouton. Le serveur décide seul : pas de nouveau message réseau, pas de nouvelle version de protocole.
- Les règles pures sont dans `core/tavern`, avec leurs tests. L'état est dans `world/data/waterline_taverne.dat`.
- Mods de primes regardés (Bounty Hunter, PlayerTrophy, Bounty Hunt) : récompenses en diamants ou en objets, sans nos doublons,
  nos équipages ni nos ports, et Bounty Hunt n'est pas libre. Rien n'en est repris.

## Essai

`scripts/essai_taverne.py`, un serveur et deux vrais clients dans un monde plat.
