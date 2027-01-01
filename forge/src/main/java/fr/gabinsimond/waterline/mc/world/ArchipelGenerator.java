package fr.gabinsimond.waterline.mc.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Ground;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.core.world.Terrain;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.data.worldgen.placement.MiscOverworldPlacements;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * Pose le monde de {@link Archipelago} en blocs. Les coraux, les minerais, les herbes et la plupart des
 * bêtes viennent des biomes de Minecraft ; le relief, le sol, les ports et les arbres, d'ici. Un monde
 * créé avant la 0.38.0 n'a pas de {@code nature} dans sa sauvegarde : il garde les arbres de Minecraft.
 */
public final class ArchipelGenerator extends ChunkGenerator {

    public static final Codec<ArchipelGenerator> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(RegistryOps.retrieveGetter(Registries.BIOME),
                Codec.INT.optionalFieldOf("nature", Archipelago.BEFORE).forGetter(sea -> sea.nature))
            .apply(instance, instance.stable(ArchipelGenerator::new)));

    static final int MIN_Y = -64;
    private static final int DEPTH = 384;

    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState LAVA = Blocks.LAVA.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** Rien qui demande une terre ferme immense, rien qui mène au Nether ou à l'End. */
    private static final Set<ResourceKey<StructureSet>> STRUCTURES = Set.of(
        BuiltinStructureSets.SHIPWRECKS, BuiltinStructureSets.OCEAN_RUINS,
        BuiltinStructureSets.BURIED_TREASURES);

    /** Dans la recette d'un monde à créer : le plus fourni que permettent les mods présents. */
    private static final int NEWEST = -1;

    /** Celle du monde, telle que la sauvegarde la retient : ajouter ou retirer un mod n'y change plus rien. */
    private final int nature;
    private volatile Archipelago world;

    ArchipelGenerator(HolderGetter<Biome> biomes, int nature) {
        this(nature == NEWEST ? Guests.present() ? Archipelago.WIDE_GUESTS : Archipelago.WIDE : nature, biomes);
    }

    private ArchipelGenerator(int nature, HolderGetter<Biome> biomes) {
        super(new ArchipelBiomes(biomes, Archipelago.invites(nature) && Guests.present()), biome -> kept(biome, nature));
        this.nature = nature;
    }

    /** Un lac ou une source de lave brûlerait un port, ou toute la forêt d'une petite île. */
    private static BiomeGenerationSettings kept(Holder<Biome> biome, int nature) {
        BiomeGenerationSettings all = biome.value().getGenerationSettings();
        BiomeGenerationSettings.PlainBuilder kept = new BiomeGenerationSettings.PlainBuilder();
        List<HolderSet<PlacedFeature>> steps = all.features();
        for (int step = 0; step < steps.size(); step++) {
            for (Holder<PlacedFeature> feature : steps.get(step)) {
                if (!feature.is(MiscOverworldPlacements.LAKE_LAVA_SURFACE)
                        && !feature.is(MiscOverworldPlacements.SPRING_LAVA)
                        && (nature == Archipelago.BEFORE || !Wilds.replaces(feature))) {
                    kept.addFeature(step, feature);
                }
            }
        }
        return kept.build();
    }

    /** L'archipel de ce monde, connu dès que Minecraft a donné sa graine. */
    public Archipelago world() {
        Archipelago known = world;
        if (known == null) {
            throw new IllegalStateException("graine du monde pas encore connue");
        }
        return known;
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /** Appelée à l'ouverture du monde, avant toute colonne : le seul endroit où passe la graine. */
    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures,
                                                    RandomState random, long seed) {
        world = new Archipelago(seed, nature);
        ((ArchipelBiomes) biomeSource).sail(world);
        Stream<Holder<StructureSet>> kept = structures.listElements()
            .filter(set -> STRUCTURES.contains(set.key())).map(set -> set);
        return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, kept);
    }

    // ------------------------------------------------------------------ les blocs

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender,
                                                        RandomState random,
                                                        StructureManager structures,
                                                        ChunkAccess chunk) {
        return CompletableFuture.supplyAsync(Util.wrapThreadWithTaskName("archipel",
            () -> fill(chunk)), Util.backgroundExecutor());
    }

    private ChunkAccess fill(ChunkAccess chunk) {
        Set<LevelChunkSection> held = new HashSet<>();
        for (LevelChunkSection section : chunk.getSections()) {
            section.acquire();
            held.add(section);
        }
        try {
            lay(chunk);
        } finally {
            held.forEach(LevelChunkSection::release);
        }
        return chunk;
    }

    private void lay(ChunkAccess chunk) {
        Archipelago isles = world();
        ChunkPos pos = chunk.getPos();
        // Une colonne de plus de chaque côté, pour connaître la pente.
        Terrain[] around = new Terrain[18 * 18];
        for (int dz = -1; dz <= 16; dz++) {
            for (int dx = -1; dx <= 16; dx++) {
                around[(dz + 1) * 18 + dx + 1] =
                    isles.at(pos.getMinBlockX() + dx, pos.getMinBlockZ() + dz);
            }
        }
        Heightmap bed = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap top = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int i = (dz + 1) * 18 + dx + 1;
                int x = pos.getMinBlockX() + dx;
                int z = pos.getMinBlockZ() + dz;
                Terrain here = around[i];
                Ground ground = isles.ground(here, x, z, slope(around, i));
                int last = Math.max(here.height(), here.surface());
                for (int y = MIN_Y; y <= last; y++) {
                    BlockState state = block(isles, here, ground, x, y, z);
                    if (state == AIR) {
                        continue;
                    }
                    chunk.getSection(chunk.getSectionIndex(y))
                        .setBlockState(dx, y & 15, dz, state, false);
                    bed.update(dx, y, dz, state);
                    top.update(dx, y, dz, state);
                }
            }
        }
    }

    private static int slope(Terrain[] around, int i) {
        int height = around[i].height();
        int steepest = 0;
        for (int next : new int[] {i - 1, i + 1, i - 18, i + 18}) {
            steepest = Math.max(steepest, Math.abs(around[next].height() - height));
        }
        return steepest;
    }

    /** Le bloc que ce monde a posé là en naissant, avant les plantes. */
    static BlockState born(Archipelago isles, int x, int y, int z) {
        Terrain here = isles.at(x, z);
        int slope = 0;
        for (Terrain next : new Terrain[] {isles.at(x - 1, z), isles.at(x + 1, z), isles.at(x, z - 1), isles.at(x, z + 1)}) {
            slope = Math.max(slope, Math.abs(next.height() - here.height()));
        }
        return block(isles, here, isles.ground(here, x, z, slope), x, y, z);
    }

    private static BlockState block(Archipelago isles, Terrain here, Ground ground,
                                    int x, int y, int z) {
        if (y > here.height()) {
            return y > here.surface() ? AIR : here.lava() ? LAVA : WATER;
        }
        return isles.hollow(here, x, y, z) ? AIR : Strata.at(here, ground, x, y, z);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level,
                             RandomState random) {
        Terrain here = world().at(x, z);
        boolean liquid = type.isOpaque().test(WATER);
        return (liquid ? Math.max(here.height(), here.surface()) : here.height()) + 1;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        Archipelago isles = world();
        Terrain here = isles.at(x, z);
        Ground ground = isles.ground(here, x, z, 0);
        BlockState[] column = new BlockState[Math.max(here.height(), here.surface()) - MIN_Y + 1];
        for (int i = 0; i < column.length; i++) {
            column[i] = block(isles, here, ground, x, MIN_Y + i, z);
        }
        return new NoiseColumn(MIN_Y, column);
    }

    // ------------------------------------------------------------------ le reste du contrat

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random,
                             ChunkAccess chunk) {
        // Le sol est posé avec le relief.
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        super.applyBiomeDecoration(level, chunk, structures);
        if (world().wild()) {
            Wilds.grow(level, world(), chunk.getPos());
        }
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random,
                             BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
                             GenerationStep.Carving step) {
        // Les grottes aussi : celles de Minecraft ouvriraient le fond de la mer.
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        ChunkPos centre = region.getCenter();
        Holder<Biome> biome = region.getBiome(
            centre.getWorldPosition().atY(region.getMaxBuildHeight() - 1));
        WorldgenRandom random = new WorldgenRandom(
            new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
        random.setDecorationSeed(region.getSeed(), centre.getMinBlockX(), centre.getMinBlockZ());
        NaturalSpawner.spawnMobsForChunkGeneration(region, biome, centre, random);
        if (world().wild()) {
            Herds.settle(region, world());
        }
    }

    @Override
    public int getMinY() {
        return MIN_Y;
    }

    @Override
    public int getGenDepth() {
        return DEPTH;
    }

    @Override
    public int getSeaLevel() {
        return Archipelago.SEA_LEVEL;
    }

    @Override
    public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {
        lines.add("Rise of Isles : " + world().watersAt(pos.getX(), pos.getZ())
            .map(isle -> "eaux de " + isle.title()).orElse("au large"));
    }
}
