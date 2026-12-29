package fr.gabinsimond.waterline.mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Une toile. Elle porte deux choses que le calcul lira : son état et son usure.
 *
 * <p>L'intégrité tient en cinq crans parce qu'un blockstate ne porte que des valeurs discrètes.
 * Cinq suffisent à voir une voile se déchirer et donnent la fraction {@code cran / 4} que le
 * cœur attend.
 */
public class SailBlock extends Block {

    public static final BooleanProperty HOISTED = BooleanProperty.create("hoisted");
    /** La toile noire des pirates. Elle ne pousse ni plus ni moins. */
    public static final BooleanProperty BLACK = BooleanProperty.create("black");
    public static final IntegerProperty INTEGRITY = IntegerProperty.create("integrity", 0, 4);

    public SailBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(HOISTED, Boolean.FALSE)
            .setValue(BLACK, Boolean.FALSE)
            .setValue(INTEGRITY, 4));
    }

    /** Le bloc ne se dessine pas : {@code client.sail.Canvas} tend une seule toile sur tous ceux d'une voile. */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    /** Une pièce de laine recoud un cran. Sans cela, une voile déchirée par un grain le resterait. */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                 BlockHitResult hit) {
        if (state.getValue(INTEGRITY) == 4 || !player.getItemInHand(hand).is(ItemTags.WOOL)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(INTEGRITY, state.getValue(INTEGRITY) + 1), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1, 1);
            if (!player.getAbilities().instabuild) {
                player.getItemInHand(hand).shrink(1);
            }
            player.displayClientMessage(Component.literal(
                state.getValue(INTEGRITY) == 3 ? "Voile recousue." : "Voile rapiécée : encore un peu de laine."), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HOISTED, BLACK, INTEGRITY);
    }
}
