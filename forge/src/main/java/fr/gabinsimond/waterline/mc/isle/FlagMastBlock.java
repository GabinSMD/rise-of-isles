package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.mc.season.GreatFlag;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Le mât d'une île : nu si elle est libre, sinon il porte le grand pavillon de qui la tient. Clic droit : la couronne des mers. */
public class FlagMastBlock extends Block implements EntityBlock {

    /** Les couleurs des équipages, dans l'ordre où on les donne. {@code NONE} : île libre. */
    public enum Flag implements StringRepresentable {
        NONE("none", 0xFFE6D4A8), RED("red", 0xFFC0392B), BLUE("blue", 0xFF4A86D0),
        GREEN("green", 0xFF4E9A4E), ORANGE("orange", 0xFFD9953A), PURPLE("purple", 0xFF8E57B5),
        CYAN("cyan", 0xFF2FA6A6), YELLOW("yellow", 0xFFE8CF4A), BLACK("black", 0xFF2B2B33),
        WHITE("white", 0xFFF2F2F2), MAGENTA("magenta", 0xFFC45BB8), LIME("lime", 0xFF9AD04A),
        BROWN("brown", 0xFF8A5A35);

        private final String id;
        private final int argb;

        Flag(String id, int argb) {
            this.id = id;
            this.argb = argb;
        }

        /** La couleur d'un équipage, la même partout : mât, carte et classement. */
        static Flag of(int crew) {
            Flag[] all = values();
            return crew <= 0 ? NONE : all[1 + (crew - 1) % (all.length - 1)];
        }

        int argb() {
            return argb;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final EnumProperty<Flag> FLAG = EnumProperty.create("flag", Flag.class);

    private static final VoxelShape SHAPE = Block.box(5, 0, 5, 11, 16, 11);

    public FlagMastBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FLAG, Flag.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FLAG);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GreatFlag(pos, state);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                               CollisionContext context) {
        return SHAPE;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer sailor) {
            Isles.show(sailor, "", true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
