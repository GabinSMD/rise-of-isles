package fr.gabinsimond.waterline.mc.town;

import fr.gabinsimond.waterline.mc.isle.IsleRegistry;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.world.ArchipelGenerator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Rend au terrain la place d'un port : chaque bloc redevient celui que le générateur avait posé. */
final class Demolition {

    /** Les fondations descendaient au plus d'autant : jusqu'au fond de l'eau, sous un ouvrage bâti en mer. */
    private static final int FOOTING = Town.SEA_FOOTING;

    /** Rien ne tombe, rien ne coule pendant la démolition : tout est remplacé aussitôt. */
    private static final int QUIET =
        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private Demolition() {}

    /** Le premier coffre ou baril qui n'est pas vide, ou {@code null}. Une caisse de cargaison ne compte pas. */
    static BlockPos somethingLeft(ServerLevel level, List<BoundingBox> works) {
        for (BoundingBox work : works) {
            if (street(work)) {
                continue;
            }
            for (BlockPos pos : BlockPos.betweenClosed(work.minX(), work.minY(), work.minZ(),
                    work.maxX(), work.maxY(), work.maxZ())) {
                BlockState state = level.getBlockState(pos);
                if (state.hasBlockEntity() && !spared(state)
                        && level.getBlockEntity(pos) instanceof Container box && !box.isEmpty()) {
                    return pos.immutable();
                }
            }
        }
        return null;
    }

    static void raze(ServerLevel level, ArchipelGenerator sea, List<BoundingBox> works) {
        for (BoundingBox work : works) {
            for (int x = work.minX(); x <= work.maxX(); x++) {
                for (int z = work.minZ(); z <= work.maxZ(); z++) {
                    NoiseColumn ground = sea.getBaseColumn(x, z, level, level.getChunkSource().randomState());
                    int soil = sea.world().at(x, z).height();
                    if (street(work)) {
                        // Une rue n'a changé que le dessus du sol, et n'a planté que des lanternes.
                        pave(level, ground, new BlockPos(x, soil, z));
                    } else {
                        column(level, ground, x, z, work);
                    }
                }
            }
        }
    }

    /** Les rues sont gardées par bandes d'une case de large ; tout le reste a de l'épaisseur. */
    private static boolean street(BoundingBox work) {
        return work.getXSpan() == 1;
    }

    private static void column(ServerLevel level, NoiseColumn ground, int x, int z, BoundingBox work) {
        for (int y = work.maxY(); y >= work.minY() - FOOTING; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState now = level.getBlockState(pos);
            BlockState then = ground.getBlock(y);
            if (now == then || spared(now) || y < work.minY() && !foundation(now)) {
                continue;
            }
            level.removeBlockEntity(pos);
            level.setBlock(pos, then, QUIET);
        }
    }

    private static void pave(ServerLevel level, NoiseColumn ground, BlockPos top) {
        BlockState now = level.getBlockState(top);
        if (now.is(Blocks.DIRT_PATH) || now.is(Blocks.GRAVEL) || now.is(Blocks.COARSE_DIRT)
                || now.is(Blocks.COBBLESTONE) || now.is(Blocks.ANDESITE)) {
            level.setBlock(top, ground.getBlock(top.getY()), QUIET);
        }
    }

    private static boolean foundation(BlockState state) {
        return state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.SANDSTONE)
            || state.is(Blocks.SPRUCE_LOG) || Town.masonry(state);
    }

    /** Le tableau, le mât et les caisses des marins ne sont pas des murs. */
    private static boolean spared(BlockState state) {
        return state.is(PortRegistry.BOARD.get()) || state.is(IsleRegistry.MAST.get())
            || state.is(PortRegistry.CRATE.get());
    }
}
