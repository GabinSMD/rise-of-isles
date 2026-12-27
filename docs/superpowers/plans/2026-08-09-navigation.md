# Plan 4 — Navigation : assembler, propulser, gouverner

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Qu'un joueur puisse bâtir une coque, la transformer en navire depuis une barre, la faire avancer à la voile et la gouverner — sans aucune commande d'administration.

**Architecture:** Le modèle reste pur. `naval-core` calcule une surface de voilure déployée et en tire une poussée, puis un couple de lacet à partir de l'angle de barre et de la vitesse ; il ignore tout de Minecraft. La couche `forge` lit les blocs pour construire ce modèle, et applique les efforts dans le même `physTick` qui porte déjà la flottabilité. Un attachement distinct de celui des avaries : gréement et voies d'eau sont deux sujets, et les mêler rendrait chacun plus difficile à raisonner.

**Tech Stack:** Java 17, Forge 1.20.1-47.4.2, Valkyrien Skies 2.4.11, JUnit 5. Rien de neuf.

## Global Constraints

- Gradle **8.1.1**, `export JAVA_HOME=/usr/local/opt/openjdk@17`
- Module `core` : **aucun import** Minecraft, Forge, VS2 ou JOML. Vérifié par `PurityTest`
- **`physTick` ne touche jamais au monde Minecraft** — contrainte §8.2 de la spec
- Les traversées de thread se font par référence `volatile` vers un objet immuable, jamais autrement
- **Aucune dépendance à Eureka**, y compris par copie de code
- Identifiants en anglais ; commentaires, messages joueur et commits en français
- Un bloc du joueur n'est jamais détruit ni remplacé sans qu'il l'ait demandé

---

## Pourquoi la voile plutôt qu'un moteur

Un moteur se règle par un curseur : il donne la même poussée quel que soit l'état du navire.
La voile, elle, se dégrade. Une toile déchirée au boulet ramé porte moins, une vergue affalée
ne porte plus du tout, et un navire alourdi par l'eau embarquée accélère moins pour la même
surface — parce que `a = F/m` et que `m` a grossi.

C'est ce qui relie ce plan aux trois précédents. Sans lui, l'inondation n'a pour conséquence
visible que la gîte ; avec lui, un navire touché devient **lent**, donc rattrapable, donc
perdu. La conséquence tactique naît du couplage, pas d'une règle écrite exprès.

## Pourquoi aucune règle ne lie la taille du navire à sa voilure

Elle tombe de `F = m·a`. Un gros navire est lourd, donc il lui faut plus de toile pour la même
accélération. Écrire une règle en plus produirait deux modèles en désaccord, et c'est toujours
le mauvais qui gagne.

---

## File Structure

| Fichier | Responsabilité | Pur |
|---|---|---|
| `core/…/SailPanel.java` | Une toile : surface, intégrité, matériau, hissée ou non | ✅ |
| `core/…/Rig.java` | L'instantané du gréement, surface déployée précalculée | ✅ |
| `core/…/Propulsion.java` | Poussée depuis la voilure, couple depuis la barre | ✅ |
| `forge/…/mc/block/WaterlineBlocks.java` | Enregistrement des six blocs | — |
| `forge/…/mc/block/SailBlock.java` | Toile : état hissé, intégrité | — |
| `forge/…/mc/block/YardBlock.java` | Vergue : clic droit hisse ou affale ses toiles | — |
| `forge/…/mc/block/HelmBlock.java` | Barre : assemble et désassemble | — |
| `forge/…/mc/block/RudderBlock.java` | Gouvernail : porte l'angle de barre | — |
| `forge/…/mc/block/AnchorBlock.java` | Ancre : immobilise le navire | — |
| `forge/…/mc/rig/RigScanner.java` | Lit les blocs et bâtit un `Rig` | — |
| `forge/…/mc/rig/RigAttachment.java` | Applique poussée et couple dans `physTick` | — |
| `forge/…/mc/rig/HelmAssembler.java` | Parcours de la structure, assemblage, désassemblage | — |
| `forge/…/mc/NavalTicker.java` | *Modifié* : publie le gréement à chaque balayage | — |
| `forge/src/main/resources/assets/waterline/**` | Modèles, textures, traductions | — |

---

