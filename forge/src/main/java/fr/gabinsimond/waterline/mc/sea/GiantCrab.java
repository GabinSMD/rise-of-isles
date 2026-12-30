package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.mc.quest.Quests;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Le grand crabe, gardien de trésor. Il pince de près, abat ses deux pinces sur un cercle annoncé, et s'enfouit pour
 * ressortir sous qui s'éloigne. Blessé, il se ferme dans sa carapace pendant que les petits accourent.
 */
public final class GiantCrab extends PathfinderMob {

    /** Ce qu'il fait. L'ordre part sur le réseau. */
    public enum Mood {
        ROAM(0), RAISE(26), SLAM(12), SHELL(70), DIG(24), LURK(30), BURST(14);

        final int lasts;

        Mood(int lasts) {
            this.lasts = lasts;
        }
    }

    private static final EntityDataAccessor<Integer> MOOD =
        SynchedEntityData.defineId(GiantCrab.class, EntityDataSerializers.INT);
    private static final ParticleOptions SHADOW = new DustParticleOptions(new Vector3f(0.45f, 0.16f, 0.05f), 1.8f);
    private static final double PINCH = 3.7;
    private static final double SLAM = 5;
    private static final double BURST = 3.4;
    /** Ceux qui l'ont vu tomber. */
    private static final double WITNESS = 24;

    private final ServerBossEvent bar = new ServerBossEvent(Component.translatable("entity.waterline.giant_crab"),
        BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
    private final Set<UUID> hunters = new LinkedHashSet<>();
    /** Depuis quand il est de cette humeur, des deux côtés. */
    private int since;
    private int nextSlam = 80;
    private int nextDig = 160;
    private int shells;
    private Vec3 burrow = Vec3.ZERO;

    public GiantCrab(EntityType<? extends GiantCrab> type, Level level) {
        super(type, level);
        xpReward = 40;
        setPersistenceRequired();
        setMaxUpStep(1.6f);
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 160).add(Attributes.MOVEMENT_SPEED, 0.26)
            .add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.ARMOR, 6).add(Attributes.FOLLOW_RANGE, 28)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    /** @param hands combien il aura d'adversaires */
    void vigour(int hands) {
        double life = SeaSettings.CRAB_LIFE.get() + (double) SeaSettings.CRAB_LIFE_PER_HAND.get() * Math.max(1, hands);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(life);
        setHealth((float) life);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(MOOD, 0);
    }

    public Mood mood() {
        return Mood.values()[entityData.get(MOOD)];
    }

