package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.sea.Rendezvous;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Ground;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Zone;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.sea.Shoal;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;

/**
 * La course : d'une bouée verte à une bouée rouge. Chaque navire a son propre chronomètre, qui part quand il quitte la
 * première : on court à l'heure qu'on veut, seul contre un temps ou bord à bord. Le meilleur à la fin a le prix.
 */
final class Regatta implements Affair {

    static final Regatta CALL = new Regatta();

    /** À cette distance d'une bouée, on y est. */
    private static final double GATE = 26;
    /** Les bouées sont mises à l'eau avant qu'on puisse les voir. */
    private static final double NEAR = 140;
    /** Un navire resté en route plus que cela a abandonné. */
    private static final long LONGEST = 30 * 1200L;

    /** L'instant où chaque navire a quitté le départ. Un redémarrage les y renvoie. */
    private static final Map<Long, Long> RUNS = new HashMap<>();

    private Regatta() {}

    static void forget() {
        RUNS.clear();
    }

    @Override
    public String title() {
        return "Course en mer";
    }

    @Override
    public String told(Call call) {
        return SeaSettings.RACE_PRIZE.get() + " doublons au navire le plus rapide, de la bouée verte à la bouée rouge, "
            + length(call) + " blocs plus loin.";
    }

    private static int length(Call call) {
        return (int) Math.round(call.spot.away(call.goal.x(), call.goal.z()));
    }

    @Override
    public String clue(Call call) {
        return call.best > 0 ? "À battre : " + clock(call.best) + ", par " + call.winners() : "Personne n'a encore de temps";
    }

    static String clock(long ticks) {
        long seconds = ticks / 20;
        return seconds < 60 ? seconds + " s" : seconds / 60 + " min " + seconds % 60 + " s";
    }

    @Override
    public int minutes() {
        return SeaSettings.RACE_MINUTES.get();
    }

    /** Qui est déjà en route a le droit de finir. */
    @Override
    public boolean busy(ServerLevel level, Call call) {
        return !RUNS.isEmpty();
    }

