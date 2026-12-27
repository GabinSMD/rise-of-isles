package fr.gabinsimond.waterline.mc.block;

import fr.gabinsimond.waterline.core.Propulsion;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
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
 * Le gouvernail. Cinq crans par bord, et la barre reste où on la laisse.
 *
 * <p>Une barre qui revient d'elle-même au milieu obligerait à rester devant elle ; une barre qui
 * tient sa position laisse le timonier aller border une voile, ce qui est exactement le genre de
 * va-et-vient qu'un équipage doit avoir à organiser.
 */
public class RudderBlock extends Block {

    private static final int NOTCHES = 5;
    private static final double STEP = Propulsion.MAX_RUDDER_ANGLE / NOTCHES;

    public RudderBlock(Properties properties) {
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
                "Ce gouvernail n'est monté sur aucun navire."), true);
            return InteractionResult.CONSUME;
        }

        RigAttachment rigging = ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new);
        double next = rigging.getRudderAngle() + (player.isShiftKeyDown() ? -STEP : STEP);
        rigging.setRudderAngle(next);

        double degrees = Math.toDegrees(rigging.getRudderAngle());
        String side = degrees > 0.5 ? "tribord" : degrees < -0.5 ? "bâbord" : "au milieu";
        player.displayClientMessage(Component.literal(
            String.format("Barre %s — %.0f°", side, Math.abs(degrees))), true);
        return InteractionResult.CONSUME;
    }
}
