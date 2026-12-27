# Waterline — mod de combat naval pour Minecraft

**Date** : 2026-08-08
**Statut** : design validé, prêt pour le plan d'implémentation

> Le nom `waterline` est une proposition : il désigne la ligne de flottaison, c'est-à-dire
> exactement ce que le joueur vise. Renommer est trivial tant que le plan n'est pas exécuté.

---

## 1. Intention

Un mod de **bataille navale en équipe** où l'on construit son bateau en blocs, où on le
rend navigable, et où l'on s'affronte au canon.

L'âme du mod est le **naufrage** : un boulet perce la coque sous la flottaison, l'eau entre
compartiment par compartiment, le navire gîte, pique du nez, et finit par couler avec son
équipage. L'équipage se bat contre l'eau autant que contre l'ennemi — colmatage, pompes,
répartition des rôles.

### Ce qui rend le mod original

L'écosystème Valkyrien Skies (VS2, Eureka, Create Big Cannons) sait déjà faire naviguer une
structure de blocs et lui accrocher des canons. **Aucun de ces mods n'a de modèle de dégâts
naval.** Chez VS2 comme chez Eureka, un navire troué flotte exactement aussi bien qu'un
navire intact.

C'est le trou que Waterline remplit, et c'est son seul argument d'existence. Tout le reste
du design découle de cette phrase.

---

## 2. Décisions cadrées

| Décision | Choix | Motif |
|---|---|---|
| Nature du projet | Mod original, VS2 en dépendance | Réécrire un moteur physique voxel coûte des années |
| Cœur | Combat et naufrage | Seul trou réel de l'écosystème |
| Modèle d'eau | Compartiments étanches | Déterministe, lisible, récompense la bonne construction |
| Substrat physique | **VS2 nu, sans Eureka** | Eureka contredit frontalement le modèle (§3.2) |
| Détection compartiments | **La nôtre**, pas celle de VS2 | Le sous-système VS2 est buggy, désactivé par défaut, en réécriture |
| Version | Minecraft **1.20.1** + **Forge** | Seule version où VS2 est officiellement stable |
| Artillerie | Canons maison, poste de tir manuel | Conçus pour le modèle de compartiments |
| Eau embarquée | **Blocs réels `bilge_water`**, nageable | VS2 gère déjà l'eau en espace navire (§5.6) |
| Voilure | Surface seule en v1, vent en v2 | `a = F/m` donne le lien taille↔toile gratuitement |
| Bloc de voile | Canevas dédié **+** laine en voile de fortune | Le canevas porte l'état hissé/affalé et l'emblème |
| Portée v1 | Naufrage + artillerie + navigation | Voir §9 |
| Env. de dev | PC perso + serveur de test conteneur dédié | Le client Minecraft doit tourner quelque part |

### Versions exactes vérifiées dans la source VS2

```
minecraft_version = 1.20.1
forge_version     = 1.20.1-47.4.2
vs_core_version   = 1.1.0+2d6eb6ff55
```

**Version de VS2 à cibler : 2.4.11.** C'est la dernière publiée sur Modrinth pour
1.20.1 Forge (`valkyrienskies-120-2.4.11.jar`). Le `mod_version = 2.4.12` lu dans
`gradle.properties` du dépôt est la version de développement, pas encore sortie — ne pas s'y
fier pour une dépendance.

**Dépendance transitive obligatoire : Kotlin for Forge** (VS2 est écrit en Kotlin). Cloth
Config est embarqué dans le jar VS2, rien à installer séparément.

Dépendances Gradle (extraites du README de VS2) :

```gradle
modApi("org.valkyrienskies:valkyrienskies-120-forge:${vs2_version}")
implementation("org.valkyrienskies.core:api:${vscore_version}")
```

---

## 3. Pourquoi VS2 seul, et pourquoi pas Eureka

### 3.1 Ce que VS2 apporte, et ce qu'il n'apporte pas

VS2 fournit ce qui coûterait des années : corps rigide voxel à 3 axes, collisions
navire↔monde et navire↔navire, joueurs debout sur un pont qui bouge, rendu de chunks sous
transformation, synchronisation client/serveur des transforms.

Son **contenu joueur entier** se limite à sept blocs de debug (Debug Chair, Hinge, Flap,
Wing, Sphere, Thruster, Levitator) et quatre outils créatifs (Ship Creator, Ship Assembler,
Ship Remover, Connection Checker). Ce n'est pas un mod de gameplay, c'est un substrat. Il ne
sait pas faire avancer un bateau.