    @Override
    public Optional<Call> plan(ServerLevel level, Archipelago world, Random dice) {
        RUNS.clear();
        Ground ground = (x, z) -> Shoal.drifts(world::sounding, x, z) && Calls.free(level, world, x, z);
        for (int i = 0; i < 4; i++) {
            Spot from = Calls.seek(level, world, ground, dice).orElse(null);
            Spot goal = from == null ? null
                : Rendezvous.across(from, SeaSettings.RACE_LENGTH.get(), ground, dice).orElse(null);
            if (goal != null) {
                Call call = new Call(SeaEvent.COURSE, "la course", level.getGameTime(), from, new Zone(from.x(), from.z(), 0));
                call.found = true;
                call.goal = goal;
                return Optional.of(call);
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean build(ServerLevel level, SeaLedger ledger, Call call) {
        if (!Ruin.loaded(level, call.spot.x(), call.spot.z(), 6)) {
            return false;
        }
        Ruin.buoy(level, ledger, call.spot.x(), call.spot.z(), Blocks.LIME_WOOL);
        Waterline.LOGGER.info("appel : départ de la course en {}, {}, arrivée en {}, {}", call.spot.x(), call.spot.z(),
            call.goal.x(), call.goal.z());
        return true;
    }

    // ------------------------------------------------------------------ courir

    @Override
    public boolean over(ServerLevel level, SeaLedger ledger, Call call) {
        if (!call.goalBuilt && Calls.anyone(level, call.goal.x(), call.goal.z(), NEAR)
                && Ruin.loaded(level, call.goal.x(), call.goal.z(), 6)) {
            Ruin.buoy(level, ledger, call.goal.x(), call.goal.z(), Blocks.RED_WOOL);
            call.goalBuilt = true;
            ledger.setDirty();
        }
        long now = level.getGameTime();
        RUNS.values().removeIf(start -> now - start > LONGEST);
        Map<Long, List<ServerPlayer>> decks = level.players().stream()
            .filter(player -> !player.isSpectator() && player.isAlive() && Voyages.under(player).isPresent())
            .collect(Collectors.groupingBy(player -> Voyages.under(player).orElseThrow().getId(), LinkedHashMap::new,
                Collectors.toList()));
        decks.forEach((ship, crew) -> {
            var at = Calls.at(crew.get(0));
            if (call.spot.away(at.x, at.z) < GATE) {
                if (RUNS.put(ship, now) == null) {
                    crew.forEach(player -> player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 1.5f, 1.2f));
                }
                say(crew, "Au départ. Le chronomètre part quand vous quittez la bouée.");
                return;
            }
            Long start = RUNS.get(ship);
            if (start == null) {
                return;
            }
            if (call.goal.away(at.x, at.z) < GATE) {
                RUNS.remove(ship);
                arrive(level, ledger, call, crew, now - start);
            } else {
                say(crew, clock(now - start) + "  ·  arrivée à "
                    + WreckSite.direction((int) (call.goal.x() - at.x), (int) (call.goal.z() - at.z)));
            }
        });
        return false;
    }

    private static void say(List<ServerPlayer> crew, String words) {
        crew.forEach(player -> player.displayClientMessage(Component.literal(words).withStyle(ChatFormatting.GOLD), true));
    }

    private static void arrive(ServerLevel level, SeaLedger ledger, Call call, List<ServerPlayer> crew, long time) {
        String names = crew.stream().map(player -> player.getGameProfile().getName()).collect(Collectors.joining(", "));
        boolean first = call.best == 0 || time < call.best;
        if (first) {
            call.best = time;
            call.racers.clear();
            crew.forEach(player -> call.racers.put(player.getUUID(), player.getGameProfile().getName()));
        }
        for (ServerPlayer player : crew) {
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1, 1);
            if (call.finishers.add(player.getUUID()) && SeaSettings.RACE_FINISH.get() > 0) {
                ledger.owe(level, player.getUUID(), SeaSettings.RACE_FINISH.get(), "Pour avoir fini la course");
            }
        }
        ledger.setDirty();
        String news = names + (first ? (crew.size() > 1 ? " prennent" : " prend") + " la tête de la course en "
            : (crew.size() > 1 ? " finissent" : " finit") + " la course en ") + clock(time) + ".";
        Calls.tell(level, news, first ? ChatFormatting.GOLD : ChatFormatting.YELLOW);
        Waterline.LOGGER.info("appel : {}", news);
    }

    /** Le prix se partage entre ceux qui étaient à bord : un équipage nombreux n'en gagne pas plus. */
    @Override
    public String settle(ServerLevel level, SeaLedger ledger, Call call) {
        RUNS.clear();
        if (call.best == 0) {
            return "La course est finie. Personne n'a franchi l'arrivée.";
        }
        String names = call.winners();
        int share = Math.max(1, SeaSettings.RACE_PRIZE.get() / call.racers.size());
        call.racers.keySet().forEach(id -> {
            ledger.owe(level, id, share, "Prix de la course");
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null) {
                Seasons.award(player, Deed.COURSE, Deed.COURSE.worth());
            }
        });
        String news = names + (call.racers.size() > 1 ? " gagnent" : " gagne") + " la course en " + clock(call.best) + ".";
        var one = call.racers.keySet().iterator().next();
        HarbourLink.tell(call.kind.id(), news, one, CrewReport.of(level.getServer(), one));
        return news;
    }

    /** Deux lieux précis : on ne cherche pas, on court. */
    @Override
    public List<ChartView.Zone> zones(Call call, int minutes) {
        return List.of(new ChartView.Zone("Course : départ", clue(call), call.spot.x(), call.spot.z(), 0, minutes),
            new ChartView.Zone("Course : arrivée", clue(call), call.goal.x(), call.goal.z(), 0, minutes));
    }
}
