package fr.gabinsimond.waterline.mc.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Le crabe des plages. Il file de côté dès qu'on approche, et ne pince que s'il est né pour défendre le grand crabe.
 */
public final class ShoreCrab extends PathfinderMob {

    /** Appelé au combat : il ne fuit plus. Ne sert qu'au serveur, et ne survit pas à un redémarrage. */
    private boolean fierce;

    public ShoreCrab(EntityType<? extends ShoreCrab> type, Level level) {
        super(type, level);
        xpReward = 1;
        setMaxUpStep(1);
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.28)
            .add(Attributes.ATTACK_DAMAGE, 2).add(Attributes.ARMOR, 4).add(Attributes.FOLLOW_RANGE, 20);
    }

    void enrage(Player player) {
        fierce = true;
        setTarget(player);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(2, new PanicGoal(this, 1.5) {
            @Override
            public boolean canUse() {
                return !fierce && super.canUse();
            }
        });
        goalSelector.addGoal(3, new AvoidEntityGoal<>(this, Player.class, 5, 1.1, 1.4, someone -> !fierce));
        goalSelector.addGoal(4, new RandomStrollGoal(this, 0.8, 60));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.SPIDER_STEP, 0.1f, 1.8f);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.TURTLE_EGG_CRACK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TURTLE_EGG_BREAK;
    }
}
