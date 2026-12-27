package fr.gabinsimond.waterline.mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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

        boolean anchored = !ship.isStatic();
        ship.setStatic(anchored);
        player.displayClientMessage(Component.literal(
            anchored ? "Ancre mouillée." : "Ancre levée."), true);
        return InteractionResult.CONSUME;
    }
}
