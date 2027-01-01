package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.mc.Waterline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * L'équipage noyé. La nuit, ou dans la tempête, il monte à bord par les deux flancs, puis son capitaine le suit. Le
 * navire n'y perd rien : c'est un abordage. Au lever du jour, tout s'efface.
 */
final class Haunting extends SeaFight {

    private enum Act { OMEN, CREW, CAPTAIN }

    private static final int OMEN = 8 * 20;
    /** Qu'il en reste ou non, le capitaine finit par monter. */
    private static final int CREW = 50 * 20;
    private static final int MOST = 7;
    /** Trop loin de sa proie, ou tombé à l'eau, le capitaine disparaît et revient près d'elle. */
    private static final double LOST = 9;

    private final List<Revenant> men = new ArrayList<>();
    private Act act = Act.OMEN;
    private Revenant captain;
    private Vec3 at;
    private int calls;

    private Haunting(Quarry quarry) {
        super(quarry, Component.translatable("entity.waterline.drowned_captain"), BossEvent.BossBarColor.BLUE);
        at = new Vec3(quarry.at().x(), level.getSeaLevel(), quarry.at().z());
    }

    static boolean rouse(ServerPlayer player) {
        Quarry quarry = quarry(player).filter(one -> dark(one.level())).orElse(null);
        if (quarry == null) {
            return false;
        }
        Haunting fight = new Haunting(quarry);
        fight.start(quarry.ship(), "Une cloche sonne sous l'eau. La brume se lève autour du navire.");
        fight.sound(SoundEvents.BELL_RESONATE, 4, 0.5f);
        Waterline.LOGGER.info("mer : l'équipage noyé suit le navire {}", fight.ship);
        return true;
    }

    static boolean dark(net.minecraft.server.level.ServerLevel level) {
        return level.isNight() || Storm.brewing();
    }

    // ------------------------------------------------------------------ mener le combat

    @Override
    void play(LoadedServerShip hull, long now, long spent) {
        Vector3dc middle = hull.getTransform().getPositionInWorld();
        at = new Vec3(middle.x(), level.getSeaLevel(), middle.z());
        men.removeIf(man -> !man.isAlive());
        if (!dark(level)) {
            retreat("Le jour se lève. L'équipage noyé s'efface.");
            return;
        }
        mist(hull, spent);
        switch (act) {
            case OMEN -> {
                if (spent % 50 == 0) {
                    sound(SoundEvents.BELL_BLOCK, 3, 0.5f);
                }
                if (spent > OMEN) {
                    board(hull, SeaRegistry.DROWNED_SAILOR.get(), Math.min(MOST, SeaSettings.REVENANTS.get() + crew.size()));
                    hail(hull, "Des noyés montent à bord ! Repoussez-les.", ChatFormatting.RED);
                    begin(Act.CREW);
                }
            }
            case CREW -> {
                if (spent > 60 && men.isEmpty() || spent > CREW) {
                    List<Revenant> risen = board(hull, SeaRegistry.DROWNED_CAPTAIN.get(), 1);
                    if (risen.isEmpty()) {
                        retreat(null);
                        return;
                    }
                    captain = risen.get(0);
                    captain.vigour(SeaSettings.CAPTAIN_LIFE.get()
                        + (double) SeaSettings.CAPTAIN_LIFE_PER_HAND.get() * Math.max(1, crew.size()));
                    hail(hull, "Le capitaine noyé réclame votre navire. Quand il lève son ancre, reculez.",
                        ChatFormatting.GOLD);
                    sound(SoundEvents.WITHER_SPAWN, 2, 0.6f);
                    begin(Act.CAPTAIN);
                }
            }
            case CAPTAIN -> {
                if (!captain.isAlive()) {
                    // Tombé sous les coups d'un marin engagé : la victoire est à celui qui le paie.
                    ServerPlayer winner = crew.stream().findFirst().orElse(null);
                    if (winner == null) {
                        retreat(null);
                    } else {
                        hit(winner);
                        slain(winner);
                    }
                } else if (now % 40 == 0) {
                    pursue(hull);
                }
            }
        }
    }

    private void begin(Act next) {
        act = next;
        since = level.getGameTime();
        Waterline.LOGGER.info("mer : équipage noyé du navire {}, {} : {} à bord", ship, next, men.size());
    }

    private void mist(LoadedServerShip hull, long spent) {
        if (spent % 4 != 0) {
            return;
        }
        for (int i = 0; i < 5; i++) {
            double way = dice.nextDouble() * 2 * Math.PI;
            double far = 9 + halfBeam(hull) + 8 * dice.nextDouble();
            double x = at.x + far * Math.sin(way);
            double z = at.z + far * Math.cos(way);
            puff(ParticleTypes.CLOUD, x, at.y + 0.6, z, 3, 2, 0.01);
            puff(ParticleTypes.SOUL_FIRE_FLAME, x, at.y + 0.4, z, 1, 1, 0.01);
        }
    }

