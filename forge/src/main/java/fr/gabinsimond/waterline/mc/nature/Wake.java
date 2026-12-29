package fr.gabinsimond.waterline.mc.nature;

import fr.gabinsimond.waterline.core.sea.Escort;
import fr.gabinsimond.waterline.core.sea.Pilot;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Vector3dc;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** Un navire qui fait route, vu par une bête qui le suit. */
record Wake(LoadedServerShip ship, double x, double z, double heading, double speed) {

    /** En dessous, en blocs par seconde, il dérive : il n'y a pas de vague d'étrave à prendre. */
    private static final double UNDERWAY = 1;

    /** Vitesse du navire en blocs par tour de jeu. */
    private static Wake of(LoadedServerShip ship) {
        Vector3dc at = ship.getTransform().getPositionInWorld();
        Vector3dc way = ship.getVelocity();
        return new Wake(ship, at.x(), at.z(), Pilot.bearing(way.x(), way.z()), Math.hypot(way.x(), way.z()) / 20);
    }

    boolean underway() {
        return speed * 20 > UNDERWAY;
    }

    static Optional<Wake> of(ServerLevel level, long id) {
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (ship.getId() == id) {
                return Optional.of(of(ship));
            }
        }
        return Optional.empty();
    }

    /** Le navire en route le plus proche, à moins de {@code reach} blocs. */
    static Optional<Wake> near(ServerLevel level, double x, double z, double reach) {
        String dimension = VSGameUtilsKt.getDimensionId(level);
        Wake best = null;
        double least = reach;
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            Wake one = of(ship);
            double far = Math.hypot(one.x - x, one.z - z);
            if (far < least && one.underway() && dimension.equals(ship.getChunkClaimDimension())) {
                best = one;
                least = far;
            }
        }
        return Optional.ofNullable(best);
    }

    double[] station(double ahead, double abeam) {
        return Escort.station(x, z, heading, ahead, abeam);
    }

    double halfLength() {
        AABBic box = ship.getShipAABB();
        return box == null ? 8 : Math.max(box.maxX() - box.minX(), box.maxZ() - box.minZ()) / 2.0;
    }

    double halfBeam() {
        AABBic box = ship.getShipAABB();
        return box == null ? 4 : Math.min(box.maxX() - box.minX(), box.maxZ() - box.minZ()) / 2.0;
    }

    /** L'eau sous la surface, en blocs. Nulle à terre, et là où rien n'est chargé. */
    static int depth(ServerLevel level, double x, double z) {
        BlockPos top = BlockPos.containing(x, level.getSeaLevel() - 1, z);
        if (!level.isPositionEntityTicking(top) || !level.getFluidState(top).is(FluidTags.WATER)) {
            return 0;
        }
        return level.getSeaLevel() - level.getHeight(Heightmap.Types.OCEAN_FLOOR, top.getX(), top.getZ());
    }
}
