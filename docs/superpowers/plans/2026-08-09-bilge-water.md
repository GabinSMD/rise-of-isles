# Plan 3 — `bilge_water`, l'eau embarquée qu'on voit et dans laquelle on nage

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rendre l'inondation visible et physique — de vrais blocs d'eau dans la coque, qui restent horizontaux pendant que le navire penche, et dans lesquels on nage et on se noie.

**Architecture:** `naval-core` sait déjà quels voxels sont mouillés — `WaterSurface.solve` les rend triés du plus bas au plus haut. Ce plan n'ajoute donc aucune simulation : il **peint**. Un fluide maison `bilge_water`, taggé `#minecraft:water`, hérite gratuitement de la nage, de la noyade, du brouillard et de la poussée — mais ne s'écoule jamais, ce qui supprime tout tick de fluide et, surtout, empêche l'eau de couler vers le bas du repère navire au lieu du bas du monde.

**Tech Stack:** Java 17, Forge 1.20.1-47.4.2, Valkyrien Skies 2.4.11, JUnit 5. Rien de neuf.

## Global Constraints

- Reprend les contraintes des plans 1 et 2 : Gradle 8.1.1, `JAVA_HOME=/usr/local/opt/openjdk@17`
- Module `core` : **aucun import** Minecraft, Forge, VS2 ou JOML. Vérifié par `PurityTest`
- **Le peintre ne tourne que sur le thread serveur.** `physTick` ne touche jamais au monde
- **On ne remplit que des voxels d'air.** Coffres, échelles, machines et blocs du joueur sont épargnés
- **On ne retire que du `bilge_water`.** Effacer un bloc qu'on n'a pas posé est inacceptable
- `preventFluidEscapingShip` de VS2 doit rester à `true` — c'est le défaut
- Identifiants en anglais ; commentaires et commits en français

---

## Pourquoi ne pas simplement verser de l'eau vanilla

L'eau de Minecraft s'écoule vers le bas **du repère où elle vit**. Sur un navire VS2 gîté de
20°, elle resterait parallèle au pont au lieu d'être horizontale, et ne s'accumulerait pas du
côté qui s'enfonce. Or c'est précisément ce retour visuel qui donne son sens à toute
l'architecture des plans 1 et 2 : sans lui, la gîte se devine à l'inclinaison de l'horizon et
rien d'autre.

Un fluide statique peint depuis `naval-core` inverse le rapport : la simulation décide, le monde
affiche. L'eau reste horizontale parce qu'on la repeint à chaque demi-seconde là où le calcul
dit qu'elle est.

---

## File Structure

| Fichier | Responsabilité | Pur |
|---|---|---|
| `core/…/PaintPlan.java` | Différence entre l'eau voulue et l'eau posée | ✅ |
| `forge/…/mc/fluid/WaterlineFluids.java` | Enregistrement du fluide, du type et du bloc | — |
| `forge/…/mc/fluid/BilgeWaterFluid.java` | Le fluide qui ne s'écoule jamais | — |
| `forge/…/mc/ship/WaterPainter.java` | Applique la différence sur le thread serveur | — |
| `forge/…/mc/ship/NavalDamageAttachment.java` | *Modifié* : expose le plan d'eau | — |
| `forge/…/mc/NavalTicker.java` | *Modifié* : appelle le peintre après le tick | — |
| `forge/src/main/resources/data/minecraft/tags/fluid/water.json` | Fait de `bilge_water` de l'eau aux yeux de vanilla | — |
| `forge/src/main/resources/assets/waterline/…` | Textures et modèle du fluide | — |

---

### Task 1: `PaintPlan` — la différence à appliquer

Repeindre chaque demi-seconde les 27 voxels d'une cale, dont 25 n'ont pas changé, serait 27
poses de bloc là où il en faut 2. Cette classe calcule ce qui change, et rien d'autre.

**Files:**
- Create: `core/src/main/java/fr/gabinsimond/waterline/core/PaintPlan.java`
- Test: `core/src/test/java/fr/gabinsimond/waterline/core/PaintPlanTest.java`

**Interfaces:**
- Consumes: rien
- Produces:
  - `record PaintPlan(long[] toFill, long[] toClear)`
  - `static PaintPlan PaintPlan.between(long[] wanted, long[] painted)` — les deux tableaux sont des **coordonnées navire empaquetées**, pas des index de grille ; le résultat est trié, donc reproductible
  - `static long pack(int x, int y, int z)`, `static int unpackX(long)`, `unpackY`, `unpackZ`
  - `boolean isEmpty()`

