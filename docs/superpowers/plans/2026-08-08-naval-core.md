# Waterline `naval-core` — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Construire `naval-core`, la bibliothèque Java pure qui contient toute la physique navale de Waterline — détection de compartiments étanches, brèches, inondation, flottabilité — entièrement prouvée par JUnit sans jamais lancer Minecraft.

**Architecture:** Une grille de voxels (`HullGrid`) décrit la coque. Une fermeture morphologique sépare l'extérieur de l'intérieur et identifie les brèches. Les composantes connexes de l'air intérieur sont les compartiments. Le plan d'eau est fourni en coordonnées navire sous forme de plan, ce qui rend le cœur indépendant de toute orientation. Les voxels de chaque compartiment sont triés une fois par distance à ce plan : ce tri donne gratuitement la surface d'eau intérieure, les voxels mouillés, et les centres d'application des forces.

**Tech Stack:** Java 17, Gradle 8, JUnit 5. Aucune dépendance à Minecraft, Forge ou Valkyrien Skies — c'est la contrainte structurante du module.

## Global Constraints

- Java 17 (imposé par Minecraft 1.20.1 / Forge 47.4.2)
- Module `core` : **aucun import** `net.minecraft.*`, `net.minecraftforge.*`, `org.valkyrienskies.*`, `org.joml.*`. Vérifié par un test.
- Package racine : `fr.gabinsimond.waterline.core`
- Unités : 1 voxel = 1 m³ = 1 m² de section. Volumes en m³, surfaces en m², débits en m³/s, temps en secondes.
- Connexité : **6-connexe** partout (jamais diagonale).
- `sealRadius` par défaut = 1 · `dischargeCoefficient` Cd = 0,6 · `g` = 9,81 · `floodRateMultiplier` = 0,15 · densité eau ρ = 1000
- Le développement réel se fait sur le PC perso ; le Raspberry Pi ne peut ni compiler ni lancer Minecraft.
- Tous les identifiants de code en anglais ; commentaires et messages de commit en français.

---

## File Structure

| Fichier | Responsabilité |
|---|---|
| `settings.gradle` | Déclare les modules `core` et (plus tard) `forge` |
| `core/build.gradle` | `java-library` + JUnit 5, rien d'autre |
| `core/src/main/java/.../HullGrid.java` | Grille d'occupation, conversion coordonnées ↔ index |
| `core/src/main/java/.../Morphology.java` | Dilatation 6-connexe à rayon N |
| `core/src/main/java/.../VoxelClass.java` | Énum SOLID / EXTERIOR / INTERIOR |
| `core/src/main/java/.../Classification.java` | Résultat de classification + masque de brèche |
| `core/src/main/java/.../VoxelClassifier.java` | Fermeture morphologique → classification |
| `core/src/main/java/.../Plane.java` | Plan d'eau en coordonnées navire, distance signée |
| `core/src/main/java/.../Breach.java` | Une brèche : voxels, surface, centroïde, ancre |
| `core/src/main/java/.../Compartment.java` | Géométrie immuable d'un compartiment |
| `core/src/main/java/.../CompartmentDetector.java` | Composantes connexes → compartiments et brèches |
| `core/src/main/java/.../WaterSurface.java` | Résout la surface d'eau intérieure |
| `core/src/main/java/.../FloodConfig.java` | Constantes physiques réglables |
| `core/src/main/java/.../FloodModel.java` | Un tick d'écoulement par différence de charge |
| `core/src/main/java/.../BuoyantForce.java` | Force + point d'application |
| `core/src/main/java/.../BuoyancySolver.java` | Compartiments → forces |
| `core/src/main/java/.../FloodReconciler.java` | Report de l'eau après refonte de la géométrie |
| `core/src/test/java/.../HullFixtures.java` | Construit une coque depuis des tranches ASCII |

Chaque fichier a une responsabilité unique et se relit d'un coup d'œil. `CompartmentDetector` orchestre `VoxelClassifier` et produit `Compartment` ; il ne contient pas lui-même de morphologie.

---

### Task 1: Squelette Gradle et module `core`

**Files:**
- Create: `settings.gradle`
- Create: `build.gradle`
- Create: `gradle.properties`
- Create: `core/build.gradle`
- Create: `.gitignore`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/PurityTest.java`

**Interfaces:**
- Consumes: rien
- Produces: un module `:core` compilable, `./gradlew :core:test` fonctionnel

- [x] **Step 1: Écrire les fichiers Gradle**

`settings.gradle` :

```groovy
rootProject.name = 'waterline'
include 'core'
```

`gradle.properties` :

```properties
org.gradle.jvmargs=-Xmx2G
javaVersion=17
```

`build.gradle` :

```groovy
subprojects {
    apply plugin: 'java'
    java {
        toolchain { languageVersion = JavaLanguageVersion.of(17) }
    }
    repositories { mavenCentral() }
    tasks.withType(JavaCompile).configureEach {
        options.encoding = 'UTF-8'
    }
}
```

`core/build.gradle` :

```groovy
plugins { id 'java-library' }

dependencies {
    testImplementation platform('org.junit:junit-bom:5.10.2')
    testImplementation 'org.junit.jupiter:junit-jupiter'
    testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
}

test {
    useJUnitPlatform()
    testLogging { events 'passed', 'failed', 'skipped' }
}
```

`.gitignore` :

```
.gradle/
build/
*.class
.idea/
*.iml
run/
```

- [x] **Step 2: Écrire le test de pureté**

Ce test est la garantie mécanique que `core` ne touchera jamais Minecraft. Il lit les sources et échoue si un import interdit apparaît.

`core/src/test/java/fr/gabinsimond/waterline/core/PurityTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PurityTest {

    private static final List<String> FORBIDDEN = List.of(
        "net.minecraft", "net.minecraftforge", "org.valkyrienskies", "org.joml");

    @Test
    void coreSourcesImportNothingFromMinecraft() throws IOException {
        Path src = Paths.get("src/main/java");
        if (!Files.exists(src)) {
            return; // aucune source encore : rien à vérifier
        }
        try (Stream<Path> files = Files.walk(src)) {
            List<Path> javaFiles = files.filter(p -> p.toString().endsWith(".java")).toList();
            for (Path file : javaFiles) {
                String content = Files.readString(file);
                for (String forbidden : FORBIDDEN) {
                    assertTrue(!content.contains("import " + forbidden),
                        file + " importe " + forbidden + " : naval-core doit rester pur");
                }
            }
        }
    }
}
```

- [x] **Step 3: Lancer le test**

Run: `./gradlew :core:test`
Expected: PASS (le répertoire `src/main/java` n'existe pas encore, le test sort tôt)

- [x] **Step 4: Commit**

```bash
git add settings.gradle build.gradle gradle.properties core/build.gradle .gitignore core/src/test
git commit -m "build: squelette Gradle et module core avec test de pureté"
```

---

### Task 2: `HullGrid` — la grille d'occupation

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/HullGrid.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/HullGridTest.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/HullFixtures.java`

**Interfaces:**
- Consumes: rien
- Produces:
  - `HullGrid(int originX, int originY, int originZ, int sizeX, int sizeY, int sizeZ)`
  - `void setSolid(int x, int y, int z, boolean solid)` — coordonnées navire absolues
  - `boolean isSolid(int x, int y, int z)` — `false` hors bornes
  - `boolean inBounds(int x, int y, int z)`
  - `int index(int x, int y, int z)` — index linéaire, `-1` hors bornes
  - `int xOf(int index)`, `int yOf(int index)`, `int zOf(int index)`
  - `int volume()` — nombre total de cellules
  - accesseurs `originX() originY() originZ() sizeX() sizeY() sizeZ()`
  - `HullFixtures.fromSlices(int originX, int originY, int originZ, String... layers)` — `layers[y]` est une tranche horizontale, lignes séparées par `\n` indexées en z, caractères indexés en x, `#` = plein, `.` = air

- [x] **Step 1: Écrire le fixture de test et les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/HullFixtures.java` :

```java
package fr.gabinsimond.waterline.core;

/** Construit des coques de test à partir de tranches ASCII. */
final class HullFixtures {

    private HullFixtures() {}

