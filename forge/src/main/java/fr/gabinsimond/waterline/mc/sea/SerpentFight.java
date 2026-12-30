package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Leap;
import fr.gabinsimond.waterline.mc.Waterline;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3f;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Le combat contre le serpent de mer. Le kraken s'en prend à la coque ; lui s'en prend aux hommes, et le navire n'y
 * perd rien. Il tourne autour, bondit par-dessus le pont, puis se dresse par le travers pour cracher.
 */
final class SerpentFight extends SeaFight {

    private enum Act { OMEN, CIRCLE, STALK, REAR, LEAP, TOWER }

    private static final int DEPTH = 10;
    private static final int OMEN = 7 * 20;
    private static final int CIRCLE = 9 * 20;
    /** Il n'arrive pas toujours à sa place : il bondit quand même. */
    private static final int STALK = 6 * 20;
    private static final int REARING = 30;
    private static final int TOWER = 10 * 20;
    private static final int INHALE = 90;
    private static final int SPIT = 130;
    private static final double RING = 24;
    private static final double RUN = 13;
    private static final double LEAPING = 1.15;
    private static final double BITE = 2.6;
    private static final double SURGE = 3;
    private static final ParticleOptions SHADOW = new DustParticleOptions(new Vector3f(0.05f, 0.3f, 0.28f), 2.2f);

    private final SeaSerpent beast;
    private final Set<UUID> bitten = new HashSet<>();
    private Act act = Act.OMEN;
    private Vec3 speed = new Vec3(0, 0, 0.5);
    /** Dans le repère du navire : il peut virer, le bond le suit. */
    private Leap leap;
    private Vector3d prey;
    private double done;
    private int leaps;
    private int side = 1;

    private SerpentFight(Quarry quarry, SeaSerpent beast) {
        super(quarry, Component.translatable("entity.waterline.sea_serpent"), BossEvent.BossBarColor.GREEN);
        this.beast = beast;
        beast.fight = this;
        beast.vigour(SeaSettings.SERPENT_LIFE.get()
            + (double) SeaSettings.SERPENT_LIFE_PER_HAND.get() * Math.max(1, crew.size()));
    }

    static boolean rouse(ServerPlayer player) {
        Quarry quarry = quarry(player).filter(one -> one.deep(26, DEPTH)).orElse(null);
        SeaSerpent beast = quarry == null ? null : SeaRegistry.SEA_SERPENT.get().create(quarry.level());
        if (beast == null) {
            return false;
        }
        beast.moveTo(quarry.at().x() + RING, quarry.level().getSeaLevel() - 8, quarry.at().z(), 0, 0);
        SerpentFight fight = new SerpentFight(quarry, beast);
        quarry.level().addFreshEntity(beast);
        fight.start(quarry.ship(), "Une crête fend l'eau et tourne autour du navire.");
        fight.sound(SoundEvents.ELDER_GUARDIAN_AMBIENT, 4, 0.7f);
        Waterline.LOGGER.info("mer : le serpent suit le navire {}, {} de vie", fight.ship, (int) beast.getMaxHealth());
        return true;
    }

    // ------------------------------------------------------------------ mener le combat

    @Override
    void play(LoadedServerShip hull, long now, long spent) {
        if (beast.isRemoved()) {
            retreat(null);
            return;
        }
        Vector3dc at = hull.getTransform().getPositionInWorld();
        double sea = level.getSeaLevel();
        switch (act) {
            case OMEN -> {
                circle(at, halfBeam(hull), sea - 2.6 + 0.8 * Math.sin(spent * 0.2), 0.55);
                if (spent % 4 == 0) {
                    puff(ParticleTypes.SPLASH, beast.getX(), sea + 0.1, beast.getZ(), 14, 0.8, 0.1);
                }
                if (spent > OMEN) {
                    hail(hull, "Un serpent de mer ! Il bondit par-dessus le pont : écartez-vous de l'ombre, puis frappez "
                        + "le corps qui passe.", ChatFormatting.RED);
                    sound(SoundEvents.ENDER_DRAGON_GROWL, 5, 1.3f);
                    begin(Act.CIRCLE);
                }
            }
            case CIRCLE -> {
                // Ses boucles sortent de l'eau l'une après l'autre.
                circle(at, halfBeam(hull), sea + 0.4 + 4.6 * Math.sin(spent * 0.17), 0.75);
                foam(sea);
                if (spent > CIRCLE) {
                    leaps = Math.min(4, 1 + Math.max(1, crew.size()));
                    begin(Act.STALK);
                }
            }
            case STALK -> {
                if (spent == 1) {
                    choose(hull);
                }
                Vec3 post = world(hull, leap.from());
                swim(new Vec3(post.x, sea - 5, post.z), 1.1, 0.16);
                if (spent > STALK || beast.position().distanceTo(new Vec3(post.x, sea - 5, post.z)) < 3) {
                    begin(Act.REAR);
                }
            }
            case REAR -> {
                Vec3 post = world(hull, leap.from());
                swim(new Vec3(post.x, sea + 3, post.z), 0.5, 0.4);
                beast.gape(true);
                if (spent == 1) {
                    sound(SoundEvents.RAVAGER_ROAR, 4, 1.4f);
                    splash(beast.position(), 1.5);
                }
                if (spent % 3 == 0) {
                    ring(level, SHADOW, world(hull, leap.through()).add(0, -1, 0), BITE);
                }
                if (spent > REARING) {
                    launch(hull);
                }
            }
            case LEAP -> {
                fly(hull);
                if (done >= 1) {
                    beast.gape(false);
                    splash(beast.position(), 2.5);
                    leaps--;
                    side = -side;
                    begin(leaps > 0 ? Act.STALK : Act.TOWER);
                }
            }
            case TOWER -> tower(hull, at, sea, spent);
        }
    }