**Pourquoi des coordonnées et non des index.** Un index de grille ne veut rien dire hors de sa
grille, et les bornes suivent l'AABB du navire : elles bougent dès qu'un bloc apparaît en
bordure. Mémoriser des index ferait désigner à la peinture précédente des cellules qui ne sont
plus les mêmes — l'eau se retrouverait effacée à un endroit et posée à un autre. C'est le piège
du §8.3 de la spec, déjà rencontré pour la réconciliation de l'eau.

- [x] **Step 1: Écrire les tests qui échouent**

`core/src/test/java/fr/gabinsimond/waterline/core/PaintPlanTest.java` :

```java
package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PaintPlanTest {

    private static long at(int x, int y, int z) {
        return PaintPlan.pack(x, y, z);
    }

    @Test
    void anEmptyHoldPaintsNothing() {
        PaintPlan plan = PaintPlan.between(new long[0], new long[0]);
        assertEquals(0, plan.toFill().length);
        assertEquals(0, plan.toClear().length);
        assertTrue(plan.isEmpty());
    }

    @Test
    void firstFloodFillsEverything() {
        PaintPlan plan = PaintPlan.between(new long[] {at(3, 1, 1), at(1, 1, 1)}, new long[0]);
        assertEquals(2, plan.toFill().length);
        assertEquals(0, plan.toClear().length);
        assertFalse(plan.isEmpty());
    }

    @Test
    void theResultIsSortedSoThePlanIsReproducible() {
        PaintPlan plan = PaintPlan.between(
            new long[] {at(3, 1, 1), at(1, 1, 1), at(2, 1, 1)}, new long[0]);
        long[] fill = plan.toFill();
        for (int i = 1; i < fill.length; i++) {
            assertTrue(fill[i - 1] < fill[i], "le plan doit être trié");
        }
    }

    @Test
    void anUnchangedHoldCostsNothing() {
        long[] cells = {at(1, 1, 1), at(2, 1, 1)};
        long[] shuffled = {at(2, 1, 1), at(1, 1, 1)};
        assertTrue(PaintPlan.between(cells, shuffled).isEmpty(),
            "l'ordre ne doit pas créer de travail");
    }

    @Test
    void risingWaterOnlyFillsTheNewVoxels() {
        PaintPlan plan = PaintPlan.between(
            new long[] {at(1, 1, 1), at(1, 2, 1)}, new long[] {at(1, 1, 1)});
        assertArrayEquals(new long[] {at(1, 2, 1)}, plan.toFill());
        assertEquals(0, plan.toClear().length);
    }

    @Test
    void drainingWaterOnlyClearsTheVoxelsThatEmptied() {
        PaintPlan plan = PaintPlan.between(
            new long[] {at(1, 1, 1)}, new long[] {at(1, 1, 1), at(1, 2, 1)});
        assertEquals(0, plan.toFill().length);
        assertArrayEquals(new long[] {at(1, 2, 1)}, plan.toClear());
    }

    @Test
    void aTiltingShipBothFillsAndClears() {
        // Le navire penche : l'eau quitte le côté haut et gagne le côté bas.
        PaintPlan plan = PaintPlan.between(
            new long[] {at(0, 1, 1), at(1, 1, 1)},
            new long[] {at(1, 1, 1), at(2, 1, 1)});
        assertArrayEquals(new long[] {at(0, 1, 1)}, plan.toFill());
        assertArrayEquals(new long[] {at(2, 1, 1)}, plan.toClear());
    }

    @Test
    void aVanishedCompartmentClearsAllItsWater() {
        PaintPlan plan = PaintPlan.between(new long[0], new long[] {at(5, 1, 1), at(4, 1, 1)});
        assertEquals(2, plan.toClear().length);
    }

    @Test
    void duplicatesDoNotCreatePhantomWork() {
        PaintPlan plan = PaintPlan.between(
            new long[] {at(1, 1, 1), at(1, 1, 1)}, new long[] {at(1, 1, 1)});
        assertTrue(plan.isEmpty());
    }

    @Test
    void packingRoundTripsIncludingNegativeCoordinates() {
        for (int[] c : new int[][] {{0, 0, 0}, {1, 2, 3}, {-40, -60, -80}, {100000, -5, 7}}) {
            long packed = PaintPlan.pack(c[0], c[1], c[2]);
            assertEquals(c[0], PaintPlan.unpackX(packed));
            assertEquals(c[1], PaintPlan.unpackY(packed));
            assertEquals(c[2], PaintPlan.unpackZ(packed));
        }
    }

    @Test
    void twoDifferentCellsNeverCollide() {
        assertTrue(PaintPlan.pack(1, 0, 0) != PaintPlan.pack(0, 1, 0));
        assertTrue(PaintPlan.pack(0, 0, 1) != PaintPlan.pack(0, 1, 0));
        assertTrue(PaintPlan.pack(-1, 0, 0) != PaintPlan.pack(0, 0, -1));
    }
}
```

