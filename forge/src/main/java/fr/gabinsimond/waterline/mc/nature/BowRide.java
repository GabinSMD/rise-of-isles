package fr.gabinsimond.waterline.mc.nature;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.phys.Vec3;

/**
 * Un dauphin prend la vague d'étrave et saute devant le navire. Ceux de Minecraft ne suivent que les canots : ils ne
 * voient pas les nôtres.
 */
final class BowRide extends Goal {

    private static final double SEEN = 56;
    private static final int LONG = 20 * 100;
    private static final int REST = 20 * 60;

    private final Dolphin dolphin;
    /** Sa place dans le banc : de quel bord, et à quelle distance. */
    private final int rank;
    private long ship;
    private int until;
    private int rested;

    BowRide(Dolphin dolphin) {
        this.dolphin = dolphin;
        rank = Math.floorMod(dolphin.getId(), 6);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private ServerLevel level() {
        return (ServerLevel) dolphin.level();
    }

    @Override
    public boolean canUse() {
        if ((dolphin.tickCount + dolphin.getId()) % 10 != 0 || dolphin.tickCount < rested || !dolphin.isInWater()
                || dolphin.getMoistnessLevel() < 1200) {
            return false;
        }
        Wake wake = Wake.near(level(), dolphin.getX(), dolphin.getZ(), SEEN).orElse(null);
        if (wake == null) {
            return false;
        }
        ship = wake.ship().getId();
        return true;
    }

    @Override
    public void start() {
        until = dolphin.tickCount + LONG + dolphin.getRandom().nextInt(400);
        dolphin.getNavigation().stop();
    }

    @Override
    public boolean canContinueToUse() {
        return dolphin.tickCount < until && dolphin.getAirSupply() > 0 && Wake.of(level(), ship)
            .filter(wake -> wake.underway() && dolphin.distanceToSqr(wake.x(), dolphin.getY(), wake.z()) < 90 * 90)
            .isPresent();
    }

    @Override
    public void stop() {
        rested = dolphin.tickCount + REST;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Wake wake = Wake.of(level(), ship).orElse(null);
        if (wake == null) {
            return;
        }
        int side = rank % 2 == 0 ? 1 : -1;
        double[] goal = wake.station(wake.halfLength() + 1 + rank * 1.4, side * (wake.halfBeam() + 1.5 + rank / 2));
        Vec3 gap = new Vec3(goal[0] - dolphin.getX(), 0, goal[1] - dolphin.getZ());
        double far = gap.length();
        double closing = Math.min(0.42, far * 0.07);
        Vec3 way = new Vec3(wake.speed() * Math.sin(wake.heading()), 0, -wake.speed() * Math.cos(wake.heading()))
            .add(far < 0.05 ? Vec3.ZERO : gap.scale(closing / far));
        if (Wake.depth(level(), dolphin.getX() + way.x * 12, dolphin.getZ() + way.z * 12) < 4) {
            until = 0; // haut-fond : il laisse filer le navire
            return;
        }
        double rise = dolphin.getDeltaMovement().y;
        if (dolphin.isInWater()) {
            double wanted = level().getSeaLevel() - 1.9;
            rise = Mth.clamp((wanted - dolphin.getY()) * 0.12, -0.22, 0.22);
            if (far < 14 && (dolphin.tickCount + rank * 13) % 54 == 0) {
                rise = 0.62; // le saut : la pesanteur fait le reste
                dolphin.playSound(SoundEvents.DOLPHIN_JUMP, 1, 1);
            } else if (dolphin.getDeltaMovement().y > 0.3) {
                rise = dolphin.getDeltaMovement().y; // il monte encore vers la surface
            }
        }
        dolphin.setDeltaMovement(way.x, rise, way.z);
        dolphin.hasImpulse = true;
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        dolphin.setYRot(Mth.approachDegrees(dolphin.getYRot(), yaw, 12));
        dolphin.yBodyRot = dolphin.getYRot();
        dolphin.yHeadRot = dolphin.getYRot();
        dolphin.setXRot((float) -Math.toDegrees(Math.atan2(rise, Math.max(0.15, way.horizontalDistance()))));
    }
}
