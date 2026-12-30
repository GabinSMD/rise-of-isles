package fr.gabinsimond.waterline.mc.world;

import fr.gabinsimond.waterline.core.world.Clime;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.fml.ModList;

/**
 * Biomes O' Plenty, s'il est installé. Rien ici n'en dépend pour compiler ni pour démarrer, et rien n'en est repris :
 * on ne cite que le nom de ses biomes.
 */
final class Guests {

    private static final String MOD = "biomesoplenty";

    private Guests() {}

    static boolean present() {
        return ModList.get().isLoaded(MOD);
    }

    static boolean planted(Holder<Biome> biome) {
        return biome.unwrapKey().filter(key -> key.location().getNamespace().equals(MOD)).isPresent();
    }

    /** Son biome pour ce climat, ou rien : les côtes, la mer, les sommets et les grottes restent les nôtres. */
    static Optional<ResourceKey<Biome>> biome(Clime clime) {
        String name = switch (clime) {
            case JUNGLE -> "rainforest";
            case JUNGLE_CLAIRE -> "tropics";
            case SAVANE -> "lush_savanna";
            case PLATEAU_DE_SAVANE -> "scrubland";
            case DESERT -> "lush_desert";
            case PRAIRIE -> "mediterranean_forest";
            case TOURNESOLS -> "field";
            case FLEURS -> "lavender_field";
            case BOULEAUX -> "aspen_glade";
            case VIEUX_BOULEAUX -> "seasonal_forest";
            case FORET -> "maple_woods";
            case FORET_SOMBRE -> "mystic_grove";
            case CERISIERS -> "jacaranda_glade";
            case ALPAGE -> "highland";
            case MARECAGE -> "bayou";
            case LANDES -> "moor";
            case TAIGA -> "coniferous_forest";
            case VIEUX_PINS -> "redwood_forest";
            case VIEUX_EPICEAS -> "fir_clearing";
            case TAIGA_ENNEIGEE -> "snowy_coniferous_forest";
            case BOSQUET_ENNEIGE -> "snowy_fir_clearing";
            default -> null;
        };
        return Optional.ofNullable(name)
            .map(path -> ResourceKey.create(Registries.BIOME, new ResourceLocation(MOD, path)));
    }
}