- [x] **Step 2: Lancer les tests pour vérifier qu'ils échouent**

Run: `./gradlew :core:test --tests '*PaintPlanTest*'`
Expected: FAIL — `PaintPlan` n'existe pas

- [x] **Step 3: Écrire l'implémentation**

`core/src/main/java/fr/gabinsimond/waterline/core/PaintPlan.java` :

```java
package fr.gabinsimond.waterline.core;

import java.util.TreeSet;

/**
 * Ce qui change entre l'eau posée dans le monde et l'eau que le calcul réclame.
 *
 * <p>Une cale de 27 voxels dont le niveau monte d'un cran ne demande qu'une pose de bloc, pas
 * vingt-sept. Repeindre l'ensemble à chaque demi-seconde ferait clignoter le rendu, saturerait
 * la synchronisation client et rendrait le mod injouable en flotte — pour un résultat identique.
 *
 * <p>Les cellules sont désignées par des <strong>coordonnées navire empaquetées</strong>, jamais
 * par des index de grille. Un index ne veut rien dire hors de sa grille, et les bornes suivent
 * l'AABB du navire : elles bougent dès qu'un bloc apparaît en bordure. Mémoriser des index ferait
 * désigner à la peinture précédente des cellules qui ne sont plus les mêmes, et l'eau serait
 * effacée à un endroit pour être posée à un autre.
 *
 * <p>Le résultat est trié : un plan reproductible se teste, se journalise et n'introduit pas de
 * différence de comportement entre deux exécutions.
 *
 * @param toFill  cellules à remplir de {@code bilge_water}
 * @param toClear cellules à vider
 */
public record PaintPlan(long[] toFill, long[] toClear) {

    private static final long MASK = 0x1FFFFF;      // 21 bits
    private static final long OFFSET = 0x100000;    // décalage pour encoder les négatifs

    public static PaintPlan between(long[] wanted, long[] painted) {
        TreeSet<Long> want = toSet(wanted);
        TreeSet<Long> have = toSet(painted);

        TreeSet<Long> fill = new TreeSet<>(want);
        fill.removeAll(have);

        TreeSet<Long> clear = new TreeSet<>(have);
        clear.removeAll(want);

        return new PaintPlan(toArray(fill), toArray(clear));
    }

    public boolean isEmpty() {
        return toFill.length == 0 && toClear.length == 0;
    }

    /**
     * Empaquette une coordonnée navire en un seul {@code long}.
     *
     * <p>21 bits par axe couvrent −1 048 576 à +1 048 575, très au-delà de tout navire
     * imaginable. Le décalage permet d'encoder les coordonnées négatives, qui sont la règle et
     * non l'exception : la grille d'une coque déborde volontiers sous zéro.
     */
    public static long pack(int x, int y, int z) {
        return ((x + OFFSET) & MASK) << 42 | ((y + OFFSET) & MASK) << 21 | ((z + OFFSET) & MASK);
    }

    public static int unpackX(long packed) {
        return (int) ((packed >>> 42) & MASK) - (int) OFFSET;
    }

    public static int unpackY(long packed) {
        return (int) ((packed >>> 21) & MASK) - (int) OFFSET;
    }

    public static int unpackZ(long packed) {
        return (int) (packed & MASK) - (int) OFFSET;
    }

    private static TreeSet<Long> toSet(long[] values) {
        TreeSet<Long> set = new TreeSet<>();
        for (long value : values) {
            set.add(value);
        }
        return set;
    }

    private static long[] toArray(TreeSet<Long> set) {
        return set.stream().mapToLong(Long::longValue).toArray();
    }
}
```

- [x] **Step 4: Lancer les tests**

Run: `./gradlew :core:test --tests '*PaintPlanTest*'`
Expected: PASS — 11 tests

- [x] **Step 5: Commit**

```bash
git add core/src
git commit -m "feat(core): différence entre l'eau posée et l'eau voulue"
```

---

### Task 2: `bilge_water` — le fluide qui ne coule pas

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/fluid/BilgeWaterFluid.java`
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/fluid/WaterlineFluids.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/Waterline.java`

**Interfaces:**
- Consumes: Forge `DeferredRegister`
- Produces:
  - `WaterlineFluids.FLUID_TYPE`, `WaterlineFluids.SOURCE`, `WaterlineFluids.FLOWING`, `WaterlineFluids.BLOCK`
  - `static void WaterlineFluids.register(IEventBus bus)`

- [x] **Step 1: Écrire le fluide**

`forge/src/main/java/fr/gabinsimond/waterline/mc/fluid/BilgeWaterFluid.java` :