    /**
     * layers[y] décrit la tranche horizontale à la hauteur y.
     * Dans une tranche, les lignes sont indexées par z et les caractères par x.
     * '#' = bloc plein, tout le reste = air.
     */
    static HullGrid fromSlices(int originX, int originY, int originZ, String... layers) {
        String[][] rows = new String[layers.length][];
        int sizeX = 0;
        int sizeZ = 0;
        for (int y = 0; y < layers.length; y++) {
            rows[y] = layers[y].split("\n");
            sizeZ = Math.max(sizeZ, rows[y].length);
            for (String row : rows[y]) {
                sizeX = Math.max(sizeX, row.length());
            }
        }
        HullGrid grid = new HullGrid(originX, originY, originZ, sizeX, layers.length, sizeZ);
        for (int y = 0; y < rows.length; y++) {
            for (int z = 0; z < rows[y].length; z++) {
                String row = rows[y][z];
                for (int x = 0; x < row.length(); x++) {
                    if (row.charAt(x) == '#') {
                        grid.setSolid(originX + x, originY + y, originZ + z, true);
                    }
                }
            }
        }
        return grid;
    }
}
```

`core/src/test/java/fr/gabinsimond/waterline/core/HullGridTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HullGridTest {

    @Test
    void storesAndReadsSolidVoxels() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 3, 3);
        assertFalse(grid.isSolid(1, 1, 1));
        grid.setSolid(1, 1, 1, true);
        assertTrue(grid.isSolid(1, 1, 1));
        grid.setSolid(1, 1, 1, false);
        assertFalse(grid.isSolid(1, 1, 1));
    }

    @Test
    void honoursNonZeroOrigin() {
        HullGrid grid = new HullGrid(100, -60, 40, 2, 2, 2);
        grid.setSolid(101, -59, 41, true);
        assertTrue(grid.isSolid(101, -59, 41));
        assertFalse(grid.isSolid(100, -60, 40));
    }

    @Test
    void treatsOutOfBoundsAsAir() {
        HullGrid grid = new HullGrid(0, 0, 0, 2, 2, 2);
        assertFalse(grid.isSolid(-1, 0, 0));
        assertFalse(grid.isSolid(5, 5, 5));
        assertFalse(grid.inBounds(-1, 0, 0));
        assertEquals(-1, grid.index(-1, 0, 0));
    }

    @Test
    void indexRoundTripsToCoordinates() {
        HullGrid grid = new HullGrid(10, 20, 30, 4, 5, 6);
        for (int x = 10; x < 14; x++) {
            for (int y = 20; y < 25; y++) {
                for (int z = 30; z < 36; z++) {
                    int i = grid.index(x, y, z);
                    assertEquals(x, grid.xOf(i));
                    assertEquals(y, grid.yOf(i));
                    assertEquals(z, grid.zOf(i));
                }
            }
        }
        assertEquals(4 * 5 * 6, grid.volume());
    }

    @Test
    void fixtureBuildsHollowBox() {
        // Boîte creuse 3x3x3 : coque pleine, un seul voxel d'air au centre
        HullGrid grid = HullFixtures.fromSlices(0, 0, 0,
            "###\n###\n###",
            "###\n#.#\n###",
            "###\n###\n###");
        assertTrue(grid.isSolid(0, 0, 0));
        assertFalse(grid.isSolid(1, 1, 1));
        assertTrue(grid.isSolid(1, 0, 1));
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test`
Expected: FAIL — compilation impossible, `HullGrid` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/HullGrid.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.BitSet;

/**
 * Grille d'occupation des blocs pleins d'un navire.
 *
 * <p>Les coordonnées passées aux méthodes publiques sont des coordonnées navire absolues ;
 * l'origine de la grille est soustraite en interne. Toute position hors bornes est
 * considérée comme de l'air, ce qui évite des tests de bornes partout dans les algorithmes.
 */
public final class HullGrid {

    private final int originX;
    private final int originY;
    private final int originZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final BitSet solid;

    public HullGrid(int originX, int originY, int originZ, int sizeX, int sizeY, int sizeZ) {
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            throw new IllegalArgumentException("dimensions de grille strictement positives requises");
        }
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.solid = new BitSet(sizeX * sizeY * sizeZ);
    }

    public boolean inBounds(int x, int y, int z) {
        int lx = x - originX;
        int ly = y - originY;
        int lz = z - originZ;
        return lx >= 0 && lx < sizeX && ly >= 0 && ly < sizeY && lz >= 0 && lz < sizeZ;
    }

    /** Index linéaire, ou -1 hors bornes. */
    public int index(int x, int y, int z) {
        if (!inBounds(x, y, z)) {
            return -1;
        }
        int lx = x - originX;
        int ly = y - originY;
        int lz = z - originZ;
        return (ly * sizeZ + lz) * sizeX + lx;
    }

    public int xOf(int index) {
        return originX + index % sizeX;
    }

    public int yOf(int index) {
        return originY + index / (sizeX * sizeZ);
    }

    public int zOf(int index) {
        return originZ + (index / sizeX) % sizeZ;
    }

    public void setSolid(int x, int y, int z, boolean value) {
        int i = index(x, y, z);
        if (i >= 0) {
            solid.set(i, value);
        }
    }

    public boolean isSolid(int x, int y, int z) {
        int i = index(x, y, z);
        return i >= 0 && solid.get(i);
    }

    public boolean isSolid(int index) {
        return solid.get(index);
    }

    public int volume() {
        return sizeX * sizeY * sizeZ;
    }

    public int originX() { return originX; }
    public int originY() { return originY; }
    public int originZ() { return originZ; }
    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test`
Expected: PASS — 5 tests dans `HullGridTest`, plus `PurityTest`

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): HullGrid, grille d'occupation des blocs de coque"
```

---

### Task 3: `Morphology` — dilatation 6-connexe

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/Morphology.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/MorphologyTest.java`

**Interfaces:**
- Consumes: `HullGrid`
- Produces: `static boolean[] Morphology.dilate(HullGrid grid, boolean[] seed, int radius)` — renvoie un nouveau masque où une cellule est vraie si elle est vraie dans `seed` ou à distance 6-connexe ≤ `radius` d'une cellule vraie de `seed`. `seed.length` doit valoir `grid.volume()`.

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/MorphologyTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MorphologyTest {

    @Test
    void radiusZeroReturnsSeedUnchanged() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 3, 3);
        boolean[] seed = new boolean[grid.volume()];
        seed[grid.index(1, 1, 1)] = true;
        boolean[] out = Morphology.dilate(grid, seed, 0);
        assertTrue(out[grid.index(1, 1, 1)]);
        assertFalse(out[grid.index(0, 1, 1)]);
    }

    @Test
    void radiusOneReachesSixNeighboursOnly() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 3, 3);
        boolean[] seed = new boolean[grid.volume()];
        seed[grid.index(1, 1, 1)] = true;
        boolean[] out = Morphology.dilate(grid, seed, 1);
        assertTrue(out[grid.index(0, 1, 1)]);
        assertTrue(out[grid.index(2, 1, 1)]);
        assertTrue(out[grid.index(1, 0, 1)]);
        assertTrue(out[grid.index(1, 2, 1)]);
        assertTrue(out[grid.index(1, 1, 0)]);
        assertTrue(out[grid.index(1, 1, 2)]);
        // les diagonales ne sont PAS atteintes : connexité 6 uniquement
        assertFalse(out[grid.index(0, 0, 1)]);
        assertFalse(out[grid.index(0, 0, 0)]);
    }

    @Test
    void radiusTwoReachesDistanceTwo() {
        HullGrid grid = new HullGrid(0, 0, 0, 5, 1, 1);
        boolean[] seed = new boolean[grid.volume()];
        seed[grid.index(2, 0, 0)] = true;
        boolean[] out = Morphology.dilate(grid, seed, 2);
        assertTrue(out[grid.index(0, 0, 0)]);
        assertTrue(out[grid.index(4, 0, 0)]);
    }

    @Test
    void doesNotMutateSeed() {
        HullGrid grid = new HullGrid(0, 0, 0, 3, 1, 1);
        boolean[] seed = new boolean[grid.volume()];
        seed[grid.index(1, 0, 0)] = true;
        Morphology.dilate(grid, seed, 1);
        assertFalse(seed[grid.index(0, 0, 0)]);
    }

    @Test
    void floodFillStopsAtImpassableCells() {
        // Couloir 5x1x1 avec un mur infranchissable en x=2
        HullGrid grid = new HullGrid(0, 0, 0, 5, 1, 1);
        boolean[] passable = new boolean[grid.volume()];
        for (int x = 0; x < 5; x++) {
            passable[grid.index(x, 0, 0)] = x != 2;
        }
        boolean[] seeds = new boolean[grid.volume()];
        seeds[grid.index(0, 0, 0)] = true;

        boolean[] reached = Morphology.floodFill(grid, seeds, passable);
        assertTrue(reached[grid.index(0, 0, 0)]);
        assertTrue(reached[grid.index(1, 0, 0)]);
        assertFalse(reached[grid.index(2, 0, 0)], "le mur bloque la propagation");
        assertFalse(reached[grid.index(3, 0, 0)], "rien ne passe derrière le mur");
        assertFalse(reached[grid.index(4, 0, 0)]);
    }

    @Test
    void floodFillIgnoresSeedsOnImpassableCells() {
        HullGrid grid = new HullGrid(0, 0, 0, 2, 1, 1);
        boolean[] passable = new boolean[grid.volume()];
        boolean[] seeds = new boolean[grid.volume()];
        seeds[grid.index(0, 0, 0)] = true; // graine sur une cellule bloquée
        boolean[] reached = Morphology.floodFill(grid, seeds, passable);
        assertFalse(reached[grid.index(0, 0, 0)]);
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*MorphologyTest*'`
Expected: FAIL — `Morphology` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/Morphology.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.ArrayDeque;

/** Opérations morphologiques 6-connexes sur un masque de voxels. */
public final class Morphology {

    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    private Morphology() {}

    /**
     * Dilate {@code seed} de {@code radius} pas 6-connexes.
     *
     * <p>C'est le mécanisme qui bouche les ouvertures étroites : une ouverture plus étroite
     * que {@code 2 * radius} est entièrement recouverte par la dilatation de la coque.
     */
    public static boolean[] dilate(HullGrid grid, boolean[] seed, int radius) {
        if (seed.length != grid.volume()) {
            throw new IllegalArgumentException("taille de masque incompatible avec la grille");
        }
        boolean[] result = seed.clone();
        if (radius <= 0) {
            return result;
        }

        ArrayDeque<Integer> frontier = new ArrayDeque<>();
        for (int i = 0; i < result.length; i++) {
            if (result[i]) {
                frontier.add(i);
            }
        }

        for (int step = 0; step < radius && !frontier.isEmpty(); step++) {
            ArrayDeque<Integer> next = new ArrayDeque<>();
            while (!frontier.isEmpty()) {
                int i = frontier.poll();
                int x = grid.xOf(i);
                int y = grid.yOf(i);
                int z = grid.zOf(i);
                for (int d = 0; d < 6; d++) {
                    int ni = grid.index(x + DX[d], y + DY[d], z + DZ[d]);
                    if (ni >= 0 && !result[ni]) {
                        result[ni] = true;
                        next.add(ni);
                    }
                }
            }
            frontier = next;
        }
        return result;
    }

    /** Remplissage 6-connexe depuis des graines, restreint aux cellules autorisées. */
    public static boolean[] floodFill(HullGrid grid, boolean[] seeds, boolean[] passable) {
        boolean[] visited = new boolean[grid.volume()];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < seeds.length; i++) {
            if (seeds[i] && passable[i]) {
                visited[i] = true;
                queue.add(i);
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            for (int d = 0; d < 6; d++) {
                int ni = grid.index(x + DX[d], y + DY[d], z + DZ[d]);
                if (ni >= 0 && !visited[ni] && passable[ni]) {
                    visited[ni] = true;
                    queue.add(ni);
                }
            }
        }
        return visited;
    }

    /** Les six décalages 6-connexes, exposés pour les autres algorithmes du module. */
    public static int neighbourCount() { return 6; }
    public static int dx(int d) { return DX[d]; }
    public static int dy(int d) { return DY[d]; }
    public static int dz(int d) { return DZ[d]; }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*MorphologyTest*'`
Expected: PASS — 4 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): dilatation et remplissage 6-connexes"
```

---

### Task 4: `VoxelClassifier` — la fermeture morphologique

C'est **le cœur intellectuel du mod**. C'est ici que se joue la différence avec VS2 : un trou de boulet doit devenir une brèche, pas faire disparaître le compartiment.

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/VoxelClass.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/Classification.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/VoxelClassifier.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/VoxelClassifierTest.java`

**Interfaces:**
- Consumes: `HullGrid`, `Morphology`
- Produces:
  - `enum VoxelClass { SOLID, EXTERIOR, INTERIOR }`
  - `record Classification(VoxelClass[] classes, boolean[] breachMask)` avec `VoxelClass classAt(HullGrid, int x, int y, int z)`
  - `static Classification VoxelClassifier.classify(HullGrid grid, int sealRadius)`

**Contrat de comportement, à retenir :** avec `sealRadius = 1`, une ouverture de 1×1, 1×N ou 2×2 est scellée (les voxels d'ouverture deviennent des voxels de brèche et le compartiment survit) ; une ouverture de 3×3 laisse entrer l'extérieur et l'espace cesse d'être un compartiment.

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/VoxelClassifierTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VoxelClassifierTest {

    /** Coque 5x5x5 pleine avec une cavité 3x3x3 au centre, plus 3 voxels de marge. */
    private static HullGrid sealedBox() {
        HullGrid grid = new HullGrid(-3, -3, -3, 11, 11, 11);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    boolean shell = x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    private static int countInterior(HullGrid grid, Classification c) {
        int n = 0;
        for (VoxelClass k : c.classes()) {
            if (k == VoxelClass.INTERIOR) {
                n++;
            }
        }
        return n;
    }

    private static int countBreachVoxels(Classification c) {
        int n = 0;
        for (boolean b : c.breachMask()) {
            if (b) {
                n++;
            }
        }
        return n;
    }

    @Test
    void sealedBoxHasInteriorAndNoBreach() {
        HullGrid grid = sealedBox();
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(27, countInterior(grid, c), "la cavité 3x3x3 doit être intérieure");
        assertEquals(0, countBreachVoxels(c));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 2, 2, 2));
        assertEquals(VoxelClass.EXTERIOR, c.classAt(grid, -2, -2, -2));
        assertEquals(VoxelClass.SOLID, c.classAt(grid, 0, 2, 2));
    }

    @Test
    void singleHoleBecomesBreachAndCompartmentSurvives() {
        HullGrid grid = sealedBox();
        grid.setSolid(0, 2, 2, false); // un trou de boulet 1x1
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(28, countInterior(grid, c), "la cavité plus le voxel de trou");
        assertEquals(1, countBreachVoxels(c));
        assertTrue(c.breachMask()[grid.index(0, 2, 2)]);
    }

    @Test
    void twoByTwoHoleIsStillABreach() {
        HullGrid grid = sealedBox();
        grid.setSolid(0, 1, 1, false);
        grid.setSolid(0, 1, 2, false);
        grid.setSolid(0, 2, 1, false);
        grid.setSolid(0, 2, 2, false);
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(4, countBreachVoxels(c));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 2, 2, 2));
    }

    @Test
    void narrowSlitIsABreachEvenWhenLong() {
        HullGrid grid = sealedBox();
        for (int y = 1; y <= 3; y++) {
            grid.setSolid(0, y, 2, false); // fente 1x3
        }
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(3, countBreachVoxels(c));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 2, 2, 2));
    }

    @Test
    void threeByThreeOpeningDestroysTheCompartment() {
        HullGrid grid = sealedBox();
        for (int y = 1; y <= 3; y++) {
            for (int z = 1; z <= 3; z++) {
                grid.setSolid(0, y, z, false); // toute la face devient une ouverture 3x3
            }
        }
        Classification c = VoxelClassifier.classify(grid, 1);
        assertEquals(0, countInterior(grid, c), "une écoutille 3x3 ouvre réellement l'espace");
        assertEquals(0, countBreachVoxels(c));
        assertEquals(VoxelClass.EXTERIOR, c.classAt(grid, 2, 2, 2));
    }

    @Test
    void twoCompartmentsSeparatedByABulkhead() {
        // Boîte 5x3x3 intérieure, cloison pleine au milieu en x
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 9, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell || x == 3) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        Classification c = VoxelClassifier.classify(grid, 1);
        // Deux cavités de 2 voxels chacune : x dans {1,2} et {4,5}, y=1, z=1
        assertEquals(4, countInterior(grid, c));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 1, 1, 1));
        assertEquals(VoxelClass.INTERIOR, c.classAt(grid, 5, 1, 1));
        assertEquals(VoxelClass.SOLID, c.classAt(grid, 3, 1, 1));
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*VoxelClassifierTest*'`
Expected: FAIL — `VoxelClassifier` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/VoxelClass.java` :

```java
package fr.gabinsimond.waterline.core;