    private void begin(Act next) {
        act = next;
        since = level.getGameTime();
        Waterline.LOGGER.info("mer : serpent du navire {}, {} : {} de vie", ship, next, (int) beast.getHealth());
    }

    /** Il nage vers un point, sans virer plus sec qu'un serpent de cette taille. */
    private void swim(Vec3 goal, double pace, double turn) {
        Vec3 gap = goal.subtract(beast.position());
        Vec3 wanted = gap.length() < pace ? gap : gap.normalize().scale(pace);
        speed = speed.add(wanted.subtract(speed).scale(turn));
        beast.setPos(beast.position().add(speed));
    }

    private void circle(Vector3dc at, double beam, double height, double pace) {
        double way = Math.atan2(beast.getX() - at.x(), beast.getZ() - at.z()) + 0.35;
        double far = RING + beam;
        swim(new Vec3(at.x() + far * Math.sin(way), height, at.z() + far * Math.cos(way)), pace, 0.2);
        // La hauteur suit de plus près que le cap, sinon les boucles s'aplatissent.
        beast.setPos(beast.getX(), Mth.lerp(0.25, beast.getY(), height), beast.getZ());
    }

    /** L'écume partout où son corps perce la surface. */
    private void foam(double sea) {
        if (level.getGameTime() % 3 != 0) {
            return;
        }
        double[] before = beast.trail().at(0);
        for (double back = 1.5; back < SeaSerpent.LENGTH; back += 1.5) {
            double[] here = beast.trail().at(back);
            if ((before[1] - sea) * (here[1] - sea) < 0) {
                puff(ParticleTypes.SPLASH, here[0], sea + 0.1, here[2], 10, 0.9, 0.1);
            }
            before = here;
        }
    }

    // ------------------------------------------------------------------ le bond

    /** Il prend son élan du bord où il est, vise un homme, et retombe de l'autre côté. */
    private void choose(LoadedServerShip hull) {
        List<ServerPlayer> within = crew.stream().filter(Player::isAlive).toList();
        ServerPlayer mark = within.isEmpty() ? null : within.get(dice.nextInt(within.size()));
        Vector3dc middle = hull.getTransform().getPositionInWorld();
        Vec3 aim = mark == null ? new Vec3(middle.x(), level.getSeaLevel() + 4, middle.z())
            : mark.position().add(0, 1, 0);
        double abeam = Voyages.heading(hull) + side * Math.PI / 2;
        double run = RUN + halfBeam(hull);
        Vec3 out = new Vec3(run * Math.sin(abeam), 0, -run * Math.cos(abeam));
        double sea = level.getSeaLevel();
        leap = new Leap(local(hull, new Vec3(aim.x + out.x, sea + 1, aim.z + out.z)), local(hull, aim),
            local(hull, new Vec3(aim.x - out.x, sea - 7, aim.z - out.z)));
    }

    /** Il part d'où il est vraiment. La cible, elle, ne bouge plus : qui a bougé s'en tire. */
    private void launch(LoadedServerShip hull) {
        leap = new Leap(local(hull, beast.position()), leap.through(), leap.to());
        done = 0;
        bitten.clear();
        sound(SoundEvents.TRIDENT_RIPTIDE_3, 4, 0.5f);
        begin(Act.LEAP);
    }

    private void fly(LoadedServerShip hull) {
        done = Math.min(1, done + leap.pace(done, LEAPING));
        Vec3 next = world(hull, leap.at(done));
        speed = next.subtract(beast.position());
        beast.setPos(next);
        puff(ParticleTypes.FALLING_WATER, next.x, next.y, next.z, 8, 1.2, 0);
        for (ServerPlayer player : level.players()) {
            if (!bitten.contains(player.getUUID()) && !player.isSpectator()
                    && player.position().add(0, 1, 0).distanceTo(next) < BITE
                    && player.hurt(beast.damageSources().mobAttack(beast), SeaSettings.SERPENT_BLOW.get())) {
                bitten.add(player.getUUID());
                // Le long du pont, pas par-dessus bord.
                Vec3 along = new Vec3(speed.z, 0, -speed.x).normalize();
                player.knockback(0.6, along.x, along.z);
            }
        }
    }

    // ------------------------------------------------------------------ la tour