```java
package fr.gabinsimond.waterline.mc.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.fluids.ForgeFlowingFluid;

/**
 * L'eau embarquée : elle a toutes les propriétés de l'eau, sauf celle de couler.
 *
 * <p>C'est le point entier du plan. L'eau vanilla s'écoule vers le bas du repère où elle vit ;
 * sur un navire gîté de 20°, elle resterait parallèle au pont. Un fluide statique laisse
 * {@code naval-core} décider où est l'eau, et le monde ne fait que l'afficher — donc elle reste
 * horizontale pendant que le navire penche.
 *
 * <p>Bénéfice secondaire, considérable : zéro tick de fluide. Une cale de 200 m³ ne coûte rien
 * en simulation, là où 200 blocs d'eau vanilla feraient ramer le serveur.
 */
public abstract class BilgeWaterFluid extends ForgeFlowingFluid {

    protected BilgeWaterFluid(Properties properties) {
        super(properties);
    }

    /** Jamais. C'est toute la raison d'être de ce fluide. */
    @Override
    protected boolean canSpreadTo(BlockGetter level, BlockPos from, BlockState fromState,
                                  net.minecraft.core.Direction direction, BlockPos to,
                                  BlockState toState, FluidState fluidState,
                                  net.minecraft.world.level.material.Fluid fluid) {
        return false;
    }

    /** Aucun tick n'est jamais programmé, mais la valeur doit rester valide. */
    @Override
    public int getTickDelay(LevelReader level) {
        return Integer.MAX_VALUE;
    }

    @Override
    protected boolean canConvertToSource(net.minecraft.world.level.Level level) {
        return false;
    }

    public static class Source extends BilgeWaterFluid {
        public Source(Properties properties) {
            super(properties);
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }

    public static class Flowing extends BilgeWaterFluid {
        public Flowing(Properties properties) {
            super(properties);
        }

        @Override
        protected void createFluidStateDefinition(
                net.minecraft.world.level.block.state.StateDefinition.Builder<
                    net.minecraft.world.level.material.Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }
}
```

- [x] **Step 2: Écrire l'enregistrement**

`forge/src/main/java/fr/gabinsimond/waterline/mc/fluid/WaterlineFluids.java` :

```java
package fr.gabinsimond.waterline.mc.fluid;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Enregistrement de {@code bilge_water} : le type, la source, l'écoulement et le bloc. */
public final class WaterlineFluids {

    private WaterlineFluids() {}

    private static final ResourceLocation STILL =
        new ResourceLocation("minecraft", "block/water_still");
    private static final ResourceLocation FLOW =
        new ResourceLocation("minecraft", "block/water_flow");

    public static final DeferredRegister<FluidType> FLUID_TYPES =
        DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, Waterline.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS =
        DeferredRegister.create(ForgeRegistries.FLUIDS, Waterline.MOD_ID);
    public static final DeferredRegister<Block> BLOCKS =
        DeferredRegister.create(ForgeRegistries.BLOCKS, Waterline.MOD_ID);

    public static final RegistryObject<FluidType> FLUID_TYPE = FLUID_TYPES.register(
        "bilge_water",
        () -> new FluidType(FluidType.Properties.create()
            .density(1000)
            .viscosity(1000)
            .canSwim(true)
            .canDrown(true)
            .canPushEntity(true)
            .supportsBoating(false)
            .fallDistanceModifier(0f)));

    public static final RegistryObject<ForgeFlowingFluid> SOURCE = FLUIDS.register(
        "bilge_water", () -> new BilgeWaterFluid.Source(properties()));

    public static final RegistryObject<ForgeFlowingFluid> FLOWING = FLUIDS.register(
        "bilge_water_flowing", () -> new BilgeWaterFluid.Flowing(properties()));

    public static final RegistryObject<LiquidBlock> BLOCK = BLOCKS.register(
        "bilge_water",
        () -> new LiquidBlock(SOURCE,
            BlockBehaviour.Properties.of()
                .mapColor(MapColor.WATER)
                .replaceable()
                .noCollission()
                .strength(100f)
                .pushReaction(PushReaction.DESTROY)
                .noLootTable()
                .liquid()));

    private static ForgeFlowingFluid.Properties properties() {
        return new ForgeFlowingFluid.Properties(FLUID_TYPE, SOURCE, FLOWING)
            .block(BLOCK);
    }

    public static void register(IEventBus bus) {
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
        BLOCKS.register(bus);
    }
}
```

> **Textures.** Le `FluidType` ci-dessus n'en déclare aucune : sans extension client, Forge
> utilise un rendu par défaut. Le rendu propre passe par un `IClientFluidTypeExtensions` qui
> renvoie {@code STILL} et {@code FLOW}, ajouté à la tâche 6. Les constantes sont déjà là pour
> qu'il n'y ait rien à chercher.

