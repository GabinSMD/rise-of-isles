# La carte des mers, à l'écran

**Date** : 2026-12-28 · **Version** : 0.18.0
**Demande** : voir les îles, leurs noms et leurs propriétaires sur une carte à l'écran, pour savoir où
naviguer.

## Ce qui existait déjà

| Projet | Licence | Pourquoi il n'est pas repris |
|---|---|---|
| Odyssey Map | Apache 2.0 | Essayé avec nos navires. Boutons gris en anglais, navires absents, et il montre les joueurs proches. Il dessine le terrain que le joueur a chargé ; le nôtre se calcule depuis la graine, donc même une côte jamais vue peut être dessinée |
| BlueMap | MIT | Sert la carte du site. Ce n'est pas un écran du jeu |

Reprendre le code d'Odyssey Map était prévu. Le dessinateur de l'archipel (`core.world.Chart`) existait déjà
et répond mieux : aucun code d'un autre projet n'est repris ici.

## Ce qu'on voit

- **Touche N**, bouton **Carte** du menu pause et de l'inventaire, ou `/carte`.
- **Une île découverte** : son relief, son nom, le pavillon et le nom de l'équipage qui la tient. Deux sabres
  clignotent pendant un siège.
- **Une île inconnue** : sa côte sur du parchemin nu et un « ? ». On sait où aller, pas ce qu'on y trouvera.
  Elle prend ses couleurs dès qu'un joueur, n'importe lequel, s'en approche.
- **Les deux ports**, **ses navires** avec leur cap, et **soi**.
- Sous la souris : qui tient l'île, à quelle distance et dans quelle direction.

## Ce qu'elle tait

- **La place des autres joueurs**, et celle de son propre navire quand d'autres sont à bord sans soi.
  Depuis la 0.52.0, un phare dit où un navire **était** : voir [les phares](2027-01-01-phares.md).
- **La graine.** Le serveur dessine et envoie des images : avec la graine, un tricheur saurait tout du monde.
- **Le nom et le relief d'une île que personne n'a découverte.** Le serveur ne les envoie pas.

## Comment

- `mc.chart.Charts` dessine des carreaux de 512 blocs, 128 pixels de côté, sur un thread à part : le premier
  passage près d'une grande île demande une demi-seconde. Il en garde 1 024, de trois à quinze kilo-octets.
- Il n'y a de carte qu'à 5 000 blocs du joueur, autour des ports, et autour des îles découvertes. Demander des
  carreaux au hasard ne peut donc pas occuper le serveur sans fin.
- `mc.client.chart` garde 384 carreaux et ne demande que ceux de l'écran, du milieu vers les bords.
- Dans un monde d'un autre type, la mer est vide, mais les îles et les ports fondés à la commande y sont.

**N et pas M** : Minecraft compte les touches par leur place sur un clavier américain. Sur un clavier français,
« M » aurait répondu à la touche virgule. Elle se change dans *Options, Contrôles*.

Pas couvert : ce que les joueurs ont bâti, une petite carte dans un coin de l'écran, un cap à suivre.

## L'essai

`scripts/essai_monde.py … --joueur --carte` : un vrai client ouvre la carte, la zoome, la fait glisser, découvre
quatre îles, en prend deux, puis regarde son navire depuis la barre.
