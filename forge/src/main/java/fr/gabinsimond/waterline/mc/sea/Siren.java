package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.mc.port.Goods;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * La sirène. Elle chante à la surface, au large. Contre quelques doublons elle dit où dort un trésor, une fois, puis
 * s'en va. Frappée, elle crie et plonge.
 */
public final class Siren extends PathfinderMob {

    private static final double HEARD = 30;
    private static final float[] SONG = {1, 1.19f, 1.5f, 1.33f, 1.19f, 0.89f, 1, 0.75f};

    private int note;
    /** Quand elle disparaît, une fois qu'elle a plongé. */
    private int gone;
    private Vec3 drift = Vec3.ZERO;
    private boolean greeted;

    public Siren(EntityType<? extends Siren> type, Level level) {
        super(type, level);
        xpReward = 0;
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.MOVEMENT_SPEED, 0.2);
    }

    public boolean diving() {
        return gone > 0;
    }

    // ------------------------------------------------------------------ flotter et chanter

    @Override
    protected void customServerAiStep() {
        Player near = level().getNearestPlayer(this, HEARD);
        if (gone > 0) {
            setDeltaMovement(getDeltaMovement().add(0, -0.05, 0).multiply(0.9, 0.95, 0.9));
            if (tickCount > gone) {
                discard();
            }
            return;
        }
        double surface = level().getSeaLevel() - 0.95 + 0.08 * Math.sin(tickCount * 0.09);
        double rise = isInWater() ? Math.max(-0.08, Math.min(0.08, (surface - getY()) * 0.1)) : -0.08;
        if (tickCount % 120 == 1) {
            double way = random.nextDouble() * 2 * Math.PI;
            drift = near == null ? new Vec3(0.03 * Math.sin(way), 0, 0.03 * Math.cos(way)) : Vec3.ZERO;
        }
        setDeltaMovement(drift.x, rise, drift.z);
        if (near != null) {
            getLookControl().setLookAt(near, 20, 30);
            float toward = (float) Math.toDegrees(Math.atan2(-(near.getX() - getX()), near.getZ() - getZ()));
            setYRot(net.minecraft.util.Mth.approachDegrees(getYRot(), toward, 4));
            yBodyRot = getYRot();
            sing(near);
        }
    }

    private void sing(Player near) {
        if (tickCount % 11 != 0 || tickCount % 220 > 120) { // elle reprend son souffle
            return;
        }
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.NOTE_BLOCK_FLUTE.value(), getSoundSource(), 2,
            SONG[note++ % SONG.length]);
        SeaFight.puff((ServerLevel) level(), ParticleTypes.NOTE, getX(), getY() + 2.1, getZ(), 1, 0.2, 1);
        if (!greeted && near instanceof ServerPlayer player && near.distanceTo(this) < 20) {
            greeted = true;
            player.sendSystemMessage(Component.literal("Une sirène chante. Pour " + SeaSettings.SIREN_PRICE.get()
                + " doublons, elle dit où dort un trésor : clic droit.").withStyle(ChatFormatting.AQUA));
        }
    }

    // ------------------------------------------------------------------ parler avec elle

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer one) || hand != InteractionHand.MAIN_HAND || diving()) {
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        int price = SeaSettings.SIREN_PRICE.get();
        if (Goods.purse(one) < price) {
            say(one, "« Rien sans or, marin. Il me faut " + price + " doublons. »");
            return InteractionResult.SUCCESS;
        }
        ItemStack map = Treasure.map(one.serverLevel(), getX(), getZ()).orElse(null);
        if (map == null || !Goods.charge(one, price)) {
            say(one, "« Je ne sais rien de ces eaux. Garde ton or. »");
            return InteractionResult.SUCCESS;
        }
        Goods.give(one, map);
        say(one, "« Creuse sous la croix. Ce qui dort là ne dort jamais seul. »");
        playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 0.7f);
        dive();
        return InteractionResult.SUCCESS;
    }

    private static void say(ServerPlayer player, String words) {
        player.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.AQUA));
    }

    private void dive() {
        gone = tickCount + 60;
        SeaFight.puff((ServerLevel) level(), ParticleTypes.SPLASH, getX(), level().getSeaLevel(), getZ(), 40, 0.8, 0.2);
        playSound(SoundEvents.DOLPHIN_SPLASH, 1.5f, 0.8f);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive() && !level().isClientSide && !diving() && source.getEntity() instanceof Player) {
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SCREAM, getSoundSource(), 2, 1.6f);
            for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(12))) {
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160));
                player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
            }
            dive();
        }
        return hurt;
    }

    @Override
    public void travel(Vec3 way) {
        move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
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
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.DOLPHIN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.DOLPHIN_DEATH;
    }
}