    /** Où il en est de ce qu'il fait, de 0 à 1. */
    public float progress(float partial) {
        return mood().lasts == 0 ? 0 : Math.min(1, (tickCount - since + partial) / mood().lasts);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOOD.equals(key)) {
            since = tickCount;
        }
    }

    private void feel(Mood next) {
        since = tickCount;
        entityData.set(MOOD, next.ordinal());
        getNavigation().stop();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1, true) {
            @Override
            protected double getAttackReachSqr(LivingEntity victim) {
                return PINCH * PINCH;
            }

            @Override
            public boolean canUse() {
                return mood() == Mood.ROAM && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return mood() == Mood.ROAM && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
        targetSelector.addGoal(0, new HurtByTargetGoal(this, ShoreCrab.class));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ------------------------------------------------------------------ se battre

    @Override
    protected void customServerAiStep() {
        bar.setProgress(getHealth() / getMaxHealth());
        LivingEntity target = getTarget();
        boolean done = tickCount - since >= mood().lasts;
        switch (mood()) {
            case ROAM -> {
                if (target != null) {
                    decide(target);
                }
            }
            case RAISE -> {
                if (tickCount % 3 == 0) {
                    SeaFight.ring((ServerLevel) level(), SHADOW, position(), SLAM);
                }
                if (done) {
                    feel(Mood.SLAM);
                    crush(SLAM, SeaSettings.CRAB_SLAM.get());
                }
            }
            case SHELL -> {
                if (done) {
                    feel(Mood.ROAM);
                }
            }
            case DIG -> {
                dust(6);
                if (done) {
                    burrow = target == null ? position() : footing(target);
                    teleportTo(burrow.x, burrow.y, burrow.z);
                    feel(Mood.LURK);
                }
            }
            case LURK -> {
                dust(3);
                if (tickCount % 3 == 0) {
                    SeaFight.ring((ServerLevel) level(), SHADOW, position(), BURST);
                }
                if (done) {
                    feel(Mood.BURST);
                    crush(BURST, SeaSettings.CRAB_SLAM.get());
                }
            }
            case SLAM, BURST -> {
                if (done) {
                    feel(Mood.ROAM);
                }
            }
        }
    }

    private void decide(LivingEntity target) {
        double far = distanceTo(target);
        if (tickCount >= nextSlam && far < SLAM) {
            nextSlam = tickCount + 130 + random.nextInt(60);
            feel(Mood.RAISE);
            playSound(SoundEvents.RAVAGER_ATTACK, 2, 0.7f);
        } else if (tickCount >= nextDig && far > 7 && onGround()) {
            nextDig = tickCount + 200 + random.nextInt(80);
            feel(Mood.DIG);
            playSound(SoundEvents.SAND_BREAK, 2, 0.5f);
        }
    }

    /** Le sol ferme sous sa proie, ou là où il est s'il n'y en a pas : dans l'eau ou sur un toit, elle est à l'abri. */
    private Vec3 footing(LivingEntity target) {
        BlockPos.MutableBlockPos feet = target.blockPosition().mutable();
        for (int down = 0; down < 6; down++, feet.move(0, -1, 0)) {
            if (level().getBlockState(feet.below()).isFaceSturdy(level(), feet.below(), net.minecraft.core.Direction.UP)) {
                Vec3 at = Vec3.atBottomCenterOf(feet);
                return level().noCollision(this, getDimensions(getPose()).makeBoundingBox(at).deflate(0.6)
                    .move(0, 0.7, 0)) ? at : position();
            }
        }
        return position();
    }

    private void dust(int count) {
        BlockState ground = level().getBlockState(blockPosition().below());
        if (!ground.isAir()) {
            SeaFight.puff((ServerLevel) level(), new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.3,
                getZ(), count * 4, 1.6, 0.1);
        }
        if (tickCount % 6 == 0) {
            playSound(SoundEvents.SAND_BREAK, 1.5f, 0.6f);
        }
    }

    private void crush(double reach, float blow) {
        dust(12);
        SeaFight.puff((ServerLevel) level(), ParticleTypes.CLOUD, getX(), getY() + 0.3, getZ(), 20, reach / 2, 0.05);
        playSound(SoundEvents.GENERIC_EXPLODE, 1.4f, 1.3f);
        for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach))) {
            Vec3 gap = player.position().subtract(position());
            if (gap.horizontalDistance() < reach && Math.abs(gap.y) < 3
                    && player.hurt(damageSources().mobAttack(this), blow)) {
                player.push(0.5 * gap.x / reach, 0.55, 0.5 * gap.z / reach);
                player.hurtMarked = true;
            }
        }
    }

    @Override
    public boolean doHurtTarget(Entity victim) {
        level().broadcastEntityEvent(this, (byte) 4);
        playSound(SoundEvents.SHEEP_SHEAR, 1.5f, 0.5f);
        return victim.hurt(damageSources().mobAttack(this), SeaSettings.CRAB_BLOW.get());
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == 4) {
            swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        } else {
            super.handleEntityEvent(event);
        }
    }

    // ------------------------------------------------------------------ encaisser

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // Sous le sable, rien ne l'atteint, et il n'étouffe pas.
        return super.isInvulnerableTo(source) || source.is(DamageTypeTags.IS_DROWNING)
            || !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && (mood() == Mood.LURK || !(source.getEntity() instanceof Player));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean closed = mood() == Mood.SHELL;
        boolean hurt = super.hurt(source, closed ? amount * 0.2f : amount);
        if (hurt && !level().isClientSide && source.getEntity() instanceof Player player) {
            hunters.add(player.getUUID());
            if (closed) {
                playSound(SoundEvents.SHIELD_BLOCK, 1.5f, 0.7f);
            } else if (isAlive() && getHealth() < getMaxHealth() * (2 - shells) / 3) {
                shells++;
                feel(Mood.SHELL);
                playSound(SoundEvents.SHULKER_CLOSE, 2, 0.5f);
                call(player);
            }
        }
        return hurt;
    }

    /** Les petits accourent, deux de plus par adversaire. */
    private void call(Player player) {
        for (int i = 0; i < Math.min(8, 1 + 2 * Math.max(1, hunters.size())); i++) {
            ShoreCrab crab = SeaRegistry.SHORE_CRAB.get().create(level());
            if (crab != null) {
                double way = random.nextDouble() * 2 * Math.PI;
                crab.moveTo(getX() + 2.6 * Math.sin(way), getY() + 0.6, getZ() + 2.6 * Math.cos(way), 0, 0);
                if (level().noCollision(crab)) {
                    crab.enrage(player);
                    level().addFreshEntity(crab);
                }
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        boolean first = !dead;
        super.die(source);
        if (first && level() instanceof ServerLevel level) {
            // Achevé par un marin engagé, il est vaincu quand même.
            level.players().stream().filter(player -> !player.isSpectator() && (hunters.contains(player.getUUID())
                || player.distanceTo(this) < WITNESS)).toList().forEach(player -> Quests.defeated(player, Foe.CRABE));
        }
        if (first && level() instanceof ServerLevel level && source.getEntity() instanceof Player player) {
            var winners = SeaFight.reward(level, hunters, SeaSettings.CRAB_BOUNTY.get(), Deed.MONSTRE.worth());
            SeaFight.boast(level, winners, player, "le grand crabe");
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    // ------------------------------------------------------------------ peser son poids

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.SPIDER_STEP, 0.8f, 0.5f);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.TURTLE_EGG_CRACK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 2;
    }

    @Override
    public float getVoicePitch() {
        return 0.6f;
    }
}
