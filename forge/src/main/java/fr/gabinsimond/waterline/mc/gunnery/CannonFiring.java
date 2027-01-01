package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.core.gunnery.Aim;
import fr.gabinsimond.waterline.core.gunnery.Calibre;
import fr.gabinsimond.waterline.core.gunnery.GunSpec;
import fr.gabinsimond.waterline.core.gunnery.LoadingCycle;
import fr.gabinsimond.waterline.core.gunnery.Munition;
import fr.gabinsimond.waterline.core.gunnery.Muzzle;
import fr.gabinsimond.waterline.core.gunnery.Penetration;
import fr.gabinsimond.waterline.core.gunnery.Vec3;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.quest.Quests;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** La mise à feu : visée, vitesse de départ, fumée. */
public final class CannonFiring {

    /**
     * La seule pièce du jeu, pour commencer : douze livres, tube moyen. Avec trois gargousses elle
     * perce la muraille jusqu'à une soixantaine de blocs, avec une seule jusqu'à une trentaine.
     */
    public static final GunSpec PIECE = new GunSpec(Calibre.MEDIUM, 2);

    /** Du centre du bloc à la bouche. */
    public static final double MUZZLE = 1.3;

    /** Le reste, étrave et poupe, est trop étroit pour être visé. */
    private static final double LENGTH_AIMED_AT = 0.6;

    private CannonFiring() {}

    /**
     * Où pointe un canonnier du jeu : la flottaison, quelque part sur la longueur. Toujours au milieu, il ne noyait
     * jamais que la cale centrale, et un grand navire ne coulait plus.
     *
     * @param spread de combien le coup peut monter au-dessus de l'eau, en blocs
     */
    public static Vec3 waterline(ServerLevel level, LoadedServerShip foe, double spread) {
        var random = level.getRandom();
        var yard = foe.getShipAABB();
        double x = (yard.minX() + yard.maxX() + 1) / 2.0;
        double z = (yard.minZ() + yard.maxZ() + 1) / 2.0;
        double along = LENGTH_AIMED_AT * (random.nextDouble() - 0.5);
        if (yard.maxX() - yard.minX() > yard.maxZ() - yard.minZ()) {
            x += along * (yard.maxX() - yard.minX());
        } else {
            z += along * (yard.maxZ() - yard.minZ());
        }
        Vec3 at = Vectors.point(foe.getTransform().getShipToWorld(), new Vec3(x, yard.minY(), z));
        return new Vec3(at.x(), level.getSeaLevel() - 0.3 + spread * random.nextDouble(), at.z());
    }

    /** Ce que demande le canonnier assis. */
    public static void order(ServerPlayer gunner, boolean trigger) {
        if (trigger) {
            pull(gunner);
        } else {
            GunnerSeat.gunOf(gunner).ifPresent(pos -> CannonBlock.serve(gunner, pos));
        }
    }

    /** Le joueur assis derrière une pièce appuie sur la détente. Tout se vérifie ici. */
    private static void pull(ServerPlayer gunner) {
        BlockPos pos = GunnerSeat.gunOf(gunner).orElse(null);
        ServerLevel level = gunner.serverLevel();
        if (pos == null || !(level.getBlockEntity(pos) instanceof CannonBlockEntity gun)) {
            return;
        }
        if (HavenGuard.inHaven(level, pos)) {
            CannonBlock.say(gunner, "On ne tire pas depuis un port. Prenez le large.");
            return;
        }
        LoadingCycle.Step step = gun.cycle().fire(level.getGameTime(), PIECE);
        if (!step.accepted()) {
            CannonBlock.say(gunner, "Refusé : " + step.refusal() + ".");
            return;
        }
        gun.advance(step.next());
        Direction facing = gun.getBlockState().getValue(CannonBlock.FACING);
        fire(level, pos, facing, aim(gunner, facing), step.fired().charges(), gunner);
        Quests.fired(gunner);
    }

    /**
     * Le regard, relatif à la pièce. Assis sur un navire, le joueur regarde dans le repère du pont :
     * quand le pont roule, la visée monte et descend avec lui.
     */
    public static Aim aim(Entity gunner, Direction facing) {
        double right = Mth.wrapDegrees(gunner.getYRot() - facing.toYRot());
        return Aim.clamped(Math.toRadians(-gunner.getXRot()), Math.toRadians(right));
    }

    private static void fire(ServerLevel level, BlockPos pos, Direction facing, Aim aim,
                             int charges, Entity gunner) {
        Vec3 axis = new Vec3(facing.getStepX(), 0, facing.getStepZ());
        Vec3 direction = aim.direction(axis, Vec3.UP);
        Vec3 muzzle = new Vec3(pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5)
            .plus(direction.scale(MUZZLE));
        Vec3 velocity = Vec3.ZERO;
        Vec3 spin = Vec3.ZERO;
        Vec3 arm = Vec3.ZERO;
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship != null) {
            var toWorld = ship.getTransform().getShipToWorld();
            direction = Vectors.direction(toWorld, direction);
            muzzle = Vectors.point(toWorld, muzzle);
            velocity = Vectors.core(ship.getVelocity());
            spin = Vectors.core(ship.getAngularVelocity());
            arm = muzzle.minus(Vectors.core(ship.getTransform().getPositionInWorld()));
        }
        shoot(level, muzzle, direction, charges, velocity, spin, arm, gunner);
    }

    /** Un coup au but, sans pièce : l'essai automatique s'en sert. {@code gunner} peut être nul. */
    public static void fire(ServerLevel level, net.minecraft.world.phys.Vec3 from,
                            net.minecraft.world.phys.Vec3 direction, int charges, Entity gunner) {
        shoot(level, Vectors.core(from), Vectors.core(direction), charges,
            Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, gunner);
    }

    /**
     * Le coup d'une pièce sans joueur, pointée par {@code Gunlayer} : son canonnier vise moins bien qu'un tube.
     *
     * @param captain le joueur pour qui il tire, ou {@code null}
     */
    public static void volley(ServerLevel level, Vec3 muzzle, Vec3 direction, int charges, double error, Vec3 drift,
                              Entity captain) {
        shoot(level, muzzle, Muzzle.scatter(direction, error, ThreadLocalRandom.current()), charges, drift,
            Vec3.ZERO, Vec3.ZERO, captain);
    }

    private static void shoot(ServerLevel level, Vec3 muzzle, Vec3 direction, int charges,
                              Vec3 velocity, Vec3 spin, Vec3 arm, Entity gunner) {
        Vec3 scattered = Muzzle.scatter(direction, PIECE.dispersion(),
            ThreadLocalRandom.current());
        CannonballEntity.launch(level, muzzle, Muzzle.launchVelocity(scattered,
                PIECE.muzzleVelocity(charges), velocity, spin, arm),
            new Penetration.Projectile(PIECE.calibre().shotMass(), Munition.SOLID), gunner);
        for (int i = 0; i < 6; i++) {
            Vec3 puff = muzzle.plus(scattered.scale(0.4 * i));
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, puff.x(), puff.y(), puff.z(),
                2, 0.15, 0.1, 0.15, 0.01);
        }
        level.sendParticles(ParticleTypes.FLAME, muzzle.x(), muzzle.y(), muzzle.z(),
            12, 0.1, 0.1, 0.1, 0.06);
        level.playSound(null, muzzle.x(), muzzle.y(), muzzle.z(), SoundEvents.GENERIC_EXPLODE,
            SoundSource.BLOCKS, 4.0f, 1.2f);
    }
}
