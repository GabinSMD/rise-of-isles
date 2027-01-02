# Les familiers

**Date** : 2027-01-01 · **Version** : 0.56.0, protocole 29, à renuméroter à la fusion

## Ce qu'on obtient

Un animal apprivoisé qui sert à quelque chose, un seul dehors à la fois, perché sur l'épaule gauche ou à vos côtés.

| Familier | Il mange | Son aptitude | On le trouve |
|---|---|---|---|
| Singe | Ananas | Rapporte ce qui traîne, fait les poches sur ordre | Jungles |
| Perroquet | Piment | Annonce ennemis, inconnus et voiles | Jungles et savanes |
| Bernard-l'ermite | Morue crue | Déterre de petites trouvailles sur les plages | Plages |

Tendez-lui sa friandise : une chance sur trois de l'apprivoiser. Il vient avec un **sifflet** : clic droit dans le vide pour
ses ordres, clic droit en visant quelqu'un pour y envoyer le singe. Une **cage** le garde, le prête ou le vend.

## Le vol : règles et limites

Le singe ne vole que sur ordre, sifflet pointé sur la cible.

- **À un joueur** : quatre objets au plus, d'une seule pile de son sac. Jamais la barre d'objets, l'armure, l'autre main,
  un objet qui ne s'empile pas ou qui porte un nom ou des données. Jamais rien dans un coffre.
- **Un vol toutes les dix minutes** par maître ; un joueur volé est tranquille **trente minutes**, envers tous.
- **Jamais** dans un port, sur la route neutre, sur l'île de départ, sur l'île de la victime hors assaut, ni dans son
  propre équipage.
- **Le volé peut se reprendre** : il est prévenu, le singe brille et court moins vite que lui. Un coup suffit : le singe
  lâche tout et boude deux minutes.
- **Réputation** : voler un honnête marin coûte deux points.
- **À un monstre ou un marin ennemi** : un objet ou un à trois doublons, une seule fois chacun. Les habitants ne sont
  jamais volés.

Au sol, il laisse ce qu'un joueur a jeté exprès, et laisse dix secondes d'avance à un autre joueur proche.

## Les choix qui comptent

- **Le perroquet parle sur une carte, pas au milieu de l'écran.** C'est la carte du vent, juste dessous : lui au centre du
  cadran, une flèche vers ce qu'il a vu, le nom, la distance et le côté. Corail pour un ennemi, or pour une voile, crème
  pour un inconnu. La flèche montre où c'était au moment du cri : il prévient, il ne piste pas.
- **L'animal n'est pas enregistré dans le monde.** Un registre (`PetLedger`) dit qui a quoi ; l'animal est refait près
  de son maître à la connexion, après une mort ou un voyage. On ne le perd donc pas, et il ne se dédouble pas.
- **Il ne meurt pas** tant qu'il a un maître : un coup le fait lâcher et bouder.
- **Tout se gagne en jouant.** Rien de la boutique ne donne un familier. Le rang Gabier remet un singe en cage, une fois par
  saison : le même que dans la jungle, donc sans avantage.

## Réglages

`serverconfig/waterline-familiers.toml`, serveur arrêté. `volerLesJoueurs = false` coupe le vol entre joueurs ;
`sauvages = 0` retire les animaux à apprivoiser. Portées, prises, délais et nombre de fouilles y sont aussi.

Joueur : `/familier`, `/familier renvoyer`, `/familier nommer <nom>`. Équipe :
`/naval familier donner <joueur> <singe|perroquet|ermite>`.

## Projets libres regardés

- [Furkin](https://www.curseforge.com/minecraft/mc-mods/furkin) (MIT) : chiens et chats surtout, rien sur les objets.
- [Practical Pets](https://modrinth.com/mod/practical-pets) (LGPL-3.0) : canard, rat, pigeon ; ni singe ni crabe.
- Alex's Mobs, déjà dans le pack : son capuchin ne ramasse ni ne vole.

Aucun ne connaît nos navires ni nos zones protégées. Code et modèles sont donc à nous.

## Essais

- `LarcenyTest`, sans Minecraft : qui peut être volé, quand, et combien.
- `scripts/essai_monde.py … --joueur --familiers`, avec deux clients. `FAMILIERS=singe,vol,perroquet,ermite,navire,sauvage,voile,poses`
  choisit les parties.
