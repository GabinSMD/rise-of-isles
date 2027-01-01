package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.hands.Shipmate;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.entity.ShipMountingEntity;

/**
 * Un marin d'un navire sans joueur : pirate, ou matelot de commerce et soldat de la Marine, qui ne se battent que si on
 * les frappe.
 *
 * <p>À son poste, il tient sur le siège de Valkyrien Skies, comme un joueur à la barre : ni le roulis ni un tronçon
 * qui se recharge ne le font tomber. Il le quitte pour se battre.
 */
public class Sailor extends PathfinderMob {

    static final int FACES = 2;
    /** Après les pirates et les matelots : l'officier de la Marine royale, puis ses soldats. */
    public static final int OFFICER = 2 * FACES;
    public static final int SOLDIERS = 4;

    private static final EntityDataAccessor<Integer> FACE =
        SynchedEntityData.defineId(Sailor.class, EntityDataSerializers.INT);

    /** À cette distance d'un ennemi, il quitte son poste. */
    private static final double BRAWL = 8;
    /** Tombé à l'eau, il nage un peu, puis on ne le revoit pas. En ticks. */
    private static final int DROWNED = 30 * 20;

    private long ship;
    private int overboard;

    public Sailor(EntityType<? extends Sailor> type, Level level) {
        super(type, level);
        xpReward = 5;
        setPersistenceRequired();
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.ATTACK_DAMAGE, 2).add(Attributes.FOLLOW_RANGE, 20);
    }

    /**
     * @param ship  le navire qu'il sert, ou zéro à terre
     * @param chief le premier à bord, à la barre
     */
    void enlist(long ship, Voyager.Kind kind, boolean chief) {
        this.ship = ship;
        entityData.set(FACE, switch (kind) {
            case PIRATE -> random.nextInt(FACES);
            case MARCHAND -> FACES + random.nextInt(FACES);
            case GALION -> OFFICER + 1 + random.nextInt(SOLDIERS); // l'or du roi voyage sous la garde du roi
            case MARINE -> chief ? OFFICER : OFFICER + 1 + random.nextInt(SOLDIERS);
        });
        if (kind != Voyager.Kind.MARCHAND) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(
                pirate() && random.nextInt(3) == 0 ? Items.IRON_AXE : Items.IRON_SWORD));
            setDropChance(EquipmentSlot.MAINHAND, 0);
        }
    }

    /** Le navire qu'il sert, ou zéro. */
    long ship() {
        return ship;
    }

    public int face() {
        return entityData.get(FACE);
    }

    public boolean pirate() {
        return face() < FACES;
    }

    /** L'attache à sa place, dans le chantier du navire. */
    void station(ServerLevel level, BlockPos post) {
        ShipMountingEntity seat = ValkyrienSkiesMod.SHIP_MOUNTING_ENTITY_TYPE.create(level);
        if (seat != null) {
            // Debout : le siège est à ses pieds, et non sous lui.
            seat.setPos(post.getX() + 0.5, post.getY() + 0.05 - seat.getPassengersRidingOffset() - getMyRidingOffset(),
                post.getZ() + 0.5);
            level.addFreshEntity(seat);
            startRiding(seat, true);
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FACE, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
        targetSelector.addGoal(0, new HurtByTargetGoal(this, Sailor.class).setAlertOthers());
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
            victim -> pirate()));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Shipmate.class, 10, true, false,
            victim -> pirate()));
    }

    @Override
    protected void customServerAiStep() {
        LivingEntity target = getTarget();
        if (target != null && distanceToSqr(target) < BRAWL * BRAWL && isPassenger() && tickCount % 10 == 0
                && brawling() < SeaSettings.PIRATE_BOARDERS.get()) {
            stopRiding();
        }
        // Sur un pont encombré, le jeu ne trouve pas toujours de chemin : il va alors droit sur l'ennemi.
        if (target != null && !isPassenger() && getNavigation().isDone() && distanceToSqr(target) > 2) {
            getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.1);
            if (horizontalCollision && onGround()) {
                getJumpControl().jump();
            }
        }
        overboard = isInWater() && !isPassenger() ? overboard + 1 : 0;
        boolean orphan = ship != 0 && tickCount % 100 == 0
            && SeaLedger.of(((ServerLevel) level()).getServer()).voyager(ship).isEmpty();
        if (overboard > DROWNED || orphan) {
            discard();
        }
    }

    /** Combien, du même bord, ont déjà quitté leur poste. Tous à la fois, ils tueraient un homme seul en cinq secondes. */
    private long brawling() {
        return level().getEntitiesOfClass(Sailor.class, getBoundingBox().inflate(24),
            other -> other.ship == ship && other.isAlive() && !other.isPassenger()).size();
    }

    /** Le même coup quelle que soit l'arme : elle est là pour l'allure. */
    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity victim) {
        return victim.hurt(damageSources().mobAttack(this), SeaSettings.PIRATE_BLOW.get());
    }

    /** Tué, noyé ou emporté : son navire compte un marin de moins. Un tronçon qui se décharge ne compte pas. */
    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && !isRemoved() && ship != 0 && level() instanceof ServerLevel level) {
            Waterline.LOGGER.info("mer : le navire {} perd un marin ({}, en {})", ship, reason == RemovalReason.KILLED
                && getLastDamageSource() != null ? getLastDamageSource().getMsgId() : reason, blockPosition());
            Voyages.lost(level, ship, getKillCredit());
        }
        super.remove(reason);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean byPlayer) {
        super.dropCustomDeathLoot(source, looting, byPlayer);
        if (byPlayer && pirate()) {
            spawnAtLocation(new ItemStack(PortRegistry.DOUBLOON.get(), 1 + random.nextInt(3)));
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** Dans l'entrepont, sous la ligne d'eau, le jeu le croit dans la mer : à son poste, il ne se noie pas. */
    @Override
    public boolean canBreatheUnderwater() {
        return isPassenger();
    }

    /** Aucun canot, aucun wagonnet ne l'emmène : il n'a de place que la sienne. */
    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        return vehicle instanceof ShipMountingEntity;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return pirate() ? SoundEvents.PILLAGER_AMBIENT : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PILLAGER_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("Navire", ship);
        tag.putInt("Visage", face());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ship = tag.getLong("Navire");
        entityData.set(FACE, tag.getInt("Visage"));
    }
}
