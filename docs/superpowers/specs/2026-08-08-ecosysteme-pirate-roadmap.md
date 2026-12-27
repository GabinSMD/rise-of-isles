# Écosystème pirate — feuille de route

**Date** : 2026-08-08
**Mise à jour** : 2026-12-25, voir « Cap et décisions »
**Ambition déclarée** : un écosystème de mods façon NationsGlory, époque pirate, serveur
public potentiellement monétisé
**Équipe** : l'utilisateur pilote le game design et les tests ; Claude assure l'essentiel de
l'implémentation

**Documents sous cette feuille de route** :
- [Waterline — le mod naval](2026-08-08-waterline-design.md)
- [Serveur RP pirate](2026-08-08-serveur-rp-pirate-design.md)

---

## Cap et décisions — 25 décembre 2026

> Cette partie dit ce qui est **décidé** et ce qui n'est qu'une **proposition**. En cas de
> contradiction avec la suite du document, c'est elle qui a raison.

### Décidé par Gabin

- **Le but** : un serveur **semi-RP de type MMORPG**, en mer, avec un monde qui dure. Le mod en est
  le moteur, pas le produit fini.
- **L'origine** : le projet s'appelait « Conquest of Islands »
  ([annonce de 2017](https://minecraft.fr/forum/threads/conquest-of-islands.223216/), confirmée par
  Gabin). Il trouve ce nom trop long.
- **Carte blanche** pour mener le projet et créer un site.

### L'intention d'origine

Ce que disait l'annonce de 2017, noté pour mémoire. **Ce n'est pas une décision d'aujourd'hui.**

- Un serveur « Semi RolePlay / PVP Faction, moddé », avec un launcher fourni.
- **L'équipage est la base du jeu** : on le crée, on s'établit sur une île, on y bâtit et protège
  son village, on construit sa flotte et on se fait une notoriété.
- On peut conquérir les îles ennemies, et les cargaisons sont exposées aux autres pirates.
- Des « conseils de piraterie » se tenaient chaque week-end sur Discord.

L'écart avec nos documents : ils partent plutôt des pavillons que de l'équipage. À trancher avec
Gabin avant l'étape où les joueurs se regroupent.

### Décidé dans le cadre de cette carte blanche

Réversible : un mot de Gabin suffit.

- **Thème Amirauté** retenu pour la fenêtre de l'installateur (issue #3). La première version
  n'annonce que ce qui existe : ni canons, ni pompe, ni pavillons, ni gazette. La carte y est un
  décor.
- **Ordre des travaux** : l'essai en jeu de la navigation passe avant les canons.
- **La fenêtre de l'installateur attend** : tant qu'il n'y a pas de groupe de test, l'installation à
  la main décrite dans le README suffit.

### Proposé, à confirmer par Gabin

| Sujet | Proposition | Pourquoi |
|---|---|---|
| Nom du serveur | « Rise of Isles » (ROI), provisoire, en cours de vérification | Le mod, lui, garde le nom Waterline |
| Semi-RP | Nom de capitaine et pavillon obligatoires, jeu de rôle encouragé mais jamais exigé | Le RP strict demande une modération que l'équipe n'a pas |
| Taille | 10 à 20 joueurs sur invitation, puis ouverture selon la charge mesurée | La charge des navires est inconnue |
| Progression | Le capitaine gagne des **métiers et des droits** (tirer, commander, affréter), jamais des dégâts bonus | Un naufrage doit rester une affaire de coque et d'équipage, pas de niveau |
| Perte au naufrage | On perd la cargaison et le navire ; l'épave se pille ; un canot de départ est toujours offert | Il faut un enjeu sans exclure personne |
| Monnaie | Des doublons, objet réel qu'on transporte en cale | Se vole au canon |
| Raid hors ligne | Jamais : terre protégée, mer dangereuse | C'est ce qui vide les serveurs RP |

### Du mod au MMORPG, dans l'ordre

| Étape | Ce que le joueur peut faire | État au 25/12/2026 |
|---|---|---|
| 1. Le naufrage | Voir sa cale se remplir et couler | Inondation et cloison vues sur le serveur ; gîte et naufrage à voir par un joueur |
| 2. La navigation | Bâtir, hisser, barrer, mouiller | Le navire avance et vire dans l'essai automatique ; essai par un joueur à faire |
| 3. Le combat | Tirer, pomper, colmater, à plusieurs | Calculs du canon testés, rien en jeu |
| 4. Le commerce | Charger une cale, vendre ailleurs, se faire voler | Commencé le 27/12/2026 : deux ports et trois contrats, pas encore de vente |
| 5. Le capitaine | Nom, métiers, réputation, premières quêtes de port | Prévu |
| 6. Les îles | Tenir une île, bloquer un port, corsaire ou pirate | Prévu |
| 7. L'ouverture | Un monde public, modéré et sauvegardé | Prévu |

**Changement proposé par rapport à la suite du document** : le personnage (étape 5) passe **avant**
les territoires (étape 6). C'est ce qui fait revenir un joueur seul, alors que les îles demandent
déjà une population. Un « MMORPG » sans raison de revenir demain n'en est pas un.

Les portes entre phases (§4) ne changent pas. La prochaine est toujours la même : **voir un navire
se remplir et sombrer est-il amusant ?**

---

## 1. Ambition et réalité

NationsGlory n'est pas un mod : c'est un réseau commercial avec une équipe professionnelle,
des années de contenu accumulé, de la modération à temps plein et une infrastructure
d'exploitation. **Son fossé défensif est le volume de contenu et la communauté, pas une
trouvaille technique.**

Ce fossé-là n'est pas rattrapable par une personne, même très assistée. Le dire tôt évite de
construire une stratégie qui suppose le contraire.

**La stratégie viable est l'inverse : un différenciateur que personne d'autre n'a.**

Couler un navire existe déjà ailleurs : sur PirateCraft, il sombre quand il a perdu une certaine
part de ses blocs ([leur guide](https://piratemc.com/guides/ships)). Ce que nous n'avons trouvé
nulle part, c'est l'**eau qui entre par la brèche**, compartiment par compartiment, et le navire
qui gîte et s'enfonce à mesure. Waterline le fait. C'est étroit, c'est profond, et c'est exactement ce qui fait traverser internet à un
joueur.

Le mode d'échec classique de ce type de projet est connu : s'éparpiller sur huit
sous-systèmes, n'en polir aucun, ouvrir un serveur vide. **La discipline de cette feuille de
route est le report.**

---

## 2. Division du travail, honnêtement

| Ce que Claude fait bien | Ce que Claude ne peut pas faire |
|---|---|
| Écrire le mod, les tests, la doc | **Jouer.** Tester une bataille navale demande 4 humains |
| Concevoir l'architecture, lire des sources tierces | Sentir si le rythme d'un rechargement est amusant |
| Assembler et configurer des mods existants | Modérer une communauté, gérer un support |
| Diagnostiquer une régression, écrire un correctif | Décider ce que le serveur doit *être* |

**Le goulot d'étranglement n'est pas le code : c'est le playtest.** Le cœur du mod est une
courbe de sensations — vitesse d'inondation, cadence de tir, tenue à la gîte — et elle ne se
règle qu'en jouant, à plusieurs.

**Conséquence actionnable : constituer un petit groupe de playtest (4 à 6 personnes) avant
même que le mod soit fini.** C'est la ressource la plus rare du projet, plus rare que le
temps de développement.

---

## 3. La carte des briques

| Brique | Nature | Traitement |
|---|---|---|
| **Naval** — coque, inondation, canons, voile | **Différenciateur** | Écrit à la main, poli à fond |
| **Worldgen archipel** | Fondation | Assemblé (datapack / mod existant) |
| **Économie & fret** | Moteur | Écrit — c'est ce qui donne un objet à la piraterie |
| **Territoires** — îles, eaux, blocus | Moteur | Socle assemblé, couche navale écrite |
| **Progression & métiers** | Rétention | Écrit, mais tard |
| **Exploration** — trésors, épaves | Contenu | Reportable à l'infini |
| **Vie de port** — PNJ, quêtes | Contenu | Reportable à l'infini |
| **Infra & exploitation** | Commodité | Sous-estimée par tout le monde |

La **génération du monde** mérite une mention particulière : un serveur pirate joué dans un
monde vanilla, c'est de la marche à pied entrecoupée de mer. Il faut un archipel. C'est
fondamental, c'est l'une des briques les moins chères, et **tout se teste dedans** — donc
elle vient tôt malgré son faible coût.

---

## 4. Feuille de route

Chaque phase se termine par une **porte** : une question à laquelle il faut répondre avant
d'engager la suivante. Une porte qui répond « non » n'est pas un échec, c'est une économie.

### Phase 0 — Fondations

- Waterline v1, six jalons (voir sa spec, §9)
- Worldgen archipel, monde de test
- Constitution du groupe de playtest

**Porte** : est-ce que voir un navire se remplir et sombrer est **amusant**, pas seulement
impressionnant ? Si non, tout le reste s'écroule — et on l'aura appris pour quelques
semaines de travail au lieu de deux ans.

### Phase 1 — Preuve et mesure

- Batailles réelles à 4-6 joueurs, réglage des courbes
- **Mesure de charge CPU** : combien de navires simultanés avant que le TPS s'effondre ?
- Première vidéo montrable

**Porte** : le serveur tient-il le nombre de joueurs visé ? Voir §5, c'est le risque
technique le plus sérieux du projet et il doit être mesuré ici, pas découvert à l'ouverture.

### Phase 2 — Le moteur économique

- Cargo massique (un navire chargé est lent et flotte bas)
- Ports, prix variables, monnaie physique pillable
- Playtest du commerce **seul**, sans piraterie

**Porte** : transporter une cargaison est-il intéressant **avant** qu'on vous attaque ? Si le
commerce est une corvée, la piraterie n'aura rien à mordre.

### Phase 3 — Territoire et conflit

- Choix du socle factions après vérification d'API
- `waterline-rp` : eaux territoriales, blocus, lettre de marque, primes

**Porte** : un blocus produit-il la bataille rangée espérée, ou juste de l'attente ?

### Phase 4 — Rétention

- Métiers : charpentier de marine, canonnier, navigateur
- Paliers de navires, progression
- Exploration : cartes au trésor, épaves

**Porte** : un joueur revient-il le lendemain ?

### Phase 5 — Exploitation publique

- Hébergement dimensionné, sauvegardes, anti-triche, modération
- Modèle économique conforme (§6)
- Ouverture

---

## 5. Risques

### Charge CPU — le risque n°1

Les navires VS2 sont des corps rigides simulés. Un serveur public avec des dizaines de
navires simultanés est une charge d'une autre nature qu'un serveur vanilla. La physique VS2
tourne sur son propre thread, ce qui aide, mais **rien ne dit aujourd'hui que le modèle tient
à 50 joueurs**.

Ce n'est pas une raison de renoncer, c'est une raison de **mesurer en phase 1**, avec un
protocole simple : N navires assemblés, N brèches ouvertes, on regarde le TPS. Le résultat
dimensionne tout le reste — nombre de joueurs par instance, taille maximale des navires,
découpage éventuel en plusieurs mondes.

### Le playtest, pas le code

Voir §2. Quatre humains disponibles simultanément est plus difficile à obtenir que quatre
semaines de développement.

### Volume de contenu

Le fossé de NationsGlory est inatteignable. La réponse n'est pas d'essayer, c'est d'être le
serveur où un navire se noie par sa brèche, et se sauve en la bouchant. Assumer l'étroitesse.

### Dépendance VS2

Waterline vit sur VS2, stable uniquement en 1.20.1. Si VS2 meurt, le serveur reste figé sur
cette version. **`naval-core` sans import Minecraft ni VS2 est la couverture** : le modèle de
compartiments, l'inondation et le solveur survivent à un changement de substrat.

### Exploitation

Modération, support joueur, gestion de communauté : un travail continu que ni l'utilisateur
seul ni Claude ne peuvent absorber à l'échelle visée. À anticiper avant l'ouverture, pas
après.

---

## 6. Licence et monétisation

### Licences des dépendances

| Mod | Licence | Conséquence |
|---|---|---|
| Valkyrien Skies 2 | **LGPLv3** | En **dépendre** laisse Waterline sous la licence de son choix. **Copier** son code contaminerait le résultat |
| Eureka | **Apache 2.0** | Réutilisation de code autorisée avec attribution (§3.3 de la spec Waterline) |

Distribuer un modpack contenant VS2 impose de respecter la LGPL (fourniture des sources,
possibilité de relier une version modifiée).

### Monétisation

Les règles d'usage commercial de Minecraft encadrent strictement ce qui est vendable :

- **Autorisé** — cosmétique, social, dons sans contrepartie de jeu
- **Interdit** — tout avantage compétitif de jeu vendu contre de l'argent

Des serveurs majeurs ont reçu des avertissements officiels et ont dû fermer leur boutique.

**Conséquence de conception, pas seulement de conformité** : un serveur pirate se prête très
bien au cosmétique — pavillons de faction, voiles teintes et blasonnées, figures de proue,
noms de navires, livrées de coque. Le bloc `voile` de Waterline a déjà été conçu comme
teintable et porteur d'emblème (§7.1 de sa spec) : c'est un support de monétisation conforme,
sans un gramme d'avantage de jeu.

> Ceci est une lecture des règles publiques, pas un avis juridique. À vérifier directement
> auprès des guidelines officielles avant de bâtir un modèle économique.

---

## 7. Ce qui n'est pas décidé

- Les cinq questions ouvertes de la spec serveur RP (raid hors ligne, perte à la mort, taille
  du serveur, monnaie, socle factions)
- Le nom du serveur et son identité visuelle
- Le modèle d'hébergement et son budget
- Si l'écosystème est publié en mods libres, gardé pour le serveur, ou les deux

Aucune ne bloque la phase 0.

---

## 8. Prochaine action

**L'essai en jeu de la navigation par Gabin** (issue #4), puis les réglages qu'il impose. Ensuite,
les canons en jeu (plan 5, partie B).