Les dirigeables, ballons, barres et voiles sont dans **Eureka**, mod séparé qu'on n'installe
pas.

**Licence VS2 : LGPLv3.** En dépendre laisse Waterline sous la licence de son choix.
Copier son code contaminerait le résultat.

### 3.2 Pourquoi Eureka est écarté

Eureka est en **Apache 2.0** — réutiliser son code est légalement libre, avec attribution.
Le refus est purement technique, et il tient en trois conflits frontaux.

**a) Eureka annule activement la gîte.** `Stabilize.kt` :

```kotlin
val angleBetween = shipUp.angle(worldUp)          // de combien le navire penche
stabilizationTorque.mul(EurekaConfig.SERVER.stabilizationTorqueConstant / ...)
forces.applyInvariantTorque(stabilizationTorque)  // couple qui le redresse
```

C'est un correcteur anti-gîte tournant à chaque tick. Waterline existe pour produire de la
gîte. Les deux se combattraient en permanence.

**b) Sa poussée n'a pas de point d'application.** `EurekaShipControl.kt` :

```kotlin
physShip.applyWorldForce(Vector3d(0.0, balloonForce, 0.0))
```

Une force sans position s'applique au centre de masse : couple nul. Structurellement
incapable de faire pencher un navire.

**c) Sa flottabilité dérive de la masse, pas du volume déplacé.**

```kotlin
physShip.buoyantFactor = getFloaterFactor(mass)
```

Un navire éventré flotte comme un navire intact.

Mettre `stabilizationTorqueConstant` à 0 en config réglerait (a), pas (b) ni (c), et
laisserait 17 ballons colorés dans l'onglet créatif plus une dépendance à casser à chaque
mise à jour.

### 3.3 Ce qu'on reprend d'Eureka malgré tout

L'Apache 2.0 l'autorise explicitement. On **adapte avec attribution**, sans dépendre :

| Élément Eureka | Usage dans Waterline |
|---|---|
| `ShipHelmScreen` + assemble / disassemble / align | Notre bloc **barre** — l'assemblage via l'API VS2 est fastidieux et déjà résolu |
| `getPlayerForwardVel`, cruise control, keybinds | Schéma joueur assis → forces navire, avec ses cas limites |
| Ancre, limite de taille configurable | Deux patterns qu'on veut de toute façon |

On prend sa plomberie, on refuse sa physique.

### 3.4 Pourquoi notre propre détection de compartiments

VS2 possède déjà un graphe de poches d'air
(`getAllAirComponentsFromClaim`, `isIsolatedAir`, `indexAirComponentVoxels`). Trois raisons
de ne pas s'appuyer dessus :

1. Leur propre changelog : *« Old (buggy) air pocket system is now able to be turned off,
   and is off by default. A better airpocket system is still in progress. »*
2. `enablePocketBuoyancy = false` par défaut. Le socle du mod serait éteint chez tout le monde.
3. Impossible à tester hors de Minecraft.

Notre détection est du Java pur : **testable en JUnit, boucle de dev en secondes**. Sur un
mod dont la valeur est une courbe de sensations à régler, c'est déterminant.

---

## 4. Architecture

Deux modules séparés par une frontière stricte.

### `naval-core` — Java pur, zéro import Minecraft, zéro import VS2

