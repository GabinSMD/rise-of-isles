package fr.gabinsimond.waterline.mc.nature;

import fr.gabinsimond.waterline.core.sea.Escort;
import fr.gabinsimond.waterline.core.sea.Pilot;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * La baleine à bosse. Elle accompagne un navire quelques minutes, à bonne distance : elle nage sous la surface, monte
 * souffler, et parfois jaillit tout entière hors de l'eau. Elle ne touche ni la coque ni les hommes.
 */
public final class Humpback extends PathfinderMob {

    /** De son dos au bord du navire, en blocs. */
    private static final double ROOM = 17;
    private static final double SWIM_DEPTH = 6;
    private static final int SHALLOW = 11;
    /** De quoi prendre son élan. */
    private static final int BREACH_DEPTH = 19;
    private static final double TURN = Math.toRadians(1.8);
    private static final double GRAVITY = 0.045;

    private enum Act { SWIM, BLOW, SOUND, RISE, FLY, LEAVE }

    private Act act = Act.SWIM;
    private int since;
    private int next = 140;
    private int side = 1;
    private long ship = -1;
    private int leaves;
    private double heading;
    private double pace = 0.12;

    public Humpback(EntityType<? extends Humpback> type, Level level) {
        super(type, level);
        xpReward = 0;
        noCulling = true;
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 160).add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    /** La voici derrière ce navire, sur ce bord. */
    void follow(Wake wake, int side, int ticks) {
        this.side = side;
        ship = wake.ship().getId();
        leaves = ticks;
        heading = wake.heading();
        face();
    }

    boolean follows(long other) {
        return ship == other;
    }

    // ------------------------------------------------------------------ nager

