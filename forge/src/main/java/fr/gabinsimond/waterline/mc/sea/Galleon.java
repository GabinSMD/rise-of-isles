package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Lane;
import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.sea.Rendezvous;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Ground;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.Route;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.sea.Shoal;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.gunnery.Shipwrecks;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Le galion chargé d'or : il traverse l'archipel avec une frégate de la Marine royale, et tout le monde sait où il va.
 * Loin des joueurs, il n'est qu'un point sur sa route. Vaincu ou coulé, il paie chacun de ceux qui l'ont attaqué.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
final class Galleon implements Affair {

    static final Galleon CALL = new Galleon();

    static final List<String> NAMES = List.of("La Toison d'Or", "Le Soleil Royal", "Le Trésorier", "La Dorade",
        "Le Doublon", "La Reine de Cuivre");

    /** Le cercle qui l'entoure tant que personne ne l'a vu. Il fait route avec lui. */
    private static final int HAZE = 160;
    /** À cette distance, on l'a vu. */
    private static final double SIGHTED = 95;
    /** Plus près d'un joueur, un navire surgirait sous ses yeux. */
    private static final double TOO_CLOSE = 45;
    /** Où il vise, devant lui sur sa route. */
    private static final double AHEAD = 90;
    /** La place de la frégate : par son travers tribord, un peu en avant. */
    private static final double ABEAM = 46;
    private static final double LEAD = 12;
    /** Où elle peut apparaître, en avant puis par le travers du galion : à sa place, de l'autre bord, ou sur l'arrière. */
    private static final double[][] PLACES = {{LEAD, ABEAM}, {LEAD, -ABEAM}, {-ABEAM, ABEAM}, {-ABEAM, -ABEAM}};
    private static final int MOST = 14;

    private Galleon() {}

    // ------------------------------------------------------------------ dire

    @Override
    public String title() {
        return "Galion chargé d'or";
    }

    @Override
    public String told(Call call) {
        return "« " + call.name + " » traverse l'archipel, escorté par « " + call.escortName
            + " », de la Marine royale. Sa destination est sur la carte.";
    }

    @Override
    public String clue(Call call) {
        return call.guards == 0 ? "Il n'a plus d'escorte" : "Escorté par « " + call.escortName + " »";
    }

    /** Lui, puis le bout de sa route : on peut l'attendre au passage. */
    @Override
    public List<ChartView.Zone> zones(Call call, int minutes) {
        List<ChartView.Zone> zones = new ArrayList<>(Affair.super.zones(call, minutes));
        zones.add(new ChartView.Zone("Destination du galion", "Au bout, son or est à l'abri", call.goal.x(), call.goal.z(),
            0, minutes));
        return zones;
    }

    @Override
    public String settle(ServerLevel level, SeaLedger ledger, Call call) {
        return "« " + call.name + " » est au port, et son or à l'abri.";
    }

    // ------------------------------------------------------------------ faire route

    private static double speed() {
        return SeaSettings.GALLEON_SPEED.get() / 10.0;
    }

    @Override
    public Optional<Call> plan(ServerLevel level, Archipelago world, Random dice) {
        Ground ground = (x, z) -> Shoal.drifts(world::sounding, x, z) && Calls.free(level, world, x, z);
        double length = SeaSettings.GALLEON_ROUTE.get();
        for (int i = 0; i < 4; i++) {
            // Le milieu de sa route est à peu près aussi loin de tous.
            Spot middle = Calls.seek(level, world, ground, dice).orElse(null);
            List<Spot> ends = middle == null ? null : Rendezvous.through(middle, length,
                (x, z) -> ground.suits(x, z) && !Calls.anyone(level, x, z, 250), dice).orElse(null);
            if (ends == null) {
                continue;
            }
            List<double[]> points = new ArrayList<>();
            points.add(new double[] {ends.get(0).x(), ends.get(0).z()});
            if (!lead(world, points, middle) || !lead(world, points, ends.get(1))) {
                continue;
            }
            Spot from = ends.get(0);
            Call call = new Call(SeaEvent.GALION, NAMES.get(dice.nextInt(NAMES.size())), level.getGameTime(), from,
                Rendezvous.around(from, HAZE, dice));
            call.lane = new Lane(points);
            call.goal = ends.get(1);
            call.goalBuilt = true; // rien à y bâtir
            call.escortName = Voyages.name(level, Voyager.Kind.MARINE);
            return Optional.of(call);
        }
        return Optional.empty();
    }

