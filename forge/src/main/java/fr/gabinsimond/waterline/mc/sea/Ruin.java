package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Ce qu'était un bout de mer avant qu'un appel y pose quelque chose, pour le lui rendre ensuite.
 *
 * @param due l'instant où le lui rendre, zéro tant que l'appel dure
 */
record Ruin(BlockPos corner, CompoundTag before, long due) {

    static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    /** Le bloc d'eau du dessus : ce qui flotte prend sa place. */
    static final int SURFACE = Archipelago.SEA_LEVEL - 1;
    /** Personne ne voit une épave s'effacer. */
    private static final double UNSEEN = 200;

    /** Garde ce qu'il y a là. À appeler avant d'y toucher. */
    static void keep(ServerLevel level, SeaLedger ledger, BlockPos corner, Vec3i size) {
        StructureTemplate before = new StructureTemplate();
        before.fillFromWorld(level, corner, size, false, null);
        ledger.ruin(new Ruin(corner, before.save(new CompoundTag()), 0));
    }

    /** Vrai si l'on peut bâtir tout autour. */
    static boolean loaded(ServerLevel level, int x, int z, int reach) {
        return level.isLoaded(new BlockPos(x - reach, SURFACE, z - reach))
            && level.isLoaded(new BlockPos(x + reach, SURFACE, z + reach))
            && level.isLoaded(new BlockPos(x - reach, SURFACE, z + reach))
            && level.isLoaded(new BlockPos(x + reach, SURFACE, z - reach));
    }

    static void put(ServerLevel level, int x, int y, int z, BlockState state) {
        level.setBlock(new BlockPos(x, y, z), state, QUIET);
    }

    static void put(ServerLevel level, int x, int y, int z, Block block) {
        put(level, x, y, z, block.defaultBlockState());
    }

    /** Une bouée à fanion, amarrée là. */
    static void buoy(ServerLevel level, SeaLedger ledger, int x, int z, Block flag) {
        keep(level, ledger, new BlockPos(x - 1, SURFACE, z - 1), new Vec3i(6, 10, 3));
        IsleJournal.unrecorded(() -> {
            put(level, x, SURFACE, z, Blocks.BARREL);
            put(level, x - 1, SURFACE, z, Blocks.BARREL);
            put(level, x + 1, SURFACE, z, Blocks.BARREL);
            put(level, x, SURFACE, z - 1, Blocks.BARREL);
            put(level, x, SURFACE, z + 1, Blocks.BARREL);
            for (int up = 1; up <= 7; up++) {
                put(level, x, SURFACE + up, z, Blocks.STRIPPED_SPRUCE_LOG);
            }
            put(level, x, SURFACE + 8, z, Blocks.LANTERN);
            for (int out = 1; out <= 4; out++) {
                for (int up = 5; up <= 7; up++) {
                    if (out < 4 || up == 6) {
                        put(level, x + out, SURFACE + up, z, flag);
                    }
                }
            }
            return null;
        });
    }

    /** Rend à la mer ce qu'elle était, une fois tout le monde parti. */
    static void clear(ServerLevel level, SeaLedger ledger) {
        for (Ruin ruin : ledger.ruins()) {
            if (ruin.due == 0 && ledger.call() == null) {
                ledger.cleared(ruin);
                ledger.ruin(new Ruin(ruin.corner, ruin.before, level.getGameTime() + SeaSettings.LINGER.get() * 1200L));
            }
            if (ruin.due == 0 || level.getGameTime() < ruin.due) {
                continue;
            }
            StructureTemplate before = new StructureTemplate();
            before.load(level.holderLookup(Registries.BLOCK), ruin.before);
            BoundingBox box = before.getBoundingBox(new StructurePlaceSettings(), ruin.corner);
            BlockPos middle = box.getCenter();
            boolean loaded = level.isLoaded(new BlockPos(box.minX(), box.minY(), box.minZ()))
                && level.isLoaded(new BlockPos(box.maxX(), box.minY(), box.maxZ()))
                && level.isLoaded(new BlockPos(box.minX(), box.minY(), box.maxZ()))
                && level.isLoaded(new BlockPos(box.maxX(), box.minY(), box.minZ()));
            if (!loaded || Calls.anyone(level, middle.getX(), middle.getZ(), UNSEEN)) {
                continue;
            }
            IsleJournal.unrecorded(() -> {
                BlockPos.betweenClosedStream(box).forEach(pos -> Clearable.tryClear(level.getBlockEntity(pos)));
                return before.placeInWorld(level, ruin.corner, ruin.corner,
                    new StructurePlaceSettings().setKeepLiquids(false), level.getRandom(), QUIET);
            });
            ledger.cleared(ruin);
            Waterline.LOGGER.info("appel : la mer a repris sa place en {}", ruin.corner.toShortString());
        }
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("corner", corner.asLong());
        tag.put("before", before);
        tag.putLong("due", due);
        return tag;
    }

    static Ruin load(CompoundTag tag) {
        return new Ruin(BlockPos.of(tag.getLong("corner")), tag.getCompound("before"), tag.getLong("due"));
    }
}
