package fr.gabinsimond.waterline.mc.pet;

import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.folk.Garb;
import fr.gabinsimond.waterline.core.pet.Species;
import fr.gabinsimond.waterline.mc.folk.Speaker;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Un familier : une bête sauvage qu'on apprivoise d'une friandise, puis un compagnon qui fait une course à la fois.
 *
 * <p>Apprivoisé, il ne meurt pas et ne gêne personne : il monte sur l'épaule dès que son maître nage, tient la barre ou
 * s'accroupit, et là on ne peut ni le viser ni le toucher. Il n'y a qu'en course qu'on peut le frapper : il lâche alors ce
 * qu'il porte. C'est ainsi qu'un volé reprend son bien.
 */
public final class Pet extends PathfinderMob implements Speaker {

    private static final EntityDataAccessor<Integer> SPECIES =
        SynchedEntityData.defineId(Pet.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COAT =
        SynchedEntityData.defineId(Pet.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> MASTER =
        SynchedEntityData.defineId(Pet.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> PERCHED =
        SynchedEntityData.defineId(Pet.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DIGGING =
        SynchedEntityData.defineId(Pet.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<ItemStack> CARRIED =
        SynchedEntityData.defineId(Pet.class, EntityDataSerializers.ITEM_STACK);

    private static final double NEAR = 2;
    private static final double FAR = 3.5;
    private static final double LOST = 14;
    /** Assez près pour prendre, ou pour rendre. */
    private static final double TOUCH = 1.9;
    /** Sans se rapprocher pendant ce temps, il renonce. En ticks. */
    private static final int PATIENCE = 40;
    private static final int LONGEST = 300;
    /** Le temps d'une grimace, son butin en main : le volé voit qui s'enfuit. */
    private static final int GRIN = 15;
    private static final int DIG = 50;
    /** Ce qu'il n'a pas su atteindre, il l'oublie pour ce temps. */
    private static final int SHUN = 600;

    private static final double TROT = 1;
    private static final double RUN = 1.5;
    /** Chargé d'un vol, il va moins vite qu'un joueur qui court. */
    private static final double LOADED = 1.05;

    private enum Errand { NONE, FETCH, ROB, DIG }

    private Errand errand = Errand.NONE;
    private Entity prey;
    private BlockPos spot;
    private int spent;
    private int lag;
    private double nearest;
    private int pause;
    private int calm;
    private int aloft;
    private boolean walking;
    private boolean deck;
    /** Ce qu'il porte vient d'un joueur : il ne le rend qu'en courant jusqu'à son maître. */
    private boolean hot;
    private Player partner;
    private final Map<UUID, Integer> shunned = new HashMap<>();

    /** De zéro, debout, à un, assis ou posé : pour l'image seulement. */
    private float seated;
    private float seatedBefore;
    private int still;

    public Pet(EntityType<? extends Pet> type, Level level) {
        super(type, level);
        xpReward = 0;
        setMaxUpStep(1);
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 8).add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.FOLLOW_RANGE, 40);
    }

    /** Une bête de passage. */
    static Pet wild(ServerLevel level, Species species, BlockPos at) {
        Pet one = PetRegistry.PET.get().create(level);
        if (one != null) {
            one.entityData.set(SPECIES, species.ordinal());
            one.entityData.set(COAT, level.random.nextInt(Species.COATS));
            one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
            level.addFreshEntity(one);
        }
        return one;
    }

    /** Un familier qui rejoint l'épaule de son maître. */
    static Pet call(ServerPlayer master, Species species, PetLedger.Kept kept) {
        Pet one = PetRegistry.PET.get().create(master.serverLevel());
        if (one == null) {
            return null;
        }
        one.entityData.set(SPECIES, species.ordinal());
        one.entityData.set(COAT, kept.coat);
        one.serve(master, kept);
        one.moveTo(master.getX(), master.getY(), master.getZ(), master.getYRot(), 0);
        one.perch(true);
        return master.serverLevel().addFreshEntity(one) ? one : null;
    }

    /** Il a un maître : plus rien de sauvage. */
    void serve(ServerPlayer master, PetLedger.Kept kept) {
        entityData.set(MASTER, Optional.of(master.getUUID()));
        goalSelector.removeAllGoals(goal -> !(goal instanceof FloatGoal));
        getNavigation().stop();
        setHealth(getMaxHealth());
        rename(kept.name);
    }

    void rename(String name) {
        setCustomName(Component.literal(name));
    }

    // ------------------------------------------------------------------ ce qu'il est

    public Species species() {
        return Species.values()[Mth.clamp(entityData.get(SPECIES), 0, Species.values().length - 1)];
    }

    public int coat() {
        return Math.floorMod(entityData.get(COAT), Species.COATS);
    }

    public Player master() {
        return entityData.get(MASTER).map(level()::getPlayerByUUID).orElse(null);
    }

    public boolean owned() {
        return entityData.get(MASTER).isPresent();
    }

    public boolean perched() {
        return entityData.get(PERCHED);
    }

    public boolean digging() {
        return entityData.get(DIGGING);
    }

    public ItemStack carried() {
        return entityData.get(CARRIED);
    }

    public float seated(float partial) {
        return Mth.lerp(partial, seatedBefore, seated);
    }

    boolean idle() {
        return errand == Errand.NONE && carried().isEmpty() && pause == 0;
    }

    /** Vrai quand son maître est sur un navire. */
    boolean aboard() {
        return deck;
    }

    private boolean treat(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.toString().equals(species().food()) || species() == Species.ERMITE && stack.is(Items.SALMON);
    }

    // ------------------------------------------------------------------ sauvage

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.6));
        goalSelector.addGoal(2, new Beg());
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    /** Il vient vers qui tient sa friandise. */
    private final class Beg extends Goal {
        private Player giver;

        Beg() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            giver = level().getNearestPlayer(getX(), getY(), getZ(), 9,
                one -> one instanceof Player player && !player.isSpectator()
                    && (treat(player.getMainHandItem()) || treat(player.getOffhandItem())));
            return giver != null;
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(giver);
            if (distanceToSqr(giver) > 5) {
                getNavigation().moveTo(giver, 1);
            } else {
                getNavigation().stop();
            }
        }

        @Override
        public void stop() {
            giver = null;
            getNavigation().stop();
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!owned()) {
            if (!treat(held)) {
                if (player instanceof ServerPlayer one) {
                    one.displayClientMessage(Component.literal("Un " + species().title() + " sauvage. Il aime ceci : "
                        + species().treat() + "."), true);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (player instanceof ServerPlayer one) {
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                playSound(SoundEvents.GENERIC_EAT, 0.6f, 1.5f);
                if (random.nextInt(100) >= PetSettings.LUCK.get()) {
                    puff(ParticleTypes.SMOKE);
                } else if (Pets.tame(one, this)) {
                    puff(ParticleTypes.HEART);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (player instanceof ServerPlayer one) {
            if (player == master()) {
                PetTalk.open(one, this);
            } else {
                one.displayClientMessage(Component.literal(getName().getString() + ", le familier de "
                    + (master() == null ? "quelqu'un" : master().getScoreboardName()) + "."), true);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    void puff(net.minecraft.core.particles.ParticleOptions what) {
        ((ServerLevel) level()).sendParticles(what, getX(), getY() + 0.6, getZ(), 7, 0.3, 0.3, 0.3, 0.02);
    }

    // ------------------------------------------------------------------ servir

    @Override
    protected void customServerAiStep() {
        if (!owned()) {
            return;
        }
        ServerPlayer master = getServer().getPlayerList().getPlayer(entityData.get(MASTER).get());
        if (master == null || master.level() != level() || !master.isAlive() || master.isSpectator()) {
            leave(master);
            return;
        }
        if (tickCount % 10 == 0) {
            deck = Voyages.under(master).isPresent();
            shunned.values().removeIf(until -> until < tickCount);
        }
        if (partner != null && (partner.isRemoved() || !hears(partner))) {
            partner = null;
        }
        aloft = master.onGround() ? 0 : aloft + 1;
        boolean needed = aloft > 12 || master.isPassenger() || master.isInWater() || master.isCrouching()
            || master.isSleeping() || master.isFallFlying() || master.getPose() == Pose.SWIMMING;
        calm = needed ? 0 : calm + 1;
        if (pause > 0) {
            pause--;
            getNavigation().stop();
            if (digging()) {
                crumble();
                if (pause == 0) {
                    unearth(master);
                }
            }
        } else if (!carried().isEmpty()) {
            bring(master);
        } else if (errand != Errand.NONE) {
            pursue(master);
        } else {
            attend(master, needed);
        }
        if (perched()) {
            setPos(master.position());
            setDeltaMovement(Vec3.ZERO);
            fallDistance = 0;
        }
    }

    /** Près de son maître, sans rien à faire. */
    private void attend(ServerPlayer master, boolean needed) {
        PetLedger.Kept kept = Pets.kept(master, species());
        boolean up = needed || deck || species() == Species.PERROQUET || kept == null || kept.perched || Pets.sulking(master, kept);
        if (perched()) {
            if (!up && calm > 15) {
                perch(false);
            }
            return;
        }
        double apart = distanceTo(master);
        if (up || apart > LOST || Math.abs(master.getY() - getY()) > 5) {
            perch(true);
            return;
        }
        walking = partner == null && apart > (walking ? NEAR : FAR);
        if (walking) {
            go(master.position(), apart > 7 ? RUN : TROT);
            if (late(apart)) {
                perch(true);
            }
        } else {
            getNavigation().stop();
            getLookControl().setLookAt(master);
            lag = 0;
            nearest = Double.MAX_VALUE;
        }
    }

    private void perch(boolean up) {
        entityData.set(PERCHED, up);
        noPhysics = up;
        setNoGravity(up);
        getNavigation().stop();
        lag = 0;
        nearest = Double.MAX_VALUE;
        if (!up) {
            // Il saute de côté, sans tomber dans un mur : le maître occupe déjà la place.
            Vec3 side = Vec3.directionFromRotation(0, getYRot() - 90).scale(0.12);
            setDeltaMovement(side.x, 0.25, side.z);
        }
    }

    /** Avance vers là. Sur un navire, le jeu ne sait pas chercher un chemin : il va droit, et saute ce qui le gêne. */
    private void go(Vec3 to, double speed) {
        if (!deck && (tickCount % 5 == 0 || getNavigation().isDone())
                && getNavigation().moveTo(to.x, to.y, to.z, speed) || !deck && !getNavigation().isDone()) {
            return;
        }
        getMoveControl().setWantedPosition(to.x, to.y, to.z, speed);
        if (horizontalCollision && onGround()) {
            getJumpControl().jump();
        }
    }

    /** Vrai s'il ne se rapproche plus. */
    private boolean late(double apart) {
        if (apart < nearest - 0.3) {
            nearest = apart;
            lag = 0;
        }
        return ++lag > PATIENCE;
    }

    // ------------------------------------------------------------------ une course

    private void start(Errand what) {
        errand = what;
        spent = 0;
        if (perched()) {
            perch(false);
        }
        lag = 0;
        nearest = Double.MAX_VALUE;
    }

    /** Vrai s'il pense pouvoir y aller à pied. */
    private boolean reachable(Entity one) {
        if (deck) {
            return Math.abs(one.getY() - getY()) < 2.5 && hasLineOfSight(one);
        }
        boolean was = onGround();
        setOnGround(true); // sur une épaule il ne touche pas terre, et le jeu refuse alors de chercher
        Path way = getNavigation().createPath(one, 1);
        setOnGround(was);
        return way != null && way.canReach();
    }

    /** Court chercher cet objet, s'il le peut. */
    boolean fetch(ItemEntity one) {
        if (shunned.containsKey(one.getUUID()) || !reachable(one)) {
            shunned.put(one.getUUID(), tickCount + SHUN / 3);
            return false;
        }
        prey = one;
        start(Errand.FETCH);
        return true;
    }

    void rob(LivingEntity victim) {
        prey = victim;
        start(Errand.ROB);
        chatter(1.4f);
    }

    void dig(BlockPos where) {
        spot = where;
        start(Errand.DIG);
    }

    private void pursue(ServerPlayer master) {
        Vec3 to = errand == Errand.DIG ? Vec3.atBottomCenterOf(spot).add(0, 1, 0) : prey.position();
        boolean gone = errand != Errand.DIG && (prey.isRemoved() || prey.level() != level()
            || prey instanceof LivingEntity one && !one.isAlive());
        double apart = position().distanceTo(to);
        if (gone || ++spent > LONGEST || late(apart) || distanceTo(master) > 40) {
            if (prey != null && !gone) {
                shunned.put(prey.getUUID(), tickCount + SHUN);
                if (errand == Errand.ROB) {
                    master.displayClientMessage(Component.literal(getName().getString() + " n'a pas pu l'atteindre."), true);
                }
            }
            forget();
            return;
        }
        if (apart > TOUCH) {
            go(to, RUN);
            return;
        }
        switch (errand) {
            case FETCH -> Pets.pick(master, this, (ItemEntity) prey);
            case ROB -> Pets.rob(master, this, (LivingEntity) prey);
            case DIG -> {
                entityData.set(DIGGING, true);
                pause = DIG;
            }
            case NONE -> { }
        }
        forget();
    }

    private void forget() {
        errand = Errand.NONE;
        prey = null;
        lag = 0;
        nearest = Double.MAX_VALUE;
    }

    /** Il tient sa prise. @param stolen vrai si elle vient d'un joueur */
    void take(ItemStack what, boolean stolen) {
        entityData.set(CARRIED, what);
        hot = stolen;
        spent = 0;
        setGlowingTag(stolen);
        pause = stolen ? GRIN : 0;
        playSound(SoundEvents.ITEM_PICKUP, 0.4f, 1.4f);
        if (stolen) {
            chatter(1.7f);
        }
    }

    private void bring(ServerPlayer master) {
        double apart = distanceTo(master);
        if (apart > TOUCH + 0.4) {
            go(master.position(), hot ? LOADED : RUN);
            if (late(apart) | ++spent > LONGEST) {
                if (hot) {
                    spill(); // un vol ne passe pas à travers les murs
                    master.displayClientMessage(Component.literal(getName().getString() + " a perdu sa prise en route."), true);
                    perch(true);
                    return;
                }
                perch(true);
            } else {
                return;
            }
        }
        hand(master);
    }

    private void hand(ServerPlayer master) {
        ItemStack what = carried();
        empty();
        Pets.receive(master, this, what);
    }

    private void empty() {
        entityData.set(CARRIED, ItemStack.EMPTY);
        setGlowingTag(false);
        hot = false;
        lag = 0;
        nearest = Double.MAX_VALUE;
    }

    /** Ce qu'il portait tombe là où il est. */
    private void spill() {
        ItemStack what = carried();
        empty();
        if (!what.isEmpty()) {
            spawnAtLocation(what);
        }
    }

    /** S'en va : son maître le renvoie, meurt, ou quitte le jeu. Ce qu'il a volé reste sur place. */
    void leave(ServerPlayer master) {
        if (!carried().isEmpty()) {
            if (hot || master == null || !master.isAlive()) {
                spill();
            } else {
                hand(master);
            }
        }
        discard();
    }

    private void crumble() {
        if (tickCount % 4 == 0) {
            BlockState sand = level().getBlockState(spot);
            ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, sand),
                spot.getX() + 0.5, spot.getY() + 1.05, spot.getZ() + 0.5, 6, 0.25, 0.1, 0.25, 0.05);
            playSound(SoundEvents.SAND_HIT, 0.5f, 1.1f);
        }
    }

    private void unearth(ServerPlayer master) {
        entityData.set(DIGGING, false);
        ItemStack found = Pets.unearth(master, this);
        if (!found.isEmpty()) {
            take(found, false);
        }
    }

    // ------------------------------------------------------------------ coups

    /** Apprivoisé, il ne se blesse pas : un coup lui fait lâcher sa prise, et il va bouder sur l'épaule de son maître. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!owned() || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return super.hurt(source, amount);
        }
        if (level().isClientSide || perched() || source.getEntity() == null || source.getEntity() == master()
                || !(master() instanceof ServerPlayer master)) {
            return false;
        }
        spill();
        forget();
        pause = 0;
        entityData.set(DIGGING, false);
        playSound(SoundEvents.FOX_HURT, 1, 1.5f);
        level().broadcastDamageEvent(this, source);
        puff(ParticleTypes.ANGRY_VILLAGER);
        perch(true);
        Pets.sulk(master, this, source.getEntity());
        return true;
    }

    @Override
    public boolean isPickable() {
        return !perched() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !owned();
    }

    @Override
    protected void pushEntities() {
        if (!owned()) {
            super.pushEntities();
        }
    }

    @Override
    public void travel(Vec3 way) {
        if (!perched()) {
            super.travel(way);
        }
    }

    @Override
    public boolean causeFallDamage(float height, float factor, DamageSource source) {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return !owned();
    }

    @Override
    public boolean shouldShowName() {
        return false; // le nom se lit en le visant, pas de loin
    }

    // ------------------------------------------------------------------ parler

    @Override
    public Attire attire() {
        return new Attire(Garb.MATELOT, false, 0);
    }

    @Override
    public void listenTo(Player player) {
        partner = player;
    }

    @Override
    public boolean listensTo(Player player) {
        return partner == player;
    }

    @Override
    public void spokenTo() {
        // Il regarde déjà son maître.
    }

    @Override
    public boolean hears(Player player) {
        return distanceToSqr(player) < 24 * 24;
    }

    void chatter(float pitch) {
        SoundEvent voice = getAmbientSound();
        if (voice != null) {
            playSound(voice, 0.8f, pitch);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return switch (species()) {
            case SINGE -> SoundEvents.FOX_AMBIENT;
            case PERROQUET -> SoundEvents.PARROT_AMBIENT;
            case ERMITE -> SoundEvents.TURTLE_SHAMBLE;
        };
    }

    @Override
    public int getAmbientSoundInterval() {
        return owned() ? 900 : 300;
    }

    @Override
    public float getVoicePitch() {
        return species() == Species.SINGE ? 1.6f : 1.2f;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (species() == Species.ERMITE) {
            playSound(SoundEvents.SPIDER_STEP, 0.08f, 1.8f);
        }
    }

    // ------------------------------------------------------------------ l'image

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            seatedBefore = seated;
            still = walkAnimation.speed() > 0.05f ? 0 : still + 1;
            seated = Mth.approach(seated, perched() || still > PATIENCE && carried().isEmpty() && !digging() ? 1 : 0, 0.15f);
        }
    }

    // ------------------------------------------------------------------ données

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SPECIES, 0);
        entityData.define(COAT, 0);
        entityData.define(MASTER, Optional.empty());
        entityData.define(PERCHED, false);
        entityData.define(DIGGING, false);
        entityData.define(CARRIED, ItemStack.EMPTY);
    }

    /** Jamais relu d'une sauvegarde : pour {@code /summon} et pour l'essai. */
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        Species.byId(tag.getString("Espece")).ifPresent(one -> entityData.set(SPECIES, one.ordinal()));
        entityData.set(COAT, tag.getInt("Robe"));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Espece", species().id());
        tag.putInt("Robe", coat());
        tag.putBoolean("Perche", perched());
        tag.putString("Course", errand.name());
        if (!carried().isEmpty()) {
            tag.put("Porte", carried().save(new CompoundTag()));
        }
    }
}
