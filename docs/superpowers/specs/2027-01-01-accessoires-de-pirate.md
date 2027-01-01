# Les accessoires de pirate

Douze vrais objets à porter : ils se voient sur le personnage, s'échangent, se vendent, et se perdent à la mort. Ils ne
changent rien au combat.

## Deux sortes de cosmétiques

| | Imperdable | Objet |
|---|---|---|
| Exemples | tenue de flibustier, manteau, singe, livrées | crochet, jambe de bois, tricorne |
| Où | onglet **Rang** | onglet **Parure** (`/parure`), ou clic droit en main |
| À la mort | reste | tombe avec le sac (reste si `keepInventory`) |
| Entre joueurs | non | oui |

Le rang de saison donne des deux. Un objet de rang est remis **une fois par saison**, au nom de qui l'a gagné : perdu,
il ne se redonne pas.

## La liste

| Accessoire | Place | D'où il vient |
|---|---|---|
| Cache-œil | Visage | établi |
| Foulard de matelot | Tête | établi |
| Collier de dents | Cou | établi |
| Crochet | Main (gauche) | établi |
| Jambe de bois | Jambe (droite) | établi |
| Boulet au pied | Jambe (droite) | établi |
| Anneau d'or | Oreille | trésor, marché noir, rang Matelot |
| Lanterne de ceinture | Ceinture | trésor, marché noir, rang Bosco |
| Paire de pistolets | Ceinture | trésor, marché noir, rang Lieutenant |
| Vieux tricorne | Tête | trésor, marché noir, rang Capitaine |
| Épaulette d'officier | Épaule (droite) | trésor, marché noir, rang Légende |
| Monocle | Visage | trésor, marché noir |

Chaque trésor enterré contient un accessoire rare. Le receleur en demande de 80 à 160 doublons.

## Choix

- **Pas de mod de plus.** Curios API (LGPL 3.0) a été étudié : il range des objets dans des emplacements, mais apporte
  son propre écran gris à côté de nos onglets, et une dépendance de plus à installer partout. Ce qu'il nous épargnerait
  tient dans `Trinkets`. Aucun mod libre de pirate utilisable n'a été trouvé pour Forge 1.20.1.
- **Rien ne trompe en combat.** Un casque cache le chapeau, l'armure reste visible, l'invisibilité cache tout.
- **Le membre manquant est vraiment remplacé** : on ne dessine que le haut de la jambe ou du bras, avec la peau du joueur.
- **Les objets portés sont sauvés avec le joueur**, comme son sac : un arrêt brutal ne peut ni les perdre ni les doubler.

## Ajouter un accessoire

1. Une ligne dans `Trinket` (`core/trinket`), à la fin d'un groupe. Prix à zéro : il se fabrique, il lui faut une recette.
2. Son modèle et son dessin dans `scripts/modeler_accessoires.py`, puis lancer ce script.
3. Son nom dans `lang/`, son fichier dans `models/item/`. `TrinketTest` dit ce qui manque.

Pour le donner au rang : une pièce `Kind.ITEM` dans `Reward`, et une ligne dans `Gifts`.

## Essai

`scripts/essai_monde.py <jar> <dossier neuf> --joueur --accessoires` : équiper par de vrais clics, se montrer sous tous
les angles, avec et sans armure, recevoir l'objet du rang, mourir.

## Limites

- Un gaucher ne voit pas son crochet en vue à la première personne. Les autres le voient.
