# Des ports vivants

> Depuis la 0.13.0, les ouvrages décrits ici sont remplacés : voir [Des ports de pirates](2026-12-28-ports-de-pirates.md).

**Date** : 2026-12-28
**Vient de** : Gabin, qui a choisi « Des ports vivants » le 28/12/2026 : de vrais ports pirates, une meilleure
arrivée et une meilleure montée à bord, puis une traversée jouée en entier. Les détails sont des choix de
Claude.

## Ce qu'on obtient

- **Deux villes de seize ouvrages.** Port-Braise, bois sombre et tuiles brunes, a un chantier naval ;
  Fort-Galet, pierre et ardoise, une batterie qui garde la passe. Chacune a sa taverne, son entrepôt, sa
  forge, ses maisons, son marché, son puits, sa grue, son phare et un voilier amarré à demeure.
- **Un ponton de vingt-neuf blocs.** Un navire amarré n'importe où le long livre sa cargaison.
- **Des habitants**, avec leurs horaires, leur métier et leur nom. Un clic droit les fait parler : conseils
  de marin, prix du moment, contrats affichés. Rien ne les blesse, et ils ne quittent pas la ville.
- **L'arrivée** se fait sur le ponton, face à la ville, avec le nom du port. Les monstres n'approchent pas.
- **La montée à bord** : main vide, clic droit sur la coque.
- **L'étrave est devant la barre**, dans quelque sens qu'on ait bâti. Avant la 0.11.0, un navire n'avançait
  droit que construit face au nord.

## Les choix qui comptent

- **Le plan est dans `core.world.TownPlan`**, sans Minecraft : il lit le relief de l'île et choisit la place
  de chaque ouvrage. Il ne change aucun nombre du relief, donc aucun monde ouvert ne bouge.
- **Les ouvrages sont des structures** (`data/waterline/structures/port`), écrites par
  `scripts/batir_ports.py`. Changer une maison, c'est changer le script et le relancer.
- **Un monde neuf bâtit ses villes tout seul. Un monde déjà ouvert, jamais** : un opérateur le demande avec
  `/naval port batir`. Une place où un joueur a construit reste comme elle est.
- **Rues, maisons et ponton sont au port**, même quand un équipage tient l'île.
- **Les habitants sont des villageois de Minecraft**, sans leur commerce : le comptoir est au tableau.

## Un défaut de Valkyrien Skies contourné

Valkyrien Skies 2.4.11 déplace les entités portées par un navire depuis le fil du réseau. Quand le jeu
parcourt ses entités au même instant, il plante sur une `ConcurrentModificationException`, vue dans un
port plein d'habitants. `MixinVSGamePackets` et `MixinVSGamePacketsServer` ramènent ces paquets au fil du
jeu, chez le joueur et sur le serveur.

## Essais

- `TownPlanTest` : le plan tient sur de nombreuses graines, aucun ouvrage ne se chevauche.
- `scripts/essai_monde.py … --joueur --traversee` : un vrai client arrive, prend une cargaison, embarque, pose
  ses caisses, hisse, barre jusqu'à l'autre port, mouille, marche jusqu'au tableau et se fait payer.

## Pas là, et pourquoi

| Absent | Raison |
|---|---|
| Des bâtiments repris d'un autre mod | Les plus beaux interdisent la reprise, ou demandent les blocs d'autres mods |
| Des villes sur les autres îles | Elles sont à prendre et à bâtir par les équipages |
