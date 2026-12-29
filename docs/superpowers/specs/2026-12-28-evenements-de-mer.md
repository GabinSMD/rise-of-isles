# Des événements en mer

**Date** : 2026-12-28
**Vient de** : Gabin, qui veut toujours quelque chose à faire, même seul, et une mer qui vit. Le choix des quatre
événements, leur fréquence et leurs récompenses sont des choix de Claude, tous réglables.

## Ce qu'on obtient

Toutes les cinq à dix minutes passées en mer, il se passe quelque chose autour du navire :

| Événement | Ce qui arrive | Ce qu'on y gagne |
|---|---|---|
| **Pirate** | Un trois-mâts à voiles noires prend le navire en chasse, se met par le travers et tire | Une prime, le coffre du capitaine, et le navire si on vient à bout de l'équipage |
| **Convoi** | Deux navires marchands passent, en route vers un port | Leurs caisses, à revendre au comptoir, ou leurs navires |
| **Tempête** | 45 secondes pour affaler, puis du vent, de la houle et des voiles qui se déchirent | De la vitesse pour qui ose, puis des caisses à la dérive |
| **Trésor** | Une bouteille à la mer, avec une carte dedans | Un coffre enterré sur une île sauvage, et ses gardiens |

`/mer`, ouverte à tous, dit ce qui est en vue et ce que montre la carte qu'on tient.

## Les choix qui comptent

- **Le temps ne compte qu'en mer, navire par navire.** Bâtir sur son île ou rester à quai n'attire personne, et
  deux amis sur un même pont n'attirent pas deux pirates. Autour des ports, la mer est sûre.
- **On vainc un navire de deux façons** : le couler, la cargaison remonte alors en caisses flottantes, ou monter à
  bord et venir à bout des marins. Le navire est alors à qui prend la barre.
- **Ces navires sont de vrais navires** : même eau dans les cales, mêmes voiles, mêmes boulets que ceux des joueurs.
  Leur pilote tient la barre et ne triche ni sur la vitesse ni sur les tirs.
- **Le pilote connaît les fonds.** `core.sea.Pilot` lit la carte de l'archipel, sonde la courbe que le navire va
  décrire et choisit le cap libre le plus proche. Dix-huit traversées entières, sur trois graines, sont rejouées à
  chaque construction : aucun échouage.
- **Ils n'existent que près des joueurs.** Valkyrien Skies ne fait pas avancer un navire loin de tous. Ils
  apparaissent donc à l'horizon et s'effacent quand plus personne n'est là pour les voir.
- **Une quille que les joueurs n'ont pas.** Les coques reprises sont hautes et étroites. `KeelAttachment` les
  redresse ; elle reste au navire quand un joueur le prend.
- **Rien d'automatique hors du monde Rise of Isles** : ailleurs, les fonds sont inconnus.

## Repris d'ailleurs

[Valkyrien Pirates](https://github.com/JSJBDEV/pirates), sous licence MIT : la coque des deux navires et l'habit des
marins. Le mod entier n'a pas été installé. Il fait voler ses navires au lieu de les faire flotter, il a ses propres
canons, et ses navires ne prennent pas l'eau.

`scripts/batir_navires.py` transforme les coques : carène plus profonde, cloisons, ponts qui ferment, nos canons, nos
voiles, notre barre. `scripts/habiller_marins.py` prépare les habits. Les deux partent du jar de Valkyrien Pirates.

Depuis la 0.44.0, piller un marchand ou vaincre un pirate change la [réputation](2026-12-29-reputation.md), et un forban croise moins de pirates.

## Essais

- `PilotTest` et `SeaTest`, sans Minecraft : traversées, chasse, visée, tirage des événements, lieu du trésor.
- `scripts/essai_monde.py … --joueur --mer` : un vrai client joue les quatre événements.

## Pas là, et pourquoi

| Absent | Raison |
|---|---|
| Des navires qui voyagent sans témoin | Valkyrien Skies les laisse immobiles loin des joueurs |
| Des marins qui courent sur le pont | Ils tiennent leur poste : une entité libre glisse d'un pont qui bouge |