    @Override
    protected void customServerAiStep() {
        ServerLevel level = (ServerLevel) level();
        int now = tickCount - since;
        Wake wake = act == Act.LEAVE ? null : Wake.of(level, ship).orElse(null);
        if (act != Act.FLY && act != Act.LEAVE && (tickCount > leaves || wake == null || !wake.underway())) {
            turn(Act.LEAVE);
            now = 0;
        }
        if (act != Act.FLY && act != Act.RISE) {
            steer(level, wake);
        }
        double sea = level.getSeaLevel();
        double rise = getDeltaMovement().y;
        switch (act) {
            case SWIM -> {
                rise = toward(sea - SWIM_DEPTH);
                if (now > next) {
                    boolean leap = random.nextInt(5) < 2 && roomToLeap(level, wake);
                    turn(leap ? Act.SOUND : Act.BLOW);
                }
            }
            case BLOW -> { // le dos affleure, puis le souffle
                rise = toward(sea - 1.7);
                if (now == 50 || now == 105) {
                    spout(level);
                }
                if (now > 150) {
                    rest();
                }
            }
            case SOUND -> { // elle plonge prendre son élan
                rise = toward(sea - 14);
                if (now > 60) {
                    turn(roomToLeap(level, wake) ? Act.RISE : Act.SWIM);
                }
            }
            case RISE -> {
                rise = Math.min(0.78, rise + 0.07);
                if (getY() > sea - 2) {
                    splash(level, 90);
                    turn(Act.FLY);
                }
            }
            case FLY -> {
                rise -= GRAVITY;
                if (rise < 0 && getY() < sea - 1) {
                    splash(level, 220);
                    rest();
                }
            }
            case LEAVE -> {
                rise = toward(sea - 16);
                if (now > 500 || now > 100 && level.getNearestPlayer(this, 60) == null) {
                    discard();
                }
            }
        }
        setDeltaMovement(pace * Math.sin(heading), rise, -pace * Math.cos(heading));
        face();
        float tilt = (float) -Math.toDegrees(Math.atan2(rise, Math.max(0.25, pace)));
        setXRot(Mth.approachDegrees(getXRot(), Mth.clamp(tilt, -62, 55), act == Act.FLY ? 5 : 2.2f));
        if (tickCount % 340 == 200) {
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.DOLPHIN_AMBIENT_WATER, getSoundSource(), 4, 0.5f);
        }
    }

    private void turn(Act then) {
        act = then;
        since = tickCount;
    }

    private void rest() {
        turn(Act.SWIM);
        next = 160 + random.nextInt(200);
    }

    private double toward(double y) {
        double wanted = Mth.clamp((y - getY()) * 0.05, -0.3, 0.2);
        return Mth.lerp(0.1, getDeltaMovement().y, wanted);
    }

    private void face() {
        setYRot((float) Math.toDegrees(heading) + 180);
        yBodyRot = getYRot();
        yHeadRot = getYRot();
    }

    /** Vers sa place le long du navire ; et loin des hauts-fonds, quoi qu'il arrive. */
    private void steer(ServerLevel level, Wake wake) {
        double wanted = heading;
        if (wake != null) {
            double[] goal = wake.station(5, side * (wake.halfBeam() + ROOM));
            double gapX = goal[0] - getX();
            double gapZ = goal[1] - getZ();
            wanted = Escort.course(gapX, gapZ, wake.heading(), 14);
            pace = Mth.lerp(0.06, pace, Escort.pace(wake.speed(), Escort.along(gapX, gapZ, wake.heading()), 0.06, 0.85));
        } else {
            pace = Mth.lerp(0.03, pace, 0.28);
        }
        if (depthAhead(level, wanted) < SHALLOW) {
            double open = heading;
            int best = depthAhead(level, heading);
            for (int step = 1; step <= 6; step++) {
                for (int way = -1; way <= 1; way += 2) {
                    int here = depthAhead(level, heading + way * step * Math.PI / 6);
                    if (here > best) {
                        best = here;
                        open = heading + way * step * Math.PI / 6;
                    }
                }
            }
            wanted = open;
            if (act != Act.LEAVE) {
                turn(Act.LEAVE); // l'île approche, elle laisse le navire
            }
        }
        heading = Escort.turn(heading, wanted, TURN);
    }

    private int depthAhead(ServerLevel level, double way) {
        return Math.min(Wake.depth(level, getX() + 14 * Math.sin(way), getZ() - 14 * Math.cos(way)),
            Wake.depth(level, getX() + 26 * Math.sin(way), getZ() - 26 * Math.cos(way)));
    }

    /** Jamais assez près pour retomber sur un pont. */
    private boolean roomToLeap(ServerLevel level, Wake wake) {
        if (wake == null || Wake.depth(level, getX(), getZ()) < BREACH_DEPTH || depthAhead(level, heading) < BREACH_DEPTH) {
            return false;
        }
        double off = (getX() - wake.x()) * Math.cos(wake.heading()) + (getZ() - wake.z()) * Math.sin(wake.heading());
        return Math.abs(off) > wake.halfBeam() + 10 && Math.abs(Pilot.wrap(heading - wake.heading())) < 0.5;
    }

    // ------------------------------------------------------------------ ce qu'on voit et entend du pont

    private void spout(ServerLevel level) {
        double x = getX() + 4 * Math.sin(heading);
        double z = getZ() - 4 * Math.cos(heading);
        double top = level.getSeaLevel() + 0.3;
        for (int i = 0; i < 9; i++) {
            puff(level, ParticleTypes.CLOUD, x, top + i * 0.55, z, 5, 0.12 + i * 0.06, 0.03);
        }
        puff(level, ParticleTypes.SPLASH, x, top, z, 40, 0.9, 0.3);
        level.playSound(null, x, top, z, SoundEvents.FIRE_EXTINGUISH, getSoundSource(), 2.5f, 0.5f);
    }

    private void splash(ServerLevel level, int drops) {
        double top = level.getSeaLevel() + 0.2;
        puff(level, ParticleTypes.SPLASH, getX(), top, getZ(), drops, 3.2, 0.5);
        puff(level, ParticleTypes.CLOUD, getX(), top, getZ(), drops / 5, 2.8, 0.09);
        puff(level, ParticleTypes.BUBBLE, getX(), top - 1, getZ(), drops / 2, 3, 0.2);
        level.playSound(null, getX(), top, getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, getSoundSource(), 4, 0.5f);
    }

    /** Visible de loin : à la portée ordinaire, le pont d'un navire n'en verrait rien. */
    private static void puff(ServerLevel level, ParticleOptions what, double x, double y, double z, int count,
                             double wide, double speed) {
        level.players().forEach(player -> level.sendParticles(player, what, true, x, y, z, count, wide, 0.15, wide, speed));
    }

    // ------------------------------------------------------------------ être une baleine

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && act != Act.FLY && act != Act.LEAVE) {
            turn(Act.LEAVE);
        }
        return hurt;
    }

    @Override
    public void travel(Vec3 way) {
        move(MoverType.SELF, getDeltaMovement());
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(7);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
        // Elle passe au large ; et rien ne la pousse.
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
    public boolean causeFallDamage(float distance, float factor, DamageSource source) {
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

    @Override
    public float getVoicePitch() {
        return 0.5f;
    }
}
