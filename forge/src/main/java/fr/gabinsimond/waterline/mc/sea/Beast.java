package fr.gabinsimond.waterline.mc.sea;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/**
 * Un morceau vivant du kraken : sa tête, ou un tentacule. Rien ne le pousse ni ne le porte : {@link Kraken} le place à
 * chaque tour de jeu. Il n'est jamais sauvegardé, un combat ne survit pas à un redémarrage.
 */
public abstract class Beast extends Mob {

    /** Une fois vaincu, le temps qu'il met à couler sous nos yeux. En tours de jeu. */
    private static final int SINKING = 70;

    Kraken kraken;
    private BeastPart[] parts = {};

    protected Beast(EntityType<? extends Beast> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
        setNoGravity(true);
        setPersistenceRequired();
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    /** Les morceaux gardent les mêmes numéros des deux côtés : ceux qui suivent le numéro du corps. */
    protected final void grow(BeastPart... parts) {
        this.parts = parts;
        setId(getId());
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; parts != null && i < parts.length; i++) { // nul tant que le constructeur du jeu travaille
            parts[i].setId(id + i + 1);
        }
    }

    /** Vrai quand on peut le toucher. */
    abstract boolean exposed();

    /** Remet la forme et les morceaux à leur place, des deux côtés. */
    protected abstract void pose();

    protected final Vec3 rooted(double[] at) {
        return new Vec3(getX() + at[0], getY() + at[1], getZ() + at[2]);
    }

    void vigour(double life) {
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(life);
        setHealth((float) life);
    }

    @Override
    public void tick() {
        super.tick();
        pose();
        if (level() instanceof ServerLevel && kraken == null) {
            discard(); // invoqué par une commande, sans combat autour
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || !isAlive() || isInvulnerableTo(source)) {
            return false;
        }
        invulnerableTime = 0; // une bordée touche plusieurs fois au même instant
        float before = getHealth();
        boolean hurt = super.hurt(source, amount);
        if (hurt && kraken != null && source.getEntity() instanceof Player player) {
            kraken.wounded(this, player, before - Math.max(0, getHealth()));
        }
        return hurt;
    }

    /** Seuls les joueurs le blessent : ni la noyade, ni la foudre, ni un pirate qui passe. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
            && !(exposed() && source.getEntity() instanceof Player);
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= SINKING && !level().isClientSide) {
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ rien ne le déplace

    @Override
    public void travel(Vec3 way) {}

    @Override
    protected void pushEntities() {}

    @Override
    protected void doPush(Entity other) {}

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false; // on touche ses morceaux
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    // ------------------------------------------------------------------ ses morceaux

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(34);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 200 * 200;
    }
}
