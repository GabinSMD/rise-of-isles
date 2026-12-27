package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.mc.rig.Seat;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.valkyrienskies.mod.common.entity.ShipMountingEntity;

/**
 * La place du canonnier, derrière la culasse.
 *
 * <p>Aucun registre : la pièce se retrouve à partir du siège, sur le serveur comme sur le client.
 */
public final class GunnerSeat {

    private GunnerSeat() {}

    static void sit(ServerPlayer gunner, BlockPos cannon, Direction facing) {
        switch (Seat.take(gunner, cannon.relative(facing.getOpposite()), facing,
                Component.literal("Visez du regard, clic gauche pour tirer."))) {
            case BLOCKED -> CannonBlock.say(gunner, "Dégagez la place derrière la pièce.");
            case TAKEN -> CannonBlock.say(gunner, "Cette pièce a déjà son canonnier.");
            case SEATED -> { }
        }
    }

    /** La pièce que sert cette personne, ou vide si elle est assise ailleurs ou debout. */
    public static Optional<BlockPos> gunOf(Entity gunner) {
        if (!(gunner.getVehicle() instanceof ShipMountingEntity seat)) {
            return Optional.empty();
        }
        Level level = gunner.level();
        BlockPos place = seat.blockPosition();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState state = level.getBlockState(place.relative(side));
            if (state.is(GunneryRegistry.CANNON.get())
                    && state.getValue(CannonBlock.FACING) == side) {
                return Optional.of(place.relative(side));
            }
        }
        return Optional.empty();
    }
}