- [x] **Step 3: Brancher l'enregistrement**

Modifier `Waterline.java` :

```java
package fr.gabinsimond.waterline.mc;

import com.mojang.logging.LogUtils;
import fr.gabinsimond.waterline.mc.fluid.WaterlineFluids;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/** Point d'entrée du mod. */
@Mod(Waterline.MOD_ID)
public final class Waterline {

    public static final String MOD_ID = "waterline";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Waterline() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        WaterlineFluids.register(bus);
        LOGGER.info("Waterline : cœur naval chargé");
    }
}
```

- [x] **Step 4: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 5: Commit**

```bash
git add forge/src
git commit -m "feat(mc): fluide bilge_water, statique par construction"
```

---

### Task 3: Le tag qui rend `bilge_water` nageable

Un seul fichier, et il porte la moitié de la valeur du plan : c'est lui qui donne gratuitement
la nage, la noyade, le brouillard sous-marin et la poussée.

**Files:**
- Create: `forge/src/main/resources/data/minecraft/tags/fluid/water.json`
- Create: `forge/src/main/resources/data/waterline/tags/fluid/bilge_water.json`

**Interfaces:**
- Consumes: rien
- Produces: `bilge_water` et `bilge_water_flowing` appartiennent à `#minecraft:water`

- [x] **Step 1: Écrire les tags**

`forge/src/main/resources/data/minecraft/tags/fluid/water.json` :

```json
{
  "replace": false,
  "values": [
    "waterline:bilge_water",
    "waterline:bilge_water_flowing"
  ]
}
```

`forge/src/main/resources/data/waterline/tags/fluid/bilge_water.json` :

```json
{
  "replace": false,
  "values": [
    "waterline:bilge_water",
    "waterline:bilge_water_flowing"
  ]
}
```

> Le second sert au peintre : il a besoin de reconnaître son propre fluide pour ne jamais
> effacer autre chose, et un tag est plus robuste qu'une comparaison de bloc.

- [x] **Step 2: Vérifier que le jeu charge les tags**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL. La vérification réelle a lieu à la tâche 7 : le journal du serveur
ne doit signaler aucun `Unknown fluid tag`.

- [x] **Step 3: Commit**

```bash
git add forge/src
git commit -m "feat(mc): bilge_water appartient à #minecraft:water"
```

---

### Task 4: `WaterPainter` — poser et retirer l'eau

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/ship/WaterPainter.java`
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/ship/NavalDamageAttachment.java`

**Interfaces:**
- Consumes: `HullModel`, `PaintPlan`, `WaterSurface`, `WaterlineFluids`
- Produces:
  - `class WaterPainter` avec `void paint(ServerLevel level, HullModel model, Plane sea, double[] water)`
  - `Plane seaPlane()` ajouté à `NavalDamageAttachment`
  - L'état interne est un **unique ensemble de coordonnées navire**, pas une liste par compartiment : le rang d'un compartiment ne survit pas à un recalcul

- [x] **Step 1: Exposer le plan d'eau**

Ajouter à `NavalDamageAttachment` :

```java
    @JsonIgnore
    public Plane seaPlane() {
        return seaPlane;
    }
```

- [x] **Step 2: Écrire le peintre**

`forge/src/main/java/fr/gabinsimond/waterline/mc/ship/WaterPainter.java` :