/** Nature d'une cellule après classification de la coque. */
public enum VoxelClass {
    /** Bloc plein de la coque. */
    SOLID,
    /** Air en communication libre avec la mer. */
    EXTERIOR,
    /** Air enfermé dans la coque — candidat à devenir compartiment. */
    INTERIOR
}
```

`core/src/main/java/fr/gabinsimond/waterline/core/Classification.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * Résultat de la classification d'une coque.
 *
 * @param classes    nature de chaque cellule, indexée comme {@link HullGrid#index}
 * @param breachMask cellules intérieures touchant l'extérieur : les voies d'eau
 */
public record Classification(VoxelClass[] classes, boolean[] breachMask) {

    public VoxelClass classAt(HullGrid grid, int x, int y, int z) {
        int i = grid.index(x, y, z);
        return i < 0 ? VoxelClass.EXTERIOR : classes[i];
    }

    public boolean isBreachAt(HullGrid grid, int x, int y, int z) {
        int i = grid.index(x, y, z);
        return i >= 0 && breachMask[i];
    }
}
```

`core/src/main/java/fr/gabinsimond/waterline/core/VoxelClassifier.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * Sépare l'air intérieur de l'air extérieur par fermeture morphologique de la coque.
 *
 * <p>Le problème : si « étanche » signifiait « inatteignable depuis la mer », un seul trou de
 * boulet ferait disparaître le compartiment et le navire perdrait d'un coup toute la
 * flottabilité de sa cale. C'est exactement le défaut du système de poches d'air de VS2.
 *
 * <p>La solution : on dilate la coque de {@code sealRadius}, ce qui bouche toute ouverture
 * plus étroite que {@code 2 * sealRadius}, on remplit la mer sur cette coque épaissie, puis
 * on érode le résultat en retour. Les ouvertures étroites deviennent des brèches et le
 * compartiment survit ; les ouvertures larges laissent réellement entrer la mer.
 */
public final class VoxelClassifier {

    private VoxelClassifier() {}

    public static Classification classify(HullGrid grid, int sealRadius) {
        int n = grid.volume();

        boolean[] solid = new boolean[n];
        for (int i = 0; i < n; i++) {
            solid[i] = grid.isSolid(i);
        }

        // 1. Dilatation : les ouvertures étroites se bouchent
        boolean[] closed = Morphology.dilate(grid, solid, sealRadius);

        // 2. Remplissage de la mer depuis le bord de la grille, à travers le non-bouché
        boolean[] passable = new boolean[n];
        for (int i = 0; i < n; i++) {
            passable[i] = !closed[i];
        }
        boolean[] seeds = borderCells(grid);
        boolean[] outerClosed = Morphology.floodFill(grid, seeds, passable);

        // 3. Érosion en retour : on redonne à la mer les cellules d'air à portée
        boolean[] air = new boolean[n];
        for (int i = 0; i < n; i++) {
            air[i] = !solid[i];
        }
        boolean[] grown = Morphology.dilate(grid, outerClosed, sealRadius);
        boolean[] exterior = new boolean[n];
        for (int i = 0; i < n; i++) {
            exterior[i] = air[i] && grown[i];
        }

        // 4. Classification
        VoxelClass[] classes = new VoxelClass[n];
        for (int i = 0; i < n; i++) {
            if (solid[i]) {
                classes[i] = VoxelClass.SOLID;
            } else if (exterior[i]) {
                classes[i] = VoxelClass.EXTERIOR;
            } else {
                classes[i] = VoxelClass.INTERIOR;
            }
        }

        // 5. Brèches : cellules intérieures qui touchent la mer
        boolean[] breach = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (classes[i] != VoxelClass.INTERIOR) {
                continue;
            }
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            for (int d = 0; d < Morphology.neighbourCount(); d++) {
                int ni = grid.index(x + Morphology.dx(d), y + Morphology.dy(d), z + Morphology.dz(d));
                if (ni >= 0 && classes[ni] == VoxelClass.EXTERIOR) {
                    breach[i] = true;
                    break;
                }
            }
        }

        return new Classification(classes, breach);
    }

    private static boolean[] borderCells(HullGrid grid) {
        boolean[] seeds = new boolean[grid.volume()];
        int x0 = grid.originX();
        int y0 = grid.originY();
        int z0 = grid.originZ();
        int x1 = x0 + grid.sizeX() - 1;
        int y1 = y0 + grid.sizeY() - 1;
        int z1 = z0 + grid.sizeZ() - 1;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    if (x == x0 || x == x1 || y == y0 || y == y1 || z == z0 || z == z1) {
                        seeds[grid.index(x, y, z)] = true;
                    }
                }
            }
        }
        return seeds;
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*VoxelClassifierTest*'`
Expected: PASS — 6 tests. Si `threeByThreeOpeningDestroysTheCompartment` échoue, la marge de grille est insuffisante : vérifier qu'il y a au moins `sealRadius + 2` voxels d'air autour de la coque.

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): classification par fermeture morphologique, brèches vs ouvertures"
```

---

### Task 5: `Plane` — le plan d'eau en coordonnées navire

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/Plane.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/PlaneTest.java`