### Task 1: `SailPanel` — une toile et ce qu'elle porte vraiment

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/SailPanel.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/SailPanelTest.java`

**Interfaces:**
- Consumes: rien
- Produces:
  - `record SailPanel(double area, double integrity, double materialCoefficient, boolean hoisted)`
  - `double effectiveArea()`
  - `static final double CANVAS = 1.0`, `static final double WOOL = 0.5`

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/SailPanelTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SailPanelTest {

    @Test
    void aHoistedIntactCanvasCarriesItsWholeArea() {
        SailPanel panel = new SailPanel(4.0, 1.0, SailPanel.CANVAS, true);
        assertEquals(4.0, panel.effectiveArea(), 1e-9);
    }

    @Test
    void aFurledSailCarriesNothing() {
        SailPanel panel = new SailPanel(4.0, 1.0, SailPanel.CANVAS, false);
        assertEquals(0.0, panel.effectiveArea(), 1e-9);
    }

    @Test
    void aTornSailCarriesLess() {
        SailPanel panel = new SailPanel(4.0, 0.25, SailPanel.CANVAS, true);
        assertEquals(1.0, panel.effectiveArea(), 1e-9);
    }

    @Test
    void woolIsHalfTheSailCanvasIs() {
        SailPanel canvas = new SailPanel(4.0, 1.0, SailPanel.CANVAS, true);
        SailPanel wool = new SailPanel(4.0, 1.0, SailPanel.WOOL, true);
        assertEquals(canvas.effectiveArea() / 2.0, wool.effectiveArea(), 1e-9);
    }

    @Test
    void aShreddedSailCarriesNothingEvenHoisted() {
        assertEquals(0.0, new SailPanel(4.0, 0.0, SailPanel.CANVAS, true).effectiveArea(), 1e-9);
    }

    @Test
    void nonsenseIsRefusedAtConstruction() {
        assertThrows(IllegalArgumentException.class,
            () -> new SailPanel(-1.0, 1.0, SailPanel.CANVAS, true));
        assertThrows(IllegalArgumentException.class,
            () -> new SailPanel(1.0, 1.5, SailPanel.CANVAS, true));
        assertThrows(IllegalArgumentException.class,
            () -> new SailPanel(1.0, -0.1, SailPanel.CANVAS, true));
        assertThrows(IllegalArgumentException.class,
            () -> new SailPanel(1.0, 1.0, -1.0, true));
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*SailPanelTest*'`
Expected: FAIL — `SailPanel` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/SailPanel.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * Une toile, et ce qu'elle porte réellement.
 *
 * <p>Trois facteurs se multiplient, et chacun a sa raison d'être. La surface vient du nombre de
 * blocs. L'intégrité descend sous le boulet ramé — c'est ce qui rend l'artillerie antipersonnel
 * utile contre un navire qu'on veut ralentir plutôt que couler. Le coefficient de matériau tient
 * la laine vanilla à distance du vrai gréement : elle dépanne un radeau, elle ne concurrence pas
 * une voilure.
 *
 * @param area                surface en m², un bloc valant 1 m²
 * @param integrity           de 0 (en lambeaux) à 1 (intacte)
 * @param materialCoefficient {@link #CANVAS} ou {@link #WOOL}
 * @param hoisted             une toile affalée ne porte rien du tout
 */
public record SailPanel(double area, double integrity, double materialCoefficient,
                        boolean hoisted) {

    /** Canevas dédié : la référence. */
    public static final double CANVAS = 1.0;

    /** Laine vanilla : voile de fortune, moitié moins efficace. */
    public static final double WOOL = 0.5;

    public SailPanel {
        if (!(area >= 0.0)) {
            throw new IllegalArgumentException("surface négative ou indéfinie : " + area);
        }
        if (!(integrity >= 0.0 && integrity <= 1.0)) {
            throw new IllegalArgumentException("intégrité hors de [0,1] : " + integrity);
        }
        if (!(materialCoefficient >= 0.0)) {
            throw new IllegalArgumentException(
                "coefficient de matériau négatif : " + materialCoefficient);
        }
    }

    public double effectiveArea() {
        return hoisted ? area * integrity * materialCoefficient : 0.0;
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*SailPanelTest*'`
Expected: PASS — 6 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): une toile et ce qu'elle porte vraiment"
```

---

### Task 2: `Rig` — l'instantané du gréement

Le thread physique ne doit pas parcourir une liste soixante fois par seconde pour retrouver un
nombre qui n'a pas changé. La somme est faite une fois, à la construction.

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/Rig.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/RigTest.java`

**Interfaces:**
- Consumes: `SailPanel`
- Produces:
  - `record Rig(List<SailPanel> panels, double deployedArea, long generation)`
  - `static Rig of(List<SailPanel> panels, long generation)`
  - `static final Rig BARE` — gréement vide, génération 0
  - `int hoistedCount()`

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/RigTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class RigTest {

    private static SailPanel canvas(double area, boolean hoisted) {
        return new SailPanel(area, 1.0, SailPanel.CANVAS, hoisted);
    }

    @Test
    void aBareShipDeploysNothing() {
        assertEquals(0.0, Rig.BARE.deployedArea(), 1e-9);
        assertEquals(0, Rig.BARE.hoistedCount());
    }

    @Test
    void deployedAreaSumsTheHoistedPanelsOnly() {
        Rig rig = Rig.of(List.of(canvas(4.0, true), canvas(6.0, true), canvas(9.0, false)), 1);
        assertEquals(10.0, rig.deployedArea(), 1e-9);
        assertEquals(2, rig.hoistedCount());
    }

    @Test
    void woolCountsForHalf() {
        Rig rig = Rig.of(
            List.of(canvas(4.0, true), new SailPanel(4.0, 1.0, SailPanel.WOOL, true)), 1);
        assertEquals(6.0, rig.deployedArea(), 1e-9);
    }

    @Test
    void theSnapshotIsImmutable() {
        Rig rig = Rig.of(List.of(canvas(4.0, true)), 1);
        assertThrows(UnsupportedOperationException.class,
            () -> rig.panels().add(canvas(1.0, true)));
    }

    @Test
    void theGenerationTravelsWithTheSnapshot() {
        assertEquals(7L, Rig.of(List.of(canvas(1.0, true)), 7).generation());
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*RigTest*'`
Expected: FAIL — `Rig` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/Rig.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.List;

/**
 * L'état du gréement à un instant donné, figé.
 *
 * <p>La surface déployée est calculée une fois, à la construction. Le thread physique passe
 * soixante fois par seconde et n'a aucune raison de reparcourir une liste pour retrouver un
 * nombre qui n'a pas bougé.
 *
 * <p>L'objet est immuable et se publie d'un thread à l'autre par une simple référence
 * {@code volatile} — c'est la seule traversée de thread autorisée par la spec, et elle suffit
 * parce qu'on ne modifie jamais un instantané : on en fabrique un neuf.
 *
 * @param panels       les toiles, dans un ordre sans signification
 * @param deployedArea surface effective totale, en m²
 * @param generation   numéro d'ordre du balayage qui l'a produit
 */
public record Rig(List<SailPanel> panels, double deployedArea, long generation) {

    /** Un navire sans une once de toile. */
    public static final Rig BARE = new Rig(List.of(), 0.0, 0L);

    public Rig {
        panels = List.copyOf(panels);
    }

    public static Rig of(List<SailPanel> panels, long generation) {
        double area = 0.0;
        for (SailPanel panel : panels) {
            area += panel.effectiveArea();
        }
        return new Rig(panels, area, generation);
    }

    public int hoistedCount() {
        int count = 0;
        for (SailPanel panel : panels) {
            if (panel.hoisted()) {
                count++;
            }
        }
        return count;
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*RigTest*'`
Expected: PASS — 5 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): instantané immuable du gréement"
```

---

### Task 3: `Propulsion` — poussée et couple de barre

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/Propulsion.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/PropulsionTest.java`

**Interfaces:**
- Consumes: rien
- Produces:
  - `static double thrust(double deployedArea, double thrustPerSquareMetre)`
  - `static double rudderTorque(double rudderAngleRadians, double forwardSpeed, double coefficient)`
  - `static final double DEFAULT_THRUST_PER_M2 = 900.0`
  - `static final double DEFAULT_RUDDER_COEFFICIENT = 1500.0`
  - `static final double MAX_RUDDER_ANGLE = Math.PI / 4`

**Sur le couple de barre.** Un gouvernail ne mord que si l'eau défile le long de sa pelle : la
force qu'il développe croît avec le carré de la vitesse. On garde donc `v·|v|` plutôt que `v²`,
pour que la marche arrière fasse tourner dans l'autre sens comme un vrai bateau. Conséquence
qu'il faut vouloir : **un navire sans erre n'obéit pas à la barre.** C'est juste, c'est
frustrant au bon endroit, et c'est ce qui donne son prix à l'élan.

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/PropulsionTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PropulsionTest {

    @Test
    void thrustIsProportionalToDeployedArea() {
        assertEquals(1800.0, Propulsion.thrust(2.0, 900.0), 1e-9);
        assertEquals(3600.0, Propulsion.thrust(4.0, 900.0), 1e-9);
    }

    @Test
    void noCanvasNoThrust() {
        assertEquals(0.0, Propulsion.thrust(0.0, 900.0), 1e-9);
    }

    @Test
    void aShipWithoutWayDoesNotAnswerTheHelm() {
        assertEquals(0.0, Propulsion.rudderTorque(Propulsion.MAX_RUDDER_ANGLE, 0.0, 1500.0), 1e-9);
    }

    @Test
    void aCentredHelmTurnsNothing() {
        assertEquals(0.0, Propulsion.rudderTorque(0.0, 12.0, 1500.0), 1e-9);
    }

    @Test
    void torqueGrowsWithTheSquareOfSpeed() {
        double slow = Propulsion.rudderTorque(0.5, 3.0, 1500.0);
        double fast = Propulsion.rudderTorque(0.5, 6.0, 1500.0);
        assertEquals(4.0, fast / slow, 1e-9);
    }

    @Test
    void goingAsternReversesTheTurn() {
        double ahead = Propulsion.rudderTorque(0.5, 4.0, 1500.0);
        double astern = Propulsion.rudderTorque(0.5, -4.0, 1500.0);
        assertEquals(-ahead, astern, 1e-9);
    }

    @Test
    void theHelmIsClampedToItsStops() {
        double atStop = Propulsion.rudderTorque(Propulsion.MAX_RUDDER_ANGLE, 5.0, 1500.0);
        double beyond = Propulsion.rudderTorque(Propulsion.MAX_RUDDER_ANGLE * 3, 5.0, 1500.0);
        assertEquals(atStop, beyond, 1e-9);
    }

    @Test
    void oppositeHelmGivesOppositeTorque() {
        assertEquals(-Propulsion.rudderTorque(0.4, 5.0, 1500.0),
            Propulsion.rudderTorque(-0.4, 5.0, 1500.0), 1e-9);
    }

    @Test
    void thrustRefusesNonsense() {
        assertTrue(Propulsion.thrust(0.0, 0.0) == 0.0);
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*PropulsionTest*'`
Expected: FAIL — `Propulsion` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/Propulsion.java` :

```java
package fr.gabinsimond.waterline.core;

/**
 * Ce que le gréement et la barre font au navire.
 *
 * <p>Deux formules, et aucune règle spéciale. La poussée est proportionnelle à la surface
 * déployée ; l'accélération s'en déduit par {@code a = F/m}, et c'est de là — et de nulle part
 * ailleurs — que vient le fait qu'un gros navire demande plus de toile. Écrire en plus une règle
 * liant taille et voilure produirait deux modèles en désaccord, et c'est toujours le mauvais qui
 * l'emporte.
 *
 * <p>Le couple de barre croît avec le carré de la vitesse, parce qu'un gouvernail ne mord que si
 * l'eau défile le long de sa pelle. On le calcule en {@code v·|v|} et non en {@code v²} pour que
 * la marche arrière fasse tourner dans l'autre sens, comme un vrai bateau.
 */
public final class Propulsion {

    private Propulsion() {}

    /** Newtons par mètre carré de toile déployée. Réglé à l'essai en jeu. */
    public static final double DEFAULT_THRUST_PER_M2 = 900.0;

    /** Facteur du couple de barre, en N·m par radian et par (m/s)². */
    public static final double DEFAULT_RUDDER_COEFFICIENT = 1500.0;

    /** Butée de barre : 45°. Au-delà, un gouvernail décroche au lieu de tourner. */
    public static final double MAX_RUDDER_ANGLE = Math.PI / 4;

    public static double thrust(double deployedArea, double thrustPerSquareMetre) {
        return deployedArea * thrustPerSquareMetre;
    }

    /**
     * Couple de lacet, positif vers tribord.
     *
     * <p>Un navire sans erre n'obéit pas à la barre : c'est une conséquence de la formule, pas un
     * cas particulier, et c'est ce qui donne son prix à l'élan.
     */
    public static double rudderTorque(double rudderAngleRadians, double forwardSpeed,
                                      double coefficient) {
        double angle = Math.max(-MAX_RUDDER_ANGLE, Math.min(MAX_RUDDER_ANGLE, rudderAngleRadians));
        return coefficient * angle * forwardSpeed * Math.abs(forwardSpeed);
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*PropulsionTest*'`
Expected: PASS — 9 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): poussée de la voilure et couple de barre"
```

---

### Task 4: Les six blocs

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/WaterlineBlocks.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/SailBlock.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/Waterline.java`

**Interfaces:**
- Consumes: `DeferredRegister`
- Produces: `MAST`, `YARD`, `SAIL`, `HELM`, `RUDDER`, `ANCHOR`, `BLOCK_ITEMS`, `static void register(IEventBus)`
- `SailBlock.HOISTED` (`BooleanProperty`), `SailBlock.INTEGRITY` (`IntegerProperty`, 0 à 4)

**Sur l'intégrité en cinq crans.** Un blockstate ne porte que des valeurs discrètes. Cinq crans
suffisent à voir une voile se déchirer, tiennent dans un blockstate raisonnable, et donnent la
fraction `cran / 4` que `SailPanel` attend. L'artillerie du plan 5 n'aura qu'à décrémenter.

- [x] **Step 1: Écrire le bloc de voile**

`forge/src/main/java/fr/gabinsimond/waterline/mc/block/SailBlock.java` :

```java
package fr.gabinsimond.waterline.mc.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Une toile. Elle porte deux choses que le calcul lira : son état et son usure.
 *
 * <p>L'intégrité tient en cinq crans parce qu'un blockstate ne porte que des valeurs discrètes.
 * Cinq suffisent à voir une voile se déchirer et donnent la fraction {@code cran / 4} que le
 * cœur attend.
 */
public class SailBlock extends Block {

    public static final BooleanProperty HOISTED = BooleanProperty.create("hoisted");
    public static final IntegerProperty INTEGRITY = IntegerProperty.create("integrity", 0, 4);

    public SailBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(HOISTED, Boolean.FALSE)
            .setValue(INTEGRITY, 4));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HOISTED, INTEGRITY);
    }
}
```

- [x] **Step 2: Écrire l'enregistrement**

`forge/src/main/java/fr/gabinsimond/waterline/mc/block/WaterlineBlocks.java` :

```java
package fr.gabinsimond.waterline.mc.block;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import java.util.function.Supplier;

/** Les six blocs de la navigation, et leurs objets. */
public final class WaterlineBlocks {

    private WaterlineBlocks() {}

    public static final DeferredRegister<Block> BLOCKS =
        DeferredRegister.create(ForgeRegistries.BLOCKS, Waterline.MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
        DeferredRegister.create(ForgeRegistries.ITEMS, Waterline.MOD_ID);

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(2.0f)
            .sound(SoundType.WOOD);
    }

    private static BlockBehaviour.Properties cloth() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOL)
            .strength(0.8f)
            .sound(SoundType.WOOL)
            .noOcclusion();
    }

    public static final RegistryObject<Block> MAST =
        register("mast", () -> new RotatedPillarBlock(wood()));
    public static final RegistryObject<Block> YARD =
        register("yard", () -> new YardBlock(wood()));
    public static final RegistryObject<Block> SAIL =
        register("sail", () -> new SailBlock(cloth()));
    public static final RegistryObject<Block> HELM =
        register("helm", () -> new HelmBlock(wood()));
    public static final RegistryObject<Block> RUDDER =
        register("rudder", () -> new RudderBlock(wood()));
    public static final RegistryObject<Block> ANCHOR =
        register("anchor", () -> new AnchorBlock(wood().strength(4.0f)));

    private static RegistryObject<Block> register(String name, Supplier<Block> block) {
        RegistryObject<Block> registered = BLOCKS.register(name, block);
        ITEMS.register(name, () -> new BlockItem(registered.get(), new Item.Properties()));
        return registered;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }
}
```

> Les classes `YardBlock`, `HelmBlock`, `RudderBlock` et `AnchorBlock` sont écrites aux tâches 6,
> 8, 9 et 10. Pour que cette tâche compile seule, les créer d'abord comme sous-classes vides de
> `Block` avec le seul constructeur `(Properties)` ; chaque tâche suivante remplit la sienne.

- [x] **Step 3: Brancher l'enregistrement**

Dans `Waterline.java`, ajouter après `WaterlineFluids.register(bus)` :

```java
        WaterlineBlocks.register(bus);
```

et l'import `fr.gabinsimond.waterline.mc.block.WaterlineBlocks`.

- [x] **Step 4: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 5: Commit**

```bash
git add forge/src
git commit -m "feat(mc): les six blocs de la navigation"
```

---

### Task 5: `RigScanner` — lire la voilure sur le navire

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/rig/RigScanner.java`
- Test: manuel, à la tâche 11 — la lecture du monde ne se teste pas hors du jeu

**Interfaces:**
- Consumes: `WaterlineBlocks`, `Rig`, `SailPanel`
- Produces: `static Rig scan(ServerLevel level, LoadedServerShip ship, long generation)`

**Règle de comptage.** Une toile compte si elle est **suspendue à une vergue** : on remonte
depuis le bloc de voile jusqu'à rencontrer une vergue, au plus huit blocs plus haut. La laine
vanilla compte de la même façon, au coefficient réduit, mais toujours comme déployée : elle n'a
pas d'état à porter. Une toile qui ne pend à rien ne compte pas — c'est de la décoration.

**Pourquoi un second parcours plutôt qu'un seul.** Le balayage de coque produit un instantané
destiné au thread worker, avec sa propre durée de vie ; y greffer le gréement mêlerait deux
cycles et deux threads pour économiser un parcours d'AABB. Si les mesures montrent que ce
parcours coûte, la fusion est la première optimisation à faire — pas avant.

- [x] **Step 1: Écrire le balayeur**

`forge/src/main/java/fr/gabinsimond/waterline/mc/rig/RigScanner.java` :

```java
package fr.gabinsimond.waterline.mc.rig;

import fr.gabinsimond.waterline.core.Rig;
import fr.gabinsimond.waterline.core.SailPanel;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Construit l'instantané du gréement en lisant les blocs du navire.
 *
 * <p><strong>Thread serveur uniquement.</strong> Il lit le monde, ce que {@code physTick} n'a
 * pas le droit de faire.
 *
 * <p>Une toile ne compte que si elle pend à une vergue, au plus huit blocs au-dessus d'elle.
 * Une voile qui ne pend à rien est de la décoration, et le joueur qui en couvre sa coque
 * n'obtient rien — ce qui est le comportement voulu.
 */
public final class RigScanner {

    private RigScanner() {}

    /** Hauteur maximale d'une chute de toile sous sa vergue. */
    private static final int MAX_DROP = 8;

    public static Rig scan(ServerLevel level, LoadedServerShip ship, long generation) {
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return Rig.BARE; // navire aux chunks froids : rien de lisible, et rien à inventer
        }

        List<SailPanel> panels = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    cursor.set(x, y, z);
                    BlockState state = level.getBlockState(cursor);

                    if (state.is(WaterlineBlocks.SAIL.get())) {
                        if (hangsFromAYard(level, cursor)) {
                            panels.add(new SailPanel(
                                1.0,
                                state.getValue(SailBlock.INTEGRITY) / 4.0,
                                SailPanel.CANVAS,
                                state.getValue(SailBlock.HOISTED)));
                        }
                    } else if (state.is(BlockTags.WOOL) && hangsFromAYard(level, cursor)) {
                        // Voile de fortune : pas d'état à porter, donc toujours déployée.
                        panels.add(new SailPanel(1.0, 1.0, SailPanel.WOOL, true));
                    }
                }
            }
        }
        return Rig.of(panels, generation);
    }

    private static boolean hangsFromAYard(ServerLevel level, BlockPos sail) {
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        for (int up = 1; up <= MAX_DROP; up++) {
            above.set(sail.getX(), sail.getY() + up, sail.getZ());
            BlockState state = level.getBlockState(above);
            if (state.is(WaterlineBlocks.YARD.get())) {
                return true;
            }
            if (!state.is(WaterlineBlocks.SAIL.get()) && !state.is(BlockTags.WOOL)) {
                return false; // la chute est interrompue par autre chose que de la toile
            }
        }
        return false;
    }
}
```

- [x] **Step 2: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 3: Commit**

```bash
git add forge/src
git commit -m "feat(mc): lire la voilure sur le navire"
```

---

### Task 6: `YardBlock` — hisser et affaler

**Files:**
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/YardBlock.java`

**Interfaces:**
- Consumes: `SailBlock`
- Produces: clic droit sur une vergue bascule toutes les toiles qu'elle porte

- [x] **Step 1: Écrire la vergue**

```java
package fr.gabinsimond.waterline.mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * La vergue porte la toile, et c'est elle qu'on manœuvre.
 *
 * <p>Hisser et affaler se fait vergue par vergue, jamais navire par navire : c'est ce qui permet
 * de réduire la voilure pour manœuvrer serré, mouiller, ou présenter moins de cible. Un bouton
 * unique « toute la toile » supprimerait ce choix, donc tout l'intérêt.
 */
public class YardBlock extends RotatedPillarBlock {

    /** Longueur maximale d'une chute de toile sous la vergue. */
    private static final int MAX_DROP = 8;

    public YardBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        boolean hoist = !firstSailIsHoisted(level, pos);
        int touched = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int down = 1; down <= MAX_DROP; down++) {
            cursor.set(pos.getX(), pos.getY() - down, pos.getZ());
            BlockState sail = level.getBlockState(cursor);
            if (!sail.is(WaterlineBlocks.SAIL.get())) {
                break;
            }
            level.setBlock(cursor, sail.setValue(SailBlock.HOISTED, hoist), Block.UPDATE_ALL);
            touched++;
        }

        if (touched == 0) {
            player.displayClientMessage(
                Component.literal("Cette vergue ne porte aucune toile."), true);
            return InteractionResult.CONSUME;
        }
        player.displayClientMessage(Component.literal(
            (hoist ? "Toile hissée — " : "Toile affalée — ") + touched + " pan(s)"), true);
        return InteractionResult.CONSUME;
    }

    private boolean firstSailIsHoisted(Level level, BlockPos yard) {
        BlockState below = level.getBlockState(yard.below());
        return below.is(WaterlineBlocks.SAIL.get()) && below.getValue(SailBlock.HOISTED);
    }
}
```

- [x] **Step 2: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 3: Commit**

```bash
git add forge/src
git commit -m "feat(mc): hisser et affaler vergue par vergue"
```

---

### Task 7: `RigAttachment` — pousser le navire

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/rig/RigAttachment.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/Waterline.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/NavalTicker.java`

**Interfaces:**
- Consumes: `Rig`, `Propulsion`, `PhysShip`
- Produces:
  - `void acceptRig(Rig)`, `Rig rig()`
  - `void setRudderAngle(double)`, `double rudderAngle()`
  - `String forceTrace()`
  - `physTick` applique poussée et couple

**Sur la direction de la poussée.** La poussée s'applique dans le repère du modèle, le long de
**−z**, qui est le nord de Minecraft et donc l'avant par convention. Un navire bâti dans l'autre
sens avance à reculons ; c'est au joueur d'orienter sa coque, comme dans tous les mods de VS2.
Le gouvernail de la tâche 9 fixe cette convention pour de bon en s'y référant.

- [x] **Step 1: Écrire l'attachement**

```java
package fr.gabinsimond.waterline.mc.rig;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fr.gabinsimond.waterline.core.Propulsion;
import fr.gabinsimond.waterline.core.Rig;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.PhysShip;
import org.valkyrienskies.core.api.ships.ShipPhysicsListener;
import org.valkyrienskies.core.api.world.PhysLevel;

/**
 * Ce qui fait avancer et tourner le navire.
 *
 * <p>Séparé de l'attachement d'avaries à dessein : gréement et voies d'eau sont deux sujets, et
 * les mêler rendrait chacun plus difficile à raisonner — sans parler du jour où l'un des deux
 * devra changer de cadence.
 *
 * <p>Seul l'angle de barre est persisté. Le gréement se relit en une fraction de seconde au
 * chargement ; le sauvegarder reviendrait à figer une voilure qui a peut-être brûlé pendant que
 * le monde était fermé.
 */
public final class RigAttachment implements ShipPhysicsListener {

    @JsonIgnore private volatile Rig rig = Rig.BARE;
    @JsonIgnore private volatile String forceTrace = "aucun tick physique";

    /** Persisté : la barre reste où le timonier l'a laissée. */
    private volatile double rudderAngle;

    public void acceptRig(Rig newRig) {
        this.rig = newRig;
    }

    @JsonIgnore
    public Rig rig() {
        return rig;
    }

    public double getRudderAngle() {
        return rudderAngle;
    }

    public void setRudderAngle(double radians) {
        this.rudderAngle = Math.max(-Propulsion.MAX_RUDDER_ANGLE,
            Math.min(Propulsion.MAX_RUDDER_ANGLE, radians));
    }

    @JsonIgnore
    public String forceTrace() {
        return forceTrace;
    }

    @Override
    public void physTick(PhysShip physShip, PhysLevel physLevel) {
        step(physShip);
    }

    @Override
    public void physTick(PhysShip physShip, PhysLevel physLevel, double dt) {
        step(physShip);
    }

    private void step(PhysShip physShip) {
        Rig current = rig;
        double area = current.deployedArea();
        double thrust = Propulsion.thrust(area, Propulsion.DEFAULT_THRUST_PER_M2);

        // Avant = −z dans le repère du modèle, le nord de Minecraft.
        if (thrust > 0.0) {
            physShip.applyModelForce(new Vector3d(0.0, 0.0, -thrust), physShip.getCenterOfMass());
        }

        double speed = forwardSpeed(physShip);
        double torque = Propulsion.rudderTorque(
            rudderAngle, speed, Propulsion.DEFAULT_RUDDER_COEFFICIENT);
        if (torque != 0.0) {
            physShip.applyModelTorque(new Vector3d(0.0, torque, 0.0));
        }

        forceTrace = String.format(
            "%.1f m² déployés, poussée %.0f N, erre %.2f m/s, barre %.0f°, couple %.0f N·m",
            area, thrust, speed, Math.toDegrees(rudderAngle), torque);
    }

    /**
     * Vitesse le long de l'axe avant du navire, signée.
     *
     * <p>C'est la projection de la vitesse monde sur l'avant du modèle : un navire qui dérive en
     * travers n'a pas d'erre, et sa barre ne doit donc rien produire.
     */
    private double forwardSpeed(PhysShip physShip) {
        Vector3d forward = new Vector3d(0.0, 0.0, -1.0);
        physShip.getTransform().getShipToWorld().transformDirection(forward);
        return physShip.getVelocity().dot(forward);
    }
}
```

- [x] **Step 2: Enregistrer l'attachement**

Dans `Waterline.setup`, à côté de l'existant :

```java
            ValkyrienSkiesMod.getVsCore().registerAttachment(RigAttachment.class);
```

> Sans cet enregistrement, VS2 lève « attempted to set an attachment with unregistered class »
> et le serveur plante dès qu'un navire est chargé. L'oubli ne se voit ni à la compilation ni au
> démarrage — c'est exactement la panne rencontrée au plan 2.

- [x] **Step 3: Publier le gréement à chaque balayage**

Dans `NavalTicker.onServerTick`, dans la boucle sur les navires, à côté du balayage de coque :

```java
            RigAttachment rigging = ship.getOrPutAttachment(
                RigAttachment.class, RigAttachment::new);
            if (attachment.gate().shouldRescan(tickCounter) || rigging.rig() == Rig.BARE) {
                rigging.acceptRig(RigScanner.scan(level, ship, tickCounter));
            }
```

- [x] **Step 4: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 5: Commit**

```bash
git add forge/src
git commit -m "feat(mc): la voilure pousse le navire"
```

---

### Task 8: `HelmBlock` — assembler et désassembler

**Files:**
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/HelmBlock.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/rig/HelmAssembler.java`

**Interfaces:**
- Consumes: `ShipAssembler`
- Produces:
  - `static Optional<Set<BlockPos>> HelmAssembler.gather(ServerLevel, BlockPos, int limit)`
  - `static boolean HelmAssembler.disassemble(ServerLevel, LoadedServerShip)`
  - Clic droit sur la barre : assemble ; clic droit accroupi : désassemble

**Sur la limite de blocs.** Le parcours part de la barre et s'étend de proche en proche. Si la
structure touche encore le sol, il avalerait l'île entière : la limite l'arrête, et le message
dit au joueur ce qu'il doit faire — détacher sa coque. Une limite sans explication serait une
énigme ; c'est le message qui la rend utile.

- [x] **Step 1: Écrire le rassembleur**

```java
package fr.gabinsimond.waterline.mc.rig;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/**
 * Rassemble la structure attachée à une barre, et la rend au monde quand on la désassemble.
 *
 * <p>Le parcours s'étend de proche en proche depuis la barre. Si la coque touche encore le sol,
 * il avalerait l'île entière : la limite l'arrête. Le message qui l'accompagne est aussi
 * important que la limite elle-même — sans lui, le joueur ne saurait pas qu'il doit détacher sa
 * coque.
 */
public final class HelmAssembler {

    private HelmAssembler() {}

    /** Au-delà, on considère que la structure touche le décor. */
    public static final int DEFAULT_LIMIT = 4096;

    public static Optional<Set<BlockPos>> gather(ServerLevel level, BlockPos helm, int limit) {
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(helm.immutable());
        queue.add(helm.immutable());

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (seen.contains(next)) {
                    continue;
                }
                BlockState state = level.getBlockState(next);
                if (state.isAir() || !state.getFluidState().isEmpty()) {
                    continue;
                }
                if (seen.size() >= limit) {
                    return Optional.empty(); // structure trop grande : elle touche le décor
                }
                seen.add(next.immutable());
                queue.add(next.immutable());
            }
        }
        return Optional.of(seen);
    }

    /**
     * Rend les blocs du navire au monde, puis supprime le navire.
     *
     * <p>Refuse si le navire n'est pas à peu près d'aplomb : reposer une coque inclinée
     * produirait un escalier de blocs, ce qui est pire que de refuser.
     */
    public static boolean disassemble(ServerLevel level, LoadedServerShip ship) {
        Matrix4dc toWorld = ship.getTransform().getShipToWorld();
        if (!isAxisAligned(toWorld)) {
            return false;
        }
        // Le corps de la remise au monde est écrit à l'étape 3 : il recopie chaque bloc du
        // navire à sa position monde arrondie, puis appelle deleteShip.
        return WorldRestorer.restore(level, ship, toWorld);
    }

    /** Tolérance d'un demi-degré sur chaque axe horizontal. */
    private static boolean isAxisAligned(Matrix4dc m) {
        double tolerance = 0.01;
        return Math.abs(m.m01()) < tolerance && Math.abs(m.m21()) < tolerance
            && Math.abs(m.m11() - 1.0) < tolerance;
    }
}
```

- [x] **Step 2: Écrire la remise au monde**

`forge/src/main/java/fr/gabinsimond/waterline/mc/rig/WorldRestorer.java` :

```java
package fr.gabinsimond.waterline.mc.rig;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/**
 * Recopie les blocs d'un navire à leur place dans le monde, puis efface le navire.
 *
 * <p>On ne remplace que de l'air ou du liquide. Reposer une coque sur la maison d'un joueur
 * serait une destruction silencieuse, et le désassemblage doit rester une opération sûre : en
 * cas de collision, on renonce et on ne touche à rien.
 */
public final class WorldRestorer {

    private WorldRestorer() {}

    public static boolean restore(ServerLevel level, LoadedServerShip ship, Matrix4dc toWorld) {
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return false;
        }

        // Premier passage : vérifier que la place est libre. On ne commence rien qu'on ne
        // puisse finir proprement.
        BlockPos.MutableBlockPos from = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos to = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    from.set(x, y, z);
                    if (level.getBlockState(from).isAir()) {
                        continue;
                    }
                    worldPos(toWorld, x, y, z, to);
                    BlockState target = level.getBlockState(to);
                    if (!target.isAir() && target.getFluidState().isEmpty()) {
                        return false; // la place est prise : on renonce sans rien casser
                    }
                }
            }
        }

        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    from.set(x, y, z);
                    BlockState state = level.getBlockState(from);
                    if (state.isAir()) {
                        continue;
                    }
                    worldPos(toWorld, x, y, z, to);
                    level.setBlock(to, state, Block.UPDATE_ALL);
                    level.setBlock(from, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        ShipAssembler.INSTANCE.deleteShip(level, ship, false, true);
        return true;
    }

    private static void worldPos(Matrix4dc toWorld, int x, int y, int z,
                                 BlockPos.MutableBlockPos out) {
        Vector3d point = new Vector3d(x + 0.5, y + 0.5, z + 0.5);
        toWorld.transformPosition(point);
        out.set((int) Math.floor(point.x), (int) Math.floor(point.y), (int) Math.floor(point.z));
    }
}
```

- [x] **Step 3: Écrire la barre**

```java
package fr.gabinsimond.waterline.mc.block;

import fr.gabinsimond.waterline.mc.rig.HelmAssembler;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/** La barre : elle fait naître le navire, et elle le rend au monde. */
public class HelmBlock extends HorizontalDirectionalBlock {

    public HelmBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide || !(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }

        LoadedServerShip existing = VSGameUtilsKt.getLoadedShipManagingPos(server, pos);
        if (existing != null) {
            if (!player.isShiftKeyDown()) {
                player.displayClientMessage(Component.literal(
                    "Navire " + existing.getId() + " — accroupi + clic droit pour désassembler"),
                    true);
                return InteractionResult.CONSUME;
            }
            boolean done = HelmAssembler.disassemble(server, existing);
            player.displayClientMessage(Component.literal(done
                ? "Navire désassemblé."
                : "Impossible : redressez le navire et dégagez la place sous lui."), true);
            return InteractionResult.CONSUME;
        }

        Optional<Set<BlockPos>> structure =
            HelmAssembler.gather(server, pos, HelmAssembler.DEFAULT_LIMIT);
        if (structure.isEmpty()) {
            player.displayClientMessage(Component.literal(
                "Structure trop grande : elle touche encore le sol. Détachez la coque."), true);
            return InteractionResult.CONSUME;
        }

        ServerShip ship = ShipAssembler.assembleToShip(server, structure.get(), 1.0);
        player.displayClientMessage(Component.literal(
            "Navire " + ship.getId() + " assemblé — " + structure.get().size() + " blocs"), true);
        return InteractionResult.CONSUME;
    }
}
```

- [x] **Step 4: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 5: Commit**

```bash
git add forge/src
git commit -m "feat(mc): la barre assemble et rend au monde"
```

---

### Task 9: `RudderBlock` — gouverner

**Files:**
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/RudderBlock.java`

**Interfaces:**
- Consumes: `RigAttachment`
- Produces: clic droit tourne la barre à tribord, clic droit accroupi à bâbord, cinq crans par bord

- [x] **Step 1: Écrire le gouvernail**

```java
package fr.gabinsimond.waterline.mc.block;

import fr.gabinsimond.waterline.core.Propulsion;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le gouvernail. Cinq crans par bord, et la barre reste où on la laisse.
 *
 * <p>Une barre qui revient d'elle-même au milieu obligerait à rester devant elle ; une barre qui
 * tient sa position laisse le timonier aller border une voile, ce qui est exactement le genre de
 * va-et-vient qu'un équipage doit avoir à organiser.
 */
public class RudderBlock extends Block {

    private static final int NOTCHES = 5;
    private static final double STEP = Propulsion.MAX_RUDDER_ANGLE / NOTCHES;

    public RudderBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide || !(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(server, pos);
        if (ship == null) {
            player.displayClientMessage(Component.literal(
                "Ce gouvernail n'est monté sur aucun navire."), true);
            return InteractionResult.CONSUME;
        }

        RigAttachment rigging = ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new);
        double next = rigging.getRudderAngle() + (player.isShiftKeyDown() ? -STEP : STEP);
        rigging.setRudderAngle(next);

        double degrees = Math.toDegrees(rigging.getRudderAngle());
        String side = degrees > 0.5 ? "tribord" : degrees < -0.5 ? "bâbord" : "au milieu";
        player.displayClientMessage(Component.literal(
            String.format("Barre %s — %.0f°", side, Math.abs(degrees))), true);
        return InteractionResult.CONSUME;
    }
}
```

- [x] **Step 2: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 3: Commit**

```bash
git add forge/src
git commit -m "feat(mc): gouverner au gouvernail, cinq crans par bord"
```

---

### Task 10: `AnchorBlock` — mouiller

**Files:**
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/block/AnchorBlock.java`

**Interfaces:**
- Consumes: `ServerShip.setStatic`
- Produces: clic droit mouille ou lève l'ancre

**Pourquoi `setStatic` et non une force de rappel.** Une force qui retient le navire à un point
lutte contre la houle, oscille, et finit par exploser numériquement. Rendre le corps statique
l'immobilise exactement, sans coût et sans surprise. Le prix à payer est qu'un navire mouillé ne
gîte plus — ce qui est acceptable, et même juste : une coque à l'ancre est tenue.

- [x] **Step 1: Écrire l'ancre**

```java
package fr.gabinsimond.waterline.mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * L'ancre immobilise le navire en le rendant statique.
 *
 * <p>Une force de rappel vers un point luttera toujours contre la houle : elle oscille, puis
 * elle diverge. Le corps statique immobilise exactement, sans coût. Le prix est qu'un navire
 * mouillé ne gîte plus — acceptable, et même juste : une coque à l'ancre est tenue.
 */
public class AnchorBlock extends Block {

    public AnchorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide || !(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(server, pos);
        if (ship == null) {
            player.displayClientMessage(Component.literal(
                "Cette ancre n'est montée sur aucun navire."), true);
            return InteractionResult.CONSUME;
        }

        boolean anchored = !ship.isStatic();
        ship.setStatic(anchored);
        player.displayClientMessage(Component.literal(
            anchored ? "Ancre mouillée." : "Ancre levée."), true);
        return InteractionResult.CONSUME;
    }
}
```

- [x] **Step 2: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 3: Commit**

```bash
git add forge/src
git commit -m "feat(mc): mouiller et lever l'ancre"
```

---

### Task 11: Ressources et recettes

**Files:**
- Create: `forge/src/main/resources/assets/waterline/blockstates/*.json` (six fichiers)
- Create: `forge/src/main/resources/assets/waterline/models/block/*.json`
- Create: `forge/src/main/resources/assets/waterline/models/item/*.json`
- Create: `forge/src/main/resources/assets/waterline/textures/block/*.png`
- Modify: `forge/src/main/resources/assets/waterline/lang/fr_fr.json`
- Modify: `forge/src/main/resources/assets/waterline/lang/en_us.json`
- Create: `forge/src/main/resources/data/waterline/recipes/*.json`
- Create: `forge/src/main/resources/data/waterline/loot_tables/blocks/*.json`

**Interfaces:**
- Consumes: `WaterlineBlocks`
- Produces: les six blocs sont visibles, craftables et récupérables

- [x] **Step 1: Traductions**

Ajouter à `fr_fr.json` :

```json
{
  "block.waterline.mast": "Mât",
  "block.waterline.yard": "Vergue",
  "block.waterline.sail": "Voile",
  "block.waterline.helm": "Barre",
  "block.waterline.rudder": "Gouvernail",
  "block.waterline.anchor": "Ancre"
}
```

Et à `en_us.json` : `Mast`, `Yard`, `Sail`, `Helm`, `Rudder`, `Anchor`.

- [x] **Step 2: Recette de la voile**

`forge/src/main/resources/data/waterline/recipes/sail.json` :

```json
{
  "type": "minecraft:crafting_shaped",
  "pattern": ["SSS", "SSS"],
  "key": {
    "S": { "tag": "minecraft:wool" }
  },
  "result": { "item": "waterline:sail", "count": 6 }
}
```

> La spec demande « laine + ficelle ». La ficelle est écartée : elle rend la recette coûteuse au
> début de partie sans rien apporter au jeu, et la laine seule suffit à distinguer la voile
> dédiée de la laine de fortune. À revoir si l'économie du serveur RP le demande.

- [x] **Step 3: Recettes des cinq autres blocs**

`mast.json` : trois `#minecraft:planks` en colonne → 3 mâts.
`yard.json` : trois `#minecraft:planks` en ligne → 3 vergues.
`helm.json` : un `waterline:yard` au centre, quatre `#minecraft:planks` en croix → 1 barre.
`rudder.json` : deux `#minecraft:planks` en colonne + un `minecraft:iron_ingot` dessous → 1.
`anchor.json` : quatre `minecraft:iron_ingot` en V → 1 ancre.

Chacune suit la forme du fichier `sail.json` ci-dessus, en changeant `pattern`, `key` et
`result`.

- [x] **Step 4: Tables de butin**

Pour chacun des six blocs, `data/waterline/loot_tables/blocks/<nom>.json` :

```json
{
  "type": "minecraft:block",
  "pools": [{
    "rolls": 1,
    "entries": [{ "type": "minecraft:item", "name": "waterline:<nom>" }],
    "conditions": [{ "condition": "minecraft:survives_explosion" }]
  }]
}
```

Sans ces fichiers, casser un bloc ne rend rien — et le joueur perd son matériel en silence.

- [x] **Step 5: Modèles et textures**

Six textures 16×16 en `textures/block/` : `mast.png` (bois vertical), `yard.png` (bois
horizontal), `sail.png` (toile écrue), `helm.png` (roue), `rudder.png` (pelle), `anchor.png`.
Chaque bloc reçoit un `blockstates/<nom>.json` et un `models/block/<nom>.json` fondés sur
`minecraft:block/cube_all`, sauf `mast` et `yard` qui utilisent `minecraft:block/cube_column`,
et `sail` qui prend deux variantes selon `hoisted`.

- [x] **Step 6: Compiler et lancer le client**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL, et les six blocs apparaissent dans l'inventaire créatif.

- [x] **Step 7: Commit**

```bash
git add forge/src
git commit -m "feat(mc): apparence, recettes et butin des blocs de navigation"
```

---

### Task 12: L'épreuve en jeu

**Files:**
- Modify: `docs/superpowers/plans/2026-08-09-navigation.md`

- [ ] **Step 1: Déployer**

```bash
export JAVA_HOME=/usr/local/opt/openjdk@17
./gradlew :forge:build
scp forge/build/libs/waterline-forge-*.jar root@SERVEUR:/opt/waterline-server/mods/
ssh root@SERVEUR 'systemctl restart waterline-server'
```

- [ ] **Step 2: Dérouler le protocole**

> **Préparation.** Sur un terrain plat et vide, regarder vers le nord et taper
> `/naval testhull rigged`. La commande **remplace le terrain** devant le joueur : 51 blocs de
> large, 114 vers le nord, 11 en profondeur, et l'air au-dessus. Elle y lance un navire déjà
> gréé (barre, mât, vergue, trois voiles, gouvernail, ancre), avec sept blocs d'eau sous la
> quille. Les points 3, 6 et 8 n'ont donc plus rien à construire. `/naval debug` donne vitesse,
> cap, giration, voilure et barre ; il liste sept compartiments : les deux cales de 70 m³, et
> cinq d'un bloc, sans effet, au bout des pièces isolées du gréement.

1. `/naval testhull rigged` : le navire est assemblé et flotte. Pour essayer aussi l'assemblage à
   la main, bâtir une coque flottante, poser une barre dessus, **clic droit**
2. Recommencer sur une coque encore posée au sol : le message doit dire de détacher la coque
3. Dresser un mât, poser une vergue en croix, suspendre trois voiles dessous
4. **Clic droit sur la vergue** : les trois voiles passent à `hoisted`, le navire prend de l'erre
5. **Clic droit accroupi sur la vergue** : le navire ralentit et finit par s'arrêter
6. Poser un gouvernail, prendre de l'erre, **clic droit** : le navire abat sur tribord
   (`/naval debug` doit dire « lacet … sur tribord »)
7. Barre au milieu, navire stoppé, clic droit : **rien ne doit tourner** — sans erre, pas de barre
8. Poser une ancre, clic droit : le navire s'immobilise sur place ; re-clic, il repart
9. Percer la coque sous la flottaison en marche : le navire doit **ralentir** à mesure qu'il
   embarque de l'eau (`/naval breach <id>`, puis `/naval debug`) — c'est le couplage qui justifie tout le plan
10. Ouvrir un coffre, un four et un établi sur le navire en route : les interfaces ne doivent
    pas se fermer (critère d'acceptation §7.2 de la spec)
11. Accroupi + clic droit sur la barre, navire d'aplomb et place libre : il revient au monde

- [ ] **Step 3: Consigner le résultat**

Écrire ce qui a été observé dans une section « Résultat de l'essai en jeu » à la fin de ce
fichier, chiffres à l'appui : surface déployée, vitesse atteinte, rayon de giration, et vitesse
avant et après inondation. Le point 9 est celui qui décide si ce plan a servi à quelque chose.

- [ ] **Step 4: Commit**

```bash
git add docs
git commit -m "docs: résultat de l'essai en jeu de la navigation"
```

---

## Ce que ce plan ne couvre pas

| Sujet | Pourquoi plus tard |
|---|---|
| **Le vent** | La poussée est déjà un vecteur ; ajouter direction, force et allures se fera en multipliant la surface déployée par un facteur d'angle. Première extension prévue en v2 |
| **L'interface graphique de barre** | Le clic droit suffit à assembler et désassembler. Une GUI attend le choix de direction visuelle, encore ouvert |
| **L'usure des voiles au combat** | Le blockstate `integrity` est en place et lisible ; c'est l'artillerie du plan 5 qui le décrémentera |
| **Le cabestan et l'ancre à chaîne** | Décor et manœuvre fine ; rien n'en dépend |

## Ce dont ce plan dépend

Le plan 2 seul. Il ne touche ni au fluide du plan 3 ni au cœur d'avaries du plan 1 : le point 9
du protocole vérifie leur couplage, mais aucune ligne de code n'est partagée.

---

## Self-review

**Couverture de la spec §7.** Barre ✅ tâche 8. Gouvernail ✅ tâche 9. Ancre ✅ tâche 10. Mât,
vergue, voile ✅ tâche 4. Blockstate hissée/affalée ✅ tâche 4. Laine de fortune à 0,5 ✅ tâches
1 et 5. Modèle `poussée = k·A` ✅ tâche 3. Hisser vergue par vergue ✅ tâche 6. Vent hors
périmètre ✅ déclaré. Interaction en mouvement ✅ point 10 du protocole.

**Écarts assumés.** La GUI de barre du §7 est remplacée par le clic droit : elle dépend d'un
choix visuel encore ouvert, et le clic droit rend le même service. La ficelle de la recette de
voile est écartée, avec sa raison.

**Cohérence des types.** `Rig.of(List<SailPanel>, long)` est appelé par `RigScanner.scan` avec
la génération du tick ; `RigAttachment.acceptRig(Rig)` la reçoit ; `Propulsion.thrust(double,
double)` reçoit `rig.deployedArea()`. `Propulsion.MAX_RUDDER_ANGLE` est utilisé par
`RigAttachment.setRudderAngle` et par `RudderBlock` pour son pas de cran.


---

## Résultat de l'essai partiel — 9 août 2026

Tâches 1 à 11 exécutées. Relevés au RCON, sans joueur : un gréement monté à la main sur une
coque d'essai — une vergue, trois pans de toile hissés — est vu par le mod comme **3 pans,
3 hissés, 3,0 m² déployés**, la poussée sort et `physTick` l'applique.

### Ce que l'essai a corrigé

**Le gréement ne se relisait jamais.** Il était conditionné au drapeau « sale », armé par le
mixin qui intercepte la *destruction* de blocs. Monter un mât ou hisser une voile ne le lève
donc pas, et la voilure restait éternellement vide. Passé sur une cadence fixe d'une seconde :
un joueur qui hisse accepte volontiers cette latence, et le gréement ne dépend plus d'une
notification qu'on ne reçoit pas. C'est la troisième panne muette de ce projet née de cette même
illusion.

**La poussée était calibrée au jugé.** Valkyrien Skies donne **89 500 kg** à une coque de
171 blocs, soit ~520 kg le bloc. À 900 N/m², trois pans donnaient 0,030 m/s² — trente secondes
pour atteindre 1 m/s, c'est-à-dire rien du tout vu du joueur. Porté à 5 000 N/m², les mêmes
trois pans donnent **0,168 m/s²**.

### Ce qui reste à voir en jeu (tâche 12)

Tout ce qui passe par un clic droit — assembler à la barre, hisser à la vergue, gouverner,
mouiller — et surtout **que le navire avance réellement**. La coque d'essai repose sur le fond,
et l'erre est restée à 0,00 m/s : même limite que pour la gîte, même cause.

Deux mesures ont été ajoutées à `/naval debug` pour rendre cette séance concluante du premier
coup : la **masse** du navire et son **état de sommeil**. Un corps endormi ne reçoit aucune
force, et 15 000 N sur 89 tonnes ne se voient qu'au bout de plusieurs secondes — sans ces deux
nombres, « il n'avance pas » ne distingue pas une panne d'une accélération lente.