```java
package fr.gabinsimond.waterline.mc.ship;

import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.HullGrid;
import fr.gabinsimond.waterline.core.PaintPlan;
import fr.gabinsimond.waterline.core.Plane;
import fr.gabinsimond.waterline.core.WaterSurface;
import fr.gabinsimond.waterline.mc.fluid.WaterlineFluids;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Peint l'eau embarquée en blocs réels, et n'écrit que ce qui change.
 *
 * <p><strong>Thread serveur uniquement.</strong> C'est la contrainte §8.2 de la spec : le thread
 * physique n'a pas le droit de toucher au monde, et ce peintre y touche à chaque pose.
 *
 * <p>L'état retenu est un <strong>unique ensemble de coordonnées navire</strong>, pas une liste
 * par compartiment. Le rang d'un compartiment naît d'un flood-fill et ne survit pas à un
 * recalcul : s'y fier ferait attribuer l'eau d'une cale à sa voisine dès qu'une cloison bouge.
 *
 * <p>Deux règles gouvernent l'écriture, et elles protègent les affaires du joueur.
 *
 * <p><b>On ne remplit que de l'air.</b> Un coffre, une échelle ou une machine dans une cale qui
 * se noie doit survivre. Le voxel reste sec à l'écran — l'eau, elle, compte quand même dans la
 * simulation, puisque {@code naval-core} raisonne sur la géométrie et non sur ce qui est affiché.
 *
 * <p><b>On ne retire que notre propre fluide.</b> Effacer un bloc qu'on n'a pas posé serait
 * impardonnable, et c'est le genre de faute qu'on ne découvre qu'après avoir détruit la
 * cargaison de quelqu'un.
 */
public final class WaterPainter {

    /** Coordonnées navire actuellement peintes, tous compartiments confondus. */
    private long[] painted = new long[0];

    public void paint(ServerLevel level, HullModel model, Plane sea, double[] water) {
        List<Compartment> comps = model.compartments();
        HullGrid grid = model.grid();

        TreeSet<Long> wanted = new TreeSet<>();
        for (int i = 0; i < comps.size(); i++) {
            double volume = i < water.length ? water[i] : 0.0;
            for (int cell : WaterSurface.solve(grid, comps.get(i), sea, volume).wetVoxels()) {
                wanted.add(PaintPlan.pack(grid.xOf(cell), grid.yOf(cell), grid.zOf(cell)));
            }
        }

        PaintPlan plan = PaintPlan.between(
            wanted.stream().mapToLong(Long::longValue).toArray(), painted);
        if (plan.isEmpty()) {
            return;
        }

        TreeSet<Long> now = new TreeSet<>();
        for (long cell : painted) {
            now.add(cell);
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (long cell : plan.toFill()) {
            cursor.set(PaintPlan.unpackX(cell), PaintPlan.unpackY(cell), PaintPlan.unpackZ(cell));
            if (level.getBlockState(cursor).isAir()) {
                level.setBlock(cursor, WaterlineFluids.BLOCK.get().defaultBlockState(),
                    Block.UPDATE_ALL);
                now.add(cell);
            }
        }

        for (long cell : plan.toClear()) {
            cursor.set(PaintPlan.unpackX(cell), PaintPlan.unpackY(cell), PaintPlan.unpackZ(cell));
            if (isOurs(level.getBlockState(cursor))) {
                level.setBlock(cursor, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            now.remove(cell);
        }

        painted = now.stream().mapToLong(Long::longValue).toArray();
    }

    private boolean isOurs(BlockState state) {
        return state.is(WaterlineFluids.BLOCK.get());
    }
}
```

- [x] **Step 3: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 4: Commit**

```bash
git add forge/src
git commit -m "feat(mc): peintre d'eau embarquée, différentiel et respectueux des blocs du joueur"
```

---

### Task 5: Brancher le peintre au tick serveur

**Files:**
- Modify: `forge/src/main/java/fr/gabinsimond/waterline/mc/NavalTicker.java`

**Interfaces:**
- Consumes: `WaterPainter`, `NavalDamageAttachment`
- Produces: l'eau est repeinte au plus une fois toutes les 10 ticks, en même temps que le rescan

- [x] **Step 1: Ajouter le peintre au tick**

Dans `NavalTicker`, après la publication du plan d'eau et avant la fin de la boucle sur les
navires, ajouter :

```java
            HullModel model = attachment.model();
            if (model != null && attachment.seaPlane() != null && tickCounter % PAINT_INTERVAL == 0) {
                painterOf(ship).paint(level, model, attachment.seaPlane(), attachment.waterSnapshot());
            }
```

Et les membres nécessaires :

```java
    /** Une demi-seconde, comme le debounce : l'œil ne distingue pas plus fin. */
    private static final int PAINT_INTERVAL = 10;

    private static final java.util.Map<Long, WaterPainter> PAINTERS =
        new java.util.concurrent.ConcurrentHashMap<>();

    private static WaterPainter painterOf(LoadedServerShip ship) {
        return PAINTERS.computeIfAbsent(ship.getId(), id -> new WaterPainter());
    }
```

Ajouter l'import `fr.gabinsimond.waterline.mc.ship.WaterPainter` et
`fr.gabinsimond.waterline.mc.ship.HullModel`.

- [x] **Step 2: Oublier les peintres des navires disparus**

Toujours dans `NavalTicker`, à la fin de `onServerTick`, après la boucle :

```java
        // Un navire coulé et désassemblé ne doit pas laisser un peintre derrière lui.
        if (tickCounter % 200 == 0) {
            java.util.Set<Long> alive = new java.util.HashSet<>();
            for (Ship any : VSGameUtilsKt.getAllShips(level)) {
                alive.add(any.getId());
            }
            PAINTERS.keySet().retainAll(alive);
        }
```

- [x] **Step 3: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 4: Commit**

```bash
git add forge/src
git commit -m "feat(mc): repeindre l'eau embarquée toutes les dix ticks"
```

---

