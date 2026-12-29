package fr.gabinsimond.waterline.mc.block;

import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.hands.Hands;
import fr.gabinsimond.waterline.mc.isle.IsleGuard;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.rig.HelmAssembler;
import fr.gabinsimond.waterline.mc.rig.Helmsman;
import fr.gabinsimond.waterline.mc.sea.Voyages;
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
                String held = Voyages.refusesHelm(server, existing.getId()).orElse(null);
                if (held != null) {
                    player.displayClientMessage(Component.literal(held), true);
                    return InteractionResult.CONSUME;
                }
                Voyages.taken((ServerPlayer) player, existing.getId());
                boolean mine = ledger.masterOf(existing.getId())
                    .filter(master -> ledger.roster().together(master, player.getUUID()))
                    .isPresent();
                ledger.take(existing.getId(), player.getUUID());
                Hands.follow((ServerPlayer) player, existing.getId());
                Helmsman.sit((ServerPlayer) player, pos, !mine);
                return InteractionResult.CONSUME;
            }
            // Sinon une coque rendue au monde chez l'ennemi y ferait un mur que lui seul pourrait bâtir.
            String refusal = IsleGuard.atHome((ServerPlayer) player,
                    BlockPos.containing(VSGameUtilsKt.toWorldCoordinates(server, pos.getCenter())))
                ? IsleJournal.unrecorded(() -> HelmAssembler.disassemble(server, existing)).orElse(null)
                : "Impossible : cette île est à un autre équipage.";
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

        if (!structure.get().stream().allMatch(part -> IsleGuard.atHome((ServerPlayer) player, part))) {
            player.displayClientMessage(Component.literal(
                "Cette île est à un autre équipage : on n'y prend pas la mer avec ses murs."), true);
            return InteractionResult.CONSUME;
        }

        // Un navire lancé n'est pas un dégât : remettre l'île en état ne doit pas le bâtir en double.
        ServerShip ship = IsleJournal.unrecorded(
            () -> ShipAssembler.assembleToShip(server, structure.get(), 1.0));
        CrewLedger.of(server.getServer()).take(ship.getId(), player.getUUID());
        Hands.follow((ServerPlayer) player, ship.getId());
        player.displayClientMessage(Component.literal(
            "Navire " + ship.getId() + " assemblé — " + structure.get().size() + " blocs"), true);
        return InteractionResult.CONSUME;
    }
}
