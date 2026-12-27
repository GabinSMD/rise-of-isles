# Plan 5 : Artillerie, la pièce, le pointage, le boulet

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Un équipage charge une pièce, la pointe au bon moment du roulis et fait feu ; le boulet vole, perce ce qu'il a l'énergie de percer, et les trous qu'il laisse noient le navire par le seul chemin d'inondation qui existe déjà.

**Architecture:** Même partage que les plans 1 à 4. `naval-core` reçoit un paquet `gunnery`, pur : la pièce et son cycle de chargement, le pointage, la trajectoire, la traversée des blocs et la dépense d'énergie. Il ne connaît pas Minecraft : un bloc lui est décrit par un `Material` (nature et dureté) qu'une fonction `BlockMedium` lui fournit. La couche `forge` construit cette fonction à partir du monde et des navires VS2, fait voler une entité boulet sur le thread serveur, et **casse les blocs** que le cœur lui désigne. Rien d'autre : le mixin du plan 2 voit la casse, le classificateur voit le trou, le modèle d'inondation fait le reste (spec §6.4).

**Tech Stack:** Java 17, Forge 1.20.1-47.4.2, Valkyrien Skies 2.4.11, JUnit 5. Rien de neuf.

## Global Constraints

- Gradle **8.1.1** (wrapper du dépôt). JDK 17 : `export JAVA_HOME=/usr/local/opt/openjdk@17` sur le Mac ; en session cloud, le JDK du conteneur
- Module `core` : **aucun import** Minecraft, Forge, VS2 ou JOML. Vérifié par `PurityTest`, qui parcourt tout `src/main/java`, sous-paquets compris
- Le cœur d'artillerie vit dans `fr.gabinsimond.waterline.core.gunnery`. Il **lit** `HullGrid` et `CompartmentDetector` dans ses tests, il ne les modifie pas
- **Aucun nouveau chemin d'inondation.** L'artillerie produit des blocs cassés, jamais une `Breach`, un volume d'eau ou un appel à `FloodModel`. C'est le critère qui justifie le plan entier (spec §6.4)
- Le boulet vole sur le **thread serveur**, pas dans `physTick` : il casse des blocs, et `physTick` n'a pas le droit de toucher au monde (spec §8.2)
- Autorité serveur : le client ne décide ni du départ, ni de la trajectoire, ni des dégâts. Il dessine un traceur
- Unités : 1 bloc = 1 m · g = 9,81 m/s² · 20 ticks/s · angles en radians dans le code, en degrés dans les messages
- Identifiants en anglais ; commentaires et messages joueur en français ; **commits en Conventional Commits anglais** (convention du dépôt depuis novembre 2026, les plans 1 à 4 la précèdent)
- Les tests comparent les vecteurs par distance (`a.minus(b).length() < ε`), jamais par `equals` contre un vecteur écrit à la main : un record compare ses `double` avec `Double.compare`, pour qui `−0.0 ≠ 0.0`
- Les constantes de réglage sont des `public static final` ou des `defaults()` nommés, seuls, documentés : les régler après l'essai ne doit demander qu'une ligne

---

## Pourquoi le boulet ne fait aucun dégât naval

Parce que le cœur sait déjà tout faire à partir d'un trou. Un boulet qui « inflige 30 % de voie
d'eau au compartiment touché » serait un second modèle de dégâts, à équilibrer contre le premier,
et qui divergerait de lui au premier cas imprévu : une cloison percée, une brèche au-dessus de la
flottaison qui passe dessous quand le navire s'enfonce, un boulet qui traverse de part en part.

En se bornant à casser des blocs, l'artillerie hérite gratuitement de tout ce que les plans 1 à 3
ont prouvé, et réciproquement : TNT, creeper, pioche et canon d'un autre mod noient un navire
exactement comme nos boulets. Le test qui clôt la partie A le vérifie sans Minecraft.

## Pourquoi une traînée vingt fois la traînée réelle

La spec §6.3 donne **deux** contraintes : `v₀` de 150 à 250 m/s, et une portée de 100 à 300 blocs.
Avec la traînée physique d'un boulet de 24 livres (k ≈ 0,00045 m⁻¹), un tir à 250 m/s et 20° de
site porte à **2 km** : les deux chiffres sont incompatibles.

La portée est la contrainte qui compte : au-delà de 300 blocs, la cible sort de la distance de vue
d'un serveur ordinaire (10 tronçons, 160 blocs) et le joueur tire sur rien. On garde donc les `v₀`
de la spec et on règle la traînée pour que la portée y tombe :

| k (m⁻¹) | 150 m/s, +20° | 250 m/s, +20° | 250 m/s, +2° |
|---|---|---|---|
| 0,00045 (physique) | 1 041 m | 1 995 m | 393 m |
| **0,01 (retenu)** | **203 m** | **260 m** | **138 m** |
| 0,02 | 122 m | 150 m | 90 m |

(Euler semi-implicite, pas de 5 ms, départ et arrivée au niveau de la mer.)

**Conséquence voulue :** le boulet perd vite son énergie. Une pièce lourde à pleine charge sort à
250 m/s et n'a plus que **91 m/s après 100 m**. De près, elle perce la muraille et une cloison ;
à 100 m, une seule planche ; au-delà, plus rien. La portée longue reste utile contre le gréement,
que le boulet ramé coupe à peu de frais (tâche 7). Deux distances, deux munitions, deux
tactiques : c'est le combat « à portée de pistolet » de la marine à voile, et il tombe de la
formule.

À valider à l'essai (voir « Décisions ouvertes »). La constante est seule dans `Ballistics`.

## Pourquoi pas de raycast

La spec l'écarte (§6.3) et elle a raison : un raycast arrive instantanément, donc il ignore la
gravité, la traînée et le temps de vol. Or le temps de vol *est* le jeu : entre le coup de feu et
l'impact, une seconde passe, le navire ennemi avance et roule. Une entité qui avance par sous-pas,
et qui à chaque sous-pas parcourt les voxels qu'elle traverse, garde la trajectoire **et** ne
saute aucun bloc, même à 12 blocs par tick.

---

## Calibrage de départ

Ces chiffres ne viennent pas de la spec, sauf mention. Ils sont choisis pour que les phrases de la
spec soient vraies, et chacun est vérifié par un test de la partie A.

| Grandeur | Valeur | Raison |
|---|---|---|
| `v₀` | 150 + 25·(charges − 1) + 25·(tubes − 1) m/s | Spec §6.3 : 150 à 250 selon charge et longueur |
| Masse du boulet | léger 2,7 kg · moyen 5,4 kg · lourd 10,9 kg | 6, 12 et 24 livres |
| Rechargement | léger 8 s · moyen 11 s · lourd 15 s | Spec §6.1 : 8 à 15 s selon calibre |
| Dispersion (demi-angle) | 1 tube 1,5° · 2 tubes 1,0° · 3 tubes 0,5° | Spec §6.1 : tube long = plus précis |
| Éclatement | 10 % si tube léger **et** 3 gargousses, 0 sinon | Spec §6.1 |
| Site, azimut | −5° à +20°, ±15° | Spec §6.2 |
| Traînée de l'air | 0,01 m⁻¹ | Voir plus haut |
| Énergie par point de dureté | 20 000 J | Planche de chêne (dureté 2) = 40 kJ |
| Ricochet | angle rasant < 12° sur un solide, < 6° sur l'eau | Spec §6.3 : « impact très oblique » |
| Restitution au ricochet | 0,5 de la vitesse | Le boulet repart, affaibli |
| Traînée de l'eau | 0,3 m⁻¹ | Un boulet perd la moitié de sa vitesse en 2,3 m d'eau |
| Arrêt dans l'eau | sous 5 m/s | Il coule |
| Toile traversée | 500 J et 1 cran d'intégrité | Une voile se troue, elle n'arrête rien |

Ce que ces chiffres donnent, et que les tests figent :

| Tir, à angle droit, sur des planches de chêne | Planches percées |
|---|---|
| Lourd, 3 tubes, 3 gargousses (250 m/s), à bout portant | **8** : muraille, cloisons et muraille opposée |
| Le même à ~100 m (90 m/s) | **1** |
| Léger, 1 tube, 1 gargousse (150 m/s), à bout portant | **0** : il s'arrête sur la muraille, intacte |
| Boulet rouge lourd à 250 m/s | **5** |
| Boulet ramé lourd à 250 m/s | **1** |
| Mitraille | **0**, toujours |

---

## Découpage en livraisons