| Classe | Rôle |
|---|---|
| `HullGrid` | Bitset d'occupation des blocs pleins, en coordonnées navire |
| `ApertureClassifier` | Groupe les ouvertures de coque, sépare brèches et vraies ouvertures |
| `CompartmentDetector` | Flood-fill → liste de `Compartment` |
| `Compartment` | volume, centroïde, AABB, point bas, niveau d'eau 0→1 |
| `Breach` | position bloc, surface, compartiment, état de colmatage |
| `FloodModel` | Avance l'inondation d'un tick (Torricelli) |
| `BuoyancySolver` | (compartiments, plan de flottaison) → liste de (force, point d'application) |

### `naval-mc` — Forge 1.20.1 + VS2

Blocs, items, canons, réseau, rendu, commandes. Une seule classe pont :

```java
class NavalDamageAttachment implements ShipPhysicsListener {
    @Override public void physTick(PhysShip physShip, PhysLevel physLevel) { ... }
}
```

attachée à chaque navire via `ship.setAttachment(...)`, sur le modèle exact de
`BuoyancyHandlerAttachment` de VS2.

### Pourquoi cette frontière n'est pas cosmétique

`naval-core` est déterministe et testable sans lancer le jeu. Un ajustement d'équilibrage se
vérifie en secondes au lieu de ~2 minutes de démarrage Minecraft.

Elle est aussi **l'assurance-vie du projet** : si VS2 meurt ou casse en 1.21, le modèle de
compartiments, l'inondation et le solveur de flottabilité survivent intacts. Seule la couche
de liaison est à refaire.

### Point ésotérique unique

Intercepter la destruction d'un bloc **sur un navire** demande un mixin sur le
`setBlockState` de la chunk — c'est ce que fait VS2 lui-même. Une vingtaine de lignes, et le
seul endroit du projet qui sorte du Java ordinaire.

---

## 5. Le cœur naval

### 5.1 Détection des compartiments

Le piège est précisément là où VS2 s'est planté : si « étanche » signifie « inatteignable
depuis l'extérieur », **un seul trou de boulet fait disparaître le compartiment** et le
navire perd d'un coup toute la flottabilité de sa cale.

Les ouvertures sont donc classées — non par leur **surface**, mais par leur **largeur**.

> **Correction apportée à l'écriture du plan.** Le critère de surface initialement retenu
> (« ≤ 4 m² → brèche ») ne tient pas : une fente de 1×5 a 5 m² de surface mais reste une
> fuite, tandis qu'une écoutille de 3×3 en fait 9 et est une vraie ouverture. C'est la
> **largeur** qui distingue une voie d'eau d'une porte. Le critère correct est morphologique.

L'algorithme est une **fermeture morphologique** de la coque, de rayon `sealRadius` (défaut
**1**) :

1. Construire `HullGrid` — voxels pleins du navire, avec 3 voxels de marge d'air
2. **Dilater** : `closed[v]` si `v` est plein ou à distance 6-connexe ≤ `sealRadius` d'un
   voxel plein. Une ouverture plus étroite que `2·sealRadius` se bouche
3. **Noyau de mer** : remplir depuis le bord de la grille, à travers les voxels non-`closed`.
   Une ouverture étroite l'arrête net, une ouverture large le laisse passer
4. **Juger chaque poche** : les voxels d'air hors du noyau forment des poches connexes. La
   **largeur de l'ouverture** d'une poche est le nombre de voxels du noyau qui la touchent
5. Sous `(2·sealRadius + 1)²`, la poche est INTÉRIEURE — c'est une voie d'eau ; au-delà,
   elle est EXTÉRIEURE — c'est une vraie ouverture, l'espace cesse d'être un compartiment
6. **Voxel de brèche** = voxel intérieur ayant un 6-voisin extérieur

Avec `sealRadius = 1`, une ouverture de 1×1, 1×N ou 2×2 est scellée et devient une brèche ;
une ouverture de 3×3 ou plus laisse l'extérieur entrer et l'espace n'est plus un compartiment.
La **surface** de la brèche reste son nombre de voxels — c'est le `A` de Torricelli.

> **Correction apportée à l'implémentation du plan 1.** Les étapes 4-5 disaient d'abord
> « éroder en retour de `sealRadius` », ce qui ne rendait à la mer que `sealRadius` couches.
> Derrière une écoutille de 3×3, les coins de la pièce restaient donc classés intérieurs et le
> navire conservait une flottabilité fantôme — 16 voxels sur une cale de 3×3×3, une cale
> entière sur le navire d'essai. Juger la poche **entière** sur la largeur de son ouverture
> donne le contrat annoncé quelle que soit la taille de la pièce derrière. Deux corollaires
> voulus : le voxel d'ouverture lui-même reste intérieur et porte la brèche, ce qui lui donne
> une ancre stable sur le bloc détruit et fait de deux trous distincts deux brèches
> distinctes ; et la peau d'air qui enveloppe la coque, dont l'ouverture sur le large est
> immense, est extérieure sans aucun cas particulier. Limite connue : le critère porte sur la
> surface d'ouverture **cumulée** d'une poche — un compartiment criblé de plus de
> `(2·sealRadius + 1)²` m² de trous est traité comme ouvert.

**Résolution du critère.** Le critère est morphologique, donc il a une résolution : un
compartiment plus mince que `sealRadius` est entièrement absorbé par la dilatation. Il reste
correctement détecté — sa poche existe et son ouverture se mesure — mais l'ouverture est
plafonnée par sa propre section. Une cale d'un voxel de section ne peut jamais présenter une
ouverture de 3×3 : la percer, c'est toujours une brèche. Les cales de jeu font au moins 3
voxels dans chaque dimension, où le critère joue pleinement.

