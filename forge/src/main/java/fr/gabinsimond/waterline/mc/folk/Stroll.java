package fr.gabinsimond.waterline.mc.folk;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * La promenade d'un habitant : quelques pas autour de sa place, une pause, un geste, un regard au passant ou au voisin.
 *
 * <p>Il ne pense que si un joueur est assez près pour le voir. Sinon il dort debout, et ne coûte rien.
 */
final class Stroll {

    private static final String HOME = "Place";
    private static final String LEASH = "Laisse";

    /** À cette distance d'un joueur, il s'anime. */
    private static final double SEEN = 44;

    /** À cette distance, il regarde qui passe ; d'encore plus près, il s'arrête, pour qu'on puisse lui parler. */
    private static final double NOTICE = 7;
    private static final double GREET = 3.5;

    private static final int WATCH = 20;

    /** Un trajet plus long que cela, en ticks, est un trajet bloqué. */
    private static final int LOST = 240;

    private static final double PACE = 0.5;

    private final Townsman one;
    private BlockPos home = BlockPos.ZERO;
    private int leash;

    private boolean seen;
    private int pause;
    private int walking;
    /** Combien de fois de suite il n'a trouvé nulle part où aller : derrière un étal, on n'essaie plus si souvent. */
    private int stuck;
    private LivingEntity watched;
    private int watching;

    Stroll(Townsman one) {
        this.one = one;
    }

    void around(BlockPos place, int length) {
        home = place.immutable();
        leash = length;
        if (leash > 0) {
            one.restrictTo(home, leash);
            one.setPathfindingMalus(BlockPathTypes.WATER, -1);
            one.getNavigation().setMaxVisitedNodesMultiplier(0.3f);
            pause = one.getRandom().nextInt(120);
        }
    }

    boolean on() {
        return leash > 0;
    }

    /** Vrai s'il peut ne rien faire du tout : personne ne le voit, et il a les pieds par terre. */
    boolean dozes() {
        return on() && !seen && one.onGround();
    }

    /** À chaque tick, éveillé ou non. */
    void watch() {
        if ((one.tickCount + one.getId()) % WATCH != 0) {
            return;
        }
        boolean now = one.level().hasNearbyAlivePlayer(one.getX(), one.getY(), one.getZ(), SEEN);
        if (!now && seen) {
            one.getNavigation().stop();
            one.setDeltaMovement(Vec3.ZERO);
        }
        seen = now;
        // Poussé à l'eau ou tombé d'un toit : il revient chez lui.
        Vec3 place = Vec3.atBottomCenterOf(home);
        if (one.isInWater() || Math.abs(one.getY() - place.y) > leash + 2
                || one.position().distanceToSqr(place) > (leash + 5) * (leash + 5)) {
            one.getNavigation().stop();
            one.teleportTo(place.x, place.y + 0.1, place.z);
        }
    }

    /** Quand il est éveillé et que personne ne lui parle. */
    void tick() {
        RandomSource chance = one.getRandom();
        if (!one.getNavigation().isDone()) {
            if (++walking > LOST) {
                one.getNavigation().stop();
            }
            return;
        }
        walking = 0;
        look(chance);
        if (chance.nextInt(160) == 0 && !one.getMainHandItem().isEmpty()) {
            one.swing(InteractionHand.MAIN_HAND);
        }
        if (--pause > 0) {
            return;
        }
        if (one.level().getNearestPlayer(one, GREET) != null) {
            pause = 30;
            return;
        }
        boolean went = walk();
        stuck = went ? 0 : Math.min(stuck + 1, 6);
        pause = went ? 50 + chance.nextInt(170) : 40 * (1 + stuck) + chance.nextInt(60);
    }

    /** Le passant d'abord, sinon un voisin de temps en temps. */
    private void look(RandomSource chance) {
        if (--watching <= 0) {
            watched = null;
            watching = 20;
            Player near = one.level().getNearestPlayer(one, NOTICE);
            if (near != null) {
                watched = near;
            } else if (chance.nextInt(4) == 0) {
                List<Townsman> around = one.level().getEntitiesOfClass(Townsman.class, one.getBoundingBox().inflate(4, 1, 4),
                    other -> other != one);
                watched = around.isEmpty() ? null : around.get(chance.nextInt(around.size()));
                watching = 40 + chance.nextInt(60);
            }
        }
        if (watched != null && watched.isAlive()) {
            one.getLookControl().setLookAt(watched, 20, 20);
        }
    }

    private boolean walk() {
        Vec3 to = LandRandomPos.getPos(one, Math.max(2, leash), Math.min(3, leash));
        if (to == null) {
            return false;
        }
        Path path = one.getNavigation().createPath(to.x, to.y, to.z, 0);
        // Un détour par toute la ville pour trois pas, non.
        if (path == null || !path.canReach() || path.getNodeCount() < 2 || path.getNodeCount() > 3 * leash + 4) {
            return false;
        }
        for (int i = 0; i < path.getNodeCount(); i++) {
            if (!path.getNodePos(i).closerThan(home, leash + 2)) {
                return false;
            }
        }
        return one.getNavigation().moveTo(path, PACE);
    }

    void save(CompoundTag tag) {
        if (on()) {
            tag.putLong(HOME, home.asLong());
            tag.putInt(LEASH, leash);
        }
    }

    void load(CompoundTag tag) {
        if (tag.contains(LEASH)) {
            around(BlockPos.of(tag.getLong(HOME)), tag.getInt(LEASH));
        }
    }
}