    /** Ils montent par les flancs, un bord après l'autre. */
    private List<Revenant> board(LoadedServerShip hull, EntityType<Revenant> kind, int wanted) {
        List<Revenant> risen = new ArrayList<>();
        for (int i = 0; i < wanted; i++) {
            Vec3 rail = rail(level, hull, i % 2 == 0 ? 1 : -1);
            Revenant man = rail == null ? null : kind.create(level);
            if (man == null) {
                continue;
            }
            man.moveTo(rail.x, rail.y, rail.z, 0, 0);
            man.fight = this;
            man.arm();
            level.addFreshEntity(man);
            men.add(man);
            risen.add(man);
            surface(rail);
        }
        return risen;
    }

    private void surface(Vec3 where) {
        puff(ParticleTypes.SPLASH, where.x, where.y + 0.5, where.z, 40, 0.6, 0.2);
        puff(ParticleTypes.SOUL, where.x, where.y + 1, where.z, 6, 0.5, 0.03);
        level.playSound(null, where.x, where.y, where.z, SoundEvents.DROWNED_SWIM,
            net.minecraft.sounds.SoundSource.HOSTILE, 2, 0.6f);
    }

    /** Un bout de pont, juste à l'intérieur de la lisse. */
    static Vec3 rail(ServerLevel level, LoadedServerShip hull, int side) {
        for (int tries = 0; tries < 8; tries++) {
            Vector3d at = Kraken.berth(level, hull, side, 0.2 + 0.6 * level.getRandom().nextDouble(), Integer.MAX_VALUE)
                .map(Kraken.Berth::rail).orElse(null);
            if (at != null) {
                Vector3d to = hull.getTransform().getShipToWorld().transformPosition(new Vector3d(at));
                return new Vec3(to.x, to.y + 0.2, to.z);
            }
        }
        return null;
    }

    /** Il ne lâche pas sa proie, et rappelle des hommes à chaque tiers de sa vie. */
    private void pursue(LoadedServerShip hull) {
        ServerPlayer prey = crew.stream().filter(Player::isAlive)
            .min((a, b) -> Double.compare(a.distanceTo(captain), b.distanceTo(captain))).orElse(null);
        if (prey != null && captain.windup(0) < 0 && (captain.isInWater() || captain.distanceTo(prey) > LOST)) {
            Vec3 best = null;
            for (int i = 0; i < 6; i++) {
                Vec3 rail = rail(level, hull, i % 2 == 0 ? 1 : -1);
                if (rail != null && (best == null || rail.distanceTo(prey.position()) < best.distanceTo(prey.position()))) {
                    best = rail;
                }
            }
            if (best != null) {
                surface(captain.position());
                captain.teleportTo(best.x, best.y, best.z);
                captain.setTarget(prey);
                surface(best);
            }
        }
        if (calls < 2 && strength() < (2 - calls) / 3.0) {
            calls++;
            board(hull, SeaRegistry.DROWNED_SAILOR.get(), Math.min(MOST, 1 + crew.size()));
            captain.playSound(SoundEvents.BELL_BLOCK, 3, 0.5f);
            tell("Il rappelle ses hommes !");
        }
    }

    void struck(Revenant man, Player player) {
        hit(player);
        if (man == captain && !man.isAlive()) {
            slain(player);
        }
    }

    // ------------------------------------------------------------------ ce qu'il est

    @Override
    double strength() {
        return captain == null ? 1 : captain.getHealth() / captain.getMaxHealth();
    }

    @Override
    Vec3 heart() {
        return at;
    }

    @Override
    void sink(boolean slain) {
        for (Revenant man : men) {
            if (man.isAlive()) {
                surface(man.position());
                man.discard();
            }
        }
    }

    @Override
    void clear() {
        men.forEach(Revenant::discard);
    }

    @Override
    Foe foe() {
        return Foe.NOYES;
    }

    @Override
    String title() {
        return "le capitaine noyé";
    }

    @Override
    String describe() {
        return captain == null ? "L'équipage noyé : " + men.size() + " à bord."
            : "Le capitaine noyé : " + Math.round(100 * strength()) + " % de sa vie.";
    }

    @Override
    String farewell(Farewell why) {
        return switch (why) {
            case SUNK -> "Le capitaine noyé a eu son navire. Il redescend avec.";
            case PORT, SHALLOW -> "L'équipage noyé ne s'approche pas de la terre. Il s'efface.";
            case BORED -> "La cloche se tait. L'équipage noyé s'efface.";
        };
    }

    @Override
    int bounty() {
        return SeaSettings.CAPTAIN_BOUNTY.get();
    }

    @Override
    int crates() {
        return SeaSettings.CAPTAIN_CRATES.get();
    }

    @Override
    int worth() {
        return Deed.PIRATE.worth();
    }
}