| Partie | Lot du backlog (#4) | Tâches | Vérification | PR |
|---|---|---|---|---|
| **A. Cœur pur** | D2 | 1 à 9 | `:core:test`, job `coeur` (GitHub et Forgejo) | une |
| **B. Couche forge, tir sans joueur** | D3 | 10 à 14 | `:forge:build` (job `forge`, GitHub seul) + `/naval fire` au RCON | une |
| **C. Couche forge, le servant** | D4 | 15 à 17 | `:forge:build` + essai court | une |
| **D. Essai en jeu** | Gabin | 18 | protocole écrit | — |

La partie A ne dépend de rien d'autre que du cœur existant : elle peut se faire pendant l'essai du
jalon 4. La partie B se vérifie entièrement au RCON, comme le plan 2 l'a été : `/naval fire` tire
depuis une position donnée, sans joueur. La partie C est la seule qui demande un joueur pour être
vue, et c'est pour cela qu'elle est séparée.

---

## File Structure

| Fichier | Responsabilité | Pur |
|---|---|---|
| `core/…/core/gunnery/Vec3.java` | Vecteur immuable minimal, sans JOML | ✅ |
| `core/…/core/gunnery/Calibre.java` | Léger, moyen, lourd : masse du boulet, rechargement | ✅ |
| `core/…/core/gunnery/GunSpec.java` | La pièce assemblée : `v₀`, dispersion, risque d'éclatement | ✅ |
| `core/…/core/gunnery/Assembly.java` | Résultat d'assemblage : pièce prête ou refus motivé | ✅ |
| `core/…/core/gunnery/Munition.java` | Plein, ramé, mitraille, rouge : ce que chacune fait aux blocs | ✅ |
| `core/…/core/gunnery/LoadingCycle.java` | Écouvillon → poudre → boulet → feu, avec rechargement | ✅ |
| `core/…/core/gunnery/Aim.java` | Site et azimut bornés, direction dans le repère du navire | ✅ |
| `core/…/core/gunnery/Muzzle.java` | Vitesse de départ (bouche + navire), dispersion | ✅ |
| `core/…/core/gunnery/Ballistics.java` | Un sous-pas de vol : gravité et traînée quadratique | ✅ |
| `core/…/core/gunnery/VoxelTraversal.java` | Les voxels traversés par un segment, dans l'ordre | ✅ |
| `core/…/core/gunnery/Material.java` | Nature et dureté d'un bloc, vu du boulet | ✅ |
| `core/…/core/gunnery/BlockMedium.java` | Interface : coordonnées → `Material` | ✅ |
| `core/…/core/gunnery/Penetration.java` | Dépense l'énergie le long d'un segment : casse, troue, ricoche, s'arrête | ✅ |
| `core/…/core/gunnery/Grapeshot.java` | Le cône de mitraille et la létalité | ✅ |
| `forge/…/mc/block/CannonCarriageBlock.java` | Affût : porte la pièce, reçoit les clics de chargement | — |
| `forge/…/mc/block/CannonTubeBlock.java` | Tube : son calibre | — |
| `forge/…/mc/block/entity/CannonBlockEntity.java` | La pièce entière : assemblage, cycle, pointage, persistance | — |
| `forge/…/mc/item/WaterlineItems.java` | Écouvillon, gargousse, quatre munitions | — |
| `forge/…/mc/gunnery/CannonScanner.java` | Lit les tubes alignés devant l'affût | — |
| `forge/…/mc/gunnery/WorldMedium.java` | `BlockMedium` sur le monde ou sur un navire | — |
| `forge/…/mc/gunnery/CannonballEntity.java` | Le boulet : vol, traversée monde et navires | — |
| `forge/…/mc/gunnery/ImpactApplier.java` | Applique un `SegmentResult` au monde | — |
| `forge/…/mc/gunnery/CannonFiring.java` | Mise à feu : départ, éclatement, recul visuel | — |
| `forge/…/mc/block/entity/WaterlineBlockEntities.java` | Enregistrement de l'entité de bloc | — |
| `forge/…/mc/gunnery/WaterlineEntities.java` | Enregistrement de l'entité boulet | — |
| `forge/…/mc/gunnery/GunnerSeat.java` | Le servant : siège derrière la culasse, lecture de la visée, descente | — |
| `forge/…/mc/network/WaterlineNetwork.java` | Canal réseau `waterline:main` | — |
| `forge/…/mc/network/FireCannonPacket.java` | Paquet de mise à feu, sans charge utile | — |
| `forge/…/mc/client/CannonballRenderer.java` | Traceur côté client | — |
| `forge/…/mc/command/NavalCommands.java` | *Modifié* : `/naval fire` | — |
| `forge/src/main/resources/**` | Modèles, textures, traductions, recettes, tables de butin | — |

---

# Partie A : le cœur pur (lot D2)

Une PR. Chaque tâche suit le cycle des plans précédents : test qui échoue, implémentation,
test qui passe, commit. Les tests sont donnés en entier : ce sont eux qui fixent le contrat.
L'implémentation est décrite par ses formules et ses règles ; elle tient à chaque fois en moins
de cent lignes.

**Toutes les commandes `./gradlew` des tâches 1 à 9 se lancent avec `WATERLINE_SANS_FORGE=1`
devant**, par exemple `WATERLINE_SANS_FORGE=1 ./gradlew :core:test --tests '*Vec3Test*'`. Sans
cette variable, Gradle configure ForgeGradle et télécharge Minecraft, ce qui coûte un quart
d'heure et 2 Go pour des tests qui n'en ont pas besoin. Les étapes l'omettent pour rester
lisibles.

Commande de la partie entière, identique au job `coeur` :

```bash
WATERLINE_SANS_FORGE=1 ./gradlew -Dorg.gradle.jvmargs=-Xmx1g :core:test
```

---

### Task 1: `Vec3`, un vecteur sans JOML

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Vec3.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/Vec3Test.java`

**Interfaces:**
- Consumes: rien
- Produces:
  - `record Vec3(double x, double y, double z)`
  - `static final Vec3 ZERO`, `UP` (0, 1, 0)
  - `Vec3 plus(Vec3)`, `minus(Vec3)`, `scale(double)`, `double dot(Vec3)`, `Vec3 cross(Vec3)`, `double length()`, `Vec3 normalized()`

Pourquoi pas JOML : `core` ne l'importe pas, c'est la règle qui garde le modèle vivant si VS2 change.
Le cœur existant passe des triplets de `double` ; l'artillerie manipule assez de vitesses et de
directions pour qu'un type immuable évite des erreurs d'ordre d'arguments.

- [ ] **Step 1: Écrire les tests qui échouent**

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class Vec3Test {

    @Test
    void arithmeticIsComponentWise() {
        Vec3 a = new Vec3(1, 2, 3);
        Vec3 b = new Vec3(4, 5, 6);
        assertEquals(new Vec3(5, 7, 9), a.plus(b));
        assertEquals(new Vec3(-3, -3, -3), a.minus(b));
        assertEquals(new Vec3(2, 4, 6), a.scale(2));
        assertEquals(32.0, a.dot(b), 1e-12);
    }

    @Test
    void crossFollowsTheRightHandRule() {
        // Nord (−z) × haut (+y) = est (+x) : la droite du canonnier qui regarde au nord.
        // Comparé par distance et non par equals : le produit donne −0.0 en y, et l'égalité
        // d'un record compare les double avec Double.compare, pour qui −0.0 ≠ 0.0.
        Vec3 right = new Vec3(0, 0, -1).cross(Vec3.UP);
        assertEquals(0.0, right.minus(new Vec3(1, 0, 0)).length(), 1e-12);
    }

    @Test
    void normalizedHasUnitLength() {
        assertEquals(1.0, new Vec3(3, 4, 12).normalized().length(), 1e-12);
    }

    @Test
    void theZeroVectorHasNoDirection() {
        assertThrows(IllegalStateException.class, Vec3.ZERO::normalized);
    }
}
```

- [ ] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*Vec3Test*'`
Expected: FAIL — `Vec3` n'existe pas

- [ ] **Step 3: Écrire l'implémentation**

Record immuable. `normalized()` lève `IllegalStateException("vecteur nul : aucune direction")` si
la longueur est inférieure à `1e-12`.

- [ ] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*Vec3Test*'`
Expected: PASS — 4 tests

- [ ] **Step 5: Commit**

```bash
git add core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Vec3.java core/src/test/java/fr/gabinsimond/waterline/core/gunnery/Vec3Test.java
git commit -m "feat(core): add a pure vector type for gunnery"
```

---

### Task 2: `Calibre`, `GunSpec` et `Assembly`, la pièce

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Calibre.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/GunSpec.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Assembly.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/GunSpecTest.java`

**Interfaces:**
- Consumes: rien
- Produces:
  - `enum Calibre { LIGHT, MEDIUM, HEAVY }` avec `double shotMass()` (kg) et `int reloadTicks()`
  - `record GunSpec(Calibre calibre, int tubes)`, `tubes` de 1 à 3
  - `static final double MIN_MUZZLE_VELOCITY = 150.0`, `MAX_MUZZLE_VELOCITY = 250.0`
  - `static final int MAX_TUBES = 3`, `MAX_CHARGES = 3`
  - `static final double OVERCHARGE_BURST_CHANCE = 0.10`
  - `double muzzleVelocity(int charges)`, `double dispersion()` (demi-angle, radians), `double burstChance(int charges)`
  - `static Assembly GunSpec.assemble(List<Calibre> tubesFromBreech)`
  - `sealed interface Assembly` avec `record Ready(GunSpec spec)` et `record Refused(String reason)`

Spec §6.1 : « Affût + 1 à 3 tubes alignés. Tube long = vitesse initiale et précision supérieures.
Le type de tube détermine le calibre. » Une pièce est donc un calibre et une longueur. Mélanger
deux calibres sur un même affût n'a pas de sens physique : c'est un refus, avec sa raison, que la
couche forge affichera telle quelle.

- [ ] **Step 1: Écrire les tests qui échouent**

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class GunSpecTest {

    @Test
    void muzzleVelocitySpansTheSpecRange() {
        // Spec §6.3 : v₀ ≈ 150–250 m/s selon charge et longueur de tube
        assertEquals(150.0, new GunSpec(Calibre.HEAVY, 1).muzzleVelocity(1), 1e-9);
        assertEquals(250.0, new GunSpec(Calibre.HEAVY, 3).muzzleVelocity(3), 1e-9);
        assertEquals(200.0, new GunSpec(Calibre.LIGHT, 1).muzzleVelocity(3), 1e-9);
    }

    @Test
    void moreChargeAndLongerTubeBothShootFaster() {
        GunSpec shortGun = new GunSpec(Calibre.MEDIUM, 1);
        GunSpec longGun = new GunSpec(Calibre.MEDIUM, 3);
        assertTrue(shortGun.muzzleVelocity(2) > shortGun.muzzleVelocity(1));
        assertTrue(longGun.muzzleVelocity(1) > shortGun.muzzleVelocity(1));
    }

    @Test
    void aLongerTubeIsMoreAccurate() {
        assertTrue(new GunSpec(Calibre.HEAVY, 3).dispersion()
            < new GunSpec(Calibre.HEAVY, 1).dispersion());
    }

    @Test
    void reloadTimeGrowsWithCalibreWithinTheSpec() {
        // Spec §6.1 : rechargement 8 à 15 s selon calibre
        assertEquals(8 * 20, Calibre.LIGHT.reloadTicks());
        assertEquals(15 * 20, Calibre.HEAVY.reloadTicks());
        assertTrue(Calibre.MEDIUM.reloadTicks() > Calibre.LIGHT.reloadTicks());
        assertTrue(Calibre.HEAVY.shotMass() > Calibre.MEDIUM.shotMass());
    }

    @Test
    void onlyAnOverchargedLightTubeMayBurst() {
        // Spec §6.1 : surcharger un tube léger de 3 gargousses risque l'éclatement
        assertEquals(GunSpec.OVERCHARGE_BURST_CHANCE,
            new GunSpec(Calibre.LIGHT, 1).burstChance(3), 1e-12);
        assertEquals(0.0, new GunSpec(Calibre.LIGHT, 1).burstChance(2), 1e-12);
        assertEquals(0.0, new GunSpec(Calibre.HEAVY, 1).burstChance(3), 1e-12);
    }

    @Test
    void chargesOutsideOneToThreeAreRefused() {
        GunSpec gun = new GunSpec(Calibre.MEDIUM, 2);
        assertThrows(IllegalArgumentException.class, () -> gun.muzzleVelocity(0));
        assertThrows(IllegalArgumentException.class, () -> gun.muzzleVelocity(4));
    }

    @Test
    void assemblyAcceptsOneToThreeTubesOfTheSameCalibre() {
        Assembly a = GunSpec.assemble(List.of(Calibre.HEAVY, Calibre.HEAVY));
        assertEquals(new GunSpec(Calibre.HEAVY, 2), assertInstanceOf(Assembly.Ready.class, a).spec());
    }

    @Test
    void assemblyRefusesMixedCalibresTooManyTubesOrNone() {
        assertInstanceOf(Assembly.Refused.class,
            GunSpec.assemble(List.of(Calibre.HEAVY, Calibre.LIGHT)));
        assertInstanceOf(Assembly.Refused.class,
            GunSpec.assemble(List.of(Calibre.LIGHT, Calibre.LIGHT, Calibre.LIGHT, Calibre.LIGHT)));
        assertInstanceOf(Assembly.Refused.class, GunSpec.assemble(List.of()));
    }
}
```

- [ ] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*GunSpecTest*'`
Expected: FAIL — les classes n'existent pas

- [ ] **Step 3: Écrire l'implémentation**

- `Calibre` : `LIGHT(2.7, 160)`, `MEDIUM(5.4, 220)`, `HEAVY(10.9, 300)`. Javadoc : 6, 12 et 24 livres.
- `muzzleVelocity(c)` = `150 + 25·(c − 1) + 25·(tubes − 1)`. Le calibre n'y entre pas : la spec
  lie `v₀` à la charge et à la longueur seulement. Le calibre pèse par la masse, donc par l'énergie.
- `dispersion()` : `toRadians(1.5)`, `toRadians(1.0)`, `toRadians(0.5)` pour 1, 2, 3 tubes.
- `burstChance(c)` : `OVERCHARGE_BURST_CHANCE` si `calibre == LIGHT && c == MAX_CHARGES`, sinon 0.
- Constructeur compact : `calibre` non nul, `tubes` dans [1, 3].
- `assemble` : refus « aucun tube devant l'affût », « une pièce porte au plus 3 tubes »,
  « tous les tubes d'une pièce doivent être du même calibre ».

- [ ] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*GunSpecTest*'`
Expected: PASS — 8 tests

- [ ] **Step 5: Commit**

```bash
git add core/src/main/java/fr/gabinsimond/waterline/core/gunnery core/src/test/java/fr/gabinsimond/waterline/core/gunnery
git commit -m "feat(core): model a gun as a calibre and a tube length"
```

---

### Task 3: `Munition` et `LoadingCycle`, le rythme d'un équipage

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Munition.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/LoadingCycle.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/LoadingCycleTest.java`

**Interfaces:**
- Consumes: `GunSpec`, `Calibre` (tâche 2)
- Produces:
  - `enum Munition { SOLID, CHAIN, GRAPE, HEATED }` avec `double solidCostFactor()`, `double riggingCostFactor()`, `int sailNotches()`, `boolean sweepsSideways()`, `boolean ignites()`, `int pellets()`
  - `record LoadingCycle(Stage stage, int charges, Munition munition, long readyAtTick)`
  - `enum LoadingCycle.Stage { FOUL, CLEAN, CHARGED, LOADED }`
  - `static LoadingCycle LoadingCycle.ready()` : pièce neuve, propre, vide
  - `Step swab()`, `Step addCharge()`, `Step loadShot(Munition)`, `Step fire(long nowTick, GunSpec spec)`
  - `record LoadingCycle.Step(LoadingCycle next, Shot fired, String refusal)` avec `boolean accepted()`
  - `record LoadingCycle.Shot(int charges, Munition munition)`

| Munition | `solidCostFactor` | `riggingCostFactor` | `sailNotches` | `sweepsSideways` | `ignites` | `pellets` |
|---|---|---|---|---|---|---|
| `SOLID` | 1,0 | 1,0 | 1 | non | non | 1 |
| `CHAIN` | 6,0 | 0,1 | 2 | **oui** | non | 1 |
| `GRAPE` | +∞ | +∞ | 1 | non | non | 9 |
| `HEATED` | 1,6 | 1,0 | 1 | non | **oui** | 1 |

Le multiplicateur de coût est le levier unique qui traduit le tableau §6.5 : un coût infini signifie
« ne casse jamais ce genre de bloc ». Le boulet ramé coûte six fois plus cher contre la coque et dix
fois moins contre un mât : « peu de pénétration, ravage gréement et voiles ».

Cycle (spec §6.1) : écouvillon → poudre (1 à 3 gargousses) → boulet → mise à feu. Le pointage
n'est pas une étape du cycle : il se fait à tout moment, c'est la tâche 4.

- [ ] **Step 1: Écrire les tests qui échouent**

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LoadingCycleTest {

    private static final GunSpec HEAVY = new GunSpec(Calibre.HEAVY, 2);

    private static LoadingCycle loaded(int charges, Munition munition) {
        LoadingCycle c = LoadingCycle.ready();
        for (int i = 0; i < charges; i++) {
            c = c.addCharge().next();
        }
        return c.loadShot(munition).next();
    }

    @Test
    void theFullDrillFiresTheShotThatWasLoaded() {
        LoadingCycle.Step fired = loaded(2, Munition.SOLID).fire(1000, HEAVY);
        assertTrue(fired.accepted());
        assertEquals(new LoadingCycle.Shot(2, Munition.SOLID), fired.fired());
        assertEquals(LoadingCycle.Stage.FOUL, fired.next().stage());
    }

    @Test
    void firingFoulsTheBoreAndStartsTheReload() {
        LoadingCycle after = loaded(1, Munition.SOLID).fire(1000, HEAVY).next();
        assertEquals(1000 + Calibre.HEAVY.reloadTicks(), after.readyAtTick());
        assertEquals(0, after.charges());
        assertNull(after.munition());
    }

    @Test
    void powderGoesIntoAFoulBoreOnlyAfterTheSwab() {
        LoadingCycle foul = loaded(1, Munition.SOLID).fire(0, HEAVY).next();
        LoadingCycle.Step refused = foul.addCharge();
        assertFalse(refused.accepted());
        assertSame(foul, refused.next());
        assertTrue(foul.swab().next().addCharge().accepted());
    }

    @Test
    void noMoreThanThreeCharges() {
        LoadingCycle three = LoadingCycle.ready().addCharge().next().addCharge().next()
            .addCharge().next();
        assertEquals(3, three.charges());
        assertFalse(three.addCharge().accepted());
    }

    @Test
    void noShotWithoutPowderAndNoFireWithoutShot() {
        assertFalse(LoadingCycle.ready().loadShot(Munition.SOLID).accepted());
        LoadingCycle charged = LoadingCycle.ready().addCharge().next();
        assertFalse(charged.fire(0, HEAVY).accepted());
    }

    @Test
    void aFastCrewStillWaitsForTheReload() {
        // Spec §6.1 : le rythme est volontairement lent, c'est celui d'un équipage
        LoadingCycle reloaded = loaded(1, Munition.SOLID).fire(0, HEAVY).next()
            .swab().next().addCharge().next().loadShot(Munition.SOLID).next();
        assertFalse(reloaded.fire(Calibre.HEAVY.reloadTicks() - 1, HEAVY).accepted());
        assertTrue(reloaded.fire(Calibre.HEAVY.reloadTicks(), HEAVY).accepted());
    }

    @Test
    void munitionsMatchTheSpecTable() {
        // Spec §6.5
        assertTrue(Double.isInfinite(Munition.GRAPE.solidCostFactor()), "la mitraille n'entame pas la coque");
        assertTrue(Munition.CHAIN.solidCostFactor() > Munition.HEATED.solidCostFactor());
        assertTrue(Munition.HEATED.solidCostFactor() > Munition.SOLID.solidCostFactor());
        assertTrue(Munition.CHAIN.riggingCostFactor() < Munition.SOLID.riggingCostFactor());
        assertTrue(Munition.HEATED.ignites());
        assertTrue(Munition.GRAPE.pellets() > 1);
    }
}
```

- [ ] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*LoadingCycleTest*'`
Expected: FAIL — les classes n'existent pas

- [ ] **Step 3: Écrire l'implémentation**

Transitions, toutes immuables ; un refus rend `this` inchangé et une raison en français :

| Action | Accepté depuis | Résultat | Refus |
|---|---|---|---|
| `swab()` | `FOUL` | `CLEAN` | « la pièce est déjà propre » |
| `addCharge()` | `CLEAN`, `CHARGED` avec `charges < 3` | `CHARGED`, `charges + 1` | « écouvillonner d'abord » (FOUL), « trois gargousses au plus », « le boulet est déjà chargé » |
| `loadShot(m)` | `CHARGED` | `LOADED`, `munition = m` | « pas de poudre » |
| `fire(now, spec)` | `LOADED` et `now ≥ readyAtTick` | `FOUL`, vide, `readyAtTick = now + reloadTicks`, `fired = Shot` | « rien à tirer », « rechargement en cours » |

- [ ] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*LoadingCycleTest*'`
Expected: PASS — 7 tests

- [ ] **Step 5: Commit**

```bash
git add core/src/main/java/fr/gabinsimond/waterline/core/gunnery core/src/test/java/fr/gabinsimond/waterline/core/gunnery
git commit -m "feat(core): add munitions and the loading drill"
```

---

### Task 4: `Aim` et `Muzzle`, pointer relativement au navire

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Aim.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Muzzle.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/AimTest.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/MuzzleTest.java`

**Interfaces:**
- Consumes: `Vec3` (tâche 1)
- Produces:
  - `record Aim(double elevation, double azimuth)`, toujours dans les bornes
  - `static final double MIN_ELEVATION = toRadians(-5)`, `MAX_ELEVATION = toRadians(20)`, `MAX_AZIMUTH = toRadians(15)`
  - `static Aim Aim.clamped(double elevation, double azimuth)`, `static final Aim LEVEL`
  - `Vec3 direction(Vec3 forward, Vec3 up)` : direction de tir dans le repère où `forward` et `up` sont exprimés
  - `static Vec3 Muzzle.launchVelocity(Vec3 direction, double muzzleSpeed, Vec3 shipVelocity, Vec3 shipOmega, Vec3 muzzleFromCentreOfMass)`
  - `static Vec3 Muzzle.scatter(Vec3 direction, double halfAngle, RandomGenerator rng)`

Le pointage est relatif au navire (spec §6.2) : `direction` reçoit l'avant de la pièce et le haut
**du navire**, exprimés dans le repère du navire. La couche forge transforme le résultat en
coordonnées monde. Quand le navire roule, ce haut s'incline et la ligne de visée monte et descend
avec lui : le geste « tirer au bon moment du roulis » ne demande aucune ligne de code.

La vitesse de départ suit la spec §6.3 : vecteur de bouche **plus** vitesse du navire au point de
bouche, `v + ω × r`. Le terme `ω × r` est ce qui rend le roulis dangereux : une pièce de flanc
monte ou descend à quelques mètres par seconde au moment du coup.

- [ ] **Step 1: Écrire les tests qui échouent**

`AimTest.java` :

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AimTest {

    private static final Vec3 NORTH = new Vec3(0, 0, -1);

    @Test
    void aimIsClampedToTheSpecArc() {
        // Spec §6.2 : site −5° à +20°, azimut ±15°
        Aim a = Aim.clamped(Math.toRadians(45), Math.toRadians(-40));
        assertEquals(Math.toRadians(20), a.elevation(), 1e-12);
        assertEquals(Math.toRadians(-15), a.azimuth(), 1e-12);
        assertEquals(Math.toRadians(-5), Aim.clamped(Math.toRadians(-30), 0).elevation(), 1e-12);
    }

    @Test
    void levelAimPointsAlongThePiece() {
        Vec3 d = Aim.LEVEL.direction(NORTH, Vec3.UP);
        assertEquals(0.0, d.minus(NORTH).length(), 1e-12);
    }

    @Test
    void elevationLiftsTheLineOfFire() {
        Vec3 d = Aim.clamped(Math.toRadians(20), 0).direction(NORTH, Vec3.UP);
        assertEquals(Math.sin(Math.toRadians(20)), d.y(), 1e-12);
        assertEquals(1.0, d.length(), 1e-12);
    }

    @Test
    void positiveAzimuthTrainsToTheGunnersRight() {
        Vec3 d = Aim.clamped(0, Math.toRadians(15)).direction(NORTH, Vec3.UP);
        assertTrue(d.x() > 0, "face au nord, la droite est l'est");
    }

    @Test
    void theLineOfFireRollsWithTheShip() {
        // Navire gîté de 10° : le « haut » du navire penche, la visée suit.
        double roll = Math.toRadians(10);
        Vec3 tiltedUp = new Vec3(Math.sin(roll), Math.cos(roll), 0);
        Vec3 starboardGun = new Vec3(Math.cos(roll), -Math.sin(roll), 0);
        Vec3 d = Aim.LEVEL.direction(starboardGun, tiltedUp);
        assertTrue(d.y() < 0, "pièce de tribord, navire gîté sur tribord : le coup plonge");
    }
}
```

`MuzzleTest.java` :

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class MuzzleTest {

    private static final Vec3 EAST = new Vec3(1, 0, 0);

    @Test
    void aStillShipAddsNothing() {
        Vec3 v = Muzzle.launchVelocity(EAST, 200, Vec3.ZERO, Vec3.ZERO, new Vec3(3, 1, 0));
        assertEquals(0.0, v.minus(new Vec3(200, 0, 0)).length(), 1e-9);
    }

    @Test
    void theShipsWayIsAddedToTheShot() {
        Vec3 v = Muzzle.launchVelocity(EAST, 200, new Vec3(0, 0, -4), Vec3.ZERO, Vec3.ZERO);
        assertEquals(-4.0, v.z(), 1e-9);
    }

    @Test
    void rollingLiftsTheMuzzleOnTheRisingSide() {
        // Spec §6.3 : + vitesse du navire au point de bouche (ω × r).
        // Roulis autour de z à 0,2 rad/s, pièce à 3 m sur tribord (+x) : ω × r = (0, 0,6, 0)
        Vec3 v = Muzzle.launchVelocity(EAST, 200, Vec3.ZERO, new Vec3(0, 0, 0.2), new Vec3(3, 0, 0));
        assertEquals(0.6, v.y(), 1e-9);
    }

    @Test
    void scatterStaysInsideTheCone() {
        double half = Math.toRadians(1.5);
        Random rng = new Random(42);
        for (int i = 0; i < 1000; i++) {
            Vec3 d = Muzzle.scatter(EAST, half, rng);
            assertEquals(1.0, d.length(), 1e-9);
            assertTrue(Math.acos(Math.min(1.0, d.dot(EAST))) <= half + 1e-9);
        }
    }

    @Test
    void scatterIsReproducibleFromASeed() {
        Vec3 a = Muzzle.scatter(EAST, 0.05, new Random(7));
        Vec3 b = Muzzle.scatter(EAST, 0.05, new Random(7));
        assertEquals(a, b);
    }

    @Test
    void aZeroConeDoesNotScatter() {
        assertEquals(0.0, Muzzle.scatter(EAST, 0.0, new Random(1)).minus(EAST).length(), 1e-12);
    }
}
```

- [ ] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*AimTest*' --tests '*MuzzleTest*'`
Expected: FAIL — les classes n'existent pas

- [ ] **Step 3: Écrire l'implémentation**

- `direction(f, u)` : `right = f × u` normalisé ; `h = cos(az)·f + sin(az)·right` ;
  `d = cos(el)·h + sin(el)·u`, normalisé.
- `launchVelocity` : `direction.normalized()·speed + shipVelocity + shipOmega × r`.
- `scatter` : tirage uniforme sur la calotte de demi-angle `α` : `cosθ = 1 − u·(1 − cos α)`,
  `φ = 2π·v`, dans une base orthonormée construite autour de `direction` (prendre `UP` comme
  auxiliaire, ou `(1, 0, 0)` si `direction` est presque verticale). `α = 0` rend `direction`.

- [ ] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*AimTest*' --tests '*MuzzleTest*'`
Expected: PASS — 11 tests

- [ ] **Step 5: Commit**

```bash
git add core/src/main/java/fr/gabinsimond/waterline/core/gunnery core/src/test/java/fr/gabinsimond/waterline/core/gunnery
git commit -m "feat(core): aim relative to the ship and add its motion to the shot"
```

---

### Task 5: `Ballistics`, la trajectoire

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Ballistics.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/BallisticsTest.java`

**Interfaces:**
- Consumes: `Vec3`
- Produces:
  - `record Ballistics.State(Vec3 position, Vec3 velocity)`
  - `static State Ballistics.step(State s, double dt, double drag)`
  - `static final double GRAVITY = 9.81`, `AIR_DRAG = 0.01` (m⁻¹)
  - `static final double TICK_SECONDS = 0.05`, `static final int SUBSTEPS_PER_TICK = 10`

Accélération `a = (0, −g, 0) − k·|v|·v`. Euler semi-implicite : `v' = v + a·dt`, puis
`p' = p + v'·dt`. Stable pour ce régime, et dix sous-pas par tick bornent le segment parcouru
à 1,25 m à 250 m/s : la traversée de voxels n'a jamais à sauter d'un bout à l'autre d'un navire.

- [ ] **Step 1: Écrire les tests qui échouent**

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BallisticsTest {

    private static final double DT = Ballistics.TICK_SECONDS / Ballistics.SUBSTEPS_PER_TICK;

    /** Tir depuis le niveau de la mer ; rend la distance horizontale au retour à y = 0. */
    private static double rangeOnFlatSea(double speed, double elevationDegrees) {
        double el = Math.toRadians(elevationDegrees);
        Ballistics.State s = new Ballistics.State(Vec3.ZERO,
            new Vec3(speed * Math.cos(el), speed * Math.sin(el), 0));
        for (int i = 0; i < 200_000; i++) {
            Ballistics.State next = Ballistics.step(s, DT, Ballistics.AIR_DRAG);
            if (next.position().y() < 0) {
                return next.position().x();
            }
            s = next;
        }
        throw new AssertionError("le boulet ne retombe jamais");
    }

    @Test
    void withoutDragTheFlightIsAParabola() {
        Ballistics.State s = new Ballistics.State(Vec3.ZERO, new Vec3(10, 10, 0));
        for (int i = 0; i < 200; i++) {
            s = Ballistics.step(s, 0.005, 0.0);
        }
        assertEquals(10.0, s.position().x(), 1e-9);
        assertEquals(10.0 - 0.5 * 9.81, s.position().y(), 0.05);
    }

    @Test
    void rangeAtFullElevationFallsInTheSpecWindow() {
        // Spec §6.3 : v₀ 150–250 m/s, portée 100–300 blocs
        double slow = rangeOnFlatSea(150, 20);
        double fast = rangeOnFlatSea(250, 20);
        assertTrue(slow >= 100 && slow <= 300, "150 m/s porte à " + slow);
        assertTrue(fast >= 100 && fast <= 300, "250 m/s porte à " + fast);
        assertTrue(fast > slow);
    }

    @Test
    void elevationBuysRange() {
        assertTrue(rangeOnFlatSea(200, 20) > rangeOnFlatSea(200, 2));
    }

    @Test
    void dragBleedsSpeedFast() {
        // C'est ce qui fait de la pénétration une affaire de distance
        Ballistics.State s = new Ballistics.State(new Vec3(0, 100, 0), new Vec3(250, 0, 0));
        while (s.position().x() < 100) {
            s = Ballistics.step(s, DT, Ballistics.AIR_DRAG);
        }
        assertTrue(s.velocity().length() < 125, "vitesse à 100 m : " + s.velocity().length());
    }

    @Test
    void dragOpposesMotion() {
        Ballistics.State s = new Ballistics.State(Vec3.ZERO, new Vec3(0, 0, -200));
        Ballistics.State next = Ballistics.step(s, DT, Ballistics.AIR_DRAG);
        assertTrue(next.velocity().z() > -200);
    }
}
```

- [ ] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*BallisticsTest*'`
Expected: FAIL — `Ballistics` n'existe pas

- [ ] **Step 3: Écrire l'implémentation**

Voir les formules ci-dessus. La javadoc de `AIR_DRAG` reprend la section « Pourquoi une traînée
vingt fois la traînée réelle » et son tableau : la prochaine personne qui la trouvera absurde doit
trouver la raison à côté du nombre.

- [ ] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*BallisticsTest*'`
Expected: PASS — 5 tests. Repères mesurés à l'écriture du plan : 203 m à 150 m/s, 260 m à 250 m/s,
91 m/s après 100 m.

- [ ] **Step 5: Commit**

```bash
git add core/src/main/java/fr/gabinsimond/waterline/core/gunnery core/src/test/java/fr/gabinsimond/waterline/core/gunnery
git commit -m "feat(core): fly a cannonball under gravity and quadratic drag"
```

---

### Task 6: `VoxelTraversal`, les blocs traversés, dans l'ordre

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/VoxelTraversal.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/VoxelTraversalTest.java`

**Interfaces:**
- Consumes: `Vec3`
- Produces:
  - `record Voxel(int x, int y, int z)` (dans `VoxelTraversal`, ou fichier propre)
  - `record Crossing(Voxel voxel, int normalX, int normalY, int normalZ, double entry, double exit)`
  - `static List<Crossing> VoxelTraversal.traverse(Vec3 from, Vec3 to)`

Algorithme d'Amanatides et Woo (1987) : on avance d'une face de voxel à la suivante, en choisissant
à chaque pas l'axe dont la prochaine face est la plus proche. `entry` et `exit` sont des distances
en mètres depuis `from`. La normale est celle de la face **par laquelle on entre** dans le voxel,
orientée vers l'extérieur du voxel, donc vers d'où vient le boulet ; elle vaut (0, 0, 0) pour le
premier voxel, celui qui contient `from`. C'est elle qui donne l'angle d'incidence du ricochet.

- [ ] **Step 1: Écrire les tests qui échouent**

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class VoxelTraversalTest {

    private static VoxelTraversal.Voxel v(int x, int y, int z) {
        return new VoxelTraversal.Voxel(x, y, z);
    }

    private static List<VoxelTraversal.Voxel> voxels(List<VoxelTraversal.Crossing> crossings) {
        return crossings.stream().map(VoxelTraversal.Crossing::voxel).toList();
    }

    @Test
    void alongAnAxis() {
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(0.5, 0.5, 0.5), new Vec3(3.5, 0.5, 0.5));
        assertEquals(List.of(v(0, 0, 0), v(1, 0, 0), v(2, 0, 0), v(3, 0, 0)), voxels(c));
        assertEquals(0.0, c.get(0).entry(), 1e-12);
        assertEquals(0.5, c.get(1).entry(), 1e-12);
        assertEquals(1.5, c.get(1).exit(), 1e-12);
        assertEquals(3.0, c.get(3).exit(), 1e-12);
        assertEquals(-1, c.get(1).normalX(), "on entre par la face ouest");
    }

    @Test
    void theFirstVoxelHasNoEntryFace() {
        VoxelTraversal.Crossing first = VoxelTraversal.traverse(
            new Vec3(0.5, 0.5, 0.5), new Vec3(3.5, 0.5, 0.5)).get(0);
        assertEquals(0, first.normalX());
        assertEquals(0, first.normalY());
        assertEquals(0, first.normalZ());
    }

    @Test
    void backwardsTheNormalFlips() {
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(3.5, 0.5, 0.5), new Vec3(0.5, 0.5, 0.5));
        assertEquals(List.of(v(3, 0, 0), v(2, 0, 0), v(1, 0, 0), v(0, 0, 0)), voxels(c));
        assertEquals(1, c.get(1).normalX());
    }

    @Test
    void diagonallyEveryCrossedVoxelIsVisited() {
        // y = 0,5 + 0,5·(x − 0,5) : coupe x=1 à y=0,75, puis y=1 à x=1,5, puis x=2 à y=1,25
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(0.5, 0.5, 0.5), new Vec3(2.5, 1.5, 0.5));
        assertEquals(List.of(v(0, 0, 0), v(1, 0, 0), v(1, 1, 0), v(2, 1, 0)), voxels(c));
        assertEquals(-1, c.get(2).normalY(), "on entre en (1,1,0) par le dessous");
    }

    @Test
    void negativeCoordinatesFloorCorrectly() {
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(-0.5, 0.5, 0.5), new Vec3(0.5, 0.5, 0.5));
        assertEquals(List.of(v(-1, 0, 0), v(0, 0, 0)), voxels(c));
    }

    @Test
    void aZeroLengthSegmentIsOneVoxel() {
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(
            new Vec3(2.2, 3.3, 4.4), new Vec3(2.2, 3.3, 4.4));
        assertEquals(List.of(v(2, 3, 4)), voxels(c));
    }

    @Test
    void lengthsAddUpToTheSegment() {
        Vec3 from = new Vec3(0.1, 0.7, 0.3);
        Vec3 to = new Vec3(4.9, -2.2, 3.8);
        List<VoxelTraversal.Crossing> c = VoxelTraversal.traverse(from, to);
        double total = c.stream().mapToDouble(x -> x.exit() - x.entry()).sum();
        assertEquals(to.minus(from).length(), total, 1e-9);
    }
}
```

- [ ] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*VoxelTraversalTest*'`
Expected: FAIL — `VoxelTraversal` n'existe pas

- [ ] **Step 3: Écrire l'implémentation**

Voxel de départ `floor(from)`. Pour chaque axe : `step = signum(d)`, `tMax` = distance jusqu'à la
prochaine face, `tDelta = 1/|d|` (infini si `d = 0`). Boucle tant que `tMax_min ≤ longueur` : **inférieur ou
égal**, pas strictement inférieur. Un segment qui s'achève pile sur une face doit rendre le voxel
d'en face, avec `entry = exit = longueur`. Sinon ce voxel deviendrait le premier du segment
suivant, celui que `Penetration` ignore (tâche 7), et un boulet tiré dans l'axe d'une rangée de
blocs, à une coordonnée entière, la traverserait sans rien payer.

Garde de sécurité : au plus `3·⌈longueur⌉ + 3` voxels, pour qu'une entrée dégénérée (NaN) ne
boucle jamais.

Cas inverse, à connaître et sans effet : un segment qui finit pile sur une face **en marche
arrière** (vers −x, face `x = k`) rend en dernier le voxel `k − 1`, de longueur nulle. Le
segment suivant part de `floor(to) = k`, le voxel qu'on vient de quitter, ignoré comme premier
voxel, puis rentre dans `k − 1` à la distance 0. Ce voxel est donc vu deux fois. Sans effet : au
premier passage, il a été cassé (il est devenu de l'air) ou il a arrêté le boulet (qui ne repart
pas). Seule une toile, qui n'est jamais cassée, serait déchirée deux fois : il faut qu'un segment
tombe exactement sur une face, le cas est accepté.

- [ ] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*VoxelTraversalTest*'`
Expected: PASS — 7 tests

- [ ] **Step 5: Commit**

```bash
git add core/src/main/java/fr/gabinsimond/waterline/core/gunnery core/src/test/java/fr/gabinsimond/waterline/core/gunnery
git commit -m "feat(core): list the voxels a segment crosses, in order"
```

---

### Task 7: `Material`, `BlockMedium` et `Penetration`, dépenser l'énergie

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Material.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/BlockMedium.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Penetration.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/PenetrationTest.java`

**Interfaces:**
- Consumes: `Vec3`, `VoxelTraversal`, `Munition`, `Calibre`
- Produces:
  - `enum Material.Kind { AIR, WATER, SOLID, RIGGING, SAIL, UNBREAKABLE }`
  - `record Material(Kind kind, double hardness)` ; constantes `AIR`, `WATER`, `SAIL`, `UNBREAKABLE` ; fabriques `solid(double)`, `rigging(double)`
  - `@FunctionalInterface interface BlockMedium { Material at(int x, int y, int z); }`
  - `record Penetration.Config(double energyPerHardness, double sailCost, double waterDrag, double stopSpeed, double ricochetAngle, double waterRicochetAngle, double restitution)` avec `static Config defaults()`
  - `record Penetration.Projectile(double mass, Munition munition)`
  - `enum Penetration.Outcome { FLYING, STOPPED, RICOCHET }`
  - `record Penetration.SailTear(VoxelTraversal.Voxel voxel, int notches)`
  - `record Penetration.Result(Outcome outcome, Vec3 position, Vec3 velocity, List<VoxelTraversal.Voxel> broken, List<SailTear> torn, VoxelTraversal.Voxel ignited, double contactDistance)`
  - `static Result Penetration.traverse(Vec3 from, Vec3 to, Vec3 velocity, Projectile p, BlockMedium medium, Config cfg)`

Le cœur de la partie A. Il parcourt les voxels du segment `from → to` (tâche 6) avec l'énergie
`E = ½·m·|v|²` et applique, voxel par voxel, la règle de sa nature :

| Nature | Règle |
|---|---|
| `AIR` | rien |
| `WATER` | `|v| ← |v|·exp(−waterDrag·longueur)` ; sous `stopSpeed`, `STOPPED` (il coule) |
| `SOLID` | coût `hardness·energyPerHardness·solidCostFactor` ; si `E ≥ coût`, le bloc est cassé et `E −= coût` ; sinon `STOPPED` à l'entrée du voxel, bloc intact |
| `RIGGING` | idem avec `riggingCostFactor` (mât, vergue) |
| `SAIL` | jamais cassée : `sailNotches` crans d'intégrité, `E −= sailCost` ; si la munition balaie, les toiles voisines latérales aussi |
| `UNBREAKABLE` | `STOPPED` |

Avant d'appliquer la règle d'un voxel non-`AIR` qu'on **entre** (normale non nulle), le test de
ricochet : angle rasant `asin(|d·n|)` sous `ricochetAngle` (solide, gréement, inébranlable) ou sous
`waterRicochetAngle` (eau) → `RICOCHET` à l'entrée du voxel, vitesse réfléchie
`(v − 2(v·n)n)·restitution`, rien n'est cassé. Le premier voxel du segment, celui où le boulet se
trouve déjà, n'est soumis qu'à la règle de l'eau : ce qu'il contient a été traité au sous-pas
précédent.

`ignited` est le voxel où un boulet rouge s'arrête, `null` sinon. `contactDistance` est la
distance du premier voxel non-`AIR` rencontré (`+∞` s'il n'y en a pas) : la couche forge s'en sert
pour départager le monde et les navires quand un même segment traverse les deux.

Défauts : `energyPerHardness = 20 000`, `sailCost = 500`, `waterDrag = 0.3`, `stopSpeed = 5`,
`ricochetAngle = toRadians(12)`, `waterRicochetAngle = toRadians(6)`, `restitution = 0.5`.

- [ ] **Step 1: Écrire les tests qui échouent**

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PenetrationTest {

    private static final Penetration.Config CFG = Penetration.Config.defaults();
    private static final Material OAK_PLANKS = Material.solid(2.0);

    private static Penetration.Projectile heavy(Munition m) {
        return new Penetration.Projectile(Calibre.HEAVY.shotMass(), m);
    }

    /** Une rangée de {@code n} planches de chêne en x = 0 … n−1, y = z = 0. */
    private static BlockMedium planks(int n) {
        return (x, y, z) -> (y == 0 && z == 0 && x >= 0 && x < n) ? OAK_PLANKS : Material.AIR;
    }

    /** Tir horizontal vers l'est à travers la rangée. */
    private static Penetration.Result shoot(double speed, Penetration.Projectile p, BlockMedium m) {
        return Penetration.traverse(new Vec3(-2.5, 0.5, 0.5), new Vec3(20.5, 0.5, 0.5),
            new Vec3(speed, 0, 0), p, m, CFG);
    }

    @Test
    void aHeavyShotAtPointBlankPiercesHullAndBulkheads() {
        // 340 kJ, 40 kJ la planche : huit planches, arrêté dans la neuvième
        Penetration.Result r = shoot(250, heavy(Munition.SOLID), planks(12));
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
        assertEquals(8, r.broken().size());
        assertTrue(r.broken().size() >= 2, "spec §6.4 : la coque et une cloison");
    }

    @Test
    void whatPassesThroughKeepsTheEnergyItDidNotSpend() {
        Penetration.Result r = shoot(250, heavy(Munition.SOLID), planks(3));
        assertEquals(Penetration.Outcome.FLYING, r.outcome());
        double e = 0.5 * Calibre.HEAVY.shotMass() * 250 * 250 - 3 * 40_000;
        assertEquals(Math.sqrt(2 * e / Calibre.HEAVY.shotMass()), r.velocity().length(), 1e-9);
        assertEquals(20.5, r.position().x(), 1e-9);
    }

    @Test
    void atAHundredMetresTheSameShotPiercesOnePlank() {
        // 91 m/s après 100 m de vol (tâche 5) : 44 kJ
        Penetration.Result r = shoot(90, heavy(Munition.SOLID), planks(12));
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 0, 0)), r.broken());
        assertEquals(1.0, r.position().x(), 1e-9, "arrêté à l'entrée de la deuxième planche");
    }

    @Test
    void aLightGunOnMinimumChargeBouncesOffTheHull() {
        Penetration.Result r = shoot(150,
            new Penetration.Projectile(Calibre.LIGHT.shotMass(), Munition.SOLID), planks(12));
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
        assertTrue(r.broken().isEmpty());
        assertEquals(2.5, r.contactDistance(), 1e-9);
    }

    @Test
    void heatedShotPiercesLessAndSetsFireWhereItStops() {
        Penetration.Result r = shoot(250, heavy(Munition.HEATED), planks(12));
        assertEquals(5, r.broken().size());
        assertEquals(new VoxelTraversal.Voxel(5, 0, 0), r.ignited());
    }

    @Test
    void solidShotSetsNoFire() {
        assertNull(shoot(250, heavy(Munition.SOLID), planks(12)).ignited());
    }

    @Test
    void chainShotBarelyDentsAHull() {
        assertEquals(1, shoot(250, heavy(Munition.CHAIN), planks(12)).broken().size());
    }

    @Test
    void grapeNeverBreaksAHull() {
        Penetration.Result r = shoot(250, heavy(Munition.GRAPE), planks(12));
        assertTrue(r.broken().isEmpty());
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
    }

    @Test
    void chainShotCutsAMastThatStopsSolidShotOfTheSameSpeed() {
        BlockMedium mastThenPlank = (x, y, z) -> {
            if (y != 0 || z != 0) return Material.AIR;
            if (x == 0) return Material.rigging(2.0);
            if (x == 1) return OAK_PLANKS;
            return Material.AIR;
        };
        Penetration.Result chain = shoot(60, heavy(Munition.CHAIN), mastThenPlank);
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 0, 0)), chain.broken());
        Penetration.Result solid = shoot(60, heavy(Munition.SOLID), mastThenPlank);
        assertTrue(solid.broken().isEmpty(), "19,6 kJ ne suffisent pas à couper un mât au boulet plein");
    }

    @Test
    void obsidianAndBedrockStopEverything() {
        BlockMedium obsidian = (x, y, z) -> (x == 0 && y == 0 && z == 0) ? Material.solid(50) : Material.AIR;
        BlockMedium bedrock = (x, y, z) -> (x == 0 && y == 0 && z == 0) ? Material.UNBREAKABLE : Material.AIR;
        assertTrue(shoot(250, heavy(Munition.SOLID), obsidian).broken().isEmpty());
        assertEquals(Penetration.Outcome.STOPPED, shoot(250, heavy(Munition.SOLID), bedrock).outcome());
    }

    @Test
    void aGrazingHitRicochetsAndBreaksNothing() {
        BlockMedium deck = (x, y, z) -> y < 0 ? OAK_PLANKS : Material.AIR;
        double a = Math.toRadians(10);
        Vec3 d = new Vec3(Math.cos(a), -Math.sin(a), 0);
        Vec3 from = new Vec3(0.5, 1.0, 0.5);
        Penetration.Result r = Penetration.traverse(from, from.plus(d.scale(20)), d.scale(200),
            heavy(Munition.SOLID), deck, CFG);
        assertEquals(Penetration.Outcome.RICOCHET, r.outcome());
        assertTrue(r.broken().isEmpty());
        assertTrue(r.velocity().y() > 0, "il repart vers le haut");
        assertEquals(100.0, r.velocity().length(), 1e-9, "restitution 0,5");
        assertEquals(0.0, r.position().y(), 1e-9);
    }

    @Test
    void aSteepHitBitesIn() {
        BlockMedium deck = (x, y, z) -> y < 0 ? OAK_PLANKS : Material.AIR;
        double a = Math.toRadians(45);
        Vec3 d = new Vec3(Math.cos(a), -Math.sin(a), 0);
        Vec3 from = new Vec3(0.5, 1.0, 0.5);
        Penetration.Result r = Penetration.traverse(from, from.plus(d.scale(20)), d.scale(200),
            heavy(Munition.SOLID), deck, CFG);
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
        assertTrue(r.broken().size() >= 1);
    }

    @Test
    void aShotTearsTheSailItCrossesAndFliesOn() {
        BlockMedium sails = (x, y, z) -> (x == 2 && y == 0 && z >= -1 && z <= 1) ? Material.SAIL : Material.AIR;
        Penetration.Result r = shoot(250, heavy(Munition.SOLID), sails);
        assertEquals(Penetration.Outcome.FLYING, r.outcome());
        assertEquals(List.of(new Penetration.SailTear(new VoxelTraversal.Voxel(2, 0, 0), 1)), r.torn());
    }

    @Test
    void chainShotShredsTheSailsBesideItsPathToo() {
        BlockMedium sails = (x, y, z) -> (x == 2 && y == 0 && z >= -1 && z <= 1) ? Material.SAIL : Material.AIR;
        Penetration.Result r = shoot(250, heavy(Munition.CHAIN), sails);
        assertEquals(3, r.torn().size());
        assertTrue(r.torn().stream().allMatch(t -> t.notches() == 2));
    }

    @Test
    void waterSlowsAShotExponentially() {
        BlockMedium sea = (x, y, z) -> y < 0 ? Material.WATER : Material.AIR;
        Penetration.Result r = Penetration.traverse(new Vec3(0.5, 0.5, 0.5),
            new Vec3(0.5, -2.0, 0.5), new Vec3(0, -100, 0), heavy(Munition.SOLID), sea, CFG);
        assertEquals(Penetration.Outcome.FLYING, r.outcome());
        assertEquals(100 * Math.exp(-0.3 * 2.0), r.velocity().length(), 1e-9);
    }

    @Test
    void aFlatShotSkipsOffTheSea() {
        BlockMedium sea = (x, y, z) -> y < 0 ? Material.WATER : Material.AIR;
        double a = Math.toRadians(4);
        Vec3 d = new Vec3(Math.cos(a), -Math.sin(a), 0);
        Vec3 from = new Vec3(0.5, 0.5, 0.5);
        Penetration.Result r = Penetration.traverse(from, from.plus(d.scale(20)), d.scale(200),
            heavy(Munition.SOLID), sea, CFG);
        assertEquals(Penetration.Outcome.RICOCHET, r.outcome());
    }

    @Test
    void openAirIsNoContact() {
        Penetration.Result r = shoot(200, heavy(Munition.SOLID), (x, y, z) -> Material.AIR);
        assertEquals(Penetration.Outcome.FLYING, r.outcome());
        assertTrue(Double.isInfinite(r.contactDistance()));
    }
}
```

- [ ] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*PenetrationTest*'`
Expected: FAIL — les classes n'existent pas

- [ ] **Step 3: Écrire l'implémentation**

Voir le tableau des règles plus haut. Points à ne pas manquer :

- La direction est `velocity.normalized()` ; la vitesse finale garde cette direction (sauf ricochet).
- Le voisinage latéral du boulet ramé : `p = (d × UP)` normalisé (si `d` est presque vertical,
  pas de balayage) ; voxels `floor(milieu ± p)`, où `milieu` est le point au centre de la traversée
  de la toile touchée. Chaque toile n'est déchirée qu'une fois par segment.
- `Result.position` vaut `to` pour `FLYING`, le point d'entrée du voxel pour `STOPPED` et `RICOCHET`.
- Les listes du résultat sont immuables (`List.copyOf`).
- Un voxel de longueur nulle en fin de segment (tâche 6) est traité comme les autres : c'est ce
  qui empêche un bloc de tomber entre deux sous-pas.

- [ ] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*PenetrationTest*'`
Expected: PASS — 17 tests

- [ ] **Step 5: Commit**

```bash
git add core/src/main/java/fr/gabinsimond/waterline/core/gunnery core/src/test/java/fr/gabinsimond/waterline/core/gunnery
git commit -m "feat(core): spend a cannonball's energy block by block"
```

---

### Task 8: `Grapeshot`, le cône et la létalité

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/gunnery/Grapeshot.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/GrapeshotTest.java`

**Interfaces:**
- Consumes: `Vec3`, `Muzzle.scatter` (tâche 4), `Munition`
- Produces:
  - `static final double HALF_ANGLE = toRadians(6)`
  - `static List<Vec3> Grapeshot.pellets(Vec3 velocity, int count, RandomGenerator rng)` : vitesses de départ des balles
  - `static double Grapeshot.pelletMass(Calibre calibre)` : masse du boulet divisée par `Munition.GRAPE.pellets()`
  - `static double Grapeshot.damage(double kineticEnergy)` : points de dégâts Minecraft (1 = un demi-cœur)
  - `static final double JOULES_PER_DAMAGE = 1500`, `MAX_DAMAGE = 40`

La mitraille « tue l'équipage, n'entame pas la coque » (spec §6.5) : la seconde moitié est
`solidCostFactor = +∞` (tâche 3) ; la première est ici. Les dégâts sont une fonction de l'énergie,
pour qu'une balle tirée de loin blesse et qu'une balle tirée de près tue. Un boulet plein qui
traverse un joueur lui inflige `MAX_DAMAGE` : la formule le donne, il n'y a pas de cas à part.

- [ ] **Step 1: Écrire les tests qui échouent**

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class GrapeshotTest {

    @Test
    void pelletsFanOutInsideTheCone() {
        Vec3 v = new Vec3(150, 0, 0);
        List<Vec3> pellets = Grapeshot.pellets(v, Munition.GRAPE.pellets(), new Random(3));
        assertEquals(Munition.GRAPE.pellets(), pellets.size());
        for (Vec3 p : pellets) {
            assertEquals(150.0, p.length(), 1e-9);
            double angle = Math.acos(Math.min(1.0, p.normalized().dot(v.normalized())));
            assertTrue(angle <= Grapeshot.HALF_ANGLE + 1e-9);
        }
    }

    @Test
    void aPelletIsAFractionOfTheShot() {
        assertEquals(Calibre.HEAVY.shotMass() / Munition.GRAPE.pellets(),
            Grapeshot.pelletMass(Calibre.HEAVY), 1e-12);
    }

    @Test
    void closeRangeGrapeHurtsMoreThanLongRange() {
        double m = Grapeshot.pelletMass(Calibre.HEAVY);
        double close = Grapeshot.damage(0.5 * m * 150 * 150);
        double far = Grapeshot.damage(0.5 * m * 50 * 50);
        assertTrue(close > far && far > 0);
    }

    @Test
    void damageIsCapped() {
        assertEquals(Grapeshot.MAX_DAMAGE, Grapeshot.damage(1e9), 1e-12);
        assertEquals(0.0, Grapeshot.damage(0.0), 1e-12);
    }
}
```

- [ ] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*GrapeshotTest*'`
Expected: FAIL — `Grapeshot` n'existe pas

- [ ] **Step 3: Écrire l'implémentation**

`pellets` : `Muzzle.scatter(velocity.normalized(), HALF_ANGLE, rng).scale(|velocity|)`, `count` fois.
`damage(E) = min(MAX_DAMAGE, max(0, E) / JOULES_PER_DAMAGE)`.

- [ ] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*GrapeshotTest*'`
Expected: PASS — 4 tests

- [ ] **Step 5: Commit**

```bash
git add core/src/main/java/fr/gabinsimond/waterline/core/gunnery core/src/test/java/fr/gabinsimond/waterline/core/gunnery
git commit -m "feat(core): add the grapeshot cone and its lethality"
```

---

### Task 9: Le boulet ne fait aucun dégât naval, prouvé sans Minecraft

**Files:**
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/gunnery/ShotScenarioTest.java`
- Modify: `README.md` (ligne du jalon 5 et nombre de tests)

**Interfaces:**
- Consumes: `Penetration` (tâche 7), et du cœur existant **en lecture seule** : `HullGrid`, `CompartmentDetector`, `Compartment`, `Breach`
- Produces: rien. C'est le test d'acceptation du lot D2.

La spec §6.4 tient en une phrase : « Le boulet ne fait aucun dégât naval : il détruit des blocs.
Le classificateur d'ouvertures voit les nouveaux trous, le modèle d'inondation fait le reste. »
Ce test la rend exécutable. Il ne passe par **aucune** classe nouvelle autre que `Penetration`, et
par aucune autre méthode du cœur que `HullGrid.setSolid(…, false)` et `CompartmentDetector.detect` :
s'il passe, il n'existe pas de second chemin d'inondation.

La coque est celle de `SinkingScenarioTest` : 9 × 5 × 5, cloison en x = 4. Rappel du comportement
du détecteur, vérifié par `CompartmentDetectorTest.destroyingTheBulkheadMergesBothHolds` : une
cloison percée **fusionne** les deux cales en un compartiment. « Deux compartiments noyés d'un
coup » (spec §6.4) se lit donc ici « les deux cales appartiennent à un compartiment percé ».

- [ ] **Step 1: Écrire le test**

```java
package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.CompartmentDetector;
import fr.gabinsimond.waterline.core.HullGrid;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Spec §6.4, bout en bout : un boulet casse des blocs, et c'est tout. */
class ShotScenarioTest {

    private static final double PLANK_HARDNESS = 2.0;

    /** Coque 9x5x5 à deux cales, cloison en x=4 (même forme que SinkingScenarioTest). */
    private static HullGrid ship() {
        HullGrid grid = new HullGrid(-4, -4, -4, 17, 13, 13);
        for (int x = 0; x < 9; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    boolean shell = x == 0 || x == 8 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (shell || x == 4) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    private static BlockMedium mediumOf(HullGrid grid) {
        return (x, y, z) -> grid.inBounds(x, y, z) && grid.isSolid(x, y, z)
            ? Material.solid(PLANK_HARDNESS) : Material.AIR;
    }

    /** Tir lourd, plein, horizontal, d'ouest en est, à hauteur y=1 (sous la flottaison). */
    private static Penetration.Result broadside(HullGrid grid, double speed) {
        Penetration.Result r = Penetration.traverse(
            new Vec3(-3.5, 1.5, 2.5), new Vec3(11.5, 1.5, 2.5), new Vec3(speed, 0, 0),
            new Penetration.Projectile(Calibre.HEAVY.shotMass(), Munition.SOLID),
            mediumOf(grid), Penetration.Config.defaults());
        for (VoxelTraversal.Voxel v : r.broken()) {
            grid.setSolid(v.x(), v.y(), v.z(), false); // la seule chose que fera la couche forge
        }
        return r;
    }

    private static Compartment holding(List<Compartment> comps, HullGrid grid, int x, int y, int z) {
        int index = grid.index(x, y, z);
        return comps.stream()
            .filter(c -> Arrays.stream(c.voxels()).anyMatch(i -> i == index))
            .findFirst().orElseThrow();
    }

    @Test
    void anIntactShipHasTwoDryHolds() {
        List<Compartment> comps = CompartmentDetector.detect(ship(), 1);
        assertEquals(2, comps.size());
        assertTrue(comps.stream().allMatch(c -> c.breaches().isEmpty()));
    }

    @Test
    void aCloseShotHolesTheHullAndTheBulkheadAndBothHoldsAreOpen() {
        HullGrid grid = ship();
        // 92 kJ : de quoi percer deux planches (80 kJ), pas trois
        Penetration.Result r = broadside(grid, 130);
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 1, 2), new VoxelTraversal.Voxel(4, 1, 2)),
            r.broken());

        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        Compartment port = holding(comps, grid, 2, 2, 2);
        Compartment starboard = holding(comps, grid, 6, 2, 2);
        assertSame(port, starboard, "la cloison percée fusionne les cales");
        assertEquals(1, port.breaches().size(), "une seule voie d'eau : le trou de la muraille");
    }

    @Test
    void aDistantShotHolesOnlyTheHull() {
        HullGrid grid = ship();
        Penetration.Result r = broadside(grid, 90);
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 1, 2)), r.broken());

        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        assertEquals(2, comps.size());
        assertEquals(1, holding(comps, grid, 2, 2, 2).breaches().size());
        assertTrue(holding(comps, grid, 6, 2, 2).breaches().isEmpty(),
            "la cloison a tenu : la cale tribord reste sèche");
    }
}
```

- [ ] **Step 2: Lancer le test**

Run: `./gradlew :core:test --tests '*ShotScenarioTest*'`
Expected: PASS — 3 tests (aucune implémentation nouvelle : si l'un échoue, c'est `Penetration`
qu'il faut corriger, jamais le cœur d'avaries)

- [ ] **Step 3: Lancer toute la suite comme le job `coeur`**

Run: `WATERLINE_SANS_FORGE=1 ./gradlew -Dorg.gradle.jvmargs=-Xmx1g :core:test :launcher:test`
Expected: PASS, `PurityTest` compris. Compter les tests : `grep -rc '@Test' core/src/test launcher/src/test | awk -F: '{s+=$2} END {print s}'`

- [ ] **Step 4: Mettre le README à jour**

Ligne `5 à 6 — artillerie, contre-jeu` → deux lignes : `5 — Artillerie` « 🚧 cœur pur : N tests.
Pièce, cycle, pointage, balistique, pénétration. Couche forge à faire » et `6 — contre-jeu`
« à venir ». Nombre de tests du paragraphe « État » et de « Démarrer » : celui de l'étape 3.

- [ ] **Step 5: Commit**

```bash
git add core/src/test/java/fr/gabinsimond/waterline/core/gunnery/ShotScenarioTest.java README.md
git commit -m "test(core): prove a cannonball floods a ship only by breaking blocks"
```

**Fin de la partie A.** PR `feat(core): add the pure gunnery model`, `Refs #4`. Critères du lot D2 :
trajectoire, perte d'énergie et pénétration testées avec les chiffres de la spec (tâches 2, 4, 5,
7) ; `PurityTest` vert ; sortie = blocs cassés, sans nouveau chemin d'inondation (tâche 9).

