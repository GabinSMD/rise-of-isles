package fr.gabinsimond.waterline.mc.sea;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.sea.Lane;
import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.sea.Route;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.sea.TrafficLedger.Passage;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * La vie de la mer : des marchands de port en port, et les patrouilles de la Marine royale.
 *
 * <p>Tous avancent sans cesse, mais seulement sur la carte. À l'approche d'un joueur, le navire se bâtit là où il en est ;
 * quand plus personne ne le voit, il redevient un point sur sa route, avec ce qui lui reste de marins et de caisses.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Traffic {

    /** Du quai au mouillage. */
    private static final double OFFSHORE = 110;

    /** Les îles où l'on fait escale, en plus des deux ports : les plus proches du centre. */
    private static final int CALLS = 10;

    /** Plus près d'un joueur, un navire surgirait sous ses yeux. */
    private static final double TOO_CLOSE = 45;

    /** Où le vrai navire vise, devant lui sur sa route. */
    private static final double AHEAD = 90;

    /** Écarté à ce point de sa route, il en trace une autre. */
    private static final double ASTRAY = 150;

    /** À cette distance du mouillage, il y est. */
    private static final double ARRIVED = 40;

    /** Le but d'une frégate déroutée : un point de la mer, et non un port. */
    private static final String AT_SEA = "la mer";

    private record Stop(String title, double x, double z) {}

    private Traffic() {}

    // ------------------------------------------------------------------ la mer entière, une fois par seconde

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 7
                || !TrafficSettings.ACTIVE.get()) {
            return;
        }
        Archipelago world = ArchipelWorld.of(level.getServer()).orElse(null);
        if (world == null) {
            return;
        }
        TrafficLedger ledger = TrafficLedger.of(level.getServer());
        List<Stop> stops = stops(world);
        muster(level, ledger, stops);
        boolean plotted = false;
        for (Passage one : ledger.passages()) {
            if (one.ship != 0) {
                follow(level, one);
            }
            if (one.waiting(level.getGameTime())) {
                show(level, ledger, one);
                continue;
            }
            if (one.lost) {
                replace(level, ledger, one, stops);
            }
            if (one.lane == null || one.along >= one.lane.length() - ARRIVED) {
                if (one.lane != null && !one.to.isEmpty()) {
                    call(level, one);
                } else if (!plotted) { // une route par seconde : jamais deux calculs dans le même tour
                    plotted = true;
                    depart(level, world, one, stops);
                }
            } else if (one.ship == 0) {
                one.along += speed(one.kind);
            }
            show(level, ledger, one);
        }
        ledger.setDirty();
    }

    /** Autant de navires que le veut le réglage. Les nouveaux sont déjà en route : la mer ne se remplit pas depuis un port. */
    private static void muster(ServerLevel level, TrafficLedger ledger, List<Stop> stops) {
        for (Voyager.Kind kind : List.of(Voyager.Kind.MARCHAND, Voyager.Kind.MARINE)) {
            int wanted = kind == Voyager.Kind.MARINE ? TrafficSettings.PATROLS.get() : TrafficSettings.MERCHANTS.get();
            List<Passage> all = ledger.passages().stream().filter(one -> one.kind == kind).toList();
            if (all.size() < wanted) {
                Passage one = ledger.add(kind, Voyages.name(level, kind));
                one.from = stops.get(level.getRandom().nextInt(stops.size())).title();
                one.along = -1; // à placer quelque part sur sa première route
            } else if (all.size() > wanted) {
                all.stream().filter(one -> one.ship == 0).findFirst().ifPresent(ledger.passages()::remove);
            }
        }
    }

    private static List<Stop> stops(Archipelago world) {
        List<Stop> stops = new ArrayList<>();
        for (Harbour harbour : Harbour.values()) {
            stops.add(stop(harbour.title(), world.isle(harbour)));
        }
        List<Isle> homes = List.of(world.isle(Harbour.BRAISE), world.isle(Harbour.GALET));
        world.isles().stream().filter(isle -> !homes.contains(isle)).limit(CALLS)
            .forEach(isle -> stops.add(stop(isle.title(), isle)));
        return stops;
    }

    private static Stop stop(String title, Isle isle) {
        return new Stop(title, isle.port().x() + isle.port().seaX() * OFFSHORE, isle.port().z() + isle.port().seaZ() * OFFSHORE);
    }

    private static double speed(Voyager.Kind kind) {
        return (kind == Voyager.Kind.MARINE ? TrafficSettings.PATROL_SPEED : TrafficSettings.MERCHANT_SPEED).get() / 10.0;
    }

    /** Au mouillage devant le port où il allait. */
    private static void call(ServerLevel level, Passage one) {
        one.from = one.to;
        one.to = "";
        int seconds = TrafficSettings.CALL.get() * 60;
        one.until = level.getGameTime() + 20L * (seconds / 2 + level.getRandom().nextInt(seconds + 1));
    }

    private static void depart(ServerLevel level, Archipelago world, Passage one, List<Stop> stops) {
        Stop from = stops.stream().filter(stop -> stop.title().equals(one.from)).findFirst().orElse(stops.get(0));
        boolean scattered = one.along < 0;
        LoadedServerShip ship = one.ship == 0 ? null : Voyages.loaded(level, one.ship).orElse(null);
        Lane.Mark here = one.lane == null ? null : one.mark();
        double x = ship != null ? ship.getTransform().getPositionInWorld().x() : here != null ? here.x() : from.x();
        double z = ship != null ? ship.getTransform().getPositionInWorld().z() : here != null ? here.z() : from.z();
        List<Stop> choices = stops.stream().filter(stop -> !stop.title().equals(from.title())).toList();
        // Un marchand va le plus souvent d'un grand port à l'autre ; la Marine passe partout.
        Stop to = one.kind == Voyager.Kind.MARCHAND && level.getRandom().nextInt(100) < 60
            ? choices.get(0) : choices.get(level.getRandom().nextInt(choices.size()));
        if (!plot(world, one, x, z, to)) {
            one.until = level.getGameTime() + 600;
            return;
        }
        one.along = scattered ? level.getRandom().nextDouble() * one.lane.length() * 0.9 : 0;
        if (one.ship == 0) { // il a refait ses vivres et sa cargaison
            one.hands = -1;
            one.crates = -1;
        }
        Waterline.LOGGER.debug("trafic : {} va de {} à {}", one.name, one.from, one.to);
    }

    private static boolean plot(Archipelago world, Passage one, double x, double z, Stop to) {
        List<double[]> points = new ArrayList<>();
        points.add(new double[] {x, z});
        points.addAll(Route.plot(world::sounding, Pilot.DRAUGHT, x, z, to.x(), to.z()));
        if (points.size() < 2) {
            return false;
        }
        one.lane = new Lane(points);
        one.along = 0;
        one.to = to.title();
        return true;
    }

    /** Un autre équipage, sur un autre navire, qui part d'un grand port. */
    private static void replace(ServerLevel level, TrafficLedger ledger, Passage one, List<Stop> stops) {
        one.lost = false;
        one.lane = null;
        one.along = 0;
        one.hands = -1;
        one.crates = -1;
        one.name = Voyages.name(level, one.kind);
        one.from = stops.get(level.getRandom().nextInt(Harbour.values().length)).title();
        one.to = "";
        ledger.setDirty();
    }

    // ------------------------------------------------------------------ vu ou pas vu

    /** Le vrai navire fait foi : où il en est, et s'il est encore à son équipage. */
    private static void follow(ServerLevel level, Passage one) {
        Voyager voyager = SeaLedger.of(level.getServer()).voyager(one.ship).orElse(null);
        if (voyager == null || !voyager.sails()) {
            one.ship = 0;
            one.lost = true;
            one.until = level.getGameTime() + TrafficSettings.REPLACED.get() * 1200L;
            return;
        }
        Voyages.loaded(level, one.ship).ifPresent(ship -> {
            Vector3dc at = ship.getTransform().getPositionInWorld();
            if (one.lane != null) {
                one.along = one.lane.nearest(at.x(), at.z());
            }
            one.hands = voyager.hands;
            one.crates = Voyages.crates(level, ship);
        });
    }

    /**
     * Plus personne ne le voit : il redevient un point sur sa route.
     *
     * @param quarry où est le navire qu'il chassait encore : il y retourne
     */
    static void withdraw(ServerLevel level, Voyager voyager, Optional<Vector3dc> quarry) {
        TrafficLedger.of(level.getServer()).passage(voyager.passage).filter(one -> one.ship == voyager.ship)
            .ifPresent(one -> {
                one.ship = 0;
                if (one.lane != null) {
                    Lane.Mark at = one.mark();
                    quarry.ifPresent(there -> divert(level, one, at.x(), at.z(), there.x(), there.z()));
                }
            });
    }

    private static void divert(ServerLevel level, Passage one, double x, double z, double toX, double toZ) {
        ArchipelWorld.of(level.getServer()).filter(world -> plot(world, one, x, z, new Stop(AT_SEA, toX, toZ)))
            .ifPresent(world -> {
                one.until = 0;
                Waterline.LOGGER.info("marine : {} se déroute vers {}, {}", one.name, (int) toX, (int) toZ);
            });
    }

    /** Jusqu'où un navire neuf avance : la physique veut aussi les tronçons d'à côté. */
    static double reach(ServerLevel level) {
        return Shipwright.sight(level);
    }

    /** Le bâtit si un joueur approche, et si la mer visible n'est pas déjà pleine. */
    private static void show(ServerLevel level, TrafficLedger ledger, Passage one) {
        if (one.ship != 0 || one.lost || one.lane == null || level.getGameTime() - one.tried < 60) {
            return;
        }
        Lane.Mark at = one.mark();
        double nearest = level.players().stream()
            .mapToDouble(player -> Math.hypot(player.getX() - at.x(), player.getZ() - at.z())).min().orElse(Double.MAX_VALUE);
        if (nearest > reach(level) || nearest < TOO_CLOSE
                || ledger.passages().stream().filter(other -> other.ship != 0).count() >= TrafficSettings.SHOWN.get()) {
            return;
        }
        one.tried = level.getGameTime();
        launch(level, one, at);
    }

    private static boolean launch(ServerLevel level, Passage one, Lane.Mark at) {
        Voyager voyager = Voyages.sail(level, one, at).orElse(null);
        if (voyager == null) {
            return false;
        }
        one.ship = voyager.ship;
        return true;
    }

    // ------------------------------------------------------------------ mener le vrai navire

    /** Le cap que veut ce navire, et sa vitesse. Vide au mouillage. */
    static Optional<double[]> steer(ServerLevel level, Voyager voyager, Vector3dc at) {
        Passage one = TrafficLedger.of(level.getServer()).passage(voyager.passage).orElse(null);
        if (one == null || one.lane == null || one.to.isEmpty() || one.waiting(level.getGameTime())) {
            return Optional.empty();
        }
        double along = one.lane.nearest(at.x(), at.z());
        Lane.Mark here = one.lane.at(along, 0);
        if (Math.hypot(here.x() - at.x(), here.z() - at.z()) > ASTRAY && level.getGameTime() % 200 == 0) {
            // La chasse l'a mené loin : revenir tout droit passerait par-dessus une île.
            ArchipelWorld.of(level.getServer()).ifPresent(world -> stops(world).stream()
                .filter(stop -> stop.title().equals(one.to)).findFirst()
                .ifPresent(stop -> plot(world, one, at.x(), at.z(), stop)));
            along = one.lane.nearest(at.x(), at.z());
        }
        boolean last = along + AHEAD >= one.lane.length();
        Lane.Mark goal = one.lane.at(along + AHEAD, last ? 0 : 24 + one.id % 3 * 7);
        return Optional.of(new double[] {Pilot.bearing(goal.x() - at.x(), goal.z() - at.z()), speed(one.kind)});
    }

    /** Un marchand appelle à l'aide : la patrouille la plus proche change de route. */
    static void alarm(ServerLevel level, double x, double z) {
        TrafficLedger.of(level.getServer()).passages().stream()
            .filter(one -> one.kind == Voyager.Kind.MARINE && !one.lost && one.ship == 0 && one.lane != null)
            .min(Comparator.comparingDouble(one -> Math.hypot(one.mark().x() - x, one.mark().z() - z)))
            .ifPresent(one -> divert(level, one, one.mark().x(), one.mark().z(), x, z));
    }

    /** Où il va, pour qui le croise. Vide s'il est au mouillage. */
    static String bound(ServerLevel level, Voyager voyager) {
        return TrafficLedger.of(level.getServer()).passage(voyager.passage).map(one -> one.to).orElse("");
    }

    /** Les voiles à l'horizon que ce joueur devine sans qu'elles soient encore de vrais navires. */
    static List<ChartView.Sight> sails(ServerPlayer player) {
        List<ChartView.Sight> sails = new ArrayList<>();
        if (!TrafficSettings.ACTIVE.get()) {
            return sails;
        }
        for (Passage one : TrafficLedger.of(player.server).passages()) {
            if (one.ship != 0 || one.lost || one.lane == null) {
                continue;
            }
            Lane.Mark at = one.mark();
            if (Math.hypot(at.x() - player.getX(), at.z() - player.getZ()) < Voyages.SIGHT) {
                sails.add(new ChartView.Sight(one.name, (int) at.x(), (int) at.z(),
                    Math.floorMod((int) Math.toDegrees(at.heading()), 360),
                    one.kind == Voyager.Kind.MARINE && Watchlist.wanted(player)));
            }
        }
        return sails;
    }

    // ------------------------------------------------------------------ commandes

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        var order = Commands.literal("trafic").requires(source -> source.hasPermission(2))
            .executes(context -> list(context.getSource()));
        for (Voyager.Kind kind : List.of(Voyager.Kind.MARCHAND, Voyager.Kind.MARINE)) {
            order.then(Commands.literal(kind.file).executes(context -> bring(context.getSource(), kind)));
        }
        event.getDispatcher().register(Commands.literal("naval").then(order));
    }

    private static int list(CommandSourceStack source) {
        List<Passage> all = TrafficLedger.of(source.getServer()).passages();
        long now = source.getServer().overworld().getGameTime();
        StringBuilder text = new StringBuilder(all.size() + " navires de passage");
        for (Passage one : all) {
            text.append('\n').append(one.kind.file).append(" « ").append(one.name).append(" » : ");
            if (one.lost) {
                text.append("perdu, remplacé dans ").append(Math.max(0, one.until - now) / 20).append(" s");
            } else if (one.lane == null) {
                text.append("à ").append(one.from);
            } else {
                Lane.Mark at = one.mark();
                text.append(one.waiting(now) || one.to.isEmpty() ? "au mouillage à " + one.from
                    : "de " + one.from + " à " + one.to).append(", ").append((int) at.x()).append(' ').append((int) at.z())
                    .append(one.ship != 0 ? ", navire " + one.ship : "");
            }
        }
        source.sendSuccess(() -> Component.literal(text.toString()), false);
        return all.size();
    }

    /** Fait passer un de ces navires près de qui le demande, sans rien changer à sa destination. */
    private static int bring(CommandSourceStack source, Voyager.Kind kind) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.serverLevel();
        Archipelago world = ArchipelWorld.of(source.getServer()).orElse(null);
        Passage one = TrafficLedger.of(source.getServer()).passages().stream()
            .filter(any -> any.kind == kind && any.ship == 0 && !any.lost && !any.to.isEmpty()).findFirst().orElse(null);
        double[] at = world == null || one == null || level.dimension() != Level.OVERWORLD ? null
            : Shipwright.offing(level, world, player.getX(), player.getZ(), Voyages.course(player)).orElse(null);
        if (at != null) {
            Stop to = stops(world).stream().filter(stop -> stop.title().equals(one.to)).findFirst()
                .orElse(stops(world).get(0));
            // Il croise devant le joueur avant de reprendre sa route.
            one.until = 0;
            if (plot(world, one, at[0], at[1], to)
                    && launch(level, one, new Lane.Mark(at[0], at[1], one.lane.at(0, 0).heading()))) {
                source.sendSuccess(() -> Component.literal(one.name + " passe " + Voyages.where(player, at)), true);
                return 1;
            }
        }
        source.sendFailure(Component.literal("pas ici : il faut le large du monde Rise of Isles, avec assez d'eau autour"));
        return 0;
    }
}