    /** Prolonge la route jusque-là, en contournant les îles. */
    private static boolean lead(Archipelago world, List<double[]> points, Spot to) {
        double[] last = points.get(points.size() - 1);
        List<double[]> more = Route.plot(world::sounding, Pilot.DRAUGHT, last[0], last[1], to.x(), to.z());
        points.addAll(more);
        return !more.isEmpty();
    }

    /** Le temps qu'il lui faut pour arriver. */
    @Override
    public long left(ServerLevel level, Call call) {
        double way = call.lane.length() - call.along;
        return way < 30 ? 0 : (long) (20 * way / speed());
    }

    /** Un navire qui n'arrive jamais serait un navire coincé. */
    @Override
    public int minutes() {
        return (int) Math.ceil(SeaSettings.GALLEON_ROUTE.get() / speed() / 60) + 5;
    }

    @Override
    public void advance(ServerLevel level, SeaLedger ledger, Call call) {
        LoadedServerShip hull = call.ship == -1 ? null : Voyages.loaded(level, call.ship).orElse(null);
        Spot now;
        if (hull != null) {
            Vector3dc at = hull.getTransform().getPositionInWorld();
            call.along = Math.max(call.along, call.lane.nearest(at.x(), at.z()));
            now = new Spot((int) at.x(), (int) at.z());
        } else {
            call.along = Math.min(call.lane.length(), call.along + speed());
            Lane.Mark at = call.lane.at(call.along, 0);
            now = new Spot((int) at.x(), (int) at.z());
        }
        call.zone = Rendezvous.shift(call.zone, call.spot, now);
        call.spot = now;
        ledger.setDirty();
    }

    /** Vrai pour le galion et sa frégate, tant que l'appel court. */
    static boolean sails(ServerLevel level, Voyager one) {
        Call call = call(level);
        return call != null && (one.ship == call.ship || one.ship == call.escort);
    }

    /** Le cap et la vitesse que veut ce navire, s'il est l'un des deux. */
    static Optional<double[]> steer(ServerLevel level, Voyager one, Vector3dc at) {
        Call call = call(level);
        if (call == null || one.ship != call.ship && one.ship != call.escort) {
            return Optional.empty();
        }
        if (one.ship == call.ship) {
            Lane.Mark goal = call.lane.at(call.lane.nearest(at.x(), at.z()) + AHEAD, 0);
            return Optional.of(new double[] {Pilot.bearing(goal.x() - at.x(), goal.z() - at.z()), speed()});
        }
        // La frégate règle son allure pour rester à sa place, sans jamais couper la route du galion.
        double late = call.along + LEAD - call.lane.nearest(at.x(), at.z());
        // Bâtie à bâbord faute de place, elle y reste : rejoindre tribord la jetterait sur le galion.
        Lane.Mark goal = call.lane.at(call.lane.nearest(at.x(), at.z()) + AHEAD,
            call.lane.aside(at.x(), at.z()) < 0 ? -ABEAM : ABEAM);
        double pace = Math.max(0.5, Math.min(TrafficSettings.PATROL_CHASE.get() / 10.0, speed() + late / 20));
        return Optional.of(new double[] {Pilot.bearing(goal.x() - at.x(), goal.z() - at.z()), pace});
    }

    // ------------------------------------------------------------------ vu ou pas vu

    private static Call call(ServerLevel level) {
        Call call = SeaLedger.of(level.getServer()).call();
        return call != null && call.kind == SeaEvent.GALION ? call : null;
    }

    /**
     * Ni trop loin, il se figerait, ni sous les yeux de quelqu'un.
     *
     * @param more de combien on peut être plus loin : la frégate se bâtit au côté du galion, même du côté opposé
     */
    private static boolean fits(ServerLevel level, double x, double z, double more) {
        return Calls.anyone(level, x, z, Shipwright.sight(level) + more) && !Calls.anyone(level, x, z, TOO_CLOSE);
    }

