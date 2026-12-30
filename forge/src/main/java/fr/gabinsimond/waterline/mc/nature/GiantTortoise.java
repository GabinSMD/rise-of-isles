package fr.gabinsimond.waterline.mc.nature;

import fr.gabinsimond.waterline.core.nature.Harvest;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.damagesource.DamageTypes;

/**
 * La tortue géante des îles chaudes. Lente, curieuse, elle se laisse mener par un ananas. Frappée, ou bousculée par
 * quelqu'un qui court, elle rentre dans sa carapace, où elle ne craint presque rien.
 */
public final class GiantTortoise extends Animal {

    private static final EntityDataAccessor<Integer> SHUT =
        SynchedEntityData.defineId(GiantTortoise.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> MOSSY =
        SynchedEntityData.defineId(GiantTortoise.class, EntityDataSerializers.BOOLEAN);

    /** De combien elle est rentrée, de 0 à 1 : pour l'image seulement. */
    private float tuck;
    private float tuckBefore;

    public GiantTortoise(EntityType<? extends GiantTortoise> type, Level level) {
        super(type, level);
        setMaxUpStep(1);
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.11)
            .add(Attributes.ARMOR, 6).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    private static Ingredient food() {
        return Ingredient.of(NatureRegistry.item(Harvest.ANANAS), Items.MELON_SLICE, Items.CACTUS, Items.SEAGRASS);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Hide());
        goalSelector.addGoal(2, new BreedGoal(this, 1));
        goalSelector.addGoal(3, new TemptGoal(this, 1.3, food(), false));
        goalSelector.addGoal(4, new FollowParentGoal(this, 1.2));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 7));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SHUT, 0);
        entityData.define(MOSSY, false);
    }

    // ------------------------------------------------------------------ la carapace

    public boolean shut() {
        return entityData.get(SHUT) > 0;
    }

    /** Les plus vieilles portent de la mousse. */
    public boolean mossy() {
        return entityData.get(MOSSY);
    }

    public float tuck(float partial) {
        return tuckBefore + (tuck - tuckBefore) * partial;
    }

    private void shut(int ticks) {
        if (!shut()) {
            playSound(SoundEvents.TURTLE_SHAMBLE, 1, 0.6f);
        }
        entityData.set(SHUT, ticks);
    }

    private final class Hide extends Goal {
        Hide() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return shut();
        }

        @Override
        public void start() {
            getNavigation().stop();
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (shut()) {
            entityData.set(SHUT, entityData.get(SHUT) - 1);
        }
        if (tickCount % 10 == 0 && !isInWater()) {
            Player near = level().getNearestPlayer(this, 4);
            if (near != null && near.isSprinting()) {
                shut(50);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        tuckBefore = tuck;
        tuck += ((shut() ? 1 : 0) - tuck) * 0.22f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean bare = source.is(DamageTypes.DROWN) || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD);
        boolean hurt = super.hurt(source, shut() && !bare ? amount * 0.2f : amount);
        if (hurt && isAlive() && !level().isClientSide && !isInWater()) {
            shut(110);
        }
        return hurt;
    }

    // ------------------------------------------------------------------ la vie ordinaire

    @Override
    public boolean isFood(ItemStack stack) {
        return food().test(stack);
    }

    /** Nourrie par quelqu'un, elle n'est plus de passage : elle reste. */
    @Override
    protected void usePlayerItem(Player player, InteractionHand hand, ItemStack stack) {
        removeTag(Passage.TAG);
        super.usePlayerItem(player, hand, stack);
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return NatureRegistry.TORTOISE.get().create(level);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        SpawnGroupData group, CompoundTag tag) {
        entityData.set(MOSSY, random.nextInt(3) == 0);
        return super.finalizeSpawn(level, difficulty, reason, group, tag);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Mousse", mossy());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(MOSSY, tag.getBoolean("Mousse"));
    }

    @Override
    public int getAmbientSoundInterval() {
        return 400;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return shut() ? null : SoundEvents.TURTLE_AMBIENT_LAND;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.TURTLE_SHAMBLE, 0.15f, 0.6f);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.TURTLE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TURTLE_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.65f;
    }
}
