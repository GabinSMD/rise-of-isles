package fr.gabinsimond.waterline.mc.block;

import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.rig.HelmAssembler;
import fr.gabinsimond.waterline.mc.rig.Helmsman;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/** La barre : elle fait naître le navire, elle le mène, et elle le rend au monde. */
public class HelmBlock extends HorizontalDirectionalBlock {

    public HelmBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** L'avant du navire : devant la roue, dont la face est tournée vers le timonier. */
    public static Direction ahead(BlockState helm) {
        return helm.getValue(FACING).getOpposite();
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide || !(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }

        LoadedServerShip existing = VSGameUtilsKt.getLoadedShipManagingPos(server, pos);
        if (existing != null) {
            if (!player.isShiftKeyDown()) {
                // Prendre la barre, c'est devenir maître du navire. À quai, HavenGuard l'a déjà
                // refusé à qui n'est pas du bord ; au large, c'est une prise.
                CrewLedger ledger = CrewLedger.of(server.getServer());
                if (ledger.isWreck(existing.getId())) {
                    player.displayClientMessage(Component.literal(
                        "Cette épave ne répond plus à la barre."), true);
                    return InteractionResult.CONSUME;
                }
                boolean mine = ledger.masterOf(existing.getId())
                    .filter(master -> ledger.roster().together(master, player.getUUID()))
                    .isPresent();
                ledger.take(existing.getId(), player.getUUID());
                Helmsman.sit((ServerPlayer) player, pos, !mine);
                return InteractionResult.CONSUME;
            }
            String refusal = HelmAssembler.disassemble(server, existing).orElse(null);
            player.displayClientMessage(Component.literal(
                refusal == null ? "Navire désassemblé." : refusal), true);
            return InteractionResult.CONSUME;
        }

        Optional<Set<BlockPos>> structure =
            HelmAssembler.gather(server, pos, HelmAssembler.DEFAULT_LIMIT);
        if (structure.isEmpty()) {
            player.displayClientMessage(Component.literal(
                "La coque touche encore le sol ou le quai. Laissez un bloc de vide autour."), true);
            return InteractionResult.CONSUME;
        }

        ServerShip ship = ShipAssembler.assembleToShip(server, structure.get(), 1.0);
        CrewLedger.of(server.getServer()).take(ship.getId(), player.getUUID());
        player.displayClientMessage(Component.literal(
            "Navire " + ship.getId() + " assemblé — " + structure.get().size() + " blocs"), true);
        return InteractionResult.CONSUME;
    }
}