### Task 6: Le rendu client

Sans cette tâche, `bilge_water` fonctionne mais s'affiche comme un fluide sans texture.

**Files:**
- Create: `forge/src/main/java/fr/gabinsimond/waterline/mc/client/WaterlineClient.java`
- Create: `forge/src/main/resources/assets/waterline/blockstates/bilge_water.json`
- Create: `forge/src/main/resources/assets/waterline/lang/fr_fr.json`
- Create: `forge/src/main/resources/assets/waterline/lang/en_us.json`

**Interfaces:**
- Consumes: `WaterlineFluids`
- Produits: le fluide est rendu avec les textures de l'eau vanilla, teintées

- [x] **Step 1: Écrire l'extension client**

`forge/src/main/java/fr/gabinsimond/waterline/mc/client/WaterlineClient.java` :

```java
package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.fluid.WaterlineFluids;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientExtensionsEvent;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Rendu de {@code bilge_water}.
 *
 * <p>On réutilise les textures de l'eau vanilla, teintées d'un vert trouble : l'eau de cale n'est
 * pas de l'eau de mer, et la distinguer d'un coup d'œil aide le joueur à comprendre ce qu'il
 * regarde quand il descend dans sa propre coque.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT,
                        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WaterlineClient {

    private static final ResourceLocation STILL =
        new ResourceLocation("minecraft", "block/water_still");
    private static final ResourceLocation FLOW =
        new ResourceLocation("minecraft", "block/water_flow");
    private static final ResourceLocation OVERLAY =
        new ResourceLocation("minecraft", "block/water_overlay");

    /** Vert trouble : de l'eau de cale, pas de l'eau de mer. */
    private static final int TINT = 0xFF3A6B4A;

    private WaterlineClient() {}

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture() { return STILL; }
            @Override public ResourceLocation getFlowingTexture() { return FLOW; }
            @Override public ResourceLocation getOverlayTexture() { return OVERLAY; }
            @Override public int getTintColor() { return TINT; }
        }, WaterlineFluids.FLUID_TYPE.get());
    }
}
```

> **À vérifier au premier lancement** : Forge 47.4.2 expose l'enregistrement des extensions de
> fluide soit par `RegisterClientExtensionsEvent`, soit par `RegisterClientFluidTypeExtensions`
> selon la révision. Si la compilation échoue sur ce nom, chercher la bonne signature avec
> `javap -cp <forge-jar> net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions`
> et adapter — le corps de l'extension, lui, ne change pas.

- [x] **Step 2: Écrire l'état de bloc**

`forge/src/main/resources/assets/waterline/blockstates/bilge_water.json` :

```json
{
  "variants": {
    "": { "model": "minecraft:block/water" }
  }
}
```

- [x] **Step 3: Écrire les traductions**

`forge/src/main/resources/assets/waterline/lang/fr_fr.json` :

```json
{
  "block.waterline.bilge_water": "Eau de cale",
  "fluid_type.waterline.bilge_water": "Eau de cale"
}
```

`forge/src/main/resources/assets/waterline/lang/en_us.json` :

```json
{
  "block.waterline.bilge_water": "Bilge Water",
  "fluid_type.waterline.bilge_water": "Bilge Water"
}
```

- [x] **Step 4: Compiler**

Run: `./gradlew :forge:build`
Expected: BUILD SUCCESSFUL

- [x] **Step 5: Commit**

```bash
git add forge/src
git commit -m "feat(mc): rendu de l'eau de cale, teintée pour se distinguer de la mer"
```

---

### Task 7: L'épreuve en jeu

**Files:**
- Modify: `docs/superpowers/plans/2026-08-09-bilge-water.md`

- [x] **Step 1: Déployer**

```bash
export JAVA_HOME=/usr/local/opt/openjdk@17
./gradlew :forge:build
scp forge/build/libs/waterline-forge-*.jar root@SERVEUR:/opt/waterline-server/mods/
ssh root@SERVEUR 'systemctl restart waterline-server'
ssh root@SERVEUR 'grep -iE "waterline|ERROR|Unknown fluid" /opt/waterline-server/logs/latest.log | head -20'
```

Expected : le mod se charge, aucun `Unknown fluid tag`, aucune erreur d'enregistrement.

- [x] **Step 2: Dérouler le protocole**

1. Reconstruire la coque à deux cales du protocole du plan 2, l'assembler, la poser sur l'eau
2. Percer un bloc sous la flottaison d'un seul côté
3. **Regarder l'eau monter dans la cale percée**, et l'autre rester sèche
4. Descendre dedans : on doit **nager**, la vue doit s'embuer, et la barre d'air descendre
5. Laisser le navire gîter : **l'eau doit rester horizontale**, pas parallèle au pont — c'est
   le point entier du plan
