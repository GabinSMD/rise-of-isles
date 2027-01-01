package fr.gabinsimond.waterline.mc.stow;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Un coffre de bord. Le commun garde son contenu en lui, le personnel n'est qu'une porte vers {@link LockerLedger}. */
final class StowBlock extends BaseEntityBlock {

    static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    static final BooleanProperty OPEN = BlockStateProperties.OPEN;

    /** Aucune ne ferme une face : un coffre ne bouche pas une brèche. */
    private static final VoxelShape[] CHEST = {Block.box(1, 0, 2, 15, 13, 14), Block.box(2, 0, 1, 14, 13, 15)};
    private static final VoxelShape[] LOCKER = {Block.box(2, 0, 4, 14, 9, 12), Block.box(4, 0, 2, 12, 9, 14)};

    final boolean shared;

    StowBlock(Properties properties, boolean shared) {
        super(properties);
        this.shared = shared;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (shared ? CHEST : LOCKER)[state.getValue(FACING).getAxis() == Direction.Axis.Z ? 0 : 1];
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return shared ? new CrewChest(pos, state) : new Locker(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : (where, pos, now, holder) -> {
            if (holder instanceof StowEntity stow) {
                stow.tick();
            }
        };
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.getBlockEntity(pos) instanceof Locker locker && placer instanceof Player player) {
            locker.assign(player);
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                 BlockHitResult hit) {
        if (player instanceof ServerPlayer sailor && level.getBlockEntity(pos) instanceof StowEntity stow) {
            stow.use(sailor);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof CrewChest chest) {
            Containers.dropContents(level, pos, chest);
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
