package fr.gabinsimond.waterline.mc.sea;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** La tête du kraken. Sa vie est celle du monstre ; on ne l'atteint que quand elle sort de l'eau. */
public final class KrakenHead extends Beast {

    /** Sa taille, par rapport à ses plans. */
    public static final float SCALE = 1.35f;

    /** De combien elle descend quand elle plonge. */
    private static final double DEEP = 30;
    private static final EntityDataAccessor<Boolean> SURFACED =
        SynchedEntityData.defineId(KrakenHead.class, EntityDataSerializers.BOOLEAN);

    private final BeastPart face;
    private final BeastPart mantle;
    private final BeastPart crest;
    private double depth = DEEP;
    private double depthO = DEEP;

    public KrakenHead(EntityType<? extends KrakenHead> type, Level level) {
        super(type, level);
        face = new BeastPart(this, 6.5f * SCALE, 5 * SCALE);
        mantle = new BeastPart(this, 8 * SCALE, 7 * SCALE);
        crest = new BeastPart(this, 5 * SCALE, 5 * SCALE);
        grow(face, mantle, crest);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SURFACED, false);
    }

    void surface(boolean up) {
        entityData.set(SURFACED, up);
    }

    public boolean surfaced() {
        return entityData.get(SURFACED) && !isDeadOrDying();
    }

    /** De combien elle est encore sous sa place, en blocs. */
    public double depth(float partial) {
        return Mth.lerp(partial, depthO, depth);
    }

    @Override
    boolean exposed() {
        return isAlive() && surfaced() && depth < 8;
    }

    @Override
    protected void pose() {
        depthO = depth;
        // Elle monte vite et freine en haut ; vaincue, elle s'enfonce lentement.
        depth += surfaced() ? -depth * 0.07 : (DEEP - depth) * (isDeadOrDying() ? 0.02 : 0.06);
        double back = Math.toRadians(getYRot());
        double bx = SCALE * Math.sin(back);
        double bz = -SCALE * Math.cos(back);
        face.follow(position().add(0, 2.2 * SCALE - depth, 0));
        mantle.follow(position().add(1.6 * bx, 7.8 * SCALE - depth, 1.6 * bz));
        crest.follow(position().add(4.2 * bx, 13 * SCALE - depth, 4.2 * bz));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.RAVAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 5;
    }

    @Override
    public float getVoicePitch() {
        return 0.5f;
    }
}
