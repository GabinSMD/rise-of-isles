package fr.gabinsimond.waterline.mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Une figure de proue, accrochée devant l'étrave. Un ornement : sans prise, elle n'accroche ni quai ni coque, et son
 * dessin déborde de son bloc.
 */
final class FigureheadBlock extends HorizontalDirectionalBlock {

    private static final VoxelShape NORTH = box(3, 0, 2, 13, 16, 16);
    private static final VoxelShape SOUTH = box(3, 0, 0, 13, 16, 14);
    private static final VoxelShape WEST = box(2, 0, 3, 16, 16, 13);
    private static final VoxelShape EAST = box(0, 0, 3, 14, 16, 13);

    FigureheadBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** Contre l'étrave, elle lui tourne le dos. Posée sur un pont, elle regarde où regarde celui qui la pose. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }
}
