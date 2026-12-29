package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Tentacle;
import fr.gabinsimond.waterline.core.sea.Tentacle.Posture;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** Un tentacule. Sa racine est à la surface, au ras de la coque ; sa posture et ce qu'il vise viennent du combat. */
public final class KrakenArm extends Beast {

    private static final EntityDataAccessor<Integer> POSTURE =
        SynchedEntityData.defineId(KrakenArm.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> AIM =
        SynchedEntityData.defineId(KrakenArm.class, EntityDataSerializers.VECTOR3);

    /** Les morceaux qu'on frappe, de la surface à la pointe. Ils se chevauchent : pas de trou où un sabre passe. */
    private static final int PARTS = 9;
    private static final double LOWEST = 0.26;

    private final Tentacle shape = new Tentacle();

    // Ce qui suit ne sert qu'au serveur : sa place, dans le repère du navire.
    Kraken.Berth berth;
    Vector3d target;
    /** Quand il change d'idée. */
    long until;
    /** La vie qu'il avait en serrant : à la moitié, il lâche. */
    float gripped;

    public KrakenArm(EntityType<? extends KrakenArm> type, Level level) {
        super(type, level);
        BeastPart[] parts = new BeastPart[PARTS];
        for (int i = 0; i < PARTS; i++) {
            float wide = (float) Math.max(1.3, 2.2 * Tentacle.radius(reach(i)));
            parts[i] = new BeastPart(this, wide, Math.max(wide, 2.2f));
        }
        grow(parts);
    }

    private static double reach(int part) {
        return LOWEST + (1 - LOWEST) * part / (PARTS - 1);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(POSTURE, Posture.SUNK.ordinal());
        entityData.define(AIM, new Vector3f(8, 3, 0));
    }

    public Posture posture() {
        return isDeadOrDying() ? Posture.SUNK : Posture.values()[entityData.get(POSTURE)];
    }

    void take(Posture posture) {
        entityData.set(POSTURE, posture.ordinal());
    }

    /** @param at ce qu'il vise, dans le monde */
    void aim(Vector3d at) {
        entityData.set(AIM, new Vector3f((float) (at.x - getX()), (float) (at.y - getY()), (float) (at.z - getZ())));
    }

    public Vector3f aim() {
        return entityData.get(AIM);
    }

    public Tentacle shape() {
        return shape;
    }

    @Override
    boolean exposed() {
        return isAlive() && posture() != Posture.SUNK;
    }

    @Override
    protected void pose() {
        Vector3f aim = aim();
        shape.step(posture(), aim.x, aim.y, aim.z, tickCount, getId() * 1.7);
        for (int i = 0; i < PARTS; i++) {
            Vec3 at = rooted(shape.at(reach(i), 1));
            ((BeastPart) getParts()[i]).follow(at);
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SLIME_SQUISH;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_HURT;
    }

    @Override
    protected float getSoundVolume() {
        return 2;
    }

    @Override
    public float getVoicePitch() {
        return 0.55f;
    }
}
