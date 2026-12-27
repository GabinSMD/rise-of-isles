package fr.gabinsimond.waterline.mc.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Clime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;

/** Un biome de Minecraft pour chaque climat de l'archipel : ses arbres, ses bêtes et son eau. */
public final class ArchipelBiomes extends BiomeSource {

    public static final Codec<ArchipelBiomes> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(RegistryOps.retrieveGetter(Registries.BIOME))
            .apply(instance, instance.stable(ArchipelBiomes::new)));

    private final Map<Clime, Holder<Biome>> biomes = new EnumMap<>(Clime.class);
    private volatile Archipelago world;

    /**
     * Minecraft demande chaque colonne une centaine de fois de suite, une par tranche de quatre
     * blocs de haut : on garde les dernières, par fil de génération.
     */
    private final ThreadLocal<Recent> recent = ThreadLocal.withInitial(Recent::new);

    private static final class Recent {
        final long[] columns = new long[256];
        final Clime[] climes = new Clime[256];
        Archipelago world;
    }

    ArchipelBiomes(HolderGetter<Biome> lookup) {
        for (Clime clime : Clime.values()) {
            biomes.put(clime, lookup.getOrThrow(biome(clime)));
        }
    }

    private static ResourceKey<Biome> biome(Clime clime) {
        return switch (clime) {
            case RIVAGE -> Biomes.BEACH;
            case RIVAGE_ROCHEUX -> Biomes.STONY_SHORE;
            case JUNGLE -> Biomes.JUNGLE;
            case JUNGLE_CLAIRE -> Biomes.SPARSE_JUNGLE;
            case FORET -> Biomes.FOREST;
            case PRAIRIE -> Biomes.PLAINS;
            case SAVANE -> Biomes.SAVANNA;
            case MANGROVE -> Biomes.MANGROVE_SWAMP;
            case SOMMET -> Biomes.STONY_PEAKS;
            case TOURNESOLS -> Biomes.SUNFLOWER_PLAINS;
            case BOULEAUX -> Biomes.BIRCH_FOREST;
            case FLEURS -> Biomes.FLOWER_FOREST;
            case CERISIERS -> Biomes.CHERRY_GROVE;
            case FORET_SOMBRE -> Biomes.DARK_FOREST;
            case TAIGA -> Biomes.TAIGA;
            case VIEUX_EPICEAS -> Biomes.OLD_GROWTH_SPRUCE_TAIGA;
            case LANDES -> Biomes.WINDSWEPT_FOREST;
            case NEIGE -> Biomes.SNOWY_SLOPES;
            case BAMBOUS -> Biomes.BAMBOO_JUNGLE;
            case DESERT -> Biomes.DESERT;
            case MESA -> Biomes.BADLANDS;
            // Pas un océan : ni épave ni ruine n'y gêne les navires.
            case CHENAL -> Biomes.RIVER;
            case LAGON -> Biomes.WARM_OCEAN;
            case MER -> Biomes.LUKEWARM_OCEAN;
            case LARGE -> Biomes.DEEP_LUKEWARM_OCEAN;
        };
    }

    void sail(Archipelago world) {
        this.world = world;
    }

    @Override
    protected Codec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return biomes.values().stream();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
        Archipelago current = world;
        if (current == null) {
            return biomes.get(Clime.LARGE); // pas encore de monde : écran de création
        }
        Recent cache = recent.get();
        if (cache.world != current) {
            cache.world = current;
            Arrays.fill(cache.climes, null);
        }
        long column = (long) quartX << 32 | quartZ & 0xFFFFFFFFL;
        int slot = (quartX & 15) << 4 | quartZ & 15;
        if (cache.climes[slot] == null || cache.columns[slot] != column) {
            int x = (quartX << 2) + 2;
            int z = (quartZ << 2) + 2;
            cache.columns[slot] = column;
            cache.climes[slot] = current.clime(current.at(x, z), x, z);
        }
        return biomes.get(cache.climes[slot]);
    }
}
