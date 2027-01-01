# Figures de proue

**But** : que chaque navire ait un visage à l'étrave, en vrai modèle 3D, comme ses voiles et son pavillon.

## Choix

- **Dix figures**, une par taille de navire : goéland (yole), dauphin (pinasse), espadon (sloop), hippocampe (cotre),
  sirène (brick et marchand), loup (corvette), lion couronné (frégate et Marine royale), dragon de mer (trois-mâts), Victoire ailée
  (galion), squelette à la lanterne (pirate).
- **Dessin seul.** Une figure pèse vingt kilos, n'arrête rien et ne change ni la vitesse ni la solidité.
- **Un bloc ordinaire.** Elle se taille à l'établi (planches, deux pépites d'or et un objet propre à chacune), se pose
  devant l'étrave, se reprend à la hache. N'importe quelle figure va sur n'importe quel navire, bâti ou acheté.
- **Style** : des boîtes et de gros points, comme une créature de Minecraft. Bois sculpté et dorures.
- **Les couleurs suivent le navire.** Livrée enfilée, la figure prend ses teintes et ses dorures, sans rien choisir ni
  poser. Sans livrée, pas de peinture : elle est sculptée dans le bois du bloc qui la porte (quatre tons), avec un peu de
  dorure usée. Gabin trouvait la première version, toute en couleurs, trop peu réaliste.
- Un navire déjà à flot n'en reçoit pas : son équipage la pose lui-même.

## Comment

- `scripts/sculpter_proues.py` sculpte, peint et écrit tout ce que le jeu attend. Chaque figure devient un maillage
  que Forge lit comme un modèle de bloc : pas d'entité, donc rien à dessiner à chaque image, et la maquette du chantier
  la montre sans une ligne de plus.
- `scripts/batir_navires.py` la met à l'étrave de chaque plan. Trois petits navires gagnent une case à l'avant ; la
  petite voile de beaupré de la frégate et du trois-mâts avance, sinon elle cachait la figure.
- `client/season/Figurehead.java` choisit l'image peinte pour la livrée du navire : le script en peint sept par figure.
- Essai : `scripts/essai_monde.py <jar> <dossier> --joueur --proues` (`COURT=couleurs` : les livrées seulement).

## Projets libres regardés

Aucun modèle repris : les figures sont dessinées ici. GeckoLib (MIT) est inutile pour un objet qui ne bouge pas.