    /** Dressé par le travers, hors de portée de sabre : c'est l'heure des canons et des arcs. */
    private void tower(LoadedServerShip hull, Vector3dc at, double sea, long spent) {
        double abeam = Voyages.heading(hull) + side * Math.PI / 2;
        double far = 15 + halfBeam(hull);
        double x = at.x() + far * Math.sin(abeam);
        double z = at.z() - far * Math.cos(abeam);
        if (spent == 1) {
            hail(hull, "Le serpent va se dresser " + Voyages.where(x - at.x(), z - at.z()) + ". Feu !", ChatFormatting.GOLD);
        }
        if (spent < 40) {
            swim(new Vec3(x, sea - 6, z), 1.2, 0.2);
        } else {
            double rise = sea + 11;
            Vec3 lean = new Vec3(at.x() - x, 0, at.z() - z).normalize().scale(Mth.clamp((spent - 60) / 8.0, 0, 5));
            swim(new Vec3(x + lean.x, rise, z + lean.z), 0.7, 0.25);
            foam(sea);
        }
        if (spent == INHALE) {
            List<ServerPlayer> within = crew.stream().filter(Player::isAlive).toList();
            prey = within.isEmpty() ? null : vector(local(hull, within.get(dice.nextInt(within.size())).position()));
            beast.gape(true);
            sound(SoundEvents.ENDER_DRAGON_GROWL, 4, 1.5f);
        }
        if (spent > INHALE && spent < SPIT && prey != null && spent % 3 == 0) {
            ring(level, SHADOW, world(hull, prey), SURGE);
            Vec3 mouth = beast.position();
            puff(ParticleTypes.BUBBLE_POP, mouth.x, mouth.y, mouth.z, 14, 1.2, 0.1);
        }
        if (spent == SPIT && prey != null) {
            spit(world(hull, prey));
        }
        if (spent == SPIT + 20) {
            beast.gape(false);
        }
        if (spent > TOWER) {
            begin(Act.CIRCLE);
        }
    }

    private void spit(Vec3 at) {
        Vec3 mouth = beast.position();
        for (double u = 0; u <= 1; u += 0.04) {
            Vec3 drop = mouth.lerp(at, u).add(0, 4 * u * (1 - u), 0);
            puff(ParticleTypes.SPLASH, drop.x, drop.y, drop.z, 12, 0.5, 0.1);
            puff(ParticleTypes.CLOUD, drop.x, drop.y, drop.z, 2, 0.3, 0.02);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 3, 0.5f);
        puff(ParticleTypes.SPLASH, at.x, at.y + 0.5, at.z, 80, 2, 0.3);
        for (ServerPlayer player : level.players()) {
            Vec3 gap = player.position().subtract(at);
            if (gap.horizontalDistance() < SURGE && Math.abs(gap.y) < 3 && !player.isSpectator()
                    && level.canSeeSky(BlockPos.containing(player.getEyePosition())) // sous le pont, on y échappe
                    && player.hurt(beast.damageSources().mobAttack(beast), SeaSettings.SERPENT_BLOW.get())) {
                player.knockback(0.8, mouth.x - at.x, mouth.z - at.z);
            }
        }
    }

    // ------------------------------------------------------------------ d'un repère à l'autre

    private static double[] local(LoadedServerShip hull, Vec3 at) {
        Vector3d to = hull.getTransform().getWorldToShip().transformPosition(new Vector3d(at.x, at.y, at.z));
        return new double[] {to.x, to.y, to.z};
    }

    private static Vector3d vector(double[] at) {
        return new Vector3d(at[0], at[1], at[2]);
    }

    private static Vec3 world(LoadedServerShip hull, double[] at) {
        return world(hull, vector(at));
    }

    private static Vec3 world(LoadedServerShip hull, Vector3d at) {
        Vector3d to = hull.getTransform().getShipToWorld().transformPosition(new Vector3d(at));
        return new Vec3(to.x, to.y, to.z);
    }

    // ------------------------------------------------------------------ ce qu'il est

    @Override
    void wounded(Beast struck, Player player) {
        super.wounded(struck, player);
        if (!beast.isAlive()) {
            slain(player);
        }
    }

    @Override
    double strength() {
        return beast.getHealth() / beast.getMaxHealth();
    }

    @Override
    Vec3 heart() {
        return beast.position();
    }

    @Override
    void sink(boolean slain) {
        beast.gape(false);
        beast.diving = !slain;
    }

    @Override
    void clear() {
        beast.discard();
    }

    @Override
    Foe foe() {
        return Foe.SERPENT;
    }

    @Override
    String title() {
        return "le serpent de mer";
    }

    @Override
    String describe() {
        return "Le serpent de mer : " + Math.round(100 * strength()) + " % de sa vie.";
    }

    @Override
    String farewell(Farewell why) {
        return switch (why) {
            case SUNK -> "Le navire coule. Le serpent s'éloigne.";
            case PORT -> "Le serpent n'approche pas des ports. Il plonge.";
            case SHALLOW -> "Trop peu d'eau pour le serpent : il renonce.";
            case BORED -> "Le serpent se lasse, et plonge.";
        };
    }

    @Override
    int bounty() {
        return SeaSettings.SERPENT_BOUNTY.get();
    }

    @Override
    int crates() {
        return SeaSettings.SERPENT_CRATES.get();
    }
}
