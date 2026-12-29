package fr.gabinsimond.waterline.mc.world;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Grove;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.core.world.Terrain;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.ForgeEventFactory;

/**
 * Les bêtes d'une île. Deux espèces y sont chez elles, tirées de son climat : on sait où aller chercher
 * des chevaux ou des chèvres. Elles s'ajoutent à celles que Minecraft y met.
 */
final class Herds {

    /** Une harde pour tant de tronçons. */
    private static final int RARE = 11;

    /**
     * @param wanted la nôtre, ou celle d'Alex's Mobs quand il est installé
     * @param known  celle de Minecraft, sinon
     */
    private record Kind(String wanted, String known, int least, int most) {

        static Kind of(String known, int least, int most) {
            return new Kind(known, known, least, most);
        }

        Optional<EntityType<?>> type() {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.tryParse(wanted))
                .or(() -> BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.tryParse(known)));
        }
    }

    // Boucaniers et naufragés ont laissé partout des cochons et des chèvres.
    private static final List<Kind> JUNGLE = List.of(Kind.of("parrot", 3, 6), Kind.of("pig", 3, 5),
        new Kind("alexsmobs:capuchin_monkey", "ocelot", 2, 4), new Kind("alexsmobs:toucan", "parrot", 2, 4),
        new Kind("alexsmobs:gorilla", "panda", 2, 4),
        new Kind("waterline:giant_tortoise", "turtle", 1, 3));
    private static final List<Kind> SAVANNA = List.of(Kind.of("goat", 3, 5), Kind.of("horse", 3, 6),
        new Kind("alexsmobs:gazelle", "donkey", 4, 7), new Kind("alexsmobs:elephant", "llama", 2, 3),
        new Kind("waterline:giant_tortoise", "turtle", 1, 3));
    private static final List<Kind> SANDS = List.of(Kind.of("camel", 2, 3), Kind.of("rabbit", 3, 5),
        new Kind("alexsmobs:roadrunner", "goat", 2, 4));
    private static final List<Kind> GREEN = List.of(Kind.of("pig", 3, 5), Kind.of("goat", 3, 5),
        Kind.of("horse", 3, 6), Kind.of("sheep", 4, 7), Kind.of("fox", 2, 3), Kind.of("rabbit", 3, 5),
        new Kind("alexsmobs:raccoon", "donkey", 2, 4));
    private static final List<Kind> COLD = List.of(Kind.of("goat", 3, 6), Kind.of("wolf", 3, 5),
        Kind.of("fox", 2, 4), new Kind("alexsmobs:moose", "sheep", 2, 3), new Kind("alexsmobs:bison", "cow", 3, 6));
    private static final List<Kind> ICE = List.of(Kind.of("polar_bear", 1, 3), Kind.of("rabbit", 3, 5),
        Kind.of("fox", 2, 4), new Kind("alexsmobs:seal", "goat", 3, 6));

    private Herds() {}

    static void settle(WorldGenRegion region, Archipelago isles) {
        ChunkPos chunk = region.getCenter();
        Random random = new Random(isles.seed() * 31 ^ chunk.x * 132897987541L + chunk.z * 341873128712L);
        int x = chunk.getMinBlockX() + 4 + random.nextInt(8);
        int z = chunk.getMinBlockZ() + 4 + random.nextInt(8);
        if (random.nextInt(RARE) > 0 || Math.abs(x) > ArchipelBiomes.FAR || Math.abs(z) > ArchipelBiomes.FAR) {
            return;
        }
        Terrain here = isles.at(x, z);
        Isle isle = here.isle();
        if (isle == null || here.port() || here.height() <= Archipelago.SEA_LEVEL || Grove.wildness(here, x, z) < 0.3) {
            return;
        }
        List<Kind> kinds = kinds(isle);
        // Deux espèces par île, toujours les mêmes.
        int first = Math.floorMod(isle.salt(), kinds.size());
        int second = Math.floorMod(isle.salt() / 7 + 1 + first, kinds.size());
        Kind kind = kinds.get(random.nextBoolean() ? first : second);
        int count = kind.least + random.nextInt(kind.most - kind.least + 1);
        kind.type().ifPresent(type -> {
            for (int i = 0; i < count; i++) {
                place(region, isles, type, x + random.nextInt(7) - 3, z + random.nextInt(7) - 3, random);
            }
        });
    }

    private static List<Kind> kinds(Isle isle) {
        return switch (isle.flora()) {
            case PALMES, JUNGLES, MANGROVES -> JUNGLE;
            case BROUSSE, SAVANES -> SAVANNA;
            case DESERTS, MESAS -> SANDS;
            case SAPINS, LANDES, PINEDES, CRETES -> COLD;
            case TOUNDRA, GLACES -> ICE;
            default -> GREEN;
        };
    }

    private static void place(WorldGenRegion region, Archipelago isles, EntityType<?> type, int x, int z, Random random) {
        BlockPos pos = new BlockPos(x, isles.at(x, z).height() + 1, z);
        if (pos.getY() <= Archipelago.SEA_LEVEL || !region.getFluidState(pos).isEmpty()) {
            return;
        }
        Entity beast = type.create(region.getLevel());
        if (!(beast instanceof Mob mob)) {
            return;
        }
        mob.moveTo(x + 0.5, pos.getY(), z + 0.5, random.nextFloat() * 360, 0);
        if (region.noCollision(mob)) {
            ForgeEventFactory.onFinalizeSpawn(mob, region, region.getCurrentDifficultyAt(pos),
                MobSpawnType.CHUNK_GENERATION, null, null);
            region.addFreshEntityWithPassengers(mob);
        }
    }
}
