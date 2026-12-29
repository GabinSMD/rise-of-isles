package fr.gabinsimond.waterline.mc.quest;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Un crabe : petit, gros, ou géant, qui tient tout un couloir. Il marche de côté, comme il se doit. */
public class Crab extends Monster {

    /** L'échelle, la vie et le coup de chaque taille. */
    private static final float[] SCALE = {0.7f, 1.3f, 2.6f};
    private static final double[] HEALTH = {8, 22, 90};
    private static final double[] BLOW = {2, 4, 7};
    private static final double[] SPEED = {0.30, 0.25, 0.22};

    private static final EntityDataAccessor<Integer> SIZE =
        SynchedEntityData.defineId(Crab.class, EntityDataSerializers.INT);

    /** Côté client : ce qui reste du coup de pince en cours. */
    private int snap;

    public Crab(EntityType<? extends Crab> type, Level level) {
        super(type, level);
        xpReward = 3;
    }

    static AttributeSupplier.Builder attributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, HEALTH[0]).add(Attributes.ATTACK_DAMAGE, BLOW[0])
            .add(Attributes.MOVEMENT_SPEED, SPEED[0]).add(Attributes.FOLLOW_RANGE, 14).add(Attributes.ARMOR, 2);
    }

    void grow(int size) {
        int now = Mth.clamp(size, 0, SCALE.length - 1);
        entityData.set(SIZE, now);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH[now]);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(BLOW[now]);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SPEED[now]);
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(now * 0.45);
        setHealth(getMaxHealth());
        refreshDimensions();
    }

    /** 0 pour un petit, 1 pour un gros, 2 pour un géant. */
    public int size() {
        return entityData.get(SIZE);
    }

    public float bulk() {
        return SCALE[size()];
    }

    public int snap() {
        return snap;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SIZE, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return super.getDimensions(pose).scale(bulk());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15, false));
        goalSelector.addGoal(2, new MoveTowardsRestrictionGoal(this, 1));
        goalSelector.addGoal(3, new RandomStrollGoal(this, 0.8, 60));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 6));
        targetSelector.addGoal(0, new HurtByTargetGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, this::minds));
    }

    private boolean minds(LivingEntity who) {
        return who instanceof ServerPlayer player && Hunts.minds(this, player);
    }

    @Override
    public boolean doHurtTarget(Entity victim) {
        level().broadcastEntityEvent(this, (byte) 4);
        playSound(SoundEvents.SHEEP_SHEAR, 0.6f, 1.5f - size() * 0.4f);
        return super.doHurtTarget(victim);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 4) {
            snap = 8;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (snap > 0) {
            snap--;
        }
    }

    @Override
    public MobType getMobType() {
        return MobType.ARTHROPOD;
    }

    /** En mode paisible, il ne fait pas mal, mais la quête reste faisable. */
    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    /** Dans l'eau comme sur le sable. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.TURTLE_EGG_CRACK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TURTLE_EGG_BREAK;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.SPIDER_STEP, 0.12f, 1.6f - size() * 0.4f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Taille", size());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        float health = getHealth();
        grow(tag.getInt("Taille"));
        if (tag.contains("Health")) {
            setHealth(health);
        }
    }
}