    @Override
    public boolean build(ServerLevel level, SeaLedger ledger, Call call) {
        Lane.Mark at = call.lane.at(call.along, 0);
        if (!fits(level, at.x(), at.z(), 0) || level.getGameTime() % 60 != 0) {
            return false;
        }
        Spot spot = new Spot((int) at.x(), (int) at.z());
        Shipwright.Launched launched = Shipwright.launch(level, "mer/" + Voyager.Kind.MARCHAND.file,
            Voyager.Kind.GALION.waterline, at.x(), at.z(), Shipwright.toward(at.heading()), (places, dice) -> {
                GhostShip.repaint(level, spot, Galleon::gild);
                Shipwright.crates(level, places, call.crates < 0 ? SeaSettings.GALLEON_CRATES.get() : call.crates, dice);
            }).orElse(null);
        if (launched == null) {
            return false;
        }
        Voyager one = new Voyager(launched.ship().getId(), Voyager.Kind.GALION, call.name, level.getGameTime(),
            call.goal.x(), call.goal.z());
        if (call.hands < 0) {
            call.hands = Math.min(MOST, SeaSettings.GALLEON_CREW.get() + SeaSettings.GALLEON_CREW_PER_HAND.get() * near(level, at));
        }
        call.ship = one.ship;
        Voyages.man(level, one, launched, at.x(), at.z(), call.hands);
        Waterline.LOGGER.info("appel : galion (navire {}) en {}, {}, {} gardes", one.ship, spot.x(), spot.z(), one.hands);
        escort(level, ledger, call); // tout de suite : dans une minute, on serait peut-être trop loin
        return true;
    }

    private static int near(ServerLevel level, Lane.Mark at) {
        return (int) level.players().stream().filter(player -> !player.isSpectator()
            && Math.hypot(Calls.at(player).x - at.x(), Calls.at(player).z - at.z()) < 2 * SIGHTED).count();
    }

    /** Le bordé clair et les lisses deviennent dorés. */
    private static BlockState gild(BlockState state) {
        if (state.is(Blocks.BLUE_WOOL)) {
            return Blocks.YELLOW_WOOL.defaultBlockState();
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String name = id.getPath();
        for (String wood : List.of("birch_", "dark_oak_")) {
            if (id.getNamespace().equals("minecraft") && name.startsWith(wood)) {
                return BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(name.replace(wood, "bamboo_")))
                    .map(block -> GhostShip.same(state, block)).orElse(state);
            }
        }
        return state;
    }

    /**
     * Le cap où elle apparaît : sur le pillard s'il y en a un, sinon celui de la route. Il lui faut deux cents blocs pour
     * faire demi-tour : partie dans l'autre sens, elle sortirait de la vue avant de pouvoir tirer.
     */
    private static double toward(ServerLevel level, Lane.Mark at) {
        return level.players().stream().filter(player -> !player.isSpectator() && Watchlist.wanted(player))
            .map(Calls::at).filter(there -> Math.hypot(there.x - at.x(), there.z - at.z()) < TrafficSettings.PATROL_SIGHT.get())
            .min(Comparator.comparingDouble(there -> Math.hypot(there.x - at.x(), there.z - at.z())))
            .map(there -> Pilot.bearing(there.x - at.x(), there.z - at.z())).orElse(at.heading());
    }

    /** La frégate le rejoint, ou revient de la brume, avec ce qui lui reste de soldats. */
    private static void escort(ServerLevel level, SeaLedger ledger, Call call) {
        Voyager frigate = ledger.voyager(call.escort).orElse(null);
        if (frigate != null) {
            call.guards = frigate.sails() ? frigate.hands : 0;
            return;
        }
        if (call.guards == 0 || level.getGameTime() % 60 != 0) {
            return;
        }
        for (double[] place : PLACES) {
            Lane.Mark at = call.lane.at(call.along + place[0], place[1]);
            Shipwright.Launched launched = !fits(level, at.x(), at.z(), 60) ? null
                : Shipwright.launch(level, Voyager.Kind.MARINE, at.x(), at.z(), toward(level, at)).orElse(null);
            if (launched != null) {
                Voyager one = new Voyager(launched.ship().getId(), Voyager.Kind.MARINE, call.escortName,
                    level.getGameTime(), call.goal.x(), call.goal.z());
                call.escort = one.ship;
                Voyages.man(level, one, launched, at.x(), at.z(),
                    call.guards < 0 ? TrafficSettings.PATROL_CREW.get() : call.guards);
                Waterline.LOGGER.info("appel : la frégate du galion (navire {}) en {}, {}", one.ship, (int) at.x(), (int) at.z());
                return;
            }
        }
    }

