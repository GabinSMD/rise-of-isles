package fr.gabinsimond.waterline.mc.block;

import fr.gabinsimond.waterline.mc.gunnery.Shipwrecks;
import fr.gabinsimond.waterline.mc.mooring.Barques;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * L'ancre immobilise le navire en le rendant statique.
 *
 * <p>Une force de rappel vers un point lutterait toujours contre la houle : elle oscille, puis
 * elle diverge. Le corps statique immobilise exactement, sans coût. Le prix est qu'un navire
 * mouillé ne gîte plus — acceptable, et même juste : une coque à l'ancre est tenue.
 *
 * <p>Accroupi, on y met la barque du navire à l'eau.
 */
public class AnchorBlock extends Block {

    public AnchorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide || !(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(server, pos);
        if (ship == null) {
            player.displayClientMessage(Component.literal(
                "Cette ancre n'est montée sur aucun navire."), true);
            return InteractionResult.CONSUME;
        }

        if (player.isShiftKeyDown() && player instanceof ServerPlayer sailor) {
            Barques.board(sailor, ship);
            return InteractionResult.CONSUME;
        }

        boolean anchored = !ship.isStatic();
        if (anchored && Roads.within(server, ship) && Shipwrecks.underFire(ship.getId(), server.getGameTime())) {
            player.displayClientMessage(Component.literal(
                "On vous tire dessus : pas de refuge dans la rade avant trente secondes."), true);
            return InteractionResult.CONSUME;
        }
        ship.setStatic(anchored);
        player.displayClientMessage(anchored
            ? Component.literal("Ancre mouillée. ").append(Component.keybind("key.sneak"))
                .append(" + clic sur l'ancre, mains vides : mettre la barque à l'eau.")
            : Component.literal("Ancre levée."), true);
        return InteractionResult.CONSUME;
    }
}
