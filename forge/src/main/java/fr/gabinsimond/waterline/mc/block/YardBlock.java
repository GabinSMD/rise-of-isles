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
