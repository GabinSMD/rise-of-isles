package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Trail;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Le serpent de mer. Sa place est celle de sa tête ; le corps suit son chemin. */
public final class SeaSerpent extends Beast {

    /** Sa longueur derrière la tête, en blocs. */
    public static final double LENGTH = 46;

    private static final int PARTS = 13;
    private static final EntityDataAccessor<Boolean> GAPING =
        SynchedEntityData.defineId(SeaSerpent.class, EntityDataSerializers.BOOLEAN);

    private final Trail trail = new Trail(LENGTH + 4);
    /** Il s'en va, ou il coule. Ne sert qu'au serveur. */
    boolean diving;

    public SeaSerpent(EntityType<? extends SeaSerpent> type, Level level) {
        super(type, level);
        BeastPart[] parts = new BeastPart[PARTS];
        for (int i = 0; i < PARTS; i++) {
            float wide = i == 0 ? 3.6f : (float) (3 * girth(back(i)));
            parts[i] = new BeastPart(this, Math.max(1.6f, wide), Math.max(1.8f, wide));
        }
        grow(parts);
    }

    /** Où est le milieu d'un morceau, derrière la tête. */
    private static double back(int part) {
        return LENGTH * part / PARTS;
    }

    /** Son épaisseur, de 1 au cou à presque rien au bout de la queue. */
    public static double girth(double back) {
        double u = back / LENGTH;
        return (0.86 + 0.14 * Math.min(1, u * 5)) * Math.min(1, 0.22 + 1.5 * (1 - u));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(GAPING, false);
    }

    void gape(boolean open) {
        entityData.set(GAPING, open);
    }

    public boolean gaping() {
        return entityData.get(GAPING) || isDeadOrDying();
    }

    public Trail trail() {
        return trail;
    }

    @Override
    boolean exposed() {
        return isAlive() && !diving;
    }

    @Override
    protected void pose() {
        if (!level().isClientSide && (diving || isDeadOrDying())) {
            setPos(getX(), getY() - (isDeadOrDying() ? 0.25 : 0.5), getZ());
        }
        trail.lead(getX(), getY(), getZ());
        for (int i = 0; i < PARTS; i++) {
            double[] at = trail.at(back(i));
            ((BeastPart) getParts()[i]).follow(new Vec3(at[0], at[1], at[2]));
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ELDER_GUARDIAN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENDER_DRAGON_GROWL;
    }

    @Override
    protected float getSoundVolume() {
        return 4;
    }

    @Override
    public float getVoicePitch() {
        return 0.6f;
    }
}