6. Reposer le bloc percé, pomper n'est pas encore possible : vérifier que l'eau cesse de monter
7. Poser un coffre dans la cale avant de la noyer : il doit **survivre** et son voxel rester sec
8. Couler le navire entièrement, le désassembler : **aucune flaque d'eau de cale** ne doit
   subsister dans le monde

- [x] **Step 3: Consigner le résultat**

Écrire ce qui a été observé dans une section « Résultat de l'essai en jeu » à la fin de ce
fichier. Le point 5 est le seul qui ne peut pas être approximé : si l'eau penche avec le navire,
le plan a échoué et il faut revenir au fluide.

- [x] **Step 4: Commit**

```bash
git add docs
git commit -m "docs: résultat de l'essai en jeu de bilge_water"
```

---

## Ce que ce plan ne couvre pas

| Plan | Contenu | Prérequis |
|---|---|---|
| **4 — Navigation et gréement** | Barre, gouvernail, ancre, mâts, vergues, voiles hissables | plan 2 |
| **5 — Artillerie** | Canon multi-bloc, pointage, balistique, munitions | plan 2 |
| **6 — Contre-jeu** | Colmatage, pompes, poste de contrôle avaries, sons | plans 3 et 5 |

L'état `COULÉ` et le désassemblage de l'épave (§5.5 de la spec) relèvent du plan 6 : ils
supposent qu'on puisse d'abord lutter contre l'inondation, sans quoi couler n'est pas un échec
mais une fatalité.

---

## Résultat de l'essai en jeu — 9 août 2026

Relevés au RCON sur le serveur d'essai, sans joueur connecté, sur la coque d'essai à deux cales.

### Ce que l'essai a prouvé

| Point du protocole | Résultat |
|---|---|
| 1. Coque assemblée, deux cales détectées | 2 compartiments de 27 m³ |
| 2. Brèche percée sous la flottaison d'un seul côté | 1 brèche, compartiment #0 |
| 3. L'eau monte dans la cale percée, l'autre reste sèche | 4,7 m³ → 11 m³ ; #1 à 0,0 m³ |
| 3 bis. Des blocs réels apparaissent dans la cale | **4 blocs pour 4,7 m³, 10 pour 11 m³** |
| 3 ter. Aucun bloc dans la cale intacte | **0 bloc**, la cloison se voit dans le monde |
| Le mod charge sans erreur de tag | aucun `Unknown fluid tag` |

Le compte de blocs suit `floor(volume)`, comme le veut `WaterSurface` : une cellule vaut 1 m³ et
n'est mouillée qu'entière.

### Ce que l'essai n'a pas pu prouver

Les points 4 à 8 du protocole — nager, se noyer, voir l'eau rester horizontale sous gîte, épargner
un coffre, ne laisser aucune flaque après désassemblage — **exigent un joueur en jeu**. Le point 5
reste le seul qui ne peut pas être approximé.

### La panne qu'il a révélée

`PaintPlan` empaquetait 21 bits par axe, dimensionnés sur la taille d'une coque. Or les
coordonnées d'un navire Valkyrien Skies sont celles de son **chantier** : le serveur d'essai
travaillait à x = −28 633 091. Le débordement était silencieux et trompeur au possible — le
peintre posait son eau à des positions fantaisistes, puis les relisait avec succès puisqu'il
relisait la mauvaise case. Vu du monde : aucun bloc. Vu du peintre : tout allait bien.

Corrigé en 26/12/26 bits, la répartition de Minecraft lui-même, avec deux tests fixant le contrat
sur des coordonnées relevées en jeu.

### Ce qui a permis de la voir

Rien, jusqu'à ce que `/naval debug` compte les blocs **en lisant le monde** plutôt qu'en
interrogeant le peintre. Un composant qui rapporte son propre état confirme toujours son propre
récit. Une première sonde bâtie sur `execute if block … run say OUI` avait d'ailleurs répondu
« oui » partout, y compris à un contrôle cherchant un bloc de diamant dans une cale : le message
d'erreur de Minecraft contenait lui-même le mot cherché.

### Deux limites du banc d'essai sans joueur

- **Les chunks du chantier sont froids.** Sans joueur, `physTick` n'est pas appelé, l'emprise du
  navire est dégénérée et une écriture de bloc ne survit pas. `/forceload add` sur la zone lève
  la difficulté pour un essai ; c'est ce qui a permis de conclure.
- **`/vs delete` exige un sélecteur avec contexte joueur**, donc inutilisable en RCON. D'où
  `/naval scuttle <id>`, ajouté ici, qui prend l'identifiant qu'affichent déjà `testhull` et
  `debug`.
