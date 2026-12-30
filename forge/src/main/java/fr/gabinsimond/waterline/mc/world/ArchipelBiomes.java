package fr.gabinsimond.waterline.mc.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Clime;
import fr.gabinsimond.waterline.core.world.Terrain;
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
            .apply(instance, instance.stable(lookup -> new ArchipelBiomes(lookup, false))));

    /**
     * Au-delà, en quarts de bloc, personne ne navigue : c'est là que Valkyrien Skies range les blocs des navires.
     * Y calculer le relief d'une île qui n'existera jamais figeait le serveur à chaque navire neuf.
     */
    private static final int EDGE = 10_000_000 >> 2;
    /** La même limite, en blocs. */
    static final int FAR = EDGE << 2;

    private final Map<Clime, Holder<Biome>> biomes = new EnumMap<>(Clime.class);
    /** Les biomes du mod invité, sur les îles qui les reçoivent ; vide s'il n'est pas là. */
    private final Map<Clime, Holder<Biome>> guests = new EnumMap<>(Clime.class);
    private volatile Archipelago world;

    /**
     * Minecraft demande chaque colonne une centaine de fois de suite, une par tranche de quatre
     * blocs de haut : on garde les dernières, par fil de génération.
     */
    private final ThreadLocal<Recent> recent = ThreadLocal.withInitial(Recent::new);

    private static final class Recent {
        final long[] columns = new long[256];
        final Clime[] climes = new Clime[256];
        final Terrain[] terrain = new Terrain[256];
        Archipelago world;
    }

    ArchipelBiomes(HolderGetter<Biome> lookup, boolean invited) {
        for (Clime clime : Clime.values()) {
            biomes.put(clime, lookup.getOrThrow(biome(clime)));
            if (invited) {
                Guests.biome(clime).ifPresent(key -> guests.put(clime, lookup.getOrThrow(key)));
            }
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
            case CHENAL_GELE -> Biomes.FROZEN_RIVER;
            case MER_TEMPEREE -> Biomes.OCEAN;
            case LARGE_TEMPERE -> Biomes.DEEP_OCEAN;
            case MER_FROIDE -> Biomes.COLD_OCEAN;
            case LARGE_FROID -> Biomes.DEEP_COLD_OCEAN;
            case BANQUISE -> Biomes.FROZEN_OCEAN;
            case LARGE_GELE -> Biomes.DEEP_FROZEN_OCEAN;
            case RIVAGE_ENNEIGE -> Biomes.SNOWY_BEACH;
            case PLATEAU_DE_SAVANE -> Biomes.SAVANNA_PLATEAU;
            case SAVANE_VENTEUSE -> Biomes.WINDSWEPT_SAVANNA;
            case MESA_ERODEE -> Biomes.ERODED_BADLANDS;
            case MESA_BOISEE -> Biomes.WOODED_BADLANDS;
            case VIEUX_BOULEAUX -> Biomes.OLD_GROWTH_BIRCH_FOREST;
            case ALPAGE -> Biomes.MEADOW;
            case MARECAGE -> Biomes.SWAMP;
            case CHAMPIGNONS -> Biomes.MUSHROOM_FIELDS;
            case VIEUX_PINS -> Biomes.OLD_GROWTH_PINE_TAIGA;
            case COLLINES_VENTEUSES -> Biomes.WINDSWEPT_HILLS;
            case COLLINES_DE_GRAVIER -> Biomes.WINDSWEPT_GRAVELLY_HILLS;
            case PLAINE_ENNEIGEE -> Biomes.SNOWY_PLAINS;
            case TAIGA_ENNEIGEE -> Biomes.SNOWY_TAIGA;
            case PICS_DE_GLACE -> Biomes.ICE_SPIKES;
            case BOSQUET_ENNEIGE -> Biomes.GROVE;
            case PICS_GELES -> Biomes.FROZEN_PEAKS;
            case PICS_ACERES -> Biomes.JAGGED_PEAKS;
            case GROTTE_LUXURIANTE -> Biomes.LUSH_CAVES;
            case GROTTE_A_CONCRETIONS -> Biomes.DRIPSTONE_CAVES;
            case ABIMES -> Biomes.DEEP_DARK;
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
        return Stream.concat(biomes.values().stream(), guests.values().stream()).distinct();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
        Archipelago current = world;
        if (current == null || Math.abs(quartX) > EDGE || Math.abs(quartZ) > EDGE) {
            return biomes.get(Clime.LARGE); // pas encore de monde (écran de création), ou hors du monde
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
            cache.terrain[slot] = current.at(x, z);
            cache.climes[slot] = current.clime(cache.terrain[slot], x, z);
        }
        Clime under = current.under(cache.terrain[slot], (quartX << 2) + 2, quartY << 2, (quartZ << 2) + 2);
        if (under != null) {
            return biomes.get(under);
        }
        Clime clime = cache.climes[slot];
        Holder<Biome> guest = guests.get(clime);
        return guest != null && cache.terrain[slot].isle() != null && current.guest(cache.terrain[slot].isle())
            ? guest : biomes.get(clime);
    }
}