**Interfaces:**
- Consumes: rien
- Produces:
  - `record Plane(double nx, double ny, double nz, double d)` — normale **unitaire** dirigée vers le haut (hors de l'eau)
  - `double signedDistance(double x, double y, double z)` — positif au-dessus de l'eau
  - `double depthBelow(double x, double y, double z)` — `max(0, -signedDistance)`
  - `static Plane horizontal(double waterY)` — cas du navire droit, utile aux tests

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/PlaneTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PlaneTest {

    @Test
    void horizontalPlaneMeasuresHeightAboveWater() {
        Plane sea = Plane.horizontal(64.0);
        assertEquals(1.0, sea.signedDistance(0, 65, 0), 1e-9);
        assertEquals(-3.0, sea.signedDistance(0, 61, 0), 1e-9);
        assertEquals(0.0, sea.signedDistance(0, 64, 0), 1e-9);
    }

    @Test
    void depthBelowIsZeroAboveWater() {
        Plane sea = Plane.horizontal(64.0);
        assertEquals(0.0, sea.depthBelow(0, 70, 0), 1e-9);
        assertEquals(3.0, sea.depthBelow(0, 61, 0), 1e-9);
    }

    @Test
    void tiltedPlaneMeasuresAlongItsNormal() {
        // Navire gîté à 45° : la normale de la mer, vue en coordonnées navire, est inclinée
        double s = Math.sqrt(0.5);
        Plane sea = new Plane(s, s, 0, 0); // passe par l'origine
        assertEquals(0.0, sea.signedDistance(0, 0, 0), 1e-9);
        assertEquals(s, sea.signedDistance(1, 0, 0), 1e-9);
        assertEquals(-s, sea.signedDistance(-1, 0, 0), 1e-9);
        assertEquals(2 * s, sea.signedDistance(1, 1, 0), 1e-9);
    }

    @Test
    void rejectsNonUnitNormal() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> new Plane(0, 2, 0, 0));
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*PlaneTest*'`
Expected: FAIL — `Plane` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/Plane.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * La surface de la mer, exprimée en coordonnées navire.
 *
 * <p>C'est ce qui permet à {@code naval-core} d'ignorer totalement la notion d'orientation :
 * le navire gîte, mais la mer reste un plan. La couche Minecraft transforme la surface du
 * monde dans le repère du navire et passe le résultat ici.
 *
 * @param nx normale unitaire, dirigée vers le haut (hors de l'eau)
 * @param d  terme constant : {@code n·p + d} est la hauteur signée au-dessus de la mer
 */
public record Plane(double nx, double ny, double nz, double d) {

    public Plane {
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (Math.abs(length - 1.0) > 1e-6) {
            throw new IllegalArgumentException("la normale du plan d'eau doit être unitaire");
        }
    }

    /** Positif au-dessus de la mer, négatif dessous. */
    public double signedDistance(double x, double y, double z) {
        return nx * x + ny * y + nz * z + d;
    }

    /** Profondeur sous la mer, nulle si le point est émergé. */
    public double depthBelow(double x, double y, double z) {
        return Math.max(0.0, -signedDistance(x, y, z));
    }

    /** Mer horizontale à l'altitude {@code waterY} : le cas d'un navire parfaitement droit. */
    public static Plane horizontal(double waterY) {
        return new Plane(0, 1, 0, -waterY);
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*PlaneTest*'`
Expected: PASS — 4 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): plan d'eau en coordonnées navire"
```

---

### Task 6: `Compartment` et `Breach` — la géométrie détectée

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/Breach.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/Compartment.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/CompartmentDetector.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/CompartmentDetectorTest.java`

**Interfaces:**
- Consumes: `HullGrid`, `VoxelClassifier`, `Classification`
- Produces:
  - `record Breach(int[] voxels, double area, double centroidX, double centroidY, double centroidZ, int anchorX, int anchorY, int anchorZ)`
  - `Compartment` avec :
    - `int[] voxels()` — indices de grille, **non triés**
    - `double volume()` — nombre de voxels
    - `double centroidX/Y/Z()` — centres de voxels (+0,5)
    - `int sumpX/Y/Z()` — voxel le plus bas, départage par x puis z ; **la clé d'identité persistée**
    - `List<Breach> breaches()`
    - `int[] sortedByDepth(HullGrid grid, Plane sea)` — indices triés par distance signée croissante (le plus bas d'abord)
  - `static List<Compartment> CompartmentDetector.detect(HullGrid grid, int sealRadius)`

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/CompartmentDetectorTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CompartmentDetectorTest {

    /** Coque 7x3x3 avec cloison pleine en x=3 : deux cales de 2 voxels. */
    private static HullGrid twinHolds() {
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 9, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell || x == 3) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    @Test
    void findsTwoCompartmentsSeparatedByABulkhead() {
        List<Compartment> comps = CompartmentDetector.detect(twinHolds(), 1);
        assertEquals(2, comps.size());
        for (Compartment c : comps) {
            assertEquals(2.0, c.volume(), 1e-9);
        }
    }

    @Test
    void computesCentroidAtVoxelCentres() {
        List<Compartment> comps = CompartmentDetector.detect(twinHolds(), 1);
        Compartment left = comps.stream().min((a, b) -> Double.compare(a.centroidX(), b.centroidX())).orElseThrow();
        // voxels x=1 et x=2, y=1, z=1 → centroïde x = (1.5 + 2.5) / 2 = 2.0
        assertEquals(2.0, left.centroidX(), 1e-9);
        assertEquals(1.5, left.centroidY(), 1e-9);
        assertEquals(1.5, left.centroidZ(), 1e-9);
    }

    @Test
    void sumpIsTheLowestVoxelWithDeterministicTieBreak() {
        List<Compartment> comps = CompartmentDetector.detect(twinHolds(), 1);
        Compartment left = comps.stream().min((a, b) -> Double.compare(a.centroidX(), b.centroidX())).orElseThrow();
        // les deux voxels sont à y=1 ; départage par x le plus petit
        assertEquals(1, left.sumpX());
        assertEquals(1, left.sumpY());
        assertEquals(1, left.sumpZ());
    }

    @Test
    void attachesBreachToItsOwnCompartment() {
        HullGrid grid = twinHolds();
        grid.setSolid(0, 1, 1, false); // trou dans la cale bâbord uniquement
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        assertEquals(2, comps.size());

        Compartment breached = comps.stream().filter(c -> !c.breaches().isEmpty()).findFirst().orElseThrow();
        Compartment intact = comps.stream().filter(c -> c.breaches().isEmpty()).findFirst().orElseThrow();

        assertEquals(1, breached.breaches().size());
        assertEquals(1.0, breached.breaches().get(0).area(), 1e-9);
        assertEquals(0, intact.breaches().size());
        assertTrue(breached.centroidX() < intact.centroidX());
    }

    @Test
    void separateHolesInTheSameCompartmentAreSeparateBreaches() {
        HullGrid grid = twinHolds();
        grid.setSolid(1, 0, 1, false); // trou dans le fond
        grid.setSolid(1, 2, 1, false); // trou dans le pont — non adjacents
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        Compartment breached = comps.stream().filter(c -> !c.breaches().isEmpty()).findFirst().orElseThrow();
        assertEquals(2, breached.breaches().size());
    }

    @Test
    void adjacentHoleVoxelsFormOneBreachWithCombinedArea() {
        HullGrid grid = twinHolds();
        grid.setSolid(1, 0, 1, false);
        grid.setSolid(2, 0, 1, false); // adjacents en x
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        Compartment breached = comps.stream().filter(c -> !c.breaches().isEmpty()).findFirst().orElseThrow();
        assertEquals(1, breached.breaches().size());
        assertEquals(2.0, breached.breaches().get(0).area(), 1e-9);
    }

    @Test
    void destroyingTheBulkheadMergesBothHolds() {
        HullGrid grid = twinHolds();
        grid.setSolid(3, 1, 1, false); // on perce la cloison
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        assertEquals(1, comps.size());
        assertEquals(5.0, comps.get(0).volume(), 1e-9); // 2 + 1 + 2
    }

    @Test
    void sortsVoxelsFromLowestToHighestAlongThePlane() {
        HullGrid grid = new HullGrid(-3, -3, -3, 9, 11, 9);
        // colonne creuse 1x3x1 dans une coque pleine
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 2 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        assertEquals(1, comps.size());
        Compartment c = comps.get(0);
        assertEquals(3.0, c.volume(), 1e-9);

        int[] sorted = c.sortedByDepth(grid, Plane.horizontal(100.0));
        assertEquals(1, grid.yOf(sorted[0]));
        assertEquals(2, grid.yOf(sorted[1]));
        assertEquals(3, grid.yOf(sorted[2]));
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*CompartmentDetectorTest*'`
Expected: FAIL — `CompartmentDetector` n'existe pas

- [x] **Step 3: Écrire les trois classes**

`core/src/main/java/fr/gabinsimond/waterline/core/Breach.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * Une voie d'eau : un groupe connexe de cellules d'ouverture étroite.
 *
 * @param voxels  indices de grille des cellules formant la brèche
 * @param area    surface en m² — c'est le {@code A} de Torricelli
 * @param anchorX cellule la plus basse, départage x puis z : clé stable pour la persistance
 */
public record Breach(int[] voxels, double area,
                     double centroidX, double centroidY, double centroidZ,
                     int anchorX, int anchorY, int anchorZ) {
}
```

`core/src/main/java/fr/gabinsimond/waterline/core/Compartment.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.Arrays;
import java.util.List;

/**
 * Un volume d'air scellé dans la coque. Géométrie immuable — le niveau d'eau vit ailleurs,
 * précisément pour que la géométrie puisse être recalculée sans perdre l'état.
 */
public final class Compartment {

    private final int[] voxels;
    private final double centroidX;
    private final double centroidY;
    private final double centroidZ;
    private final int sumpX;
    private final int sumpY;
    private final int sumpZ;
    private final List<Breach> breaches;

    Compartment(int[] voxels, double centroidX, double centroidY, double centroidZ,
                int sumpX, int sumpY, int sumpZ, List<Breach> breaches) {
        this.voxels = voxels;
        this.centroidX = centroidX;
        this.centroidY = centroidY;
        this.centroidZ = centroidZ;
        this.sumpX = sumpX;
        this.sumpY = sumpY;
        this.sumpZ = sumpZ;
        this.breaches = List.copyOf(breaches);
    }

    public int[] voxels() { return voxels; }
    public double volume() { return voxels.length; }
    public double centroidX() { return centroidX; }
    public double centroidY() { return centroidY; }
    public double centroidZ() { return centroidZ; }
    public int sumpX() { return sumpX; }
    public int sumpY() { return sumpY; }
    public int sumpZ() { return sumpZ; }
    public List<Breach> breaches() { return breaches; }

    /**
     * Cellules triées de la plus basse à la plus haute par rapport au plan d'eau.
     *
     * <p>Comme une cellule vaut 1 m³, les {@code floor(V_eau)} premières cellules de ce
     * tableau sont exactement celles qui sont mouillées. C'est ce qui donne la surface d'eau
     * intérieure, les cellules à peindre en {@code bilge_water}, et le centre de gravité de
     * l'eau embarquée — sans aucune itération numérique.
     */
    public int[] sortedByDepth(HullGrid grid, Plane sea) {
        Integer[] boxed = new Integer[voxels.length];
        for (int i = 0; i < voxels.length; i++) {
            boxed[i] = voxels[i];
        }
        // Départage par index : deux cellules à la même hauteur doivent se remplir dans un
        // ordre stable, sinon la réconciliation et le rendu deviennent non déterministes.
        Arrays.sort(boxed, (a, b) -> {
            int byHeight = Double.compare(height(grid, sea, a), height(grid, sea, b));
            return byHeight != 0 ? byHeight : Integer.compare(a, b);
        });
        int[] out = new int[boxed.length];
        for (int i = 0; i < boxed.length; i++) {
            out[i] = boxed[i];
        }
        return out;
    }

    static double height(HullGrid grid, Plane sea, int index) {
        return sea.signedDistance(
            grid.xOf(index) + 0.5, grid.yOf(index) + 0.5, grid.zOf(index) + 0.5);
    }
}
```

`core/src/main/java/fr/gabinsimond/waterline/core/CompartmentDetector.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Regroupe les cellules classées en compartiments et en brèches par connexité. */
public final class CompartmentDetector {

    private CompartmentDetector() {}

    public static List<Compartment> detect(HullGrid grid, int sealRadius) {
        Classification c = VoxelClassifier.classify(grid, sealRadius);
        VoxelClass[] classes = c.classes();
        boolean[] breachMask = c.breachMask();

        boolean[] visited = new boolean[grid.volume()];
        List<Compartment> result = new ArrayList<>();

        for (int start = 0; start < classes.length; start++) {
            if (classes[start] != VoxelClass.INTERIOR || visited[start]) {
                continue;
            }
            List<Integer> members = component(grid, classes, visited, start, VoxelClass.INTERIOR);
            result.add(build(grid, members, breachMask));
        }
        return result;
    }

    /** Composante connexe 6-connexe des cellules de classe {@code want}. */
    private static List<Integer> component(HullGrid grid, VoxelClass[] classes, boolean[] visited,
                                           int start, VoxelClass want) {
        List<Integer> members = new ArrayList<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(start);
        visited[start] = true;
        while (!queue.isEmpty()) {
            int i = queue.poll();
            members.add(i);
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            for (int d = 0; d < Morphology.neighbourCount(); d++) {
                int ni = grid.index(x + Morphology.dx(d), y + Morphology.dy(d), z + Morphology.dz(d));
                if (ni < 0 || visited[ni] || classes[ni] != want) {
                    continue;
                }
                visited[ni] = true;
                queue.add(ni);
            }
        }
        return members;
    }

    private static Compartment build(HullGrid grid, List<Integer> members, boolean[] breachMask) {
        int[] voxels = members.stream().mapToInt(Integer::intValue).toArray();

        double sx = 0;
        double sy = 0;
        double sz = 0;
        int sumpX = Integer.MAX_VALUE;
        int sumpY = Integer.MAX_VALUE;
        int sumpZ = Integer.MAX_VALUE;
        for (int i : voxels) {
            int x = grid.xOf(i);
            int y = grid.yOf(i);
            int z = grid.zOf(i);
            sx += x + 0.5;
            sy += y + 0.5;
            sz += z + 0.5;
            if (y < sumpY || (y == sumpY && (x < sumpX || (x == sumpX && z < sumpZ)))) {
                sumpX = x;
                sumpY = y;
                sumpZ = z;
            }
        }
        int n = voxels.length;

        List<Breach> breaches = findBreaches(grid, voxels, breachMask);
        return new Compartment(voxels, sx / n, sy / n, sz / n, sumpX, sumpY, sumpZ, breaches);
    }

    private static List<Breach> findBreaches(HullGrid grid, int[] voxels, boolean[] breachMask) {
        boolean[] member = new boolean[grid.volume()];
        for (int i : voxels) {
            member[i] = true;
        }

        boolean[] seen = new boolean[grid.volume()];
        List<Breach> breaches = new ArrayList<>();

        for (int i : voxels) {
            if (!breachMask[i] || seen[i]) {
                continue;
            }
            List<Integer> group = new ArrayList<>();
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(i);
            seen[i] = true;
            while (!queue.isEmpty()) {
                int j = queue.poll();
                group.add(j);
                int x = grid.xOf(j);
                int y = grid.yOf(j);
                int z = grid.zOf(j);
                for (int d = 0; d < Morphology.neighbourCount(); d++) {
                    int nj = grid.index(x + Morphology.dx(d), y + Morphology.dy(d), z + Morphology.dz(d));
                    if (nj >= 0 && !seen[nj] && member[nj] && breachMask[nj]) {
                        seen[nj] = true;
                        queue.add(nj);
                    }
                }
            }

            int[] cells = group.stream().mapToInt(Integer::intValue).toArray();
            double bx = 0;
            double by = 0;
            double bz = 0;
            int ax = Integer.MAX_VALUE;
            int ay = Integer.MAX_VALUE;
            int az = Integer.MAX_VALUE;
            for (int j : cells) {
                int x = grid.xOf(j);
                int y = grid.yOf(j);
                int z = grid.zOf(j);
                bx += x + 0.5;
                by += y + 0.5;
                bz += z + 0.5;
                if (y < ay || (y == ay && (x < ax || (x == ax && z < az)))) {
                    ax = x;
                    ay = y;
                    az = z;
                }
            }
            int m = cells.length;
            breaches.add(new Breach(cells, m, bx / m, by / m, bz / m, ax, ay, az));
        }
        return breaches;
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*CompartmentDetectorTest*'`
Expected: PASS — 8 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): détection des compartiments et des brèches par connexité"
```

---

### Task 7: `WaterSurface` — la surface d'eau intérieure

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/WaterSurface.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/WaterSurfaceTest.java`

**Interfaces:**
- Consumes: `Compartment`, `HullGrid`, `Plane`
- Produces:
  - `record WaterSurface.Result(int[] wetVoxels, int[] dryVoxels, double surfaceHeight)` — `surfaceHeight` est la distance signée au plan d'eau du dessus de la nappe ; vaut `Double.NEGATIVE_INFINITY` si le compartiment est sec
  - `static Result WaterSurface.solve(HullGrid grid, Compartment c, Plane sea, double waterVolume)`

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/WaterSurfaceTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class WaterSurfaceTest {

    /** Colonne creuse de 3 voxels empilés en y = 1, 2, 3. */
    private static HullGrid column() {
        HullGrid grid = new HullGrid(-3, -3, -3, 9, 11, 9);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 2 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    @Test
    void dryCompartmentHasNoWetVoxels() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        WaterSurface.Result r = WaterSurface.solve(grid, c, Plane.horizontal(100), 0.0);
        assertEquals(0, r.wetVoxels().length);
        assertEquals(3, r.dryVoxels().length);
        assertEquals(Double.NEGATIVE_INFINITY, r.surfaceHeight());
    }

    @Test
    void waterFillsTheLowestVoxelsFirst() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        WaterSurface.Result r = WaterSurface.solve(grid, c, Plane.horizontal(100), 1.0);
        assertEquals(1, r.wetVoxels().length);
        assertEquals(1, grid.yOf(r.wetVoxels()[0]), "l'eau occupe le voxel du bas");
        assertEquals(2, r.dryVoxels().length);
    }

    @Test
    void surfaceHeightTracksTheTopOfTheWater() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(100);
        WaterSurface.Result r = WaterSurface.solve(grid, c, sea, 2.0);
        // voxels mouillés y=1 et y=2 ; le dessus de la nappe est le haut du voxel y=2, soit y=3
        assertEquals(3.0 - 100.0, r.surfaceHeight(), 1e-9);
    }

    @Test
    void fullCompartmentHasNoDryVoxels() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        WaterSurface.Result r = WaterSurface.solve(grid, c, Plane.horizontal(100), 3.0);
        assertEquals(3, r.wetVoxels().length);
        assertEquals(0, r.dryVoxels().length);
    }

    @Test
    void volumeIsClampedToCompartmentCapacity() {
        HullGrid grid = column();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        WaterSurface.Result r = WaterSurface.solve(grid, c, Plane.horizontal(100), 99.0);
        assertEquals(3, r.wetVoxels().length);
    }

    @Test
    void tiltedSeaMakesWaterPoolOnTheLowSide() {
        // Cale 3x1x1 horizontale, mer inclinée : l'eau doit aller vers les x négatifs
        HullGrid grid = new HullGrid(-3, -3, -3, 11, 9, 9);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 4 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        assertEquals(3.0, c.volume(), 1e-9);

        double s = Math.sqrt(0.5);
        Plane tilted = new Plane(s, s, 0, 0); // penche vers les x négatifs
        WaterSurface.Result r = WaterSurface.solve(grid, c, tilted, 1.0);
        assertEquals(1, grid.xOf(r.wetVoxels()[0]), "l'eau s'accumule du côté bas");
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*WaterSurfaceTest*'`
Expected: FAIL — `WaterSurface` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/WaterSurface.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.Arrays;

/**
 * Répartit un volume d'eau dans un compartiment.
 *
 * <p>Comme une cellule vaut exactement 1 m³, il n'y a rien à résoudre numériquement : on trie
 * les cellules par hauteur par rapport au plan d'eau et les {@code floor(V)} premières sont
 * mouillées. Le résultat sert à trois choses d'un coup — la contre-pression dans la formule
 * de débit, les cellules à peindre en {@code bilge_water}, et le centre de gravité de l'eau
 * embarquée qui fait gîter le navire.
 */
public final class WaterSurface {

    private WaterSurface() {}

    /**
     * @param wetVoxels     cellules sous la nappe, de la plus basse à la plus haute
     * @param dryVoxels     cellules restées en l'air
     * @param surfaceHeight hauteur signée du dessus de la nappe par rapport au plan d'eau,
     *                      {@link Double#NEGATIVE_INFINITY} si le compartiment est sec
     */
    public record Result(int[] wetVoxels, int[] dryVoxels, double surfaceHeight) {}

    public static Result solve(HullGrid grid, Compartment compartment, Plane sea, double waterVolume) {
        int[] sorted = compartment.sortedByDepth(grid, sea);
        int capacity = sorted.length;
        int wetCount = (int) Math.floor(Math.max(0.0, Math.min(waterVolume, capacity)));

        int[] wet = Arrays.copyOfRange(sorted, 0, wetCount);
        int[] dry = Arrays.copyOfRange(sorted, wetCount, capacity);

        double surface = Double.NEGATIVE_INFINITY;
        if (wetCount > 0) {
            // le dessus de la nappe est la face haute de la dernière cellule mouillée
            int top = wet[wetCount - 1];
            surface = Compartment.height(grid, sea, top) + 0.5;
        }
        return new Result(wet, dry, surface);
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*WaterSurfaceTest*'`
Expected: PASS — 6 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): résolution de la surface d'eau intérieure"
```

---

### Task 8: `FloodModel` — l'écoulement par différence de charge

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/FloodConfig.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/FloodModel.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/FloodModelTest.java`

**Interfaces:**
- Consumes: `Compartment`, `Breach`, `HullGrid`, `Plane`, `WaterSurface`
- Produces:
  - `record FloodConfig(double dischargeCoefficient, double gravity, double rateMultiplier)` avec `static FloodConfig defaults()` → `(0.6, 9.81, 0.15)`
  - `static double FloodModel.tick(HullGrid grid, Compartment c, Plane sea, double waterVolume, double dtSeconds, FloodConfig cfg)` → nouveau volume d'eau, borné à `[0, volume]`
  - `static double FloodModel.tick(..., ToDoubleFunction<Breach> effectiveArea)` — même chose, mais la surface de chaque brèche est fournie par la fonction. C'est le point d'accroche du **colmatage** (§5.3 de la spec) : le plan 6 y branchera l'état de bouchage sans rouvrir le cœur.
  - `static double FloodModel.pump(double waterVolume, double rateCubicMetresPerSecond, double dtSeconds)` → nouveau volume, borné à `[0, +∞)`

**Formule, à respecter exactement :** pour chaque brèche, `Δh = profondeur_extérieure − profondeur_intérieure`, puis `Q = signe(Δh) · Cd · A · √(2·g·|Δh|) · rateMultiplier`. `Δh > 0` fait entrer l'eau, `Δh < 0` la fait sortir. Un seul chemin de code pour l'inondation et la vidange.

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/FloodModelTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FloodModelTest {

    /** Cale creuse de 5x3x3 = 27 m³ avec un trou de 1 m² dans le flanc bas. */
    private static HullGrid holedHold() {
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 11, 11);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    boolean shell = x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        grid.setSolid(0, 1, 2, false); // brèche de 1 m² à hauteur y=1
        return grid;
    }

    @Test
    void breachDeepUnderwaterLetsWaterIn() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        assertEquals(1, c.breaches().size());

        Plane sea = Plane.horizontal(10.0); // brèche très profonde
        double after = FloodModel.tick(grid, c, sea, 0.0, 1.0, FloodConfig.defaults());
        assertTrue(after > 0.0, "une brèche immergée doit embarquer de l'eau");
    }

    @Test
    void breachAboveWaterTakesNothing() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(-50.0); // mer très en dessous
        double after = FloodModel.tick(grid, c, sea, 0.0, 1.0, FloodConfig.defaults());
        assertEquals(0.0, after, 1e-9);
    }

    @Test
    void matchesTorricelliExactly() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Breach b = c.breaches().get(0);

        // on place la mer 3 m au-dessus du centre de la brèche
        Plane sea = Plane.horizontal(b.centroidY() + 3.0);
        FloodConfig cfg = FloodConfig.defaults();

        double expectedQ = cfg.dischargeCoefficient() * b.area()
            * Math.sqrt(2 * cfg.gravity() * 3.0) * cfg.rateMultiplier();
        double after = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg);
        assertEquals(expectedQ, after, 1e-6);
    }

    @Test
    void floodingSlowsAsInternalWaterRises() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(6.0);
        FloodConfig cfg = FloodConfig.defaults();

        double firstStep = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg);
        double laterStep = FloodModel.tick(grid, c, sea, 10.0, 1.0, cfg) - 10.0;
        assertTrue(laterStep < firstStep,
            "la contre-pression intérieure doit réduire le débit");
    }

    @Test
    void waterDrainsOutWhenTheSeaIsBelowTheInternalLevel() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(0.0); // mer sous la brèche
        double after = FloodModel.tick(grid, c, sea, 12.0, 1.0, FloodConfig.defaults());
        assertTrue(after < 12.0, "une cale pleine au-dessus de la mer doit se vider");
    }

    @Test
    void waterNeverExceedsCompartmentVolume() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(1000.0); // totalement immergé
        double after = FloodModel.tick(grid, c, sea, 0.0, 3600.0, FloodConfig.defaults());
        assertEquals(c.volume(), after, 1e-9);
    }

    @Test
    void waterNeverGoesNegative() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(-1000.0);
        double after = FloodModel.tick(grid, c, sea, 2.0, 3600.0, FloodConfig.defaults());
        assertEquals(0.0, after, 1e-9);
    }

    @Test
    void intactCompartmentNeverFloods() {
        HullGrid grid = new HullGrid(-3, -3, -3, 11, 11, 11);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    boolean shell = x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(1000.0);
        assertEquals(0.0, FloodModel.tick(grid, c, sea, 0.0, 60.0, FloodConfig.defaults()), 1e-9);
    }

    @Test
    void pumpRemovesWaterAndStopsAtZero() {
        assertEquals(9.5, FloodModel.pump(10.0, 0.5, 1.0), 1e-9);
        assertEquals(0.0, FloodModel.pump(0.2, 0.5, 1.0), 1e-9);
    }

    @Test
    void pluggingABreachHalvesItsFlow() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(10.0);
        FloodConfig cfg = FloodConfig.defaults();

        double open = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg);
        double halfPlugged = FloodModel.tick(grid, c, sea, 0.0, 1.0, cfg, b -> b.area() * 0.5);
        assertEquals(open / 2.0, halfPlugged, 1e-9);
    }

    @Test
    void fullyPluggedBreachStopsTheFlood() {
        HullGrid grid = holedHold();
        Compartment c = CompartmentDetector.detect(grid, 1).get(0);
        Plane sea = Plane.horizontal(10.0);
        double after = FloodModel.tick(grid, c, sea, 0.0, 60.0, FloodConfig.defaults(), b -> 0.0);
        assertEquals(0.0, after, 1e-9);
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*FloodModelTest*'`
Expected: FAIL — `FloodModel` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/FloodConfig.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * Constantes physiques de l'écoulement.
 *
 * @param dischargeCoefficient coefficient de débit d'un orifice, ~0,6 pour un trou vif
 * @param gravity              accélération de la pesanteur, m/s²
 * @param rateMultiplier       ralentisseur de confort — la physique brute noie une cale en
 *                             13 s, ce qui ne laisse aucune place au jeu. C'est le bouton
 *                             de réglage principal du mod.
 */
public record FloodConfig(double dischargeCoefficient, double gravity, double rateMultiplier) {

    public static FloodConfig defaults() {
        return new FloodConfig(0.6, 9.81, 0.15);
    }
}
```

`core/src/main/java/fr/gabinsimond/waterline/core/FloodModel.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * Fait avancer l'inondation d'un compartiment d'un pas de temps.
 *
 * <p>L'inondation et la vidange ne sont pas deux cas : le débit d'une brèche est piloté par
 * la différence de charge entre la mer et l'eau embarquée. Charge positive, l'eau entre ;
 * négative, elle sort. Un seul chemin de code, donc un seul chemin à tester.
 *
 * <p>La spirale de la mort en découle sans être écrite : à mesure que le navire s'enfonce,
 * les brèches restées sèches passent sous la flottaison et la charge croît sur toutes les
 * autres.
 */
public final class FloodModel {

    private FloodModel() {}

    /** Toutes les brèches grandes ouvertes : le cas du navire qu'on ne répare pas. */
    public static double tick(HullGrid grid, Compartment compartment, Plane sea,
                              double waterVolume, double dtSeconds, FloodConfig cfg) {
        return tick(grid, compartment, sea, waterVolume, dtSeconds, cfg, Breach::area);
    }

    /**
     * @param effectiveArea surface réellement ouverte de chaque brèche, en m². C'est ici que
     *                      se branche le colmatage : un kit posé réduit la surface, un
     *                      bouchage complet renvoie 0 et l'inondation s'arrête.
     */
    public static double tick(HullGrid grid, Compartment compartment, Plane sea,
                              double waterVolume, double dtSeconds, FloodConfig cfg,
                              java.util.function.ToDoubleFunction<Breach> effectiveArea) {
        if (compartment.breaches().isEmpty()) {
            return clamp(waterVolume, compartment.volume());
        }

        WaterSurface.Result surface = WaterSurface.solve(grid, compartment, sea, waterVolume);
        double net = 0.0;

        for (Breach breach : compartment.breaches()) {
            double breachHeight =
                sea.signedDistance(breach.centroidX(), breach.centroidY(), breach.centroidZ());

            // profondeur sous la mer, nulle si la brèche est émergée
            double outsideHead = Math.max(0.0, -breachHeight);

            // profondeur sous la nappe intérieure, nulle si la brèche est au-dessus
            double insideHead = surface.surfaceHeight() == Double.NEGATIVE_INFINITY
                ? 0.0
                : Math.max(0.0, surface.surfaceHeight() - breachHeight);

            double head = outsideHead - insideHead;
            double area = effectiveArea.applyAsDouble(breach);
            if (head == 0.0 || area <= 0.0) {
                continue;
            }
            double speed = Math.sqrt(2 * cfg.gravity() * Math.abs(head));
            double flow = cfg.dischargeCoefficient() * area * speed * cfg.rateMultiplier();
            net += Math.signum(head) * flow;
        }

        return clamp(waterVolume + net * dtSeconds, compartment.volume());
    }

    /** Retire de l'eau à la main. Une pompe ne peut jamais créer de volume négatif. */
    public static double pump(double waterVolume, double rateCubicMetresPerSecond, double dtSeconds) {
        return Math.max(0.0, waterVolume - rateCubicMetresPerSecond * dtSeconds);
    }

    private static double clamp(double value, double capacity) {
        return Math.max(0.0, Math.min(value, capacity));
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*FloodModelTest*'`
Expected: PASS — 9 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): écoulement par différence de charge, inondation et vidange unifiées"
```

---

### Task 9: `BuoyancySolver` — les forces qui font gîter

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/BuoyantForce.java`
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/BuoyancySolver.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/BuoyancySolverTest.java`

**Interfaces:**
- Consumes: `Compartment`, `HullGrid`, `Plane`, `WaterSurface`
- Produces:
  - `record BuoyantForce(double magnitude, double pointX, double pointY, double pointZ)` — force **verticale** en newtons, positive vers le haut, appliquée au point donné en coordonnées navire
  - `static List<BuoyantForce> BuoyancySolver.solve(HullGrid grid, List<Compartment> comps, double[] waterVolumes, Plane sea, double waterDensity, double gravity)`

**Le principe à ne pas trahir :** deux forces par compartiment, chacune à son propre point. La poussée agit au centre de l'**air immergé** ; le poids de l'eau agit au centre de l'**eau embarquée**. C'est le décalage entre ces deux points qui crée le couple de gîte. Une force unique au centroïde géométrique ne ferait jamais pencher le navire.

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/BuoyancySolverTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class BuoyancySolverTest {

    /** Deux cales côte à côte en x, séparées par une cloison, chacune de 2 m³. */
    private static HullGrid twinHolds() {
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 9, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell || x == 3) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    private static List<Compartment> ordered(HullGrid grid) {
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        comps.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        return comps;
    }

    @Test
    void submergedDryCompartmentPushesUp() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(100.0); // tout est immergé
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {0.0, 0.0}, sea, 1000.0, 9.81);

        double total = forces.stream().mapToDouble(BuoyantForce::magnitude).sum();
        // 4 m³ d'air immergé × 1000 × 9,81
        assertEquals(4 * 1000.0 * 9.81, total, 1e-6);
        assertTrue(total > 0);
    }

    @Test
    void emergedCompartmentProducesNoBuoyancy() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(-100.0); // tout est hors de l'eau
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {0.0, 0.0}, sea, 1000.0, 9.81);
        assertEquals(0.0, forces.stream().mapToDouble(BuoyantForce::magnitude).sum(), 1e-6);
    }

    @Test
    void embarkedWaterWeighsDownEvenWhenEmerged() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(-100.0);
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {2.0, 0.0}, sea, 1000.0, 9.81);

        double total = forces.stream().mapToDouble(BuoyantForce::magnitude).sum();
        assertEquals(-2 * 1000.0 * 9.81, total, 1e-6);
    }

    @Test
    void floodingOneSideCreatesAHeelingMoment() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(100.0);

        // cale bâbord (x faible) pleine, tribord sèche
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {2.0, 0.0}, sea, 1000.0, 9.81);

        // moment autour de x = 3.5 (le milieu du navire) : négatif = penche vers les x faibles
        double moment = 0.0;
        for (BuoyantForce f : forces) {
            moment += f.magnitude() * (f.pointX() - 3.5);
        }
        assertTrue(moment < 0, "la cale noyée doit tirer le navire de son côté");
    }

    @Test
    void symmetricFloodingCreatesNoMoment() {
        HullGrid grid = twinHolds();
        List<Compartment> comps = ordered(grid);
        Plane sea = Plane.horizontal(100.0);
        // Les deux cales entièrement noyées : le remplissage est sans ambiguïté, les deux
        // poids s'appliquent aux centroïdes symétriques et le couple doit s'annuler.
        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {2.0, 2.0}, sea, 1000.0, 9.81);

        double moment = 0.0;
        for (BuoyantForce f : forces) {
            moment += f.magnitude() * (f.pointX() - 3.5);
        }
        assertEquals(0.0, moment, 1e-6);
    }

    @Test
    void waterActsLowerThanTheCompartmentCentroid() {
        // Colonne de 3 voxels : avec 1 m³ d'eau, le poids doit s'appliquer au voxel du bas,
        // strictement sous le centroïde géométrique.
        HullGrid grid = new HullGrid(-3, -3, -3, 9, 11, 9);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 2 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        Compartment c = comps.get(0);
        Plane sea = Plane.horizontal(-100.0); // émergé : seule la force de poids subsiste

        List<BuoyantForce> forces =
            BuoyancySolver.solve(grid, comps, new double[] {1.0}, sea, 1000.0, 9.81);
        BuoyantForce weight = forces.stream().filter(f -> f.magnitude() < 0).findFirst().orElseThrow();
        assertTrue(weight.pointY() < c.centroidY(),
            "l'eau s'accumule en bas, pas au centre géométrique");
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*BuoyancySolverTest*'`
Expected: FAIL — `BuoyancySolver` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/BuoyantForce.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * Une force verticale et son point d'application, en coordonnées navire.
 *
 * <p>Le point d'application est tout l'intérêt : c'est lui qui produit le couple. La couche
 * Minecraft passera ces valeurs à {@code physShip.applyWorldForceToModelPos}.
 *
 * @param magnitude newtons, positif vers le haut
 */
public record BuoyantForce(double magnitude, double pointX, double pointY, double pointZ) {}
```

`core/src/main/java/fr/gabinsimond/waterline/core/BuoyancySolver.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Traduit l'état d'inondation en forces applicables au moteur physique.
 *
 * <p>Deux forces par compartiment, à deux points distincts :
 * <ul>
 *   <li>la poussée d'Archimède, au centre de l'air <em>immergé</em> ;
 *   <li>le poids de l'eau embarquée, au centre de l'eau — qui s'accumule en bas.
 * </ul>
 *
 * <p>C'est l'écart entre ces deux points qui fait naître le couple de gîte. Aucune ligne de
 * code ne calcule un angle : noyer les compartiments d'un bord rend les forces asymétriques
 * et le navire penche tout seul. C'est exactement ce que VS2 et Eureka ne peuvent pas faire,
 * puisqu'ils appliquent une poussée unique sans point d'application.
 */
public final class BuoyancySolver {

    private BuoyancySolver() {}

    public static List<BuoyantForce> solve(HullGrid grid, List<Compartment> compartments,
                                           double[] waterVolumes, Plane sea,
                                           double waterDensity, double gravity) {
        if (waterVolumes.length != compartments.size()) {
            throw new IllegalArgumentException("un volume d'eau par compartiment est attendu");
        }
        List<BuoyantForce> forces = new ArrayList<>();

        for (int i = 0; i < compartments.size(); i++) {
            Compartment c = compartments.get(i);
            WaterSurface.Result surface = WaterSurface.solve(grid, c, sea, waterVolumes[i]);

            // Poussée : uniquement les cellules sèches qui sont sous la mer
            int submergedAir = 0;
            double ax = 0;
            double ay = 0;
            double az = 0;
            for (int index : surface.dryVoxels()) {
                double x = grid.xOf(index) + 0.5;
                double y = grid.yOf(index) + 0.5;
                double z = grid.zOf(index) + 0.5;
                if (sea.signedDistance(x, y, z) < 0) {
                    submergedAir++;
                    ax += x;
                    ay += y;
                    az += z;
                }
            }
            if (submergedAir > 0) {
                forces.add(new BuoyantForce(
                    waterDensity * gravity * submergedAir,
                    ax / submergedAir, ay / submergedAir, az / submergedAir));
            }

            // Poids de l'eau embarquée, au centre des cellules mouillées
            int wet = surface.wetVoxels().length;
            if (wet > 0) {
                double wx = 0;
                double wy = 0;
                double wz = 0;
                for (int index : surface.wetVoxels()) {
                    wx += grid.xOf(index) + 0.5;
                    wy += grid.yOf(index) + 0.5;
                    wz += grid.zOf(index) + 0.5;
                }
                forces.add(new BuoyantForce(
                    -waterDensity * gravity * wet,
                    wx / wet, wy / wet, wz / wet));
            }
        }
        return forces;
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*BuoyancySolverTest*'`
Expected: PASS — 6 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): solveur de flottabilité, deux forces par compartiment"
```

---

### Task 10: `FloodReconciler` — survivre au recalcul de la géométrie

C'est le piège le plus subtil du mod. Les compartiments sortent d'un flood-fill : **leurs indices ne survivent pas à un recalcul**. Persister « compartiment n°3 : 60 % d'eau » ferait téléporter l'eau dès qu'une cloison bouge.

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/FloodReconciler.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/FloodReconcilerTest.java`

**Interfaces:**
- Consumes: `Compartment`, `HullGrid`, `Plane`
- Produces: `static double[] FloodReconciler.reconcile(HullGrid grid, List<Compartment> previous, double[] previousWater, List<Compartment> current, Plane sea)`

**L'algorithme, un seul pour les deux cas :** pour chaque **ancien** compartiment portant `V` m³, parcourir ses cellules de la plus basse à la plus haute et verser 1 m³ dans le **nouveau** compartiment propriétaire de cette cellule, jusqu'à épuiser `V`. Cloison détruite (fusion) → tout va dans le même nouveau compartiment. Cloison réparée (scission) → le nouveau compartiment le plus bas se remplit d'abord, puis déborde. L'eau est conservée par construction, sauf celle qui tombe sur des cellules devenues pleines ou extérieures — perte physiquement correcte.

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/FloodReconcilerTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FloodReconcilerTest {

    private static HullGrid twinHolds(boolean withBulkhead) {
        HullGrid grid = new HullGrid(-3, -3, -3, 13, 9, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 2 || z == 0 || z == 2;
                    if (shell || (withBulkhead && x == 3)) {
                        grid.setSolid(x, y, z, true);
                    }
                }
            }
        }
        return grid;
    }

    private static List<Compartment> ordered(HullGrid grid) {
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        comps.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        return comps;
    }

    @Test
    void unchangedGeometryPreservesWaterExactly() {
        HullGrid grid = twinHolds(true);
        List<Compartment> before = ordered(grid);
        double[] water = {2.0, 1.0};
        double[] after = FloodReconciler.reconcile(grid, before, water, ordered(grid), Plane.horizontal(100));
        assertEquals(2.0, after[0], 1e-9);
        assertEquals(1.0, after[1], 1e-9);
    }

    @Test
    void destroyingTheBulkheadSumsBothVolumes() {
        HullGrid withWall = twinHolds(true);
        List<Compartment> before = ordered(withWall);
        double[] water = {2.0, 1.0};

        HullGrid breached = twinHolds(true);
        breached.setSolid(3, 1, 1, false); // on perce la cloison
        List<Compartment> after = ordered(breached);
        assertEquals(1, after.size());

        double[] result = FloodReconciler.reconcile(breached, before, water, after, Plane.horizontal(100));
        assertEquals(3.0, result[0], 1e-9);
    }

    @Test
    void repairingTheBulkheadFillsTheLowerCompartmentFirst() {
        // Avant : un seul compartiment en L, dont une moitié est plus basse.
        HullGrid open = new HullGrid(-3, -3, -3, 13, 11, 9);
        // cale de 5 de long, 3 de haut ; le sol de la moitié droite est surélevé de 1
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell) {
                        open.setSolid(x, y, z, true);
                    }
                }
            }
        }
        for (int x = 4; x <= 5; x++) {
            open.setSolid(x, 1, 1, true); // plancher surélevé à tribord
        }
        List<Compartment> before = CompartmentDetector.detect(open, 1);
        assertEquals(1, before.size());
        double capacity = before.get(0).volume();
        double[] water = {2.0};

        // Après : on repose une cloison en x=3, ce qui scinde en deux
        HullGrid split = new HullGrid(-3, -3, -3, 13, 11, 9);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 3; z++) {
                    boolean shell = x == 0 || x == 6 || y == 0 || y == 4 || z == 0 || z == 2;
                    if (shell || x == 3) {
                        split.setSolid(x, y, z, true);
                    }
                }
            }
        }
        for (int x = 4; x <= 5; x++) {
            split.setSolid(x, 1, 1, true);
        }
        List<Compartment> after = CompartmentDetector.detect(split, 1);
        after.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        assertEquals(2, after.size());

        double[] result = FloodReconciler.reconcile(split, before, water, after, Plane.horizontal(100));
        assertEquals(2.0, result[0], 1e-9, "l'eau doit remplir le compartiment bas d'abord");
        assertEquals(0.0, result[1], 1e-9);
        assertTrue(capacity > 0);
    }

    @Test
    void waterIsNeverCreated() {
        HullGrid grid = twinHolds(true);
        List<Compartment> comps = ordered(grid);
        double[] water = {2.0, 2.0};
        double[] result = FloodReconciler.reconcile(grid, comps, water, comps, Plane.horizontal(100));
        double total = result[0] + result[1];
        assertTrue(total <= 4.0 + 1e-9, "la réconciliation ne doit jamais créer d'eau");
    }

    @Test
    void waterOnRemovedCellsIsLost() {
        HullGrid before = twinHolds(true);
        List<Compartment> beforeComps = ordered(before);
        double[] water = {2.0, 0.0};

        // On ouvre grand la cale bâbord : elle cesse d'être un compartiment
        HullGrid after = twinHolds(true);
        for (int y = 0; y <= 2; y++) {
            for (int z = 0; z <= 2; z++) {
                after.setSolid(0, y, z, false);
            }
        }
        List<Compartment> afterComps = ordered(after);
        double[] result = FloodReconciler.reconcile(after, beforeComps, water, afterComps, Plane.horizontal(100));

        double total = 0;
        for (double v : result) {
            total += v;
        }
        assertEquals(0.0, total, 1e-9, "une cale éventrée ne retient plus rien");
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*FloodReconcilerTest*'`
Expected: FAIL — `FloodReconciler` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/FloodReconciler.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.List;

/**
 * Reporte l'eau embarquée d'une géométrie de compartiments vers la suivante.
 *
 * <p>Les compartiments naissent d'un flood-fill : leurs indices ne survivent pas à un
 * recalcul. Persister « compartiment n°3 : 60 % d'eau » ferait téléporter l'eau dès qu'une
 * cloison bouge. On ne reporte donc jamais par identifiant, mais par <em>position</em>.
 *
 * <p>Un seul algorithme couvre la fusion et la scission : pour chaque ancien compartiment,
 * on verse son eau cellule par cellule, de la plus basse à la plus haute, dans le nouveau
 * compartiment propriétaire de la cellule. Une cloison détruite fait converger tout le monde
 * au même endroit ; une cloison reposée remplit le côté bas d'abord, puis déborde.
 */
public final class FloodReconciler {

    private FloodReconciler() {}

    public static double[] reconcile(HullGrid grid,
                                     List<Compartment> previous, double[] previousWater,
                                     List<Compartment> current, Plane sea) {
        if (previousWater.length != previous.size()) {
            throw new IllegalArgumentException("un volume d'eau par ancien compartiment est attendu");
        }

        // Table cellule → index du nouveau compartiment, -1 si la cellule n'en fait plus partie
        int[] owner = new int[grid.volume()];
        java.util.Arrays.fill(owner, -1);
        for (int i = 0; i < current.size(); i++) {
            for (int cell : current.get(i).voxels()) {
                owner[cell] = i;
            }
        }

        double[] result = new double[current.size()];
        double[] capacity = new double[current.size()];
        for (int i = 0; i < current.size(); i++) {
            capacity[i] = current.get(i).volume();
        }

        for (int p = 0; p < previous.size(); p++) {
            double remaining = previousWater[p];
            if (remaining <= 0) {
                continue;
            }
            for (int cell : previous.get(p).sortedByDepth(grid, sea)) {
                if (remaining <= 0) {
                    break;
                }
                int target = owner[cell];
                if (target < 0) {
                    // la cellule est devenue pleine ou ouverte sur la mer : l'eau s'échappe
                    remaining -= 1.0;
                    continue;
                }
                double room = capacity[target] - result[target];
                if (room <= 0) {
                    continue;
                }
                double poured = Math.min(1.0, Math.min(remaining, room));
                result[target] += poured;
                remaining -= poured;
            }
        }
        return result;
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*FloodReconcilerTest*'`
Expected: PASS — 5 tests

- [x] **Step 5: Lancer la suite complète et commiter**

Run: `./gradlew :core:test`
Expected: PASS — l'ensemble des tests du module, dont `PurityTest`

```bash
git add core/src
git commit -m "feat(core): réconciliation de l'eau à travers fusion et scission"
```

---

### Task 11: Scénario d'intégration — un navire coule

Le dernier test n'ajoute pas de code de production : il prouve que les pièces s'assemblent et que le comportement promis par la spec est réellement là.

**Files:**
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/SinkingScenarioTest.java`

**Interfaces:**
- Consumes: tout le module
- Produces: rien — c'est le filet de sécurité contre les régressions

- [x] **Step 1: Écrire le test de scénario**

`core/src/test/java/fr/gabinsimond/waterline/core/SinkingScenarioTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Le comportement promis par la spec, bout en bout, sans Minecraft. */
class SinkingScenarioTest {

    /** Coque 9x5x5 à deux cales, cloison en x=4. */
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

    private static List<Compartment> ordered(HullGrid grid) {
        List<Compartment> comps = CompartmentDetector.detect(grid, 1);
        comps.sort((a, b) -> Double.compare(a.centroidX(), b.centroidX()));
        return comps;
    }

    @Test
    void aBallBelowTheWaterlineFloodsOneHoldAndHeelsTheShip() {
        HullGrid grid = ship();
        assertEquals(2, ordered(grid).size());

        // Un boulet perce le flanc bâbord à hauteur y=1
        grid.setSolid(0, 1, 2, false);
        List<Compartment> comps = ordered(grid);
        assertEquals(2, comps.size());
        assertEquals(1, comps.get(0).breaches().size(), "seule la cale bâbord est percée");
        assertEquals(0, comps.get(1).breaches().size());

        // Flottaison à y=3 : la brèche est à 2 m sous l'eau
        Plane sea = Plane.horizontal(3.0);
        FloodConfig cfg = FloodConfig.defaults();

        double[] water = {0.0, 0.0};
        for (int tick = 0; tick < 200; tick++) {
            water[0] = FloodModel.tick(grid, comps.get(0), sea, water[0], 0.05, cfg);
            water[1] = FloodModel.tick(grid, comps.get(1), sea, water[1], 0.05, cfg);
        }

        assertTrue(water[0] > 0.0, "la cale percée embarque de l'eau");
        assertEquals(0.0, water[1], 1e-9, "la cale intacte reste sèche : le cloisonnement sauve");

        // Le déséquilibre doit produire un couple vers bâbord
        List<BuoyantForce> forces = BuoyancySolver.solve(grid, comps, water, sea, 1000.0, 9.81);
        double moment = 0.0;
        for (BuoyantForce f : forces) {
            moment += f.magnitude() * (f.pointX() - 4.5);
        }
        assertTrue(moment < 0, "le navire doit gîter du côté noyé");
    }

    @Test
    void aDeeperBreachFloodsFasterThanAShallowOne() {
        HullGrid shallow = ship();
        shallow.setSolid(0, 3, 2, false); // brèche haute
        HullGrid deep = ship();
        deep.setSolid(0, 1, 2, false); // brèche basse

        Plane sea = Plane.horizontal(5.0);
        FloodConfig cfg = FloodConfig.defaults();

        double shallowWater = FloodModel.tick(
            shallow, ordered(shallow).get(0), sea, 0.0, 1.0, cfg);
        double deepWater = FloodModel.tick(
            deep, ordered(deep).get(0), sea, 0.0, 1.0, cfg);

        assertTrue(deepWater > shallowWater,
            "plus la brèche est profonde, plus la charge est forte");
    }

    @Test
    void aThreeByThreeHatchIsNotABreach() {
        HullGrid grid = ship();
        for (int y = 1; y <= 3; y++) {
            for (int z = 1; z <= 3; z++) {
                grid.setSolid(0, y, z, false);
            }
        }
        List<Compartment> comps = ordered(grid);
        // La cale bâbord est ouverte sur la mer : il ne reste que la cale tribord
        assertEquals(1, comps.size());
        assertEquals(0, comps.get(0).breaches().size());
    }
}
```

- [x] **Step 2: Lancer le test**

Run: `./gradlew :core:test --tests '*SinkingScenarioTest*'`
Expected: PASS — 3 tests. Ils doivent passer sans modifier une ligne de production : si l'un échoue, c'est une vraie régression dans les tâches précédentes, pas un test à ajuster.

- [x] **Step 3: Lancer toute la suite**

Run: `./gradlew :core:test`
Expected: PASS

- [x] **Step 4: Commit**

```bash
git add core/src
git commit -m "test(core): scénario de naufrage bout en bout"
```

---

## Amendements apportés à l'exécution

Le plan a été exécuté intégralement — 61 tests verts. Quatre écarts, tous constatés par les
tests avant d'être corrigés.

**1. Wrapper Gradle (tâche 1).** Toutes les commandes du plan reposent sur `./gradlew`, que
la tâche 1 ne créait pas. Le wrapper 8.7 a été ajouté au dépôt.

**2. `VoxelClassifier` — l'érosion en retour ne tenait pas sa promesse (tâche 4).** L'étape 4
de la spec ne rendait à la mer que `sealRadius` couches d'air. Derrière une écoutille de 3×3,
les coins de la pièce restaient donc classés INTÉRIEURS : `threeByThreeOpeningDestroysThe­Compartment`
attendait 0 voxel intérieur et en obtenait **16**, `aThreeByThreeHatchIsNotABreach` attendait
1 compartiment et en obtenait **2**, et une cale éventrée conservait un voxel de flottabilité.
Le noyau de mer décide désormais du passage, et chaque poche d'air qu'il n'occupe pas est
jugée sur la **largeur de son ouverture** — le nombre de cellules du noyau qui la touchent,
comparé à `(2·sealRadius + 1)²`. Le voxel d'ouverture reste INTÉRIEUR et porte la brèche, ce
qui donne les 28 voxels attendus par `singleHoleBecomesBreachAndCompartmentSurvives` et fait
de deux trous distincts deux brèches distinctes. Spec §5.1 mise à jour.

**3. Signe du couple de gîte (tâches 9 et 11).** Les forces étant comptées positives vers le
haut, le moment `Σ F·(x − x₀)` est **positif** quand le navire penche vers les x faibles : un
poids appliqué du côté bas donne un produit de deux quantités négatives. Les deux assertions
`moment < 0` sont devenues `moment > 0`. Le code de production était juste ; vérifié
numériquement sur `twinHolds` — poids −19 620 N en x = 2, poussée +19 620 N en x = 5, moment
= +58 860 N·m.

**4. Fixture d'éventrement (tâche 10).** `waterOnRemovedCellsIsLost` retirait la face x = 0
d'une cale d'un seul voxel de section. Vue de l'intérieur, cette ouverture ne fait que 1 m² :
c'est une brèche au sens du critère de largeur, pas une porte. Le fixture emporte désormais
toute l'enveloppe de la cale bâbord, ce qui correspond à l'intention écrite du test.

---

## Ce que ce plan ne couvre pas

Ce plan livre `naval-core` complet et prouvé. Les jalons suivants feront chacun l'objet de leur propre plan :

| Plan | Contenu | Prérequis |
|---|---|---|
| **2 — Liaison VS2** | `NavalDamageAttachment implements ShipPhysicsListener`, mixin `setBlockState`, debounce, thread worker, sérialisation par point bas | ce plan |
| **3 — Matérialiseur d'eau** | Fluide `bilge_water`, peinture des cellules mouillées en coordonnées monde, nage et noyade | plan 2 |
| **4 — Navigation et gréement** | Barre, gouvernail, ancre, mâts, vergues, voiles hissables | plan 2 |
| **5 — Artillerie** | Canon multi-bloc, pointage, balistique, munitions | plan 2 |
| **6 — Contre-jeu** | Colmatage, pompes, poste de contrôle avaries, sons | plans 3 et 5 |

Les plans 2 et 3 ensemble constituent le **moment de vérité** de la feuille de route : c'est là qu'on saura si le cœur est amusant.
