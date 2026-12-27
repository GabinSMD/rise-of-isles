package fr.gabinsimond.waterline.mc.gunnery;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.entity.ShipMountingEntity;

/**
 * La place du canonnier, derrière la culasse.
 *
 * <p>Le siège est celui de Valkyrien Skies : la caméra suit alors le roulis du pont, et c'est tout
 * le geste. Il disparaît seul quand on se lève. Aucun registre : la pièce se retrouve à partir du
 * siège, sur le serveur comme sur le client.
 */
public final class GunnerSeat {

    private GunnerSeat() {}

    static void sit(ServerPlayer gunner, BlockPos cannon, Direction facing) {
        ServerLevel level = gunner.serverLevel();
        BlockPos place = cannon.relative(facing.getOpposite());
        if (!level.getBlockState(place).getCollisionShape(level, place).isEmpty()) {
            CannonBlock.say(gunner, "Dégagez la place derrière la pièce.");
            return;
        }
        if (!level.getEntitiesOfClass(ShipMountingEntity.class, new AABB(place),
                Entity::isVehicle).isEmpty()) {
            CannonBlock.say(gunner, "Cette pièce a déjà son canonnier.");
            return;
        }
        ShipMountingEntity seat = ValkyrienSkiesMod.SHIP_MOUNTING_ENTITY_TYPE.create(level);
        if (seat == null) {
            return;
        }
        seat.setPos(place.getX() + 0.5, place.getY() + 0.2, place.getZ() + 0.5);
        seat.setYRot(facing.toYRot());
        level.addFreshEntity(seat);
        gunner.startRiding(seat, true);
        CannonBlock.say(gunner, "Visez du regard, clic gauche pour tirer.");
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
