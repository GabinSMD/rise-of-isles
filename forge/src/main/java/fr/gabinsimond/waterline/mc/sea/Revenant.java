package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.mc.hands.Shipmate;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Un marin que la mer a gardé, ou son capitaine. Il marche au fond comme sur un pont. Le capitaine fauche tout autour
 * de lui avec son ancre : un cercle au sol prévient.
 */
public final class Revenant extends PathfinderMob implements Enemy {

    private static final EntityDataAccessor<Boolean> WINDING =
        SynchedEntityData.defineId(Revenant.class, EntityDataSerializers.BOOLEAN);
    private static final ParticleOptions SHADOW = new DustParticleOptions(new Vector3f(0.1f, 0.6f, 0.55f), 1.8f);
    private static final int WINDUP = 24;
    private static final double SWEEP = 3.6;

    Haunting fight;
    private int nextSweep = 60;
    private int since;

    public Revenant(EntityType<? extends Revenant> type, Level level) {
        super(type, level);
        xpReward = 5;
        setPersistenceRequired();
        setMaxUpStep(1);
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 16).add(Attributes.MOVEMENT_SPEED, 0.24)
            .add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 32);
    }

    static AttributeSupplier.Builder captain() {
        return attributes().add(Attributes.MAX_HEALTH, 120).add(Attributes.MOVEMENT_SPEED, 0.22)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.8).add(Attributes.ARMOR, 4);
    }

    public boolean isCaptain() {
        return getType() == SeaRegistry.DROWNED_CAPTAIN.get();
    }

    void vigour(double life) {
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(life);
        setHealth((float) life);
    }

    void arm() {
        if (!isCaptain()) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(random.nextInt(3) == 0 ? Items.STONE_AXE : Items.STONE_SWORD));
            setDropChance(EquipmentSlot.MAINHAND, 0);
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(WINDING, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (WINDING.equals(key)) {
            since = tickCount;
        }
    }

    /** Où il en est de son élan, de 0 à 1 ; moins de zéro s'il n'en prend pas. */
    public float windup(float partial) {
        return entityData.get(WINDING) ? Math.min(1, (tickCount - since + partial) / WINDUP) : -1;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1, true));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
        targetSelector.addGoal(0, new HurtByTargetGoal(this, Revenant.class).setAlertOthers());
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, false));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Shipmate.class, false));
    }

    @Override
    protected void customServerAiStep() {
        LivingEntity target = getTarget();
        // Sur un pont encombré, le jeu ne trouve pas toujours de chemin : il va alors droit sur l'ennemi.
        if (target != null && getNavigation().isDone() && distanceToSqr(target) > 2 && windup(0) < 0) {
            getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1);
            if (horizontalCollision && onGround()) {
                getJumpControl().jump();
            }
        }
        if (!isCaptain()) {
            return;
        }
        if (windup(0) >= 0) {
            getNavigation().stop();
            if (tickCount % 3 == 0) {
                SeaFight.ring((ServerLevel) level(), SHADOW, position(), SWEEP);
            }
            if (windup(0) >= 1) {
                entityData.set(WINDING, false);
                sweep();
            }
        } else if (target != null && tickCount >= nextSweep && distanceTo(target) < SWEEP) {
            nextSweep = tickCount + 90 + random.nextInt(50);
            since = tickCount;
            entityData.set(WINDING, true);
            playSound(SoundEvents.CHAIN_PLACE, 2, 0.5f);
        }
    }

    private void sweep() {
        swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.5f);
        playSound(SoundEvents.ANVIL_LAND, 0.8f, 0.6f);
        SeaFight.puff((ServerLevel) level(), ParticleTypes.SWEEP_ATTACK, getX(), getY() + 1, getZ(), 8, 1.8, 0);
        for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(SWEEP))) {
            Vec3 gap = player.position().subtract(position());
            if (gap.horizontalDistance() < SWEEP && player.hurt(damageSources().mobAttack(this),
                    SeaSettings.CAPTAIN_SWEEP.get())) {
                player.knockback(0.5, gap.x, gap.z); // l'ancre ramène vers lui : pas d'homme à la mer
            }
        }
    }

    @Override
    public boolean doHurtTarget(Entity victim) {
        return victim.hurt(damageSources().mobAttack(this),
            isCaptain() ? SeaSettings.CAPTAIN_BLOW.get() : SeaSettings.REVENANT_BLOW.get());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && fight != null && source.getEntity() instanceof Player player) {
            fight.struck(this, player);
        }
        return hurt;
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean byPlayer) {
        super.dropCustomDeathLoot(source, looting, byPlayer);
        if (byPlayer && !isCaptain()) {
            spawnAtLocation(new ItemStack(PortRegistry.DOUBLOON.get(), 1 + random.nextInt(2)));
        }
    }

    @Override
    public MobType getMobType() {
        return MobType.UNDEAD;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.DROWNED_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.DROWNED_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.DROWNED_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return isCaptain() ? 0.6f : super.getVoicePitch();
    }
}