Deux propriétés tombent gratuitement :

Deux propriétés tombent gratuitement :

- **Un sabord est une ouverture.** Un sabord ouvert trop bas embarque l'eau — c'est ainsi
  que le Vasa a coulé en 1628. Le bloc sabord a donc un état ouvert/fermé.
- **Une cloison détruite fusionne deux compartiments** au recalcul suivant. Aucun modèle
  d'adjacence à écrire.

### 5.2 Débit d'une brèche — Torricelli

```
v = Cd · √(2 · g · h)     avec Cd = 0,6, h = profondeur de la brèche sous la flottaison
Q = A · v                 A = surface de la brèche en m²
```

Unité : **un voxel d'ouverture = 1 m²**. Une brèche de 3 voxels a donc `A = 3`.

| Brèche | Débit brut | Cale de 60 m³, physique brute | Avec `floodRateMultiplier` = 0,15 |
|---|---|---|---|
| 1 m² à fleur d'eau | ~0 | jamais | jamais |
| 1 m² à 3 m sous l'eau | 4,6 m³/s | 13 s | ~87 s |
| 4 m² à 3 m sous l'eau | 18,4 m³/s | 3 s | ~22 s |

La spirale de la mort est **émergente, pas scriptée** : à mesure que le navire s'enfonce,
les brèches sèches passent sous l'eau et `h` croît sur toutes les autres.

La physique brute est trop brutale pour être amusante — d'où `floodRateMultiplier`
(**0,15 au départ**), appliqué à `Q`. C'est le bouton de réglage principal du mod, et
exactement ce que les tests JUnit permettent d'itérer en secondes.

### 5.2 bis — Écoulement piloté par la différence de charge

> **Correction apportée à l'écriture du plan.** La spec traitait l'inondation et la vidange
> (§8.4) comme deux cas séparés. Ils n'en sont qu'un.

Une brèche est traversée par un débit proportionnel à la **différence de charge** entre l'eau
extérieure et l'eau intérieure :

```
Δh = profondeur_sous_l'eau_extérieure − profondeur_sous_l'eau_intérieure
Q  = signe(Δh) · Cd · A_efficace · √(2 g |Δh|) · floodRateMultiplier
```

`Δh > 0` fait entrer l'eau, `Δh < 0` la fait sortir. La vidange d'un navire en cale sèche, le
reflux par une brèche haute, et l'équilibrage entre coque et mer deviennent le même calcul.
Un seul chemin de code, donc un seul chemin à tester.

**Le plan d'eau est un plan, pas une altitude.** Le navire étant incliné, `naval-core` reçoit
la surface de la mer sous forme d'un plan exprimé en coordonnées navire — `Plane(n, d)` — et
la profondeur d'un point est `max(0, −(n·p + d))`. Le cœur reste ainsi totalement
indépendant de toute notion d'orientation.

**Surface d'eau intérieure** : les voxels du compartiment sont triés une fois pour toutes par
distance signée au plan. Comme 1 voxel = 1 m³, les `⌊V_eau⌋` premiers voxels sont mouillés et
le dernier donne le niveau. Exact, sans itération, et c'est aussi ce qui pilote le
matérialiseur (§5.6).

### 5.3 Contre-jeu

- **Kit de colmatage** — item, clic droit maintenu ~4 s sur une brèche, réduit sa surface.
  Consommable.
- **Pompe de cale** — bloc manœuvré à la main par un joueur, évacue **0,5 m³/s** (valeur de
  départ, configurable), soit tout juste de quoi tenir une brèche de 1 m² peu profonde une
  fois le multiplicateur appliqué. Volontairement
  incapable de compenser une grosse brèche : il faut colmater d'abord. C'est ce qui force la
  répartition des rôles dans l'équipage.
- **Reposer le bloc de coque** referme définitivement la brèche — dans une cale noyée, bon
  courage.

### 5.4 Couplage physique

> **Correction apportée à l'écriture du plan.** Une force unique au centroïde du compartiment
> sous-estime la gîte. L'eau embarquée s'accumule **en bas** du compartiment, donc du côté qui
> penche : son centre de gravité est décalé par rapport au centroïde géométrique, et ce
> décalage *est* le bras de levier qui fait chavirer. Le tri des voxels (§5.2 bis) le donne
> gratuitement.

Dans `physTick`, **deux** forces par compartiment, chacune à son propre point d'application :

