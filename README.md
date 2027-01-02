# Waterline

Mod Minecraft de **combat naval** : on construit son bateau en blocs, un boulet perce la coque
sous la ligne de flottaison, l'eau entre compartiment par compartiment, le navire gîte et
finit par sombrer avec son équipage.

> **Où en est-on ?** Les cales se remplissent pour de vrai. Les voiles et le gouvernail marchent
> dans l'essai automatique, et attendent comme l'ancre leur premier essai par un joueur. Deux ports
> proposent trois contrats, achètent et vendent six marchandises dont les prix bougent. Les canons tirent, la pompe vide
> les cales, un naufrage s'annonce à tous, et des îles se prennent, se défendent et se couronnent.

## Jouer en solo

Il faut Minecraft Java **1.20.1** et le lanceur officiel.

1. Installer [Forge 1.20.1, version 47.4.2](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.20.1.html),
   puis lancer le jeu une fois avec le profil Forge, et le quitter.
2. Mettre trois fichiers dans le dossier `mods` de Minecraft (`%appdata%\.minecraft\mods` sous
   Windows, `~/Library/Application Support/minecraft/mods` sous macOS, `~/.minecraft/mods` sous
   Linux) :
   - `waterline-forge-….jar`, depuis les [versions publiées](https://github.com/GabinSMD/rise-of-isles/releases) ;
   - [Valkyrien Skies 2.4.11 pour Forge](https://cdn.modrinth.com/data/V5ujR2yw/versions/pOkdwuUh/valkyrienskies-120-2.4.11.jar) ;
   - [Kotlin for Forge 4.12.0](https://cdn.modrinth.com/data/ordsPcFz/versions/Zsh14XeQ/kotlinforforge-4.12.0-all.jar).
3. Relancer le profil Forge et créer un monde **créatif, superplat, commandes autorisées**.
4. Pour un premier navire tout prêt : monter à une quinzaine de blocs au-dessus du sol, se poser
   sur un bloc, regarder vers le nord et taper `/naval testhull rigged`. La commande **remplace le
   terrain** devant soi, sur 51 blocs de large et 114 de long.

Ne pas installer Eureka : il redresse les navires, et empêcherait Waterline de les faire gîter.

**Sur un Mac à écran Retina**, le jeu calcule l'image à la taille de la fenêtre, pour chauffer moins
et rester fluide. Pour une image plus fine, mettre `pleine_definition = true` sous `[affichage]` dans
`config/waterline-client.toml`, puis relancer le jeu.

### Les écrans du jeu

Accueil, menu pause, inventaire, coffres, fours, établis, options, chat, liste des joueurs : tout Minecraft prend les
lettres du launcher. Des cartes sombres, le monde visible derrière, et les objets du jeu
par-dessus. Rien à installer ni à régler.

- À l'accueil, **Prendre la mer** mène droit au serveur que le launcher a inscrit, et dit combien de
  joueurs y sont.
- Le menu pause et l'inventaire ouvrent la **carte**, le **contrat**, la **couronne**, l'**équipage**, le **rang**, le **renom** et la **parure**.
  L'inventaire montre aussi la bourse.
- Le menu pause propose quatre **couleurs** : noir goudron, bordeaux, rhum et vert profond. Le choix se voit
  aussitôt et reste sur l'ordinateur du joueur, sous `[affichage]` dans `config/waterline-client.toml`.
- La police de Minecraft reste dans son monde : pancartes et noms au-dessus des têtes.
- Un pack de ressources du joueur peut passer devant : le placer au-dessus de « Rise of Isles » dans
  *Options, Packs de ressources*.

Aucune image de Minecraft n'est dans ce dépôt, même recolorée : le mod repeint celles du jeu installé,
au chargement.

### Bâtir et mener son navire

Une coque qui flotte est un **volume d'air fermé** : il lui faut un pont, et des cloisons pour ne
pas tout perdre à la première brèche. Une coque pleine coule.

| Bloc | Recette | Usage |
|---|---|---|
| **Barre** | une vergue entourée de 4 planches, en croix | Clic droit : assemble tout ce qui la touche, puis s'assoit derrière la roue. Les touches gauche et droite tournent, un cran par pression, et la barre reste où on la laisse. Accroupi + clic droit : rend le navire au monde. Le bloc derrière la roue, où l'on se tient, doit rester libre |
| **Mât** ×3 | 3 planches en colonne | Porte la vergue |
| **Vergue** ×3 | 3 planches en ligne | Clic droit : hisse ou affale la toile suspendue dessous |
| **Voile** ×6 | 6 laines, sur deux lignes de trois | À suspendre sous une vergue, 8 blocs au plus. La laine seule marche aussi, deux fois moins bien |
| **Gouvernail** | 2 planches et un lingot de fer, en colonne | Se mène depuis la barre, ou d'un clic droit : tribord, accroupi : bâbord. Sans vitesse, il ne fait rien |
| **Ancre** | 6 lingots de fer : `I I`, `III`, ` I ` | Clic droit : mouille ou relève |

Le navire avance **devant la barre** : placez-vous à l'arrière, face à l'étrave, et posez-la. Tout est dans l'onglet créatif **Rise of Isles**.

Arrêtent l'eau : planches, blocs pleins, escaliers, dalles, portes et trappes **fermées**. La
laissent passer : torches, tapis, vitres, barrières, portes ouvertes.

Pour désassembler, le navire doit être droit et tourné face au nord, à l'est, au sud ou à l'ouest,
à 10° près.

### Le monde Rise of Isles

À la création du monde, choisir le type **Rise of Isles** (onglet Monde), et la graine qu'on veut.
Une mer sans fin et sans régularité : des archipels serrés, des îles seules au large, des îles espacées de cinq à dix
minutes de voile, de 220 à 1 000 blocs de large. De loin en loin, une très grande île de deux kilomètres, avec sa
chaîne de montagnes et ses fleuves. Chacune
a son relief, sa végétation et son nom, tirés de la graine : volcan, montagne enneigée, plaine fleurie,
désert, mangrove, atoll… Le nord est froid, le sud est chaud, et tous les biomes de surface de Minecraft
1.20.1 y sont. Les arbres sont d'ici : cocotiers penchés, fromagers à contreforts, baobabs, saules pleureurs,
pins couchés par le vent, en bosquets et en clairières. Des rivières remontent au fond des vallées. Les côtes ont des criques où cacher un navire, des pitons en mer et des arches, et
chaque île a deux espèces de bêtes bien à elle. **Toutes les îles sont à prendre** : leur mât se dresse quand on approche.

**Port-Braise** et **Fort-Galet** sont déjà bâtis sur deux îles voisines, et restent à tout le monde.
Port-Braise est le repaire : maisons de bois aux étages en surplomb, taverne sous un mât de navire, chantier
naval, et **le Nid**, un amas d'épaves empilées où l'on habite. Fort-Galet est la ville coloniale : murs
ocre et tuiles rouges, église, et un **grand fort en étoile** les pieds dans la mer. Un long ponton où
s'amarrer et un grand voilier à demeure dans chacun. Leurs habitants vaquent à leurs affaires, et un clic droit les fait parler : conseils, prix du
moment, contrats à prendre. On arrive sur le ponton de Port-Braise, la ville devant soi. Ni Nether ni
End : les distances comptent.

Pas besoin d'échelle pour embarquer : **main vide, clic droit sur la coque**, depuis le quai, un canot ou
l'eau. Seulement sur un navire à soi, à son équipage ou à personne.

Sur un serveur : `level-type=waterline\:archipel` dans
`server.properties`, avant le premier démarrage.

**La carte des mers** s'ouvre avec la touche **N**, ou par le bouton **Carte** du menu pause et de l'inventaire.
Elle montre les îles et qui les tient, les ports, ses navires et soi, jamais les autres joueurs. Une île que
personne n'a découverte n'y a que sa côte et un « ? ».

L'archipel est aussi dessiné dans le dossier `carte` de la sauvegarde. Pour voir celle d'une graine sans lancer
le jeu :

```bash
./gradlew :core:carte --args="2017 /tmp/carte"
```

### L'arrivée d'un nouveau joueur

Sur un serveur, on accepte d'abord **les règles**, puis le maître du port guide jusqu'à la première paie : lui
parler, prendre un courrier, avoir de quoi naviguer, ouvrir la carte, livrer. L'étape du moment et une flèche restent
dans un coin de l'écran. Sur l'île de départ, une barque attend à chaque ponton : `/barque` montre le chemin.
`/guide` relit les règles, `/guide ranger` et `/guide reprendre` cachent ou rendent le guide.

Règles, avis et prime se règlent dans `serverconfig/waterline-accueil.toml`, dans le dossier du monde, serveur
arrêté. Augmenter `edition` fait accepter les règles de nouveau à tout le monde. L'avis sur ce que le serveur
note n'apparaît que si GriefLogger est installé.

### La rade et la barque

Autour de l'île de départ, les navires restent au large et l'on finit à la rame. On jette l'ancre dans **la rade**,
où personne ne tire et où le navire est protégé. Plus près, un courant le ramène en mer.

Accroupi, un clic sur l'ancre, mains vides, met **la barque** à l'eau : cinq places, plus rapide à deux rameurs.
Vide le long du bord, elle est hissée toute seule. Sans navire, le **passeur** du ponton prête une barque, ou mène à
Port-Braise et en ramène, sans marchandises.

Distances, places et traversée se règlent dans `serverconfig/waterline-mouillage.toml`, dans le dossier du monde,
serveur arrêté.

### Ports et contrats

Pour essayer tout de suite : `/naval testhull ports`, comme au point 4 ci-dessus. La commande pose
en plus **Port-Braise** derrière le quai et **Fort-Galet** à l'autre bout du bassin. Ailleurs, un
opérateur fonde un port sur n'importe quel rivage, tourné vers la mer, avec `/naval port braise` et
`/naval port galet`. Refaire la commande déménage le port.

Dans un monde ouvert avant la 0.11.0, les ports n'ont que leur tableau et leur quai, et rien ne bouge tout
seul. `/naval port batir` élève les deux villes autour, sans toucher à ce que des joueurs ont construit : une
maison dont la place est prise n'est pas bâtie, et le compte rendu le dit.

Dans un monde dont les ports datent d'avant la 0.16.0, `/naval port rebatir confirmer` les démonte et les
rebâtit avec les ouvrages d'aujourd'hui. Le terrain redevient celui du générateur là où le port se tenait, et
nulle part ailleurs : contrats, tableau, mât, caisses et constructions voisines restent. **Sauvegardez le monde
avant**, il n'y a pas de retour en arrière. Un coffre qui n'est pas vide arrête tout, sans rien toucher.

Clic droit sur le tableau : trois contrats y sont toujours affichés. On en prend un à la fois, rien
n'expire, et y renoncer ne coûte rien.

| Contrat | À faire | Payé |
|---|---|---|
| **Courrier** | Porter 3 à 5 lettres à l'autre port, comme on veut | 20 doublons, plus 4 par 100 blocs |
| **Cargaison** | Poser 6 à 10 caisses à bord et amener le navire à moins de 40 blocs du tableau, donc n'importe où le long du ponton d'en face. Chaque caisse pèse 200 kg | 40 à 50 doublons, plus 10 par 100 blocs |
| **Épave** | Repêcher 4 caisses, entre 3 et 12 blocs de fond, repérables à leurs bulles, et les rapporter | 60 doublons |

`/contrat`, ouverte à tous, montre le contrat en cours, avec une boussole vers la prochaine caisse ou le port
d'arrivée. On y livre à quai, ou on y renonce depuis la mer. `/contrat cap` dit la même chose en une ligne. Les doublons sont des objets : ils se transportent et se perdent.

### Comptoir

Bouton **Comptoir** du tableau. Un port vend ce qu'il produit et achète le reste : il faut traverser. L'écran
montre le prix du moment dans les deux ports, et si le cours monte ou baisse.

| Marchandise | S'achète à | Se vend à | Prix courant, à la caisse |
|---|---|---|---|
| **Sucre** | Port-Braise | Fort-Galet | 12, puis 22 |
| **Fer** | Port-Braise | Fort-Galet | 18, puis 32 |
| **Rhum** | Port-Braise | Fort-Galet | 26, puis 47 |
| **Bois d'œuvre** | Fort-Galet | Port-Braise | 14, puis 25 |
| **Étoffes** | Fort-Galet | Port-Braise | 20, puis 36 |
| **Épices** | Fort-Galet | Port-Braise | 32, puis 58 |

- **Les cours bougent seuls**, jusqu'à 15 % de part et d'autre, en une demi-heure ou plus.
- **Une nouvelle toutes les 45 minutes**, annoncée à tous : un port manque d'une marchandise et la paie moitié
  plus cher, ou en a reçu trop et la vend 30 % de moins. La meilleure route change donc sans cesse.
- Chaque caisse achetée fait monter le prix de 3 à 6 %, chaque caisse vendue le fait baisser d'autant : les
  marchandises les plus chères bougent le plus vite. L'effet s'efface de moitié en 40 minutes.
- On vend ce qui est **posé à bord** de son navire ou de celui de son équipage, à quai. Une caisse
  appartient à qui l'a : volée au large, elle se vend.
- Le port vend aussi planches, voiles, fer, vivres et armes. Le canot est offert.

`/comptoir cours`, ouverte partout, donne les prix des deux ports. `/comptoir acheter`, `vendre` et `prendre`
font la même chose que l'écran, devant le tableau. Prix, cours et nouvelles se règlent dans
`serverconfig/waterline-commerce.toml`, dans le dossier du monde, serveur arrêté.

### Le marché d'une île

L'équipage qui tient une île y monte un marché : `/ile marche`, ou le bouton au pied du mât, 100 doublons. On clique le sol
là où sera le comptoir ; il faut 13 blocs sur 7, à peu près plats. Un marché par île.

- **Le marchand** vend deux marchandises et achète les quatre autres, à des prix propres à son île. Il prend aussi les
  caisses à bord d'un navire mouillé dans ses eaux. De temps en temps, l'île a une envie et la paie 30 % de plus.
- **Entre marins** : un clic sur un objet de son sac le met en vente ou en commande autant, au prix choisi. Tout est
  payé d'avance ; ce qu'on gagne se retire dans n'importe quel marché.
- **Les autres marchés** : leurs prix, leur cap et leur distance, dans la fenêtre ou avec `/ile marches`.
- L'équipage de l'île touche 5 % sur les affaires des autres, 100 doublons par jour au plus.
- Trêve à 12 blocs autour. Le marché reste debout quand l'île change de main, et ferme pendant une bataille.

`/ile marche demonter` le range. Réglages : `serverconfig/waterline-marches.toml`, serveur arrêté. Règles et choix :
`docs/superpowers/specs/2026-12-29-marches-des-iles.md`.

### Les phares

La carte (touche N) montre les navires que les phares ont vus passer, **avec deux minutes de retard** : on sait où un
navire était, pas où il est. Le signe pâlit, puis s'efface six minutes plus tard.

- **Phares publics** : un par port, et un sur une île sauvage sur quatre. Tout le monde lit ce qu'ils voient.
- **Phare d'équipage** : `/ile phare`, ou le bouton au pied du mât, 150 doublons. Lui seul lit ce qu'il voit. Un par île,
  trois allumés à la fois.
- **Passer discrètement** : un petit navire, la moitié de la toile rentrée, ou une tempête. Le cercle de points, sur la
  carte, dit jusqu'où un phare voit un grand navire.
- Celui qu'un phare voit en est prévenu aussitôt.

`/ile phares` donne la liste en mots, `/ile phare demonter` range le sien. Réglages :
`serverconfig/waterline-phares.toml`. Règles et choix : `docs/superpowers/specs/2027-01-01-phares.md`.

### Chantier naval

Un marchand tient un étal près des quais, dans chaque port et sur l'île de départ. Il montre neuf navires en 3D : on les
tourne à la souris, la molette approche. Le charpentier de Port-Braise, le maître du port et `/chantier` ouvrent le même écran.

| Navire | Canons | Marins | Plan | Construction |
|---|---|---|---|---|
| **Yole** (11 blocs) | 0 | 1 à 2 | 10 | 5 |
| **Pinasse** (21) | 0 | 1 à 3 | 30 | 20 |
| **Sloop** (27) | 4 | 2 à 4 | 100 | 200 |
| **Cotre** (50) | 6 | 3 à 6 | 150 | 300 |
| **Brick** (45) | 0 | 2 à 5 | 250 | 150 |
| **Corvette** (45) | 10 | 4 à 8 | 400 | 500 |
| **Frégate** (54) | 16 | 5 à 10 | 600 | 750 |
| **Trois-mâts** (47) | 20 | 6 à 12 | 800 | 1000 |
| **Galion** (72) | 24 | 8 à 16 | 1500 | 1800 |

- Prix en doublons gagnés en jeu. Le plan s'achète une fois et reste au joueur ; chaque navire construit se paie.
- L'étal se monte tout seul là où il y a de la place, sans rien remplacer. Pour en choisir une autre : `/naval etal poser`.
- Le navire attend à l'ancre devant le port, ou dans la rade de l'île de départ, voiles hissées, et personne d'autre n'y
  touche. On monte, on lève l'ancre, on prend la barre. Il faut l'emmener avant d'en commander un autre.

Les prix se règlent, en pour cent, dans `serverconfig/waterline-chantier.toml`, dans le dossier du monde, serveur arrêté.

Chacun porte sa figure de proue, du goéland de la yole à la Victoire ailée du galion. Sculptée dans le bois du navire, elle prend d'elle-même les couleurs de sa livrée. Toutes se taillent aussi à l'établi :
des planches, deux pépites d'or et un objet propre à chacune. Un ornement : ni le poids ni la vitesse ne changent.

### Canon, pompe et naufrage

Pour essayer tout de suite : `/naval testhull canons` lance un navire armé, une cible par son
travers, et vous donne de quoi tirer.

| Objet | Recette | Au comptoir |
|---|---|---|
| **Canon** | 1 bloc de fer et 2 lingots au-dessus de 3 planches | 40 doublons |
| **Gargousse** ×2 | papier et poudre à canon | 6 les huit |
| **Boulet** ×2 | 1 lingot de fer | 6 les huit |
| **Pompe** | 2 lingots de fer entourés de 7 planches | 10 doublons |

1. Clic droit sur la pièce avec une à trois **gargousses** (plus loin, plus fort), puis un **boulet**.
2. Clic droit **main vide** : on s'assoit derrière. La vue suit le roulis du pont.
3. **Clic gauche** : feu. On ne pointe que de 15° de chaque côté, de 20° vers le bas comme vers le haut : de près, visez la flottaison.
4. Clic droit main vide pour nettoyer, puis on recharge sans se lever. Onze secondes entre deux coups.

- Un boulet casse les **navires**, et les bâtiments d'une île **pendant sa bataille**. Le sol, les quais
  et les navires à quai ne craignent rien, et on ne tire pas depuis un port.
- L'eau arrête les boulets : on coule un navire en le touchant **à la flottaison**.
- La **pompe** vide la cale qui est sous elle. Garder le clic droit enfoncé pompe sans arrêt. Tant que la mer entre dans une petite
  cale, elle ne fait que gagner du temps : il faut boucher.
- Quand toutes ses cales sont sous l'eau, le navire est perdu. Le naufrage est annoncé à tous, avec le
  nom de qui l'a coulé, et l'épave n'a plus de maître : sa cargaison est à qui plonge la chercher.

### Îles et couronne

Toutes les îles se prennent, et la mer n'a pas de bord. L'équipage qui en tient le plus porte la
couronne. `/couronne` montre le classement et les îles connues les plus proches.

- **Île libre** : clic droit sur son mât, puis **Hisser**. Elle est à votre équipage.
- **Île tenue** : hisser commence un **blocus**. Gardez dix minutes un navire dans ses eaux, plus
  nombreux que les défenseurs, et la **bataille** est annoncée : le soir même à 21 h, ou le lendemain si
  c'est dans moins de deux heures.
- **Bataille** : tenez seuls le pied du mât deux minutes, en vingt minutes au plus. Amener plus de
  navires que le camp d'en face fait perdre le droit d'y compter.
- **On n'attaque pas des absents.** Si les défenseurs manquent le rendez-vous, il est remis d'un jour,
  une fois. Après une bataille, l'île a un jour de trêve.
- Une île rapporte 10 doublons par jour et en garde trois jours. Au-delà de **quatre îles**, chacune
  attend ses caisses de marchandise avant la fin de la semaine : 4 pour la cinquième île, 5 pour la
  sixième, et ainsi de suite. Elles se livrent **sur place**, à bord d'un navire dans ses eaux. Une île
  qui n'a pas son compte redevient libre.
- À partir de **cinq îles**, le meneur est une cible : une prime tombe sur ses navires, et les autres
  équipages peuvent s'allier contre lui en rejoignant un blocus.
- Une **saison** dure huit semaines et finit un soir, à 21 h, annoncée une semaine avant. Les dernières
  batailles se jouent, le roi est couronné, les îles se libèrent, et la suivante s'ouvre le lendemain.
  Équipages, navires, doublons et bâtiments restent. Le nom du roi est gravé sur une **stèle** dans les deux
  ports, et `/couronne palmares` les montre tous.
- Le meneur proclame une loi par semaine : `/couronne loi <texte>`.

**Protection.** Sur une île tenue, seul son équipage bâtit, casse et ouvre coffres et portes. La limite
est celle de ses eaux, au bloc près. Pendant la bataille, les deux camps peuvent casser ce qui est bâti
et vider les coffres, mais personne ne creuse le sol ; l'équipage de l'île, lui, reste chez lui. Une île
libre est à tout le monde.

**Retour en arrière.** Le serveur note chaque bloc d'une île avant qu'il change, quelle qu'en soit la
cause. Un opérateur peut donc annuler un assaut : les bâtiments et les coffres reviennent comme avant la
bataille, et l'île à qui la tenait. Ce que les joueurs ont emporté reste sur eux. Les notes sont gardées
quatorze jours.

Toutes ces valeurs se règlent dans `serverconfig/waterline-server.toml`, dans le dossier du monde.

### Les événements en mer

Seul ou à plusieurs, il se passe quelque chose toutes les cinq à dix minutes **passées en mer**. Rien n'arrive à
quai, à terre, ni autour des ports.

| Événement | Ce qui arrive | Ce qu'on y gagne |
|---|---|---|
| **Pirate** | Un trois-mâts à voiles noires prend le navire en chasse et tire par le travers | 40 doublons de prime, le coffre du capitaine, et son navire |
| **Convoi** | Deux marchands passent, en route vers un port. Ils ne tirent pas | Les caisses sur leurs ponts, à revendre au comptoir |
| **Tempête** | 45 secondes pour affaler, puis quatre minutes de vent et de houle. Une voile hissée se déchire peu à peu | On va plus vite, et des caisses dérivent ensuite |
| **Trésor** | Une bouteille à la mer, avec une carte | Un coffre enterré sous la croix, sur une île que personne ne tient. Deux pirates le gardent |
| **Kraken** | Rare. Des tentacules sortent le long de la coque, s'abattent sur le pont ou serrent jusqu'à ouvrir une voie d'eau. Quand ils sont tranchés, la tête monte par le travers | 60 doublons à chacun de ceux qui l'ont blessé, des caisses et une carte au trésor |
| **Serpent de mer** | Rare. Il tourne autour du navire, bondit par-dessus le pont, puis se dresse par le travers et crache. Le navire n'y perd rien | 50 doublons à chacun de ceux qui l'ont blessé, des caisses et une carte au trésor |
| **Équipage noyé** | La nuit ou dans la tempête. Des noyés montent par les flancs, puis leur capitaine, une ancre à la main. Au jour, ils s'effacent | 45 doublons à chacun, des caisses et une carte au trésor |

Et toutes les 20 à 35 minutes, un **appel** est lancé **à tout le serveur** :

| Appel | Ce qui attend là | Ce qu'on y gagne |
|---|---|---|
| **Épave au trésor** | Un navire éventré sur un haut-fond : un mât et des lambeaux de voile dépassent de l'eau. Trois coffres, des noyés à chaque ouverture | 90 doublons, des caisses, de la poudre, de l'or et une carte au trésor |
| **Cargaison abandonnée** | Un navire marchand qui dérive, sans personne | Huit caisses, ou le navire entier pour qui prend la barre |
| **Naufragé** | Un homme seul sur un radeau : sa fumée se voit de loin. Personne à combattre | Au premier qui lui parle, à son choix : 50 doublons, ou la carte de son magot |
| **Grande foire** | Un port, montré sur la carte, paie une marchandise deux fois son prix pendant 25 minutes | Le prix baisse à chaque caisse vendue, par qui que ce soit : les premiers font la meilleure affaire |
| **Course en mer** | D'une bouée verte à une bouée rouge, 700 blocs. Le chronomètre de chaque navire part quand il quitte la première | 80 doublons au plus rapide, à partager à bord, et 15 à chaque joueur qui finit. On recommence tant qu'on veut |
| **Vaisseau fantôme** | À la tombée de la nuit seulement. Un navire bleu dans la brume, un équipage de noyés, puis leur capitaine. Au jour, il disparaît | 60 doublons à chacun de ceux qui se sont battus, des caisses, une carte au trésor, et le navire à prendre |
| **Galion chargé d'or** | Il traverse l'archipel, escorté par une frégate de la Marine. La carte montre où il va et, dès qu'on l'a vu, où il est. Au bout de sa route, il est au port | 70 doublons à chacun de ceux qui l'ont attaqué, six caisses, le navire à prendre, et la Marine aux trousses |

La carte des mers montre un **cercle d'or** où chercher. Il se resserre deux fois, et l'endroit exact est donné à tous
dès que quelqu'un a trouvé. Après un coffre, un équipage attend une minute avant d'en ouvrir un autre ; les autres
équipages, non. Seul, on a donc tout ; à plusieurs, il faut tenir la place.

Sur les plages courent des **crabes de rivage**. Un coffre enterré sur quatre est gardé par le **grand crabe** au lieu
de pirates : quand il lève les pinces ou disparaît sous le sable, sortir du cercle ; quand il se ferme, attendre. Au
large, une **sirène** chante parfois : contre 25 doublons, un clic droit, elle donne une carte au trésor.

Pour vaincre un **kraken** : quand une ombre cerclée apparaît sur le pont, en sortir, puis frapper le tentacule tant
qu'il y repose. Celui qui serre la coque lâche si on le blesse assez. À la tête : canons, arcs, arbalètes. Trancher
des tentacules suffit aussi à le vaincre, sans canon. Seul, on en affronte trois ; il en vient un de plus par marin.

Pour vaincre un navire : le **couler**, sa cargaison remonte et flotte ; ou l'**aborder** et vaincre ses marins, puis
**prendre la barre** d'un clic droit. Il est alors à vous. La prime est la même.

`/mer`, ouverte à tous, dit ce qui est en vue et ce que montre la carte au trésor qu'on tient. La carte des mers
montre les pirates en rouge, les marchands en brun, et la croix des trésors.

Même sans événement, la mer est vivante : des **marchands** vont de port en port, et des **frégates de la Marine
royale** patrouillent. Elles attaquent les pirates et laissent les autres tranquilles. Qui attaque un marchand, ou voit sa
tête mise à prix 100 doublons ou plus, est pris en chasse. Les forbans le sont toujours. `waterline-trafic.toml` règle leur nombre et leur humeur.

Une voile déchirée se recoud d'un clic droit avec de la laine. Un opérateur lance un événement avec
`/naval evenement`. Fréquence, chances, vitesses, prime, butin, durée : tout se règle dans
`serverconfig/waterline-mer.toml`, dans le dossier du monde, serveur arrêté : en marche, Forge peut remettre le fichier
à ses valeurs d'origine. `actifs = false` éteint tout.

### Le vent

Le vent a un sens et une force, et il n'y a **rien à régler** : on hisse, on barre. Dans le dos, il pousse un peu plus ;
de côté ou de face, il ne freine jamais. À bord, un cadran le montre dans le coin de l'écran. Il se voit aussi dans les
pavillons, les voiles, la pluie, et en traînées sur l'eau. Pendant une tempête, il souffle fort et saute d'un bord à
l'autre. Le bonus se règle dans `serverconfig/waterline-mer.toml` ; chacun peut cacher le cadran ou les traînées dans
`config/waterline-client.toml`. Un opérateur le tient avec `/naval vent <d'où il vient, en degrés> [force]`.

### La longue-vue

Celle de Minecraft, vendue 8 doublons au comptoir. Visez un navire : sa fiche s'affiche à côté de la lunette.

| Distance | Ce qu'on lit |
|---|---|
| Jusqu'à 320 blocs | Pavillon ou nom, qui le mène, prime, cap et allure |
| Moins de 130 | Marins à bord, canons, état de la coque et eau dans les cales, cale vide ou pleine |
| Moins de 64 | Chaque marchandise, et le nombre de coffres, jamais ce qu'ils contiennent. Trous ouverts, vitesse à laquelle l'eau monte, et temps avant qu'il sombre |

Une île entre les deux cache le navire. Pirates et marchands se lisent comme les navires des joueurs.

### Vitesse et naufrage

Rien à régler à bord : **un petit navire est vif, un grand est lent et solide**, d'après sa seule masse. Plus de voiles
qu'il n'en faut n'y change rien. Une cale pleine de caisses coûte de 10 à 20 % de l'allure ; l'eau embarquée ralentit
bien davantage.

Une cale touchée se remplit peu à peu, si éventrée soit-elle, et les pompes du bord tiennent seules deux ou trois trous
dans une grande cale : une bordée isolée ne coule personne. On a donc le temps d'enfoncer un tampon, de pomper, ou de
fuir. Le navire sombre quand assez de cales sont noyées : des cloisons étanches le sauvent plus sûrement qu'une coque
épaisse.

Vitesse, virage, coût de la cargaison, débit des trous et temps de remplissage se règlent dans
`serverconfig/waterline-navires.toml`, dans le dossier du monde, serveur arrêté. Pour mesurer un navire sans personne à
bord, un opérateur a `/naval banc lancer|barre|caisses|trous`.

### Bêtes et plantes des îles

Des perroquets et des mouettes tournent autour des ports, des singes vivent dans les jungles, et des tortues géantes sur
les côtes chaudes. En mer, des dauphins rejoignent l'étrave, et parfois une baleine à bosse longe le navire, souffle et
saute. Mouettes et singes viennent d'Alex's Mobs ; sans lui, le reste marche quand même.

Ananas, piment, tabac, indigo et cochléaire poussent à l'état sauvage. Mûre, une plante se cueille d'un clic droit et
repousse. Le marchand d'un port achète la récolte par lots de 8, ou l'on en fait un ragoût, une salade ou un punch.
Les comptes se règlent dans `serverconfig/waterline-nature.toml`.
Le détail : `docs/superpowers/specs/2026-12-29-faune-et-flore.md`.

### Familiers

Un singe, un perroquet ou un bernard-l'ermite s'apprivoise avec un ananas, un piment ou une morue crue. Le singe rapporte
ce qui traîne et fait les poches sur ordre, le perroquet annonce ennemis et voiles, le bernard-l'ermite fouille les plages.
Le **sifflet** donne les ordres, la **cage** garde ou prête l'animal. Jamais de vol dans un port ni dans un coffre.

Réglages : `serverconfig/waterline-familiers.toml`, serveur arrêté. Règles et limites :
[Les familiers](docs/superpowers/specs/2027-01-01-familiers.md).

### Rang de saison

Contrats, commerce, trésors, pirates, batailles : tout ce qu'on réussit en mer donne de l'expérience, de
**Mousse** à **Légende**. Se répéter rapporte moins. `/rang` montre l'échelle et ses pièces en 3D : de
grands pavillons à hisser en haut d'un mât, un singe qui suit son maître, une tenue de flibustier, un manteau de capitaine, un
perroquet d'or, et trois livrées qui repeignent un navire et ses voiles. **De la décoration seulement.** Le rang repart de zéro à chaque saison ;
les pièces restent, portent son numéro et ne se regagnent plus. L'équipage du roi reçoit son propre pavillon.
Le site classe les marins de la saison ; sur Discord, `/capitaine` donne le rang et la Gazette annonce les Légendes.

Vitesse et affichage se règlent dans `serverconfig/waterline-rang.toml`, dans le dossier du monde, serveur arrêté.

### Les accessoires de pirate

Cache-œil, crochet, jambe de bois, tricorne, lanterne… Douze **vrais objets** qui se portent dans l'onglet **Parure**
(`/parure`) ou d'un clic droit. Ils se fabriquent, se trouvent dans un trésor, s'achètent au marché noir ou se gagnent au
rang. De la décoration seulement, mais ils s'échangent, se vendent et tombent à la mort. Règles et choix :
[`docs/superpowers/specs/2027-01-01-accessoires-de-pirate.md`](docs/superpowers/specs/2027-01-01-accessoires-de-pirate.md).

### Réputation

Le rang dit combien on a navigué, la réputation dit comment. Piller un marchand ou couler un innocent mène vers **Forban**
puis **Terreur des mers** ; vaincre des pirates et honorer ses contrats, vers **Corsaire** puis **Héros de la Marine**.
Port-Braise fait de meilleurs prix aux premiers et leurs semblables les évitent ; Fort-Galet choie les seconds. Aucun port
ne fait payer plus cher. Le nom se lit dans la discussion et au-dessus des têtes. `/reputation` montre tout, et la grâce
s'achète à Fort-Galet.

Points, prix et affichage se règlent dans `serverconfig/waterline-reputation.toml`, serveur arrêté.

### Équipages

`/equipage` ouvre l'écran de l'équipage : marins, pavillon, îles tenues et doublons à y toucher. On y fonde,
invite, rejoint et débarque ; les mêmes gestes se tapent (`/equipage fonder <nom>`, puis `inviter`, `rejoindre`,
`quitter`, `debarquer`). Contrat, couronne, équipage et rang passent de l'un à l'autre par leurs onglets, et s'ouvrent
aussi depuis la pause et l'inventaire. Huit marins au plus. Le
nom s'affiche devant celui du joueur, et deux membres d'un même bord ne se blessent pas.

Le capitaine nomme jusqu'à deux **quartiers-maîtres**, d'un clic sur le rôle d'un marin ou par `/equipage nommer <joueur>`.

Assembler un navire ou **prendre sa barre** (clic droit) en fait le vôtre. À quai, personne d'autre que
votre équipage ne peut y toucher, et le quai lui-même ne se démonte pas. Au large, tout est permis. Un
opérateur n'est jamais arrêté par ces protections.

### Les coffres de bord

Deux coffres se posent à bord, et nulle part ailleurs. On les fabrique, ou on les achète au comptoir.

| Coffre | Recette | Au comptoir | Pour qui |
|---|---|---|---|
| **Coffre d'équipage** | un coffre entre 2 lingots de fer, sur 3 planches | 12 doublons | Tout l'équipage, 54 places |
| **Coffre de marin** | un coffre et 1 lingot de fer | 6 doublons | Vous seul : 27 places au capitaine, 18 au quartier-maître, 9 au matelot |

Plus le navire est grand, plus il en porte : d'un coffre d'équipage sur une yole à huit sur un galion. Le capitaine et ses
quartiers-maîtres posent ceux de l'équipage. Un étranger peut en **forcer la serrure** en dix secondes, et l'équipage est prévenu.

Navire pris ou coulé, le coffre d'équipage est perdu. Vos affaires à vous, non : posez un coffre de marin sur le navire suivant, elles y
sont. Tout se règle dans `serverconfig/waterline-coffres.toml`, dans le dossier du monde.

### Des marins à engager

Seul en mer, on engage jusqu'à quatre marins à la taverne : timonier, gabier, canonnier, charpentier, sabreur. Le timonier mène
le navire d'un port à l'autre, le gabier s'occupe des voiles, le canonnier charge et tire, le charpentier rebouche la coque et
pompe, le sabreur défend le pont et suit à l'abordage. Ils se servent dans les coffres du bord : poudre, boulets, planches, laine.
La touche O, ou un clic droit sur l'un d'eux, donne les ordres ; `/ordres` aussi. Plus il y a de joueurs connectés dans l'équipage,
moins il y a de marins au travail. Réglages : `serverconfig/waterline-marins.toml`.

### Le lien avec le site, le launcher et Discord

Un petit service, la [capitainerie](capitainerie/README.md), relie les outils et porte le panel
d'administration. Le serveur s'y branche par `config/waterline-common.toml` ; sans réglage, la
liaison est éteinte et rien ne change en jeu.

Un joueur connecté à Discord dans le launcher voit son Minecraft se relier en entrant sur le serveur. Sinon,
`/lier`, ouverte à tous, donne le code à recopier sur le site ou Discord.

### Les droits de l'équipe

Avec [LuckPerms 5.4.102](https://modrinth.com/plugin/luckperms) sur le serveur, les rôles Discord Admin et Modérateur
donnent aussi des commandes en jeu, au compte Minecraft relié. Sans LuckPerms, rien ne change.

- Waterline crée deux groupes, `admin` et `moderateur`, et y tient l'équipe : un joueur ajouté à la main en
  sort dans la minute. Leurs commandes se règlent ensuite dans LuckPerms.
- **Modérateur** : `muet`, `parole`, `avertir`, `dossier`, la recherche de GriefLogger, `kick`, `ban`, `pardon`, `whitelist`, `tp`. **Admin** : en plus `naval`, `gamemode`, `give`,
  `clear`, `effect`, `time`, `weather`, `save-all`. Jamais `op`, `stop` ni `execute`.

### La modération

`/signaler <joueur> <raison>` est ouverte à tous. L'équipe a `/avertir`, `/muet <joueur> <30m, 2h, 7j ou toujours>
[raison]`, `/parole` et `/dossier`, en jeu comme au panel.

Touche K, ou `/panel` : la même équipe a son [panel en jeu](docs/superpowers/specs/2026-12-29-panel-equipe.md). Joueurs,
signalements et registre pour un modérateur ; le serveur et ses réglages en plus pour un admin.

Pour savoir qui a cassé un bloc ou vidé un coffre, à terre ou à bord, ajouter
[GriefLogger 2.0.1](https://modrinth.com/mod/grieflogger) côté serveur seulement, avec ses deux bibliothèques Knot 2.1.2 et YAML
Config 2.1.0 : `/grieflogger inspect` puis cliquer, ou `/grieflogger lookup user.Rival time.1h`. Il note aussi le chat
et les commandes : l'écran des règles le dit aux joueurs.

### Commandes

Réservées aux opérateurs, sauf `/signaler`, `/contrat`, `/comptoir`, `/chantier`, `/equipage`, `/ile`, `/couronne`, `/mer`, `/guide`, `/rang`, `/reputation`, `/parure`, `/barque`, `/ordres` et `/lier`.
`<id>` est le numéro donné à l'assemblage.

| Commande | Effet |
|---|---|
| `/naval testhull rigged` | Creuse un bassin et y lance un navire gréé. **Remplace le terrain** |
| `/naval testhull ports` | La même chose, avec un port à chaque bout. **Remplace le terrain** |
| `/naval testhull canons` | Un navire armé et une cible à couler. **Remplace le terrain** |
| `/naval fire <de> <vers> <gargousses>` | Tire un boulet sans canon, d'une position à une autre |
| `/naval port braise` ou `galet` | Fonde le port aux pieds du joueur, ou le déménage |
| `/naval port batir` | Élève les deux villes, dans un monde Rise of Isles ouvert avant la 0.11.0 |
| `/naval port rebatir confirmer` | Démonte les deux villes et les rebâtit dans leur dernière version |
| `/naval depart batir confirmer` | Pose l'île de départ en mer entre les deux ports, si son paquet de données est dans le monde |
| `/naval passeur poser` ou `retirer` | Place un passeur aux pieds du joueur, sur un ponton de l'île de départ, ou retire le plus proche |
| `/naval etal poser` ou `retirer` | Monte l'étal du port ou de l'île de départ devant soi, à la place de l'ancien, ou le retire |
| `/naval testhull mouillage` | Le même navire gréé, à flot là où l'on est, l'étrave devant soi. Ne creuse rien |
| `/naval testhull arme` | Le même, avec deux canons et une pompe |
| `/naval marin <métier>` | Engage un marin sans payer : `timonier`, `gabier`, `canonnier`, `charpentier` ou `sabreur` |
| `/naval marins` | Dit ce que fait chacun de vos marins |
| `/naval ile <id> <nom>` | Dresse le mât d'une île à prendre, aux pieds du joueur |
| `/naval bataille <id>` | Commence tout de suite la bataille d'une île bloquée |
| `/naval restaurer [assaut\|defaire] [île]` | Seul : dit où en est l'île. `assaut` : annule le dernier assaut, blocs et pavillon. `defaire` : annule le dernier retour en arrière. Sans nom, l'île où l'on est |
| `/naval restaurer minutes <n> [île]` | Remet les blocs comme il y a `n` minutes, à cinq minutes près, sans changer qui tient l'île |
| `/naval evenement pirate\|convoi\|tempete\|tresor\|kraken\|serpent\|noyes [joueur]` | Lance un événement de mer autour d'un joueur |
| `/naval evenement epave\|cargaison\|rescape\|foire\|course\|fantome\|galion` | Lance un appel à tout le serveur |
| `/naval evenement calme` | Arrête la tempête, renvoie les monstres et oublie l'appel en cours |
| `/naval escorte dauphins\|baleine [joueur]` | Appelle des dauphins ou une baleine autour du navire en route d'un joueur |
| `/naval couronner` | Finit la saison maintenant. **Libère toutes les îles** |
| `/naval experience <joueur> <points>` | Donne de l'expérience de saison |
| `/naval reputation <joueur> <points>` | Fixe la réputation, de -100 à 100 |
| `/reputation`, `/reputation grace` | Montre la réputation, achète la grâce à Fort-Galet |
| `/naval decouronner` | Reprend la saison qu'on vient de finir, pavillons compris, tant que la suivante n'a pas commencé |
| `/naval testhull` | Petite coque sans voile, posée presque au fond |
| `/naval debug [id]` | Gîte, vitesse, cap, voilure, eau dans chaque cale |
| `/naval breach <id>` | Perce la première cale |
| `/naval disassemble <id>` | Rend le navire au monde |
| `/naval scuttle <id>` | Supprime le navire et ses blocs |

## Pourquoi ce mod existe

L'écosystème Valkyrien Skies sait déjà faire naviguer une structure de blocs et lui accrocher
des canons. **Aucun de ces mods n'a de modèle de dégâts naval** : chez VS2 comme chez Eureka,
un navire troué flotte exactement aussi bien qu'un navire intact.

C'est le trou que Waterline remplit, et c'est son seul argument d'existence.

## État — 2026-12-27

**684 tests verts** (646 pour le cœur et le launcher, 12 pour la couche Minecraft, 26 pour la
capitainerie), et
l'inondation fonctionne pour de bon sur le serveur. Une coque percée sous la flottaison se
remplit, sa cloison étanche tient, la poussée tombe de 26 % et le centre de carène se déporte
de 1,12 m — le tout mesuré en jeu, pas simulé en test.

Ce qui n'a **pas encore** été vu tient en une phrase : **tout ce qui demande un navire flottant
librement**. Les coques d'essai reposent sur le fond, et un navire posé ne gîte pas, n'avance
pas et n'obéit pas à la barre. Restent donc à voir la gîte, la nage dans l'eau de cale et son
horizontalité, et la navigation à la voile.

| Jalon | État |
|---|---|
| **1 — `naval-core`** | ✅ 80 tests. Compartiments, brèches, inondation, flottabilité |
| **2 — Liaison VS2** | ✅ **validé en jeu.** Inondation, cloisons, hydrostatique |
| **3 — `bilge_water`** | ✅ 13 tests. Blocs d'eau réels dans la cale, peinture différentielle |
| **Launcher L1 — cœur pur** | ✅ 65 tests. Manifeste signé, réconciliation, ligne de commande |
| **Launcher L2 — installation** | ✅ 61 tests. Produit un `.minecraft` complet et jouable |
| **Launcher L3 — fenêtre** | 🚧 installe, met à jour et ouvre le jeu. La session Microsoft attend l'accord de Mojang ; d'ici là, le lanceur Minecraft prend le relais. Il se met à jour seul. Installeur Windows fait, `.dmg` et `.deb` à faire |
| **4 — Navigation** | 🚧 11 tâches sur 12. Voilure, barre, gouvernail, ancre. **Essai en jeu à faire**, avec `/naval testhull rigged` |
| **5 — Artillerie** | 🚧 cœur pur : 69 tests. Pièce, cycle, pointage, balistique, pénétration. **En jeu** : canon, pompe et naufrage, essayés par un vrai client. Un seul calibre |
| 6 — contre-jeu | à venir |
| **Archipel** | 🚧 type de monde sans fin, noms et climats, carte. Vérifié sur un vrai serveur, essai par un joueur à faire |
| **Ports et contrats** | 🚧 deux ports, trois contrats, doublons. Traversée chargée réussie dans l'essai automatique, essai par un joueur à faire. |
| **Comptoir et équipages** | 🚧 trois marchandises à prix variable, fournitures, équipages, port abrité. Achat, traversée et vente réussis dans l'essai automatique |
| **Îles et couronne** | 🚧 prise, blocus, bataille, entretien, saison, loi. Prise et couronnement réussis dans l'essai automatique ; une vraie bataille demande deux joueurs |
| **Chantier naval** | 🚧 neuf navires à acheter, aperçu 3D. Achat, construction et navigation réussis dans l'essai automatique. Les prix restent à juger en jouant |
| **Rang de saison** | 🚧 rang, pavillons, singe, tenue, manteau, livrées de navire. Réussi dans l'essai automatique. Le rythme reste à juger en jouant |
| **Réputation** | 🚧 cinq noms, prix des ports, pirates, grâce. Réussie dans l'essai automatique. L'équilibre reste à juger en jouant |

## Cible technique

Minecraft **1.20.1** + **Forge 47.4.2**, avec **Valkyrien Skies 2.4.11** et **Kotlin for
Forge 4.12.0** en dépendances — sans Eureka, dont le correcteur anti-gîte contredit
frontalement le modèle.

## Architecture

Quatre modules Gradle, séparés par des frontières strictes, et la capitainerie à côté.

- **`core`** — Java pur, **zéro import** Minecraft, Forge, VS2 ou JOML, vérifié par un test.
  Toute la physique navale, prouvée en JUnit sans lancer le jeu. C'est aussi l'assurance-vie
  du projet : si VS2 casse, le modèle survit intact.
- **`forge`** — la couche Minecraft : l'attachment branché sur `physTick`, le mixin qui
  intercepte la destruction de blocs, la commande de diagnostic.
- **`launcher`** — Kotlin. Installe et met à jour le pack chez les joueurs. Il n'importe
  **jamais** de code d'interface graphique, pour que remplacer sa peau ne coûte pas son
  squelette.
- **`launcher-ui`** — la fenêtre du launcher, en Compose. Elle dépend de `launcher`, jamais
  l'inverse.

## Démarrer

```bash
export JAVA_HOME=/usr/local/opt/openjdk@17   # macOS avec Homebrew
./gradlew test                                # les 648 tests du cœur et du launcher
```

Le module `core` ne demande qu'un JDK 17 — ni Minecraft, ni Forge. Le module `forge` télécharge
et décompile Minecraft au premier build : compter 5 à 15 minutes et environ 2 Go.

> **Gradle 8.1.1 est imposé**, pas choisi : ForgeGradle 6 échoue sous Gradle ≥ 8.6 sur
> `DefaultToolchainSpec`. C'est la version du MDK Forge 1.20.1.

### Essayer le jar sur un vrai serveur

```bash
python3 scripts/essai_serveur.py forge/build/libs/waterline-forge-0.67.0.jar
```

Installe un serveur Forge jetable avec Valkyrien Skies et vérifie qu'un navire que personne ne regarde
ne le ralentit pas. Avec `--joueur`, comme la CI à chaque PR, un vrai client rejoint le serveur, puis
lance, hisse, perce, rebouche et désassemble un navire. Le port 25575 doit être libre.
Avec `--joueur --rang`, il monte en rang, hisse ses pavillons, porte un singe et change de saison.

`scripts/importer_ile.py` reprend une construction d'un vieux monde (1.7.10 compris) pour en faire l'île de départ :
un paquet de données à poser dans `world/datapacks/`, jamais dans le dépôt ni dans le jar.
`scripts/essai_import.py` et `scripts/essai_depart.py` l'essaient.

`scripts/essai_barque.py`, avec `--joueur`, essaie la rade, la barque et le passeur autour d'une île inventée.

`scripts/essai_taverne.py` essaie les avis de recherche et le marché noir avec deux vrais clients, sans les fichiers de l'île.

`scripts/essai_monde.py … --joueur --phares` fait signaler deux navires, et vérifie qui l'apprend et quand.
`scripts/essai_marches.py` monte deux marchés et y commerce, avec deux équipages et deux vrais clients.

`scripts/essai_reputation.py`, avec `--joueur`, essaie la réputation avec deux vrais clients : combat, prix des ports et grâce.

`scripts/essai_habitants.py`, avec `--joueur`, essaie l'allure des habitants et la fenêtre de discussion dans un monde plat.
`scripts/habiller_habitants.py` redessine leurs apparences.

`scripts/essai_quetes.py`, avec `--joueur --ile <paquet>`, joue toutes les quêtes d'une île de départ avec un vrai client.
`scripts/peindre_crabe.py` repeint les crabes.

`scripts/essai_monde.py` prend les mêmes arguments et essaie le monde Rise of Isles : ports, îles,
mâts, chenaux, carte et temps de génération.
Avec `--joueur --conquete`, un vrai client prend six îles de ce monde, les ravitaille par mer, puis
porte la couronne après un redémarrage.
Avec `--joueur --mer`, il combat et prend un pirate, pille un convoi, essuie une tempête et déterre un trésor.
Avec `--joueur --appels`, il cherche l'épave au trésor, ouvre ses coffres, puis monte sur le navire abandonné.
Avec `--joueur --course`, il secourt le naufragé, lit les prix de la foire et court d'une bouée à l'autre.
Avec `--joueur --fantome`, il réveille le vaisseau fantôme et abat son capitaine.
Avec `--joueur --galion`, il rejoint le galion et sa frégate, s'en prend à eux et touche sa part.
Avec `--joueur --galion-canon`, il le coule, puis essuie le feu de sa frégate.
Avec `--joueur --kraken`, le kraken attaque son navire, et il en vient à bout au sabre, à l'arc et au canon.

Avec `--joueur --coffres`, deux marins posent leurs coffres à bord, puis l'un force celui de l'autre.

Avec `--joueur --monstres`, il affronte le serpent, l'équipage noyé et le grand crabe, puis parle à la sirène.
`--monstres=crabe,sirene` n'en joue que deux.
Avec `--joueur --faune`, il croise les bêtes de passage, cueille et vend. `MODS=<dossier>` y ajoute Alex's Mobs et Citadel.
Avec `--joueur --carte`, il ouvre la carte des mers, la déplace et y retrouve ses îles et son navire.

### Ouvrir la fenêtre du launcher

```bash
./gradlew :launcher-ui:run                               # depuis le dépôt
./gradlew :launcher-ui:jarUnique -Pcible=macos-x64       # un seul jar, à lancer avec java -jar
```

L'adresse du pack se donne à la construction, avec `-PpackUrl=https://…/manifest.json` ou une ligne
`packUrl=…` dans `~/.gradle/gradle.properties`. Sans elle, la fenêtre s'ouvre et dit que le serveur
est injoignable.

Cibles : `macos-x64`, `macos-arm64`, `windows-x64`, `linux-x64`, `linux-arm64`. Il faut Java 17 et le
lanceur Minecraft, déjà ouvert une fois. « Prendre la mer » pose Forge et les mods, ajoute
l'installation **Rise of Isles** au lanceur Minecraft et l'ouvre ; il reste à cliquer sur Jouer. Le jeu
vit dans son propre dossier, les mondes et les mods habituels n'y sont pas mêlés. Ce que dit la
fenêtre dans chaque cas : `./gradlew :launcher-ui:test`, puis `launcher-ui/build/apercus/`.

Avec `-PmicrosoftClientId=…`, le numéro d'une application enregistrée chez Microsoft et
[admise par Mojang](https://aka.ms/mce-reviewappid), le lanceur Minecraft n'est plus nécessaire : le
joueur se connecte une fois dans son navigateur, puis « Prendre la mer » ouvre le jeu sur le serveur.
Il faut toujours un compte qui possède Minecraft : Java Edition.

Dans l'onglet **Réglages**, **Image du jeu** a trois niveaux : Léger, Équilibré et Beau. À la première installation, le
launcher prend Léger avec 8 Go de mémoire ou moins, ou quatre processeurs logiques ou moins. Il baisse alors les
effets, demande 2 ou 3 Go au lieu de 4, et n'installe pas les mods marqués `"extra": true` dans le manifeste : n'y mettre que
des mods d'ambiance, absents du serveur. Un joueur qui a déjà ses réglages les garde.

L'onglet **Réglages** change aussi la mémoire du jeu, ouvre les captures d'écran et répare l'installation. Le
personnage de l'accueil est celui du joueur connecté, sinon du dernier qui a joué sur cette machine.

À l'ouverture, le launcher cherche sa dernière version et se met à jour seul, avant d'afficher sa fenêtre.
[Comment en publier une](infra/manifest/README.md#publier-une-nouvelle-version-du-launcher).
`python3 launcher-ui/essayer_maj.py <jar> <captures>` l'essaie en entier, sur une machine jetable.

Sur Mac, `launcher-ui/macos/construire.sh <jar> <dossier>` range ce jar dans « Rise of Isles.app ».
C'est elle qu'il faut ouvrir pour le vocal : macOS accorde le micro à l'application dont descend le
jeu, et le lanceur Minecraft ne le demande pas. Elle démarre donc ce lanceur elle-même, refuse d'en
rejoindre un déjà ouvert, et finit avec la partie. Il faut Java 17 et les outils Xcode.

Sous Windows, `launcher-ui\windows\construire.ps1 <jar> <JRE 17> <dossier>` en fait un installeur : un
seul fichier, sans Java à installer ni droits d'administrateur. Il faut un JDK 17 et
[NSIS](https://nsis.sourceforge.io). Il n'est pas signé : Windows prévient à la première ouverture,
*Informations complémentaires* puis *Exécuter quand même*. GitHub le construit et l'essaie à chaque
changement du launcher, sans adresse de pack.

### Installer un client en ligne de commande

```bash
./gradlew :launcher:install \
  --args="https://pack.example.org/files/manifest.json ~/waterline-client"
```

Télécharge Minecraft, ses ressources, pose Forge et les mods aux versions exactes du serveur.
Le manifeste est signé en ed25519 et vérifié avant toute écriture. Relancée, la commande ne
retélécharge rien. Elle demande Java 17 et **ne lance pas le jeu** : dans le lanceur officiel,
créer une installation Forge 1.20.1 dont le répertoire est `~/waterline-client`.

`pack.example.org` tient la place de l'adresse du pack, qui n'est pas publique : le serveur de test
n'est ouvert qu'à son équipe.

## Documentation

| Document | Contenu |
|---|---|
| [Feuille de route de l'écosystème](docs/superpowers/specs/2026-08-08-ecosysteme-pirate-roadmap.md) | L'ambition, 5 phases à portes |
| [Spec Waterline](docs/superpowers/specs/2026-08-08-waterline-design.md) | Compartiments, inondation, artillerie, gréement |
| [Spec du launcher](docs/superpowers/specs/2026-08-09-launcher-design.md) | Manifeste, réconciliation, authentification |
| [Spec serveur RP](docs/superpowers/specs/2026-08-08-serveur-rp-pirate-design.md) | Factions, îles, blocus |
| [L'archipel](docs/superpowers/specs/2026-12-27-archipel.md) | Le monde de jeu, ses règles, la carte pour les autres outils |
| [La carte des mers](docs/superpowers/specs/2026-12-28-carte-en-jeu.md) | La carte en jeu : ce qu'elle montre et ce qu'elle tait |
| [Ports et contrats](docs/superpowers/specs/2026-12-27-ports-et-contrats.md) | Ce qui est fait, ce qui attend une décision |
| [Conquête](docs/superpowers/specs/2026-12-27-conquete.md) | Du comptoir à la couronne, en trois étapes |
| [La fin d'une saison](docs/superpowers/specs/2026-12-29-saison-et-couronne.md) | Dernier soir, couronnement, trêve, stèle et palmarès |
| [Un marché sur chaque île](docs/superpowers/specs/2026-12-29-marches-des-iles.md) | Marchand, échanges entre marins, part de l'équipage, trêve |
| [Les phares](docs/superpowers/specs/2027-01-01-phares.md) | Qui voit passer quoi, avec quel retard, et comment y échapper |
| [Le chantier naval](docs/superpowers/specs/2026-12-29-chantier-naval.md) | Neuf plans à acheter, leurs prix, et où le navire attend |
| [Le rang de saison](docs/superpowers/specs/2026-12-29-rang-de-saison.md) | Ce qui rapporte, ce que donne chaque rang, et pourquoi rien n'aide au combat |
| [La réputation](docs/superpowers/specs/2026-12-29-reputation.md) | Ce qui fait un forban ou un héros, et ce que la mer répond |
| [La rade et la barque](docs/superpowers/specs/2026-12-29-rade-et-barque.md) | Où les navires mouillent, comment on gagne l'île de départ |
| [Des marins à engager](docs/superpowers/specs/2026-12-29-equipage-de-marins.md) | Métiers, solde, ordres et comportement des marins engagés |
| [Les coffres de bord](docs/superpowers/specs/2026-12-30-coffres-de-bord.md) | Combien par navire, qui les ouvre, et ce qu'un naufrage emporte |
| [Des ports vivants](docs/superpowers/specs/2026-12-28-ports-vivants.md) | Les deux villes, leurs habitants, l'arrivée et la montée à bord |
| [Des ports de pirates](docs/superpowers/specs/2026-12-28-ports-de-pirates.md) | L'allure des deux villes, leurs modèles, et comment les rebâtir |
| [Les familiers](docs/superpowers/specs/2027-01-01-familiers.md) | Ce que font singe, perroquet et bernard-l'ermite, et les limites du vol |
| [Le trafic en mer](docs/superpowers/specs/2026-12-30-trafic-en-mer.md) | Marchands et Marine royale, qui est recherché, et pourquoi un navire loin de tous ne coûte rien |
| [Capitainerie](docs/superpowers/specs/2026-12-27-capitainerie.md) | Le contrat d'échange entre le jeu, le site, le launcher, Discord et le panel |
| [Première inondation validée](docs/validation/2026-08-09-premiere-inondation.md) | Relevés en jeu, chiffres, pièges rencontrés |
| [Publication du manifeste](infra/manifest/README.md) | Estampiller, signer, publier |

Les plans d'implémentation vivent dans [`docs/superpowers/plans/`](docs/superpowers/plans/).
Chacun consigne en fin de fichier les écarts constatés à l'exécution — ils sont souvent plus
instructifs que le plan lui-même.

## Licence

**LGPL-3.0-or-later**, comme le déclare `mods.toml`. Le texte est dans [LICENSE](LICENSE) ; la
LGPL complète la GPL, dont le texte est dans [COPYING](COPYING).

Le relief des îles est adapté de [ReTerraForged](https://github.com/racoonman2/ReTerraForged), sous
licence MIT : [texte](core/src/main/resources/META-INF/LICENSE-ReTerraForged.txt).

Les proportions de quatre arbres viennent de
[Regions Unexplored](https://github.com/Apollounknowndev/RegionsUnexplored), sous licence MIT :
[texte](core/src/main/resources/META-INF/LICENSE-RegionsUnexplored.txt).

Les deux voiliers amarrés dans les ports, les épaves du Nid, les navires pirates, marchands et royaux et l'habit de leurs
marins viennent de
[Valkyrien Pirates](https://github.com/JSJBDEV/pirates), sous licence MIT :
[texte](core/src/main/resources/META-INF/LICENSE-ValkyrienPirates.txt). Les bâtiments sont dessinés ici, par
`scripts/batir_ports.py`.
