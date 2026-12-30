package fr.gabinsimond.waterline.mc.shipyard;

import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.shipyard.Blueprint;
import fr.gabinsimond.waterline.core.shipyard.Slipway;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.net.ShipyardView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.PortBoardBlock;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Desk;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.rig.KeelAttachment;
import fr.gabinsimond.waterline.mc.sea.Shipwright;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le chantier naval d'un port. On y achète un plan une fois pour toutes, puis on fait construire le navire autant de fois
 * qu'on le perd. Il attend à l'ancre devant le quai, prêt à partir, et il est à qui l'a payé.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Shipyard {

    /** Le charpentier travaille à l'écart du quai : on traite partout dans la ville. En blocs, jusqu'au tableau. */
    static final double TOWN = 160;

    /** Un grand navire ne tient pas toujours au ponton : au pire, il mouille au bout de la baie. */
    private static final double BERTH = 110;

    /** Autour de l'île de départ, les navires restent au large : on va plus loin en barque. */
    private static final double ROADS = 200;

    /** On regarde si les navires neufs sont partis tous les tant de ticks. */
    private static final int WATCH = 20;

    /** Mis à l'eau, mais pas encore lestés. */
    private static final Set<Long> FRESH = new HashSet<>();

    private Shipyard() {}

    /**
     * Le chantier où traite ce joueur.
     *
     * @param centre d'où l'on cherche une place à flot
     * @param sea    de quel côté est le large
     * @param roads  vrai sur l'île de départ : aucun navire n'y accoste, le chantier livre dans la rade
     */
    private record Yard(String title, BlockPos centre, Direction sea, boolean roads) {}

    private static Optional<Yard> yard(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Desk desk = Ports.nearest(player).orElse(null);
        if (desk == null) {
            return Optional.empty();
        }
        if (desk.relay()) {
            return Stalls.of(player.server).stand(Stalls.Place.DEPART)
                .filter(stall -> stall.keeper().closerToCenterThan(player.position(), TOWN))
                .map(stall -> new Yard(desk.title(), stall.keeper(), stall.front(), true));
        }
        BlockState sign = level.getBlockState(desk.board());
        return !desk.board().closerToCenterThan(player.position(), TOWN) ? Optional.empty()
            : Optional.of(new Yard(desk.title(), desk.board(), sign.hasProperty(PortBoardBlock.FACING)
                ? sign.getValue(PortBoardBlock.FACING) : Direction.NORTH, false));
    }

    private static Outcome away() {
        return Ports.no("Les chantiers navals sont dans les ports. Cherchez l'étal du charpentier, près du quai.");
    }

    private static int price(Blueprint plan) {
        return plan.price() * ShipyardSettings.PLANS.get() / 100;
    }

    private static int labour(Blueprint plan) {
        return plan.labour() * ShipyardSettings.LABOUR.get() / 100;
    }

    private static Outcome poor(ServerPlayer player, int needed) {
        return Ports.no("Il vous manque " + (needed - Goods.purse(player)) + " doublons.");
    }

    // ------------------------------------------------------------------ montrer

    /** Ouvre l'écran, où qu'on soit dans le port. */
    public static Outcome open(ServerPlayer player) {
        if (yard(player).isEmpty()) {
            return away();
        }
        show(player, "", true);
        return Ports.yes("");
    }

    /** @param open faux pour rafraîchir un écran déjà là, sans le rouvrir à qui l'a fermé */
    public static void show(ServerPlayer player, String footer, boolean open) {
        ShipyardLedger ledger = ShipyardLedger.of(player.server);
        WaterlineNetwork.show(player, new ShipyardView(yard(player).map(Yard::title).orElse(""), Goods.purse(player),
            Arrays.stream(Blueprint.values()).map(plan -> new ShipyardView.Row(plan, price(plan), labour(plan),
                ledger.owns(player.getUUID(), plan))).toList(), footer, open));
    }

    // ------------------------------------------------------------------ acheter

    public static Outcome buy(ServerPlayer player, Blueprint plan) {
        ShipyardLedger ledger = ShipyardLedger.of(player.server);
        if (yard(player).isEmpty()) {
            return away();
        }
        if (ledger.owns(player.getUUID(), plan)) {
            return Ports.no("Vous avez déjà ce plan.");
        }
        if (!Goods.charge(player, price(plan))) {
            return poor(player, price(plan));
        }
        ledger.grant(player.getUUID(), plan);
        Waterline.LOGGER.info("chantier : {} achète le plan « {} » pour {} doublons", player.getScoreboardName(),
            plan.id(), price(plan));
        return Ports.yes("Le plan est à vous, pour toujours.");
    }

    // ------------------------------------------------------------------ construire

    public static Outcome build(ServerPlayer player, Blueprint plan) {
        ShipyardLedger ledger = ShipyardLedger.of(player.server);
        Yard yard = yard(player).orElse(null);
        if (yard == null) {
            return away();
        }
        if (!ledger.owns(player.getUUID(), plan)) {
            return Ports.no("Il vous faut d'abord ce plan.");
        }
        int cost = labour(plan);
        if (Goods.purse(player) < cost) {
            return poor(player, cost);
        }
        ServerLevel level = player.serverLevel();
        if (waiting(level, ledger.latest(player.getUUID()))) {
            return Ports.no("Votre dernier navire est encore au port. Emmenez-le d'abord.");
        }
        ServerShip ship = launch(level, yard, plan).orElse(null);
        if (ship == null) {
            return Ports.no("Plus une place à flot par ici. Revenez plus tard.");
        }
        Goods.charge(player, cost);
        CrewLedger.of(player.server).take(ship.getId(), player.getUUID());
        ledger.built(player.getUUID(), ship.getId());
        Waterline.LOGGER.info("chantier : {} fait construire « {} » (navire {}) pour {} doublons",
            player.getScoreboardName(), plan.id(), ship.getId(), cost);
        return Ports.yes("À l'ancre, " + where(player, ship) + (yard.roads ? ". Le passeur prête une barque."
            : ". Main vide, cliquez la coque."));
    }

    /** Vrai si ce navire encombre encore un port. */
    private static boolean waiting(ServerLevel level, OptionalLong latest) {
        if (latest.isEmpty()) {
            return false;
        }
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (ship.getId() == latest.getAsLong()) {
                return !CrewLedger.of(level.getServer()).isWreck(ship.getId()) && HavenGuard.docked(level, ship);
            }
        }
        return false;
    }

    /** Vrai pour un navire neuf qui n'a pas encore quitté sa place : le port le garde, même un peu au large. */
    public static boolean guards(ServerLevel level, LoadedServerShip ship) {
        return ship.isStatic() && ShipyardLedger.of(level.getServer()).waiting(ship.getId());
    }

    private static String where(ServerPlayer player, ServerShip ship) {
        var box = ship.getWorldAABB();
        int dx = (int) ((box.minX() + box.maxX()) / 2 - player.getX());
        int dz = (int) ((box.minZ() + box.maxZ()) / 2 - player.getZ());
        return WreckSite.direction(dx, dz);
    }

    /** Met le navire à l'eau à la première place libre, à l'ancre : sans elle, ses voiles l'emmèneraient seul. */
    private static Optional<ServerShip> launch(ServerLevel level, Yard yard, Blueprint plan) {
        StructureTemplate template = level.getStructureManager()
            .get(new ResourceLocation(Waterline.MOD_ID, plan.structure())).orElse(null);
        if (template == null) {
            Waterline.LOGGER.error("chantier : le plan « {} » manque", plan.id());
            return Optional.empty();
        }
        Vec3i size = template.getSize();
        for (Slipway.Berth berth : Slipway.berths(size.getX(), size.getZ(), yard.sea.getStepX(), yard.sea.getStepZ(),
                yard.roads ? ROADS : BERTH)) {
            double x = yard.centre.getX() + 0.5 + berth.x();
            double z = yard.centre.getZ() + 0.5 + berth.z();
            double halfX = (berth.quarters() % 2 == 0 ? size.getX() : size.getZ()) / 2.0;
            double halfZ = (berth.quarters() % 2 == 0 ? size.getZ() : size.getX()) / 2.0;
            if (yard.roads && !Roads.berth(level, x - halfX, z - halfZ, x + halfX, z + halfZ)) {
                continue;
            }
            Shipwright.Launched done = Shipwright.launch(level, plan.structure(), plan.waterline(),
                x, z, Rotation.values()[berth.quarters()],
                (places, dice) -> { }).orElse(null);
            if (done != null) {
                ServerShip ship = done.ship();
                ship.setStatic(true);
                FRESH.add(ship.getId());
                return Optional.of(ship);
            }
        }
        return Optional.empty();
    }

    /** Ce que {@link #trial} sait lancer. */
    public static List<String> trials() {
        return Stream.concat(Arrays.stream(Blueprint.values()).map(Blueprint::id),
            Voyages.PRIZES.keySet().stream().sorted()).toList();
    }

    /** Un navire sans maître et sans port, toile hissée, pour les mesures. */
    public static Optional<ServerShip> trial(ServerLevel level, String id, double x, double z, Direction ahead) {
        Blueprint plan = Blueprint.byId(id).orElse(null);
        Integer waterline = plan != null ? Integer.valueOf(plan.waterline()) : Voyages.PRIZES.get(id);
        if (waterline == null) {
            return Optional.empty();
        }
        Rotation turn = Arrays.stream(Rotation.values()).filter(one -> one.rotate(Direction.NORTH) == ahead)
            .findFirst().orElse(Rotation.NONE);
        return Shipwright.launch(level, plan != null ? plan.structure() : "mer/" + id, waterline, x, z, turn,
            (places, dice) -> { }).map(done -> {
                FRESH.add(done.ship().getId());
                return done.ship();
            });
    }

    /** Valkyrien Skies met quelques ticks à charger un navire neuf : avant, on ne peut rien lui attacher. */
    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || FRESH.isEmpty() && level.getGameTime() % WATCH != 0) {
            return;
        }
        ShipyardLedger ledger = ShipyardLedger.of(level.getServer());
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (FRESH.remove(ship.getId())) {
                ship.getOrPutAttachment(KeelAttachment.class, KeelAttachment::new);
            } else if (!ship.isStatic()) {
                ledger.left(ship.getId());
            }
        }
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        FRESH.clear();
    }
}