```
voxels mouillés  = les ⌊V_eau⌋ voxels les plus bas    → centre_eau
voxels d'air immergés = les voxels secs sous le plan  → centre_air_immergé

poussée   = +ρ·g·(nb voxels d'air immergés)   appliquée à centre_air_immergé
poids eau = −ρ·g·V_eau                        appliquée à centre_eau

physShip.applyWorldForceToModelPos(new Vector3d(0, F, 0), point)
```

Plus un terme de poussée pour le volume de coque pleine immergée (un radeau sans intérieur
doit flotter).

**Il n'y a aucune ligne de code pour la gîte.** Noyer les compartiments tribord rend les
forces asymétriques, le couple naît, le navire penche. Noyer l'avant le fait piquer du nez.
Le chavirement aussi. Tout tombe du solveur.

C'est le bénéfice entier de garder un centre de poussée par compartiment là où VS2 et Eureka
en moyennent un seul, et c'est la justification de toute l'architecture.

`enablePocketBuoyancy` doit rester à `false` (c'est déjà le défaut) pour éviter le double
comptage avec VS2.

### 5.5 Naufrage

Poussée nette durablement négative → le navire descend, VS2 le pose sur le fond. Après
**10 s** de submersion totale : état `COULÉ`, contrôles morts. Puis, après un délai
configurable (**5 min** par défaut, pour laisser le temps de piller l'épave), désassemblage
en blocs réels sur le fond. Une épave explorable, et zéro coût physique résiduel.

### 5.6 Matérialisation de l'eau — l'eau est réelle et on nage dedans

VS2 possède déjà tout ce qu'il faut pour que de **vrais blocs d'eau** dans une coque fassent
nager, noyer, pousser et embuer la vue :

```
feature/water_in_ships_entity/MixinEntity.java   nage et noyade en espace navire
feature/submarines/MixinWaterFluid.java          occlusion d'eau en espace scellé
feature/fluid_escaping_ship_config/              preventFluidEscapingShip = true (défaut)
feature/fluid_camera_fix/MixinCamera.java        brouillard sous-marin correct
```

Leur `MixinEntity` réécrit `updateFluidHeightAndDoFluidPushing` et `updateFluidOnEyes` pour
fonctionner en coordonnées navire, et expose `vs$isInSealedArea()` pour qu'une cabine étanche
ne compte pas comme immergée.

**Mais l'eau vanilla s'écoule vers le bas du repère navire.** Sur une coque gîtée à 20°, elle
resterait parallèle au pont au lieu d'être horizontale, et ne s'accumulerait pas du côté bas —
ce qui détruirait précisément le retour visuel de la gîte, c'est-à-dire l'âme du mod.

**Solution : `naval-core` simule, un matérialiseur peint le résultat en blocs.**

- Fluide maison **`bilge_water`**, taggé `#minecraft:water` → nage, noyade, brouillard et
  poussée gratuits par vanilla — mais **il ne s'écoule jamais**. Zéro tick de fluide.
- À chaque tick de debounce (0,5 s), pour chaque voxel d'air du compartiment : on transforme
  son centre en coordonnées **monde** et on le remplit si sa hauteur monde est sous le plan
  d'eau du compartiment. Seul le delta est appliqué.
- Conséquence : **l'eau reste horizontale pendant que le navire penche** et s'accumule
  visiblement du côté qui s'enfonce.

Coût : une inondation de 60 m³ étalée sur ~20 s = environ 37 poses de bloc par demi-seconde
et par compartiment. Négligeable, et sans aucun tick de fluide puisque `bilge_water` est
statique.

Contraintes :

- `preventFluidEscapingShip` doit rester à `true` (c'est le défaut)
- On ne remplit que des voxels d'air : coffres, échelles et machines sont épargnés
- `bilge_water` éteint le feu et noie les torches comme l'eau normale — c'est voulu

Cette approche remplace le quad translucide virtuel envisagé initialement. Elle est
supérieure sur tous les plans, et rend caduc le traitement manuel de la noyade (§8.4).

---

## 6. Artillerie

### 6.1 La pièce

**Affût** + 1 à 3 **tubes** alignés. Tube long = vitesse initiale et précision supérieures.
Le type de tube détermine le calibre. Un `CannonBlockEntity` sur l'affût possède la pièce
entière.

Cycle : écouvillon → poudre (1 à 3 gargousses) → boulet → pointage → mise à feu.
Rechargement 8 à 15 s selon calibre. Surcharger un tube léger de 3 gargousses risque
l'éclatement. Le rythme est volontairement lent : c'est celui d'un équipage.

### 6.2 Pointage

Clic droit sur la culasse : le joueur devient servant. Caméra derrière la pièce, souris en
site (−20° à +20°) et en azimut (±15°, borné par le sabord).

**Le pointage est relatif au navire.** Le roulis promène la ligne de visée de haut en bas :
tirer trop tôt envoie le boulet au ciel, trop tard le fait plonger. Il faut **tirer au bon
moment du roulis**. C'est le geste réel du canonnier de marine, et c'est le skill central du
mod.

### 6.3 Balistique et pénétration

Entité balistique, pas de raycast. `v₀` ≈ 150–250 m/s selon charge et longueur de tube.
Vitesse initiale = vecteur de bouche **+ vitesse du navire au point de bouche**
(translation + ω×r). Gravité et traînée quadratique. Portée 100–300 blocs.
Autorité serveur, traceur léger côté client.

Le boulet porte une énergie cinétique, traverse les blocs en la consommant selon leur
dureté, s'arrête quand elle est épuisée. Impact très oblique → ricochet.

### 6.4 L'interface avec le cœur tient en une phrase

**Le boulet ne « fait » aucun dégât naval : il détruit des blocs.** Le classificateur
d'ouvertures voit les nouveaux trous, le modèle d'inondation fait le reste.

Conséquences gratuites :

- Un boulet bien chargé traverse la coque **et** une cloison interne → deux compartiments
  noyés d'un coup
- TNT, creeper, canon d'un autre mod, pioche : tout fonctionne déjà
- Aucun système de dégâts parallèle à équilibrer

### 6.5 Munitions

| Munition | Effet |
|---|---|
| **Boulet plein** | Pénétration maximale, brèche nette — l'anti-coque |
| **Boulet ramé** | Peu de pénétration, ravage gréement et voiles |
| **Mitraille** | Cône de projectiles, tue l'équipage, n'entame pas la coque |
| **Boulet rouge** | Pénétration moyenne + incendie |

---

## 7. Navigation

Conséquence directe du refus d'Eureka : la navigation est notre charge.

- **Barre** — bloc d'assemblage et de gouverne. GUI assemble / désassemble / aligne, adaptée
  de `ShipHelmScreen` (Apache 2.0, avec attribution)
- **Gouvernail** — couple de lacet fonction de la vitesse
- **Ancre** — immobilise le navire

### 7.1 Gréement et voilure

**Blocs** : `mât` (vertical), `vergue` (horizontal, porte la toile), `voile`.

Le bloc `voile` est un **canevas dédié**, craft laine + ficelle, avec un blockstate
`hissée` / `affalée`. Un bloc dédié plutôt que de la laine parce qu'il faut porter cet état,
parce qu'il doit s'abîmer au boulet ramé, et parce qu'il pourra être teint et porter un
emblème de faction — utile pour le serveur RP (voir la spec serveur associée).

**La laine vanilla est acceptée comme voile de fortune**, avec un coefficient réduit
(**0,5** au départ) et sans état hissé/affalé. Elle sert le radeau de survie et le
début de partie ; elle ne concurrence pas le vrai gréement.

**Modèle de vitesse** :

```
poussée = k · A_déployée_effective
accélération = poussée / masse
```

Il n'y a **aucune règle spéciale liant la taille du bateau à la voilure nécessaire** : elle
tombe de `F = m·a`. Un gros navire est lourd, donc il lui faut plus de toile pour la même
accélération. C'est exactement le comportement demandé, obtenu gratuitement.

`A_déployée_effective` = somme des surfaces de voile **hissées**, chacune pondérée par son
état d'intégrité (une voile déchirée au boulet ramé porte moins) et par son coefficient de
matériau (canevas 1,0 ; laine 0,5).

**Hisser / affaler** se fait vergue par vergue, par clic droit sur la vergue. Affaler
permet de ralentir, de manœuvrer serré, de mouiller, et de présenter moins de cible.

**Le vent est hors périmètre v1**, mais l'architecture le prévoit : la poussée est déjà un
vecteur, et l'ajout d'un vent global (direction, force, girouette, allures) se fera en
multipliant `A_déployée_effective` par un facteur d'angle au vent. C'est ce qui transformera
la navigation en vraie voile, et c'est la première extension prévue en v2.

### 7.2 Stockage et interaction en mouvement

Ouvrir un coffre sur un navire en mouvement doit fonctionner. VS2 embarque déjà
`MixinContainerEntity` et un mixin `screen_distance_check`, donc c'est probablement acquis.

**À vérifier explicitement au plan** : ouvrir un coffre, un four et un établi sur un navire
en route, et confirmer que la GUI ne se ferme pas. Si un problème subsiste, il sera petit et
localisé. Cette vérification est un critère d'acceptation du jalon 3.

C'est le plus simple des trois chantiers de la v1, mais il doit exister dans le plan.

---

## 8. Retours joueur, performances, cas limites

### 8.1 Retours joueur

- **L'eau est réelle** — blocs `bilge_water` peints par le matérialiseur (§5.6). On la voit,
  on nage dedans, on s'y noie, la vue s'embue sous la surface. Elle reste horizontale pendant
  que le navire gîte
- **Poste de contrôle avaries** — bloc + GUI schématique : chaque compartiment, son % d'eau,
  ses brèches. Le poste de l'officier de sécurité
- **Son** — ruissellement près d'une brèche, volume proportionnel au débit ; bois qui craque
  quand la gîte augmente
- **La gîte elle-même** reste le meilleur retour du jeu

### 8.2 Performances

Le calcul par tick est négligeable : ~30 compartiments sur un gros navire, une force chacun.
Le danger est le **recalcul du flood-fill** — une bordée casse 40 blocs dans le même tick.

- **Debounce** — drapeau « sale », recalcul au plus une fois toutes les 10 ticks (0,5 s)
- **Thread worker** — le flood-fill ne tourne jamais sur le thread serveur ; résultat publié
  atomiquement
- **Filtrage** — seuls les blocs pleins arment le drapeau

Ordre de grandeur : coque 40×12×15 = 7 200 voxels, deux passes ≈ 0,1 ms. Une flotte de 8
navires reste sous le bruit de fond.

**Contrainte de threading** : `physTick` tourne sur le thread physique de VS2, pas le thread
serveur. Interdiction absolue d'y toucher au monde Minecraft. Les données passent par un
instantané `@Volatile`, exactement comme `BuoyancyData` de VS2.

### 8.3 Identité des compartiments — le piège subtil

Les compartiments viennent d'un flood-fill : **leurs identifiants ne survivent pas à un
recalcul**. Persister « compartiment #3 : 60 % d'eau » ferait téléporter l'eau au premier
recalcul.

Règle : **on ne persiste jamais d'ID.**

- Les **brèches** sont ancrées à des coordonnées de bloc, stables par nature
- L'**eau** est ancrée au **point bas** du compartiment (voxel le plus bas ; départage
  déterministe par x puis z)
- Au recalcul, ré-appariement par ce point bas
**Fusion et scission suivent un seul algorithme.** Pour chaque **ancien** compartiment
porteur de `V` m³ d'eau, on parcourt ses voxels triés du plus bas au plus haut et on attribue
1 m³ au **nouveau** compartiment propriétaire de ce voxel, jusqu'à épuiser `V`.

- Cloison détruite (fusion) → tous les voxels appartiennent au même nouveau compartiment,
  les volumes se somment
- Cloison réparée (scission) → l'eau remplit d'abord le nouveau compartiment le plus bas,
  puis déborde dans l'autre

Un seul algorithme, les deux cas, et l'eau est conservée par construction.

L'état est sérialisé par le système d'attachments de VS2 (Jackson).

### 8.4 Cas limites traités en v1

| Cas | Traitement |
|---|---|
| **Noyade et nage** | Résolu gratuitement par §5.6 : `bilge_water` est taggé `#minecraft:water` et VS2 gère déjà l'eau en espace navire. Aucun code d'asphyxie à écrire |
| **Cabine étanche** | `vs$isInSealedArea()` de VS2 évite qu'un compartiment sec soit traité comme immergé |
| **Vidange** | Plus un cas particulier : `Δh < 0` dans la formule unique de §5.2 bis fait sortir l'eau. Même chemin de code que l'inondation |
| **Plan d'eau ≠ y=63** | On échantillonne le fluide réel à la position du navire (rivière, lac) |
| **Scission VS2** | Navire coupé en deux → recalcul complet sur chaque moitié, brèches réattribuées par position |
| **Navire hors de l'eau** | Immersion nulle → aucune force de compartiment. Dégradation propre |
| **Navire volant** | Idem : pas d'eau, pas de forces. Le mod ne casse rien |
| **Navire géant** | Limite de taille configurable, avertissement en log |
| **Chunk déchargé** | Pas de tick, pas d'inondation |

Hors périmètre v1 : objets et mobs flottants dans les compartiments.

### 8.5 Stratégie de test

**JUnit sur `naval-core`** — les coques de test sont décrites en tranches ASCII dans le
fichier de test :

- nombre de compartiments, volume, centroïde
- classification d'ouverture **au seuil exact** de `sealRadius = 1` : 1×1, 1×5 et 2×2 →
  brèche ; 3×3 → vraie ouverture (le compartiment cesse d'exister)
- débits Torricelli à plusieurs profondeurs
- **signe du couple** : tribord noyé → gîte tribord
- conservation de l'eau à travers fusion et scission
- invariant : l'eau d'un compartiment n'excède jamais son volume

**En jeu** — commande `/naval debug` qui dessine les AABB des compartiments et vide leur
état ; coque de test préfabriquée dans un monde superplat.

---

## 9. Périmètre de la v1

**Dedans** — le cœur naval (§5) y compris l'eau réelle nageable (§5.6), l'artillerie (§6),
la navigation et le gréement (§7), les retours joueur (§8.1).

**Dehors, explicitement** :

- **Tout le gameplay serveur** — factions, îles privatisées, déclenchement de batailles,
  blocus, économie. C'est l'objet d'une **spec séparée** (serveur RP pirate), parce que le
  mélanger ici rendrait Waterline inutilisable hors d'un serveur précis
- **Le vent** — première extension v2 (§7.1), l'architecture est prête
- **Cargo qui alourdit le navire** — excellente mécanique pirate (un navire chargé est lent
  et flotte bas, donc il se fait chasser), prévue v2
- **Réparation avancée** — le colmatage et la repose de blocs suffisent en v1 ; chantier
  naval, kit de charpentier et réparation à l'ancre viendront en v2
- Incendie propagé (le boulet rouge se contente du feu vanilla)
- Navires pilotés par IA
- Météo et vagues

### Avertissement de périmètre

La v1 contient **trois chantiers**, pas un. Le cadrage initial visait le seul naufrage ; les
canons maison ont été ajoutés par choix explicite, et la navigation est devenue nécessaire en
écartant Eureka. C'est assumé, mais le plan d'implémentation doit le refléter honnêtement et
séquencer pour qu'une partie jouable arrive le plus tôt possible.

Ordre recommandé, chaque jalon étant testable :

1. `naval-core` seul, sous JUnit — compartiments, brèches, inondation, flottabilité
2. Liaison VS2 — un navire assemblé à la commande gîte et coule quand on casse sa coque
3. Matérialiseur d'eau — `bilge_water`, on voit la cale se remplir et **on nage dedans**
4. Navigation et gréement — barre, gouvernail, ancre, mâts, vergues, voiles hissables
   *(critère d'acceptation : ouvrir un coffre sur un navire en route, §7.2)*
5. Artillerie — canon, pointage, balistique, munitions
6. Contre-jeu et retours — colmatage, pompes, poste avaries, sons

**Les jalons 2 et 3 sont le moment de vérité** : c'est là qu'on saura si le cœur est amusant,
et c'est le premier moment où le mod se montre en vidéo.

---

## 10. Environnement de développement

- **Code et client Minecraft** sur le PC perso — seul endroit où l'on peut voir le bateau
  couler
- **Dépôt** sur GitHub
- **Serveur de test dédié** en conteneur dédié,
  pour les sessions multijoueur

Rappel : le Raspberry Pi (Raspberry Pi 4, ARM) n'a ni Java ni Gradle et ne peut pas lancer le client.
Ce n'est pas une machine de développement pour ce projet.

---

## 11. Sources

- Source Valkyrien Skies 2 v2.4.12 lue directement — `BuoyancyHandlerAttachment.kt`,
  `BlockStateInfoProvider.kt`, `VSGameConfig.kt`, `changelog.md`, `LICENSE`, `en_us.json`,
  et les mixins `feature/water_in_ships_entity/MixinEntity.java`,
  `feature/fluid_escaping_ship_config/MixinFlowingFluid.java`, `feature/submarines/`,
  `feature/fluid_camera_fix/`
- Source Eureka lue directement — `Stabilize.kt`, `EurekaShipControl.kt`, `LICENSE`,
  `en_us.json`
- [Valkyrien-Skies-2 sur GitHub](https://github.com/ValkyrienSkies/Valkyrien-Skies-2)
- [Support 1.21+ — issue #1768](https://github.com/ValkyrienSkies/Valkyrien-Skies-2/issues/1768)
- [Valkyrien Skies API — wiki](https://wiki.valkyrienskies.org/wiki/Valkyrien_Skies_API)