    // ------------------------------------------------------------------ le combat

    @Override
    public boolean over(ServerLevel level, SeaLedger ledger, Call call) {
        Voyager one = ledger.voyager(call.ship).orElse(null);
        if (one == null) { // plus personne ne le voyait : il redevient un point sur sa route
            call.ship = -1;
            call.built = false;
            return false;
        }
        LoadedServerShip hull = Voyages.loaded(level, call.ship).orElse(null);
        if (hull == null) {
            return false;
        }
        call.hands = one.hands;
        call.crates = Voyages.crates(level, hull);
        escort(level, ledger, call);
        for (long ship : new long[] {call.ship, call.escort}) {
            Shipwrecks.assailant(ship, level.getGameTime(), 40).ifPresent(gunner -> join(level, call, gunner));
        }
        if (!call.found) {
            level.players().stream().filter(player -> player.isAlive() && !player.isSpectator()
                    && call.spot.away(Calls.at(player).x, Calls.at(player).z) < SIGHTED).findFirst()
                .ifPresent(player -> Calls.found(player, call, player.getGameProfile().getName() + " a « " + call.name
                    + " » en vue."));
        }
        return false;
    }

    /** Un coup au but compte pour tous ceux qui sont à bord du navire qui l'a tiré. */
    private static void join(ServerLevel level, Call call, UUID gunner) {
        call.finishers.add(gunner);
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(gunner);
        if (player != null) {
            Voyages.under(player).ifPresent(deck -> level.players().stream()
                .filter(mate -> !mate.isSpectator() && Voyages.under(mate).filter(other -> other.getId() == deck.getId()).isPresent())
                .forEach(mate -> call.finishers.add(mate.getUUID())));
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingDamageEvent event) {
        if (event.getEntity() instanceof Sailor sailor && sailor.ship() != 0
                && event.getSource().getEntity() instanceof ServerPlayer player) {
            Call call = call(player.serverLevel());
            if (call != null && (sailor.ship() == call.ship || sailor.ship() == call.escort)) {
                call.finishers.add(player.getUUID());
                SeaLedger.of(player.server).setDirty();
            }
        }
    }

    /** Son dernier garde est tombé, ou il vient de sombrer : l'or se partage. */
    static void fallen(ServerLevel level, Voyager one, ServerPlayer winner) {
        Call call = call(level);
        if (call == null || one.ship != call.ship) {
            return;
        }
        if (winner != null) {
            call.finishers.add(winner.getUUID());
        }
        // Le dernier boulet a pu porter depuis la dernière seconde.
        Shipwrecks.assailant(call.ship, level.getGameTime(), 1200).ifPresent(gunner -> join(level, call, gunner));
        call.beaten = true;
        SeaLedger ledger = SeaLedger.of(level.getServer());
        List<ServerPlayer> heroes = new ArrayList<>();
        for (UUID who : call.finishers) {
            if (SeaSettings.GALLEON_SHARE.get() > 0) {
                ledger.owe(level, who, SeaSettings.GALLEON_SHARE.get(), "Votre part de l'or du galion");
            }
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(who);
            if (player != null) {
                heroes.add(player);
                Seasons.award(player, Deed.PRISE, Deed.PRISE.worth());
            }
        }
        Calls.close(level, call);
        if (heroes.isEmpty()) {
            Calls.tell(level, "« " + call.name + " » n'arrivera jamais au port.", ChatFormatting.GOLD);
            return;
        }
        String news = heroes.stream().map(player -> player.getGameProfile().getName()).collect(Collectors.joining(", "))
            + (heroes.size() > 1 ? " ont pris l'or de « " : " a pris l'or de « ") + call.name + " ».";
        Calls.tell(level, news, ChatFormatting.GOLD);
        UUID first = heroes.get(0).getUUID();
        HarbourLink.tell(call.kind.id(), news, first, CrewReport.of(level.getServer(), first));
        Waterline.LOGGER.info("appel : {}", news);
    }
}
