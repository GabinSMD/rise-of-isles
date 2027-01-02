package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.core.gunnery.LoadingCycle;
import fr.gabinsimond.waterline.core.gunnery.LoadingCycle.Stage;
import fr.gabinsimond.waterline.core.gunnery.Munition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * La pièce : un seul bloc, affût et tube. On la charge à la main, puis on s'assoit derrière.
 *
 * <p>Gargousse, boulet, main vide : trois clics droits, dans l'ordre que {@link LoadingCycle}
 * impose. {@code FACING} est le sens du tir.
 */
public class CannonBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 13, 15);

    public CannonBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    /** La bouche part devant le joueur qui pose : il est déjà à la place du canonnier. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                               CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CannonBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !tool(player.getMainHandItem())) {
            return InteractionResult.PASS; // un bloc en main se pose, il ne sert pas la pièce
        }
        if (player instanceof ServerPlayer gunner) {
            serve(gunner, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Vrai si cet objet en main sert la pièce. */
    public static boolean tool(ItemStack held) {
        return held.isEmpty() || held.is(GunneryRegistry.POWDER.get())
            || held.is(GunneryRegistry.SHOT.get());
    }

    /** Un geste du service, selon ce qu'on tient. Assis, on sert la pièce sans la regarder. */
    static void serve(ServerPlayer gunner, BlockPos pos) {
        ItemStack held = gunner.getMainHandItem();
        if (!tool(held) || !(gunner.level().getBlockEntity(pos) instanceof CannonBlockEntity gun)) {
            return;
        }
        if (held.is(GunneryRegistry.POWDER.get())) {
            handle(gunner, gun, gun.cycle().addCharge(), held, SoundEvents.SAND_PLACE);
        } else if (held.is(GunneryRegistry.SHOT.get())) {
            handle(gunner, gun, gun.cycle().loadShot(Munition.SOLID), held,
                SoundEvents.ANVIL_STEP);
        } else if (gun.cycle().stage() == Stage.FOUL) {
            handle(gunner, gun, gun.cycle().swab(), held, SoundEvents.WOOL_PLACE);
        } else if (GunnerSeat.gunOf(gunner).filter(pos::equals).isPresent()) {
            say(gunner, describe(gun.cycle()));
        } else {
            GunnerSeat.sit(gunner, pos, gun.getBlockState().getValue(FACING));
        }
    }

    private static void handle(ServerPlayer gunner, CannonBlockEntity gun, LoadingCycle.Step step,
                               ItemStack held, SoundEvent sound) {
        if (!step.accepted()) {
            say(gunner, "Refusé : " + step.refusal() + ".");
            return;
        }
        gun.advance(step.next());
        if (!gunner.getAbilities().instabuild && !held.isEmpty()) {
            held.shrink(1);
        }
        gunner.level().playSound(null, gun.getBlockPos(), sound, SoundSource.BLOCKS, 1.0f, 0.8f);
        say(gunner, describe(step.next()));
    }

    /** L'étape suivante, toujours : personne n'a à connaître l'ordre par cœur. */
    public static String describe(LoadingCycle cycle) {
        return switch (cycle.stage()) {
            case FOUL -> "Encrassé : main vide pour nettoyer.";
            case CLEAN -> "Propre : mettez une gargousse.";
            case CHARGED -> cycle.charges() + (cycle.charges() > 1 ? " gargousses" : " gargousse") + " sur 3 : une autre, ou le boulet.";
            case LOADED -> "Chargé : main vide pour s'asseoir et viser.";
        };
    }

    static void say(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }
}
