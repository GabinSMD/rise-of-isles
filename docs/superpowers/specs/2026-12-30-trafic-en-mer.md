# Le trafic en mer

**Date** : 2026-12-30 · **Version** : 0.52.0

## Ce qu'on obtient

La mer n'est plus vide quand il y a peu de joueurs. Des **marchands** vont de port en port et font escale aux îles. Des
**frégates de la Marine royale** patrouillent sur les mêmes routes, pavillon bleu à l'ancre d'or.

| Qui on est | Ce que fait la Marine |
|---|---|
| Un marin tranquille | Elle passe son chemin et salue |
| Attaqué par un pirate sans joueur | Si elle le voit, elle l'attaque |
| Recherché | Elle prend en chasse, somme d'affaler, puis tire |

On est recherché quinze minutes après avoir attaqué un marchand ou une frégate, ou tant que sa tête est mise à prix pour
100 doublons ou plus à la taverne, ou tant qu'on porte le nom de forban ou de terreur des mers. Un navire coulé par la Marine solde l'attaque, ni la prime ni la réputation. Vaincre
une frégate coûte 18 points de réputation.

## Les choix qui comptent

- **Un navire loin de tous n'est qu'un point sur une route.** Il avance sans coque, sans marins ni physique. Il n'est
  construit qu'à l'approche d'un joueur, et redevient un point quand il s'éloigne. Sa position, ses marins et ses
  caisses sont gardés, y compris à l'arrêt du serveur.
- **Quatre navires construits au plus**, réglable : c'est eux qui coûtent.
- **Un navire perdu manque vraiment** : un autre prend la mer après quinze minutes.
- **Une seule frégate par navire recherché.** À deux, elles ne laissaient aucune chance.
- **Un seul endroit dit qui est recherché** : `Watchlist.wanted`. L'attaque, la prime et la réputation s'y rejoignent.

## Réglages

`serverconfig/waterline-trafic.toml`, serveur arrêté : nombre de marchands (9) et de frégates (4), navires visibles,
escale, remplacement, vitesses, équipage, butin, vue, sommation, durée des recherches. `actif = false` éteint tout.

Équipe : `/naval trafic` liste les navires en route, `/naval trafic marine` ou `marchand` en fait passer un tout près.

## Repris

La coque de la frégate vient de [Valkyrien Pirates](https://github.com/JSJBDEV/pirates) (MIT), comme les autres
navires sans joueur. Le pavillon et les couleurs sont à nous.

## Essais

- `LaneTest`, sans Minecraft : les routes contournent les îles et relient les ports, sur trois graines.
- `scripts/essai_monde.py … --joueur --trafic` : les passages, le secours, la chasse, la réputation et la charge.
  `TRAFIC=voir,secours,chasse,nom,charge` choisit les parties.

Pas essayé : plusieurs joueurs, le modpack complet, l'île de départ.