---

# Partie B : la couche forge, tirer sans joueur (lot D3)

Une PR, après la fusion de la partie A. Vérification : `./gradlew :forge:build` sur le job `forge`
de GitHub (le runner Forgejo n'a pas la mémoire pour ForgeGradle), puis `/naval fire` au RCON.
Les tâches de cette partie ne donnent pas le code en entier : ce sont des liaisons, et leur forme
exacte dépend d'API VS2 et Forge à vérifier dans la source avant d'écrire, comme l'ont été celles
du plan 2.

**API VS2 à vérifier dans la source 2.4.11 avant la tâche 13** (noms supposés, d'après l'usage
du plan 2 et de VS2) : `VSGameUtilsKt.getShipsIntersecting(Level, AABB)`,
`ship.getTransform().getWorldToShip()` / `getShipToWorld()`, `ship.getVelocity()`,
`ship.getOmega()`, `VSGameUtilsKt.getShipManagingPos(Level, BlockPos)`. Les trois dernières sont
déjà employées par `RigAttachment`, `HelmAssembler` et `NavalTicker`.

---

### Task 10: Les blocs, les objets, l'entité de bloc

**Vérification :** `:forge:build`, puis au serveur de test : `/give @p waterline:cannon_carriage` et les cinq autres identifiants répondent ; une pièce posée, chargée, puis le serveur redémarré garde son étape et ses charges (`/data get block <x> <y> <z>` montre le NBT de la tâche).

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/CannonCarriageBlock.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/CannonTubeBlock.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/entity/CannonBlockEntity.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/entity/WaterlineBlockEntities.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/item/WaterlineItems.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/WaterlineBlocks.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/Waterline.java` (enregistrement)
- Create: `forge/src/main/resources/assets/waterline/{blockstates,models/block,models/item}/…` pour `cannon_carriage`, `cannon_tube_light`, `cannon_tube_medium`, `cannon_tube_heavy`, et les modèles d'objet des six objets
- Modify: `forge/src/main/resources/assets/waterline/lang/{fr_fr,en_us}.json`
- Create: `forge/src/main/resources/data/waterline/loot_tables/blocks/{cannon_carriage,cannon_tube_*}.json`

**Interfaces:**
- Consumes: `Calibre`, `Munition`, `LoadingCycle`, `Aim`, `GunSpec` (partie A)
- Produces:
  - `CannonCarriageBlock` : `HorizontalDirectionalBlock`, `FACING` = sens du tir ; `EntityBlock`
  - `CannonTubeBlock(Calibre)` : trois blocs enregistrés, un par calibre, `FACING`
  - `CannonBlockEntity` : champs `LoadingCycle cycle`, `Aim aim`, `GunSpec spec` (nul si refus), `String refusal` ; `load`/`saveAdditional` en NBT (étape, charges, munition, `readyAtTick`, site, azimut)
  - Objets : `rammer` (écouvillon), `powder_charge` (gargousse), `round_shot`, `chain_shot`, `grape_shot`, `heated_shot` ; `static Munition WaterlineItems.munitionOf(ItemStack)` (nul si ce n'est pas une munition)

Trois blocs de tube plutôt qu'une propriété de calibre : une recette, un modèle et une texture par
calibre, sans état à lire.

- [ ] **Step 1:** Enregistrer blocs, entité de bloc et objets ; ressources minimales (modèles cubiques
  provisoires, textures de bois et de fer vanilla) et traductions.
- [ ] **Step 2:** `CannonBlockEntity` : persistance NBT des cinq grandeurs. Le `GunSpec` n'est
  **pas** persisté : il se relit des blocs (tâche 11), comme le gréement du plan 4.
- [ ] **Step 3: Vérifier**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add forge/src
git commit -m "feat(mc): register the cannon blocks, block entity and gunnery items"
```

---

### Task 11: Assembler et charger la pièce

**Vérification :** `:forge:build`, puis points 1 et 2 du protocole de la tâche 18 (assemblage, refus du calibre mêlé, cycle complet, gargousse refusée avant l'écouvillon). Ces points se font avec un joueur mais sans navire.

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/gunnery/CannonScanner.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/CannonCarriageBlock.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/entity/CannonBlockEntity.java`

**Interfaces:**
- Consumes: `GunSpec.assemble`, `LoadingCycle` (partie A) ; `CannonTubeBlock`
- Produces:
  - `static Assembly CannonScanner.scan(Level, BlockPos carriage, Direction facing)` : lit au plus 4 blocs devant l'affût ; s'arrête au premier bloc qui n'est pas un tube orienté dans le même sens
  - `CannonCarriageBlock.use(…)` : écouvillon → `swab`, gargousse → `addCharge` (consomme l'objet), munition → `loadShot` (consomme), main vide → tâche 15 ; chaque refus est affiché au joueur dans la barre d'action, tel que le cœur l'a rédigé

- [ ] **Step 1:** `CannonScanner.scan` ; rescan à chaque `use` et à chaque tir (une pièce dont on a
  cassé un tube doit le savoir au coup suivant).
- [ ] **Step 2:** Les quatre interactions, côté serveur seulement. Son vanilla à chaque étape
  acceptée (bois, poudre, métal).
- [ ] **Step 3: Vérifier**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add forge/src
git commit -m "feat(mc): assemble a gun from its tubes and load it by hand"
```

---

### Task 12: `WorldMedium`, le monde vu du boulet

**Vérification :** `:forge:build` ; la correspondance bloc → `Material` est exercée par les cas 2 à 5 de `/naval fire` (tâche 14) : planches percées, mitraille arrêtée, feu du boulet rouge.

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/gunnery/WorldMedium.java`

**Interfaces:**
- Consumes: `BlockMedium`, `Material` (partie A) ; `SailBlock`, `WaterlineBlocks.MAST`, `WaterlineBlocks.YARD`
- Produces:
  - `final class WorldMedium implements BlockMedium` ; `WorldMedium(Level level, Predicate<BlockPos> treatWaterAsAir)`
  - `static Material WorldMedium.materialOf(BlockState state, Level level, BlockPos pos)`

Correspondance, dans cet ordre :

| Bloc | `Material` |
|---|---|
| sans boîte de collision (air, herbe, torche, fluide hors eau) | `AIR` |
| fluide taggé `#minecraft:water` (mer **et** `bilge_water`) | `WATER` |
| `SailBlock` | `SAIL` |
| mât, vergue | `rigging(destroySpeed)` |
| `destroySpeed < 0` (bedrock, barrière) | `UNBREAKABLE` |
| tout le reste | `solid(destroySpeed)` |

**Piège à traiter ici.** Un navire VS2 vit dans le chantier naval ; dans le monde, sous sa
position, il y a la mer. Un boulet qui entre dans une cale située sous la flottaison traverserait
donc, côté monde, des blocs d'eau qui « n'existent pas » pour le joueur. Le prédicat
`treatWaterAsAir` dit « ce point du monde est à l'intérieur d'un navire » : la tâche 13 le
construit à partir des boîtes des navires croisés, et l'eau du monde y devient de l'air.

- [ ] **Step 1:** Écrire `WorldMedium` et `materialOf`.
- [ ] **Step 2: Vérifier**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add forge/src
git commit -m "feat(mc): describe world and ship blocks to the ballistic core"
```

---

### Task 13: `CannonballEntity` et `ImpactApplier`, le vol et la casse

**Vérification :** `:forge:build`, puis les cas de `/naval fire` de la tâche 14, dont le **cas 6**, écrit pour cette tâche : il exerce le départage monde/navire par `contactDistance` et le prédicat `treatWaterAsAir`. Si le départage se révèle délicat, l'extraire dans `core.gunnery` (`Penetration.earliest(List<Result>)`) avec son test, dans la même PR.

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/gunnery/CannonballEntity.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/gunnery/ImpactApplier.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/gunnery/WaterlineEntities.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/Waterline.java`

**Interfaces:**
- Consumes: `Ballistics`, `Penetration`, `Grapeshot` (partie A) ; `WorldMedium` (tâche 12)
- Produces:
  - `CannonballEntity extends Entity` : données synchronisées (munition, pour le rendu) ; état serveur `Ballistics.State`, `Penetration.Projectile`, âge
  - `static void CannonballEntity.launch(ServerLevel, Vec3 position, Vec3 velocity, Penetration.Projectile)` (types `core.gunnery.Vec3` ; conversion JOML et Minecraft dans ce fichier seulement)
  - `static void ImpactApplier.apply(ServerLevel, Penetration.Result, Function<Voxel, BlockPos> toBlockPos)`

Chaque tick serveur, `SUBSTEPS_PER_TICK` fois :

1. `next = Ballistics.step(state, dt, AIR_DRAG)`
2. Segment `state.position → next.position` en monde. Navires dont la boîte monde croise le
   segment : pour chacun, segment et vitesse transformés par `getWorldToShip()`, puis
   `Penetration.traverse` sur un `WorldMedium` du chantier naval
3. Côté monde : `Penetration.traverse` sur un `WorldMedium` dont `treatWaterAsAir` est vrai dans
   les boîtes de ces navires
4. On garde le résultat dont `contactDistance` est la plus petite ; position et vitesse revenues
   en monde par `getShipToWorld()` s'il vient d'un navire
5. `ImpactApplier.apply` : `level.destroyBlock(pos, false)` pour chaque bloc cassé, sans butin ;
   `SailBlock.INTEGRITY` décrémenté de `notches` (plancher 0) ; feu vanilla sur les voisins d'air
   inflammables de `ignited`
6. `STOPPED` → l'entité disparaît (gerbe d'eau si elle a fini dans l'eau) ; `RICOCHET` → l'état
   repart du résultat ; `FLYING` → `state = next` (vitesse corrigée par la pénétration)

Entités touchées : `ProjectileUtil.getEntityHitResult` sur chaque segment ; dégâts
`Grapeshot.damage(½·m·v²)`, source `DamageSource` de type projectile attribuée au tireur s'il est
connu. Le boulet ne s'arrête pas sur une entité.

Garde-fous : disparition après 15 s de vol, hors des tronçons chargés, ou sous `y = level.getMinBuildHeight()`.

**Pourquoi `destroyBlock` et rien d'autre.** Il passe par `setBlockState`, donc par
`MixinLevelChunk`, qui arme le rescan de coque (plan 2). C'est tout le §6.4. Une brèche ne doit
jamais être créée ici à la main : si l'inondation ne suit pas, c'est le mixin qu'il faut regarder.

- [ ] **Step 1:** Enregistrer l'entité (`MobCategory.MISC`, taille 0,3, `clientTrackingRange` 16
  tronçons, mise à jour chaque tick).
- [ ] **Step 2:** Boucle de vol et départage monde/navires.
- [ ] **Step 3:** `ImpactApplier`.
- [ ] **Step 4: Vérifier**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add forge/src
git commit -m "feat(mc): fly cannonballs through the world and ships and break what they pierce"
```

---

### Task 14: `CannonFiring` et `/naval fire`, la mise à feu

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/gunnery/CannonFiring.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/command/NavalCommands.java`
- Modify: `docs/serveur-de-test.md` (la commande et son usage au RCON)

**Interfaces:**
- Consumes: `LoadingCycle.fire`, `GunSpec`, `Aim`, `Muzzle`, `Grapeshot` (partie A) ; `CannonballEntity.launch`
- Produces:
  - `static void CannonFiring.fire(ServerLevel, BlockPos carriage, CannonBlockEntity gun, ServerPlayer shooterOrNull)`
  - `/naval fire <calibre> <tubes> <charges> <munition> <site> [azimut]` : permission 2 ; tire depuis la position et l'orientation de l'exécutant, sans pièce

`fire` : `cycle.fire(gameTime, spec)` ; refus → message. Accepté :

1. Bouche = centre du dernier tube + 0,6 bloc dans l'axe, en coordonnées navire si l'affût est
   sur un navire (`getShipManagingPos`), sinon en monde
2. Direction `aim.direction(facing, UP)` dans le repère du navire, puis en monde ; `Muzzle.scatter`
   avec `spec.dispersion()`
3. Vitesse `Muzzle.launchVelocity(…)` avec la vitesse et la rotation du navire, `r` = bouche −
   centre de masse, en monde
4. Mitraille : `Grapeshot.pellets` balles de `pelletMass` ; sinon un boulet de `shotMass`
5. Tirage d'éclatement avec `spec.burstChance(charges)` sur l'aléa du niveau : explosion de
   puissance 2 au centre de l'affût, la pièce est perdue
6. Fumée et flamme de bouche (particules vanilla), son d'explosion vanilla grave

`/naval fire` existe pour vérifier toute la chaîne au RCON, sans joueur, comme `/naval breach`
l'a fait pour le plan 2 : il construit un `GunSpec`, un `LoadingCycle` chargé et une `Aim`, puis
appelle le même chemin que la pièce à partir de l'étape 2.

- [ ] **Step 1:** `CannonFiring.fire`.
- [ ] **Step 2:** `/naval fire`.
- [ ] **Step 3: Vérifier**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Vérifier au RCON sur le serveur de test** (session locale ou Gabin : le serveur
  n'est joignable que par le tailnet)

1. `/naval testhull` puis, depuis 10 blocs à l'ouest de la coque, `/naval fire heavy 3 3 solid 0` :
   la muraille et la cloison sont percées, `/naval debug` montre une brèche et l'eau qui monte
2. Même tir depuis 100 blocs : une seule planche cassée
3. `/naval fire light 1 1 solid 0` depuis 10 blocs : rien n'est cassé
4. `/naval fire heavy 1 2 grape 0` : aucun bloc cassé
5. `/naval fire heavy 1 2 heated 0` : feu à l'endroit de l'arrêt
6. Coque d'essai assemblée en navire : `/naval fire heavy 3 3 solid 0` exécuté dans l'eau, à
   1 bloc de la muraille et 1 bloc sous la surface. Le boulet traverse ~1 m d'eau de mer
   (vitesse × 0,74, il garde 187 kJ), perce la muraille, traverse la cale **sans** freinage
   (l'eau du monde y est de l'air) et perce la cloison. Si la cloison tient, c'est que l'eau du
   monde freine encore dans la cale : départage et `treatWaterAsAir` à la fois

- [ ] **Step 5: Commit**

```bash
git add forge/src docs/serveur-de-test.md
git commit -m "feat(mc): fire a loaded gun and add /naval fire for headless checks"
```

**Fin de la partie B.** PR `feat(mc): fire cannons and break ship blocks`, `Refs #4`.

---

# Partie C : le servant (lot D4)

Une PR, après la partie B. C'est la partie qui porte le geste central du mod, et la seule qui
demande un joueur pour être vue.

---

### Task 15: `GunnerSeat`, devenir servant

**Vérification :** `:forge:build`, puis point 3 du protocole de la tâche 18 (bornes du site et de l'azimut affichées en degrés) et, sur un navire au roulis, le point 4.

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/gunnery/GunnerSeat.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/CannonCarriageBlock.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/entity/CannonBlockEntity.java`

**Interfaces:**
- Consumes: `Aim.clamped` (partie A)
- Produces:
  - clic droit main vide sur l'affût → le joueur monte une entité de siège placée derrière la culasse
  - chaque tick serveur, tant qu'il est assis : regard du joueur → repère du navire → site et azimut relatifs à `FACING` → `Aim.clamped` → `CannonBlockEntity.aim`
  - accroupi → il descend

Spec §6.2 : « caméra derrière la pièce, souris en site et en azimut ». S'asseoir derrière la
culasse place la caméra derrière la pièce sans toucher au rendu, et lire le regard côté serveur
évite tout paquet de visée : la souris pointe, le serveur borne.

**À vérifier d'abord dans la source VS2 :** l'entité de siège `ShipMountingEntity` (employée par
les sièges d'Eureka) fait-elle tourner la caméra du passager avec le navire ? Si oui, la réutiliser
(dépendre de VS2 est permis, copier Eureka ne l'est pas). Sinon, un siège maison, et la tâche
consigne ce que fait le roulis à la caméra. C'est ce point qui décide si « tirer au bon moment du
roulis » se ressent.

- [ ] **Step 1:** Vérifier `ShipMountingEntity` ; écrire le siège.
- [ ] **Step 2:** Lecture du regard et bornage ; affichage du site et de l'azimut en degrés dans
  la barre d'action.
- [ ] **Step 3: Vérifier**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add forge/src
git commit -m "feat(mc): let a player man a gun and train it with the mouse"
```

---

### Task 16: Faire feu depuis le siège

**Vérification :** `:forge:build`, puis : assis, clic gauche, le coup part ; debout, le clic gauche frappe normalement ; une pièce en rechargement affiche « rechargement en cours ».

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/network/WaterlineNetwork.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/network/FireCannonPacket.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/client/WaterlineClient.java`

**Interfaces:**
- Consumes: `CannonFiring.fire` (tâche 14)
- Produces:
  - `SimpleChannel` `waterline:main`, version de protocole `"1"`
  - `FireCannonPacket` client → serveur, sans charge utile : le serveur retrouve la pièce par le siège du joueur et refuse si le joueur n'est assis sur aucune

Le clic gauche dans le vide n'atteint pas le serveur ; un paquet est nécessaire. Il ne transporte
**rien** que le client pourrait falsifier : ni visée, ni position, ni munition.

- [ ] **Step 1:** Canal et paquet ; côté client, le clic gauche d'un joueur assis sur un siège de pièce envoie le paquet et est annulé.
- [ ] **Step 2: Vérifier**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add forge/src
git commit -m "feat(mc): fire the manned gun with a server-checked packet"
```

---

### Task 17: Traceur, recettes, et ce que le joueur voit

**Vérification :** `:forge:build`, puis : le boulet se voit en vol depuis un second client ; chaque recette se fabrique à l'établi, le boulet rouge au four (`/recipe give @p *` puis le livre de recettes).

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/client/CannonballRenderer.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/client/WaterlineClient.java`
- Create: `forge/src/main/resources/data/waterline/recipes/{cannon_carriage,cannon_tube_light,cannon_tube_medium,cannon_tube_heavy,rammer,powder_charge,round_shot,chain_shot,grape_shot}.json`
- Create: `forge/src/main/resources/data/waterline/recipes/heated_shot_smelting.json`

**Interfaces:**
- Consumes: `CannonballEntity`
- Produces: rendu d'une sphère sombre et d'une traînée de fumée ; recettes

Recettes (à ajuster au goût de Gabin) : affût = planches et lingots de fer ; tubes = blocs de fer
(léger 3, moyen 5, lourd 7 lingots) ; écouvillon = bâton et laine ; gargousse = papier et poudre ;
boulet plein = lingots de fer ; ramé = deux boulets et une chaîne ; mitraille = pépites de fer et
laine ; **boulet rouge = boulet plein cuit au four**. Le boulet rouge ne refroidit pas en v1.

- [ ] **Step 1:** Rendu et enregistrement côté client.
- [ ] **Step 2:** Recettes.
- [ ] **Step 3: Vérifier**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add forge/src
git commit -m "feat(mc): render cannonballs and add gunnery recipes"
```

**Fin de la partie C.** PR `feat(mc): man and fire a gun`, `Refs #4`.

---

# Partie D : l'épreuve en jeu (Gabin)

### Task 18: L'essai

**Files:**
- Modify: `docs/superpowers/plans/2026-11-26-artillerie.md`

Préalable : un navire qui flotte librement (lot B1 du backlog). Sans lui, le roulis n'existe pas,
et le point 4 ne peut pas être jugé.

- [ ] **Step 1: Déployer**

```bash
./gradlew :forge:build
scp forge/build/libs/waterline-forge-*.jar root@SERVEUR:/opt/waterline-server/mods/
ssh root@SERVEUR 'systemctl restart waterline-server'
```

- [ ] **Step 2: Dérouler le protocole**

1. Poser un affût et deux tubes lourds sur le pont : la pièce s'annonce « lourde, 2 tubes ».
   Ajouter un tube léger : refus « même calibre »
2. Gargousse avant écouvillon sur une pièce qui vient de tirer : refus. Dérouler le cycle complet
3. S'asseoir, pointer : le site s'arrête à −5° et +20°, l'azimut à ±15°
4. Navire au roulis, cible fixe à 50 blocs : **les coups montent et descendent selon le moment du
   tir**. C'est le point qui décide si le plan a servi à quelque chose (spec §6.2)
5. Boulet plein lourd à 20 blocs sous la flottaison d'une coque d'essai : muraille et cloison
   percées, la cale se remplit, le navire gîte
6. Le même à 100 blocs : une planche ; à 200 : rien
7. Boulet ramé sur un gréement : voiles déchirées, vitesse qui baisse (couplage avec le plan 4)
8. Mitraille sur un mannequin ou un joueur volontaire : blessé ; la coque derrière est intacte
9. Boulet rouge : feu à bord
10. Tube léger, trois gargousses, vingt coups : au moins un éclatement en moyenne (10 %)
11. Deux navires en marche, l'un tire sur l'autre : le boulet hérite de la vitesse du tireur

- [ ] **Step 3: Consigner**

Section « Résultat de l'essai en jeu » à la fin de ce fichier : portée mesurée au site maximal,
planches percées à 20, 100 et 200 blocs, cadence réelle d'un équipage, et le ressenti du point 4.

- [ ] **Step 4: Commit**

```bash
git add docs/superpowers/plans/2026-11-26-artillerie.md
git commit -m "docs: record the gunnery field test"
```

---

## Décisions ouvertes

Aucune ne bloque la partie A : chacune y est une constante seule, réglable en une ligne.

| Sujet | Proposition du plan | Ce qui la tranchera |
|---|---|---|
| **Portée contre réalisme** | Traînée 0,01 m⁻¹, vingt fois la traînée réelle, pour tenir à la fois les `v₀` et la portée de la spec. Conséquence : la coque ne se perce qu'en deçà de ~100 blocs | Gabin, sur le principe ; l'essai, sur le chiffre |
| **Énergie par point de dureté** | 20 000 J : un léger à charge minimale s'arrête sur la muraille sans la percer, un lourd à pleine charge traverse tout le navire de près | L'essai (points 5 et 6) |
| **Angles de ricochet** | 12° sur un solide, 6° sur l'eau | L'essai |
| **Recettes** | Tâche 17 | Gabin |

## Ce que ce plan ne couvre pas

| Sujet | Pourquoi plus tard |
|---|---|
| **Le bloc sabord** (spec §5.1) | Un sabord ouvert est une ouverture de coque : il touche au scanner de coque, donc au cœur d'avaries, et mérite son propre lot. En attendant, une pièce tire par-dessus le plat-bord ou par une ouverture laissée dans la muraille, que le classificateur traite déjà |
| **Le recul sur le navire** | Une impulsion appliquée dans `physTick` ; sans intérêt tant que le tir lui-même n'a pas été jugé |
| **L'aperçu de trajectoire** | Tuerait le geste du canonnier, que la spec veut central |
| **Le refroidissement du boulet rouge** | Logistique ; rien n'en dépend |
| **Les sons dédiés** | Les sons vanilla suffisent à l'essai ; les sons d'ambiance sont au jalon 6 (spec §8.1) |
| **L'incendie propagé** | Hors périmètre v1 (spec §9) : le boulet rouge allume du feu vanilla, rien de plus |
| **La compatibilité Create Big Cannons** | Gratuite pour la casse (spec §6.4), rien à écrire |

## Ce dont ce plan dépend

- **Partie A** : le cœur du plan 1 (`HullGrid`, `CompartmentDetector`), en lecture seule dans un test
- **Partie B** : le mixin du plan 2 (`MixinLevelChunk`), sans lequel la casse n'arme pas le rescan ;
  `SailBlock.INTEGRITY` du plan 4, que l'artillerie décrémente enfin
- **Partie D** : un navire qui flotte librement (lot B1, essai du jalon 4)

Aucune ligne de la navigation n'est modifiée. Si l'essai du jalon 4 remet la navigation en cause,
les parties A à C ne sont pas touchées.

---

## Self-review

**Couverture de la spec §6.** Affût et 1 à 3 tubes ✅ tâches 2, 10, 11. Calibre par type de tube ✅
tâche 2. Cycle écouvillon, poudre, boulet, feu ✅ tâches 3, 11. Rechargement 8 à 15 s ✅ tâche 2.
Éclatement du tube léger surchargé ✅ tâches 2, 14. Servant, caméra derrière la pièce ✅ tâche 15.
Site −5° à +20°, azimut ±15° ✅ tâche 4. Pointage relatif au navire ✅ tâche 4. Entité balistique,
pas de raycast ✅ tâches 5, 13. `v₀` 150 à 250 ✅ tâche 2. Vitesse du navire au point de bouche ✅
tâche 4. Gravité et traînée quadratique ✅ tâche 5. Portée 100 à 300 ✅ tâche 5. Autorité serveur,
traceur client ✅ tâches 13, 17. Énergie consommée selon la dureté ✅ tâche 7. Ricochet ✅ tâche 7.
§6.4 en une phrase ✅ tâche 9. Quatre munitions ✅ tâches 3, 7, 8.

**Écarts assumés.** La traînée est vingt fois la traînée physique, avec sa raison et son tableau.
« Deux compartiments noyés d'un coup » devient « les deux cales dans un compartiment percé », parce
que le détecteur du plan 1 fusionne deux cales que relie un trou de cloison ; l'effet en jeu est le
même. Le sabord est reporté. Les tâches forge ne donnent pas leur code en entier : elles dépendent
d'API VS2 à relire, et un code écrit d'avance sur des noms supposés serait faux en silence.

**Cohérence des types.** `GunSpec.muzzleVelocity(int)` et `dispersion()` sont lus par
`CannonFiring` ; `LoadingCycle.fire(long, GunSpec)` rend le `Shot` dont `CannonFiring` tire la
munition ; `Aim.direction(Vec3, Vec3)` reçoit `FACING` et le haut du navire ;
`Muzzle.launchVelocity` reçoit `ship.getVelocity()`, `ship.getOmega()` et `bouche − centre de masse` ;
`Ballistics.step` et `Penetration.traverse` sont appelés à chaque sous-pas par `CannonballEntity` ;
`Penetration.Result.broken` est appliqué par `ImpactApplier` et, dans le test de la tâche 9, par
`HullGrid.setSolid` ; `contactDistance` départage monde et navires ; `Grapeshot.damage` sert à la
mitraille comme au boulet plein.
