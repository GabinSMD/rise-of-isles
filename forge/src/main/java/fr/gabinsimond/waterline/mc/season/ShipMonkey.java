package fr.gabinsimond.waterline.mc.season;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Le singe de gabier. Chaque client fait vivre le sien : le serveur n'en sait rien.
 *
 * <p>On ne peut ni le viser, ni le toucher, ni buter dedans. Il monte sur l'épaule dès que son maître nage,
 * vole, tient la barre ou s'accroupit : il ne trahit jamais qui se cache.
 */
public final class ShipMonkey extends Entity {

    private static final double NEAR = 1.7;
    private static final double FAR = 2.8;
    private static final double LOST = 12;
    private static final int PATIENCE = 40;

    public final WalkAnimationState walk = new WalkAnimationState();
    private UUID master;
    private boolean perched = true;
    private boolean walking;
    private int calm;
    private int aloft;
    private int stuck;
    private int still;

    /** De zéro, debout, à un, assis. */
    private float seated;
    private float seatedBefore;

    public ShipMonkey(EntityType<ShipMonkey> type, Level level) {
        super(type, level);
        setMaxUpStep(0.6f);
    }

    public void follow(Player player) {
        master = player.getUUID();
        moveTo(player.getX(), player.getY(), player.getZ(), player.yBodyRot, 0);
    }

    public Player master() {
        return master == null ? null : level().getPlayerByUUID(master);
    }

    public boolean perched() {
        return perched;
    }

    public float seated(float partial) {
        return Mth.lerp(partial, seatedBefore, seated);
    }

    @Override
    public void tick() {
        Player player = level().isClientSide ? master() : null;
        if (player == null || player.isRemoved()) {
            discard();
            return;
        }
        super.tick();
        seatedBefore = seated;
        aloft = player.onGround() ? 0 : aloft + 1;
        boolean needed = aloft > 12 || player.isPassenger() || player.isInWater() || player.isCrouching()
            || player.isSleeping() || player.isFallFlying() || player.isSpectator()
            || player.getPose() == Pose.SWIMMING;
        calm = needed || !player.onGround() ? 0 : calm + 1;
        if (perched) {
            ride(player);
        } else {
            run(player, needed);
        }
        seated = Mth.approach(seated, !perched && still > PATIENCE ? 1 : 0, 0.15f);
    }

    private void ride(Player player) {
        setPos(player.position());
        setYRot(player.yBodyRot);
        setDeltaMovement(Vec3.ZERO);
        walk.update(0, 0.4f);
        still = 0;
        if (calm > 15) {
            perched = false;
            Vec3 side = Vec3.directionFromRotation(0, player.yBodyRot - 90).scale(0.15);
            setDeltaMovement(side.x, 0.25, side.z);
        }
    }

    private void run(Player player, boolean needed) {
        Vec3 way = player.position().subtract(position());
        double distance = way.horizontalDistance();
        if (needed || distance > LOST || Math.abs(way.y) > 3.5 || stuck > PATIENCE) {
            perched = true;
            stuck = 0;
            return;
        }
        walking = distance > (walking ? NEAR : FAR);
        Vec3 pace = getDeltaMovement();
        double drop = onGround() && pace.y < 0 ? -0.08 : pace.y - 0.08;
        if (walking) {
            double speed = Mth.clamp(0.1 + (distance - NEAR) * 0.07, 0.1, 0.45) / distance;
            setDeltaMovement(way.x * speed, horizontalCollision && onGround() ? 0.45 : drop, way.z * speed);
        } else {
            setDeltaMovement(pace.x * 0.5, drop, pace.z * 0.5);
        }
        double x = getX();
        double z = getZ();
        move(MoverType.SELF, getDeltaMovement());
        double gone = Math.hypot(getX() - x, getZ() - z);
        walk.update(Math.min(1, (float) gone * 5), 0.4f);
        stuck = walking && gone < 0.02 ? stuck + 1 : 0;
        still = walking ? 0 : still + 1;
        if (distance > 0.3) {
            float aim = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
            setYRot(Mth.approachDegrees(getYRot(), aim, walking ? 30 : 6));
        }
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
