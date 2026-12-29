package fr.gabinsimond.waterline.mc.block;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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

    /** Longueur maximale d'une vergue, de part et d'autre du clic. */
    private static final int REACH = 24;

    public YardBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        List<BlockPos> yards = whole(level, pos, state.getValue(AXIS));
        boolean hoist = yards.stream().noneMatch(yard -> firstSailIsHoisted(level, yard));
        int touched = 0;
        for (BlockPos yard : yards) {
            for (int down = 1; down <= MAX_DROP; down++) {
                BlockPos at = yard.below(down);
                BlockState sail = level.getBlockState(at);
                if (!sail.is(WaterlineBlocks.SAIL.get())) {
                    break;
                }
                level.setBlock(at, sail.setValue(SailBlock.HOISTED, hoist), Block.UPDATE_ALL);
                touched++;
            }
        }

        if (touched == 0) {
            player.displayClientMessage(
                Component.literal("Cette vergue ne porte aucune toile."), true);
            return InteractionResult.CONSUME;
        }
        level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1.5f, hoist ? 0.6f : 0.8f);
        player.displayClientMessage(Component.literal(
            (hoist ? "Toile hissée — " : "Toile affalée — ") + touched + " pan(s)"), true);
        return InteractionResult.CONSUME;
    }

    /** Toute la vergue, d'un bout à l'autre, même si un mât la coupe : on n'affale pas une voile par bandes. */
    private static List<BlockPos> whole(Level level, BlockPos pos, Direction.Axis axis) {
        List<BlockPos> yards = new ArrayList<>(List.of(pos));
        for (int side : new int[] {-1, 1}) {
            for (int far = 1; far <= REACH; far++) {
                BlockPos at = pos.relative(axis, side * far);
                BlockState next = level.getBlockState(at);
                if (next.is(WaterlineBlocks.YARD.get()) && next.getValue(AXIS) == axis) {
                    yards.add(at);
                } else if (!next.is(WaterlineBlocks.MAST.get())) {
                    break;
                }
            }
        }
        return yards;
    }

    private boolean firstSailIsHoisted(Level level, BlockPos yard) {
        BlockState below = level.getBlockState(yard.below());
        return below.is(WaterlineBlocks.SAIL.get()) && below.getValue(SailBlock.HOISTED);
    }
}
