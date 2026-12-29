# Le bestiaire : trois monstres, trois créatures

**Date** : 2026-12-29 · **Version** : 0.37.0
**But** : d'autres monstres dans le style du kraken, et des créatures pour peupler la mer entre deux combats. Tous les
chiffres se règlent dans `serverconfig/waterline-mer.toml`.

## Les monstres

**Le serpent de mer.** Il s'en prend aux hommes, pas à la coque. Il tourne autour du navire, bondit par-dessus le pont là
où se tenait un joueur, puis se dresse par le travers et crache. Un cercle au sol montre chaque coup une seconde et
demie avant. Pendant le bond, tout son corps passe à portée de sabre ; dressé, il est à portée d'arc et de canon.

**L'équipage noyé.** La nuit ou dans la tempête seulement. Deux noyés plus un par joueur montent par les flancs, puis le
capitaine. Il fauche tout autour de lui avec son ancre (un cercle prévient), rappelle des hommes à chaque tiers de sa vie,
et revient près de sa proie s'il la perd ou tombe à l'eau. Au lever du jour, tout s'efface.

**Le grand crabe.** Il garde un coffre enterré sur quatre, à la place des pirates. Il pince, abat ses pinces sur un cercle
annoncé, s'enfouit pour ressortir sous qui s'éloigne. À chaque tiers de sa vie il se ferme, encaisse cinq fois mieux, et
des petits accourent.

## Les créatures

- **Crabe de rivage** : sur les plages, de sable ou de galets. Il file de côté dès qu'on approche.
  Aucun sur l'île de départ : les crabes des quêtes y sont une autre bête, et ceux-ci ne compteraient pas.
- **Matelot noyé** : l'équipage du capitaine.
- **Sirène** : rare, au large, loin des ports. Elle chante. Contre 25 doublons, elle donne une carte au trésor, une fois,
  puis plonge. Frappée, elle crie (nausée, faiblesse) et s'enfuit.

## Les choix qui comptent

- **Un seul combat à la fois par navire.** `SeaFight` porte ce que les combats en mer ont en commun : qui est à bord,
  quand renoncer, la barre de vie, la prime égale pour tous ceux qui ont frappé.
- **La vie suit le nombre de joueurs**, et un joueur seul peut gagner au sabre.
- **Le corps du serpent n'est pas envoyé.** `core.sea.Trail` retient le chemin de la tête : le serveur et le client y
  posent chacun le même corps. Pas de nouveau message réseau.
- **Le grand crabe est sauvegardé**, parce qu'il attend près d'un coffre. Les noyés et le serpent ne le sont pas.

- **`Wildlife` pose lui-même crabes et sirènes.** Avec les règles du jeu, les chauves-souris des grottes prenaient toutes
  les places de leur famille, et aucun crabe ne venait.

## Les mods regardés

Pour Forge 1.20.1 : Treasures of the Dead (MIT) a des squelettes pirates, avec ses propres structures ; Ben's Sharks
(LGPL) a des requins ; Alex's Mobs, déjà dans le pack, a requins, orques et calmar géant. Aucun projet libre trouvé
n'apporte un serpent de mer, un crabe géant ou un capitaine noyé à combattre. Ceux-ci sont faits ici : des cubes
(`SerpentClient`, `CreatureClient`) et des peaux peintes par `scripts/peindre_creatures.py`.

## Essais

`scripts/essai_monde.py <jar> <dossier> --joueur --monstres` : un vrai client mène les trois combats et rencontre la
sirène. Pas essayé : plusieurs joueurs, le modpack complet, les shaders.
