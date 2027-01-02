package fr.gabinsimond.waterline.mc.chart;

import fr.gabinsimond.waterline.core.Bow;
import fr.gabinsimond.waterline.core.RestartableWorker;
import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.ChartTile;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.lookout.Lookouts;
import fr.gabinsimond.waterline.mc.net.ChartSheet;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.sea.Calls;
import fr.gabinsimond.waterline.mc.sea.SeaEvents;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * La carte en jeu, côté serveur. Il dessine les carreaux et choisit ce qui s'y voit : le joueur ne reçoit
 * ni la graine du monde, ni le nom d'une île que personne n'a découverte, ni la place des autres. Des phares, il apprend
 * seulement où ils étaient.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Charts {

    /** Jusqu'où un joueur voit des terres autour de lui, en blocs : deux ou trois îles plus loin. */
    private static final double SIGHT = 5000;

    /** Autour d'une île découverte ou des deux premiers ports, la carte existe où que l'on soit. */
    private static final double AROUND = 1200;

    /** Les plus proches seulement : la liste repart toutes les deux secondes. */
    private static final int MOST_ISLES = 256;
    private static final int MOST_SHIPS = 8;

    /** Carreaux en attente par joueur. Au-delà on ignore : son écran redemandera. */
    private static final int MOST_WAITING = 48;

    /** Ce qu'un joueur obtient par seconde, au plus : un écran honnête en demande moins. */
    private static final int MOST_A_SECOND = 120;
    private static final int NEWS_REST = 20;

    /** Carreaux gardés, de trois à quinze kilo-octets chacun. */
    private static final int KEPT = 1024;

    /** Un carreau ne change que si l'on découvre une des îles qui le touchent. */
    private record Tile(int column, int row, Set<String> known) {}

    /** Le premier passage près d'une grande île calcule son relief, une demi-seconde : pas dans un tick. */
    private static final RestartableWorker WORKER = new RestartableWorker("waterline-cartes");

    /** Sur le thread du serveur seulement. */
    private static final Map<Tile, ChartSheet> SHEETS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Tile, ChartSheet> eldest) {
            return size() > KEPT;
        }
    };
    private static final Map<UUID, Customer> CUSTOMERS = new HashMap<>();

    /** Ce qu'un joueur a demandé dernièrement. Un client trafiqué ne doit pas occuper le serveur. */
    private static final class Customer {
        private int waiting;
        private int served;
        private int second;
        private int news = -NEWS_REST;

        boolean mayAsk(int tick) {
            if (tick / 20 != second) {
                second = tick / 20;
                served = 0;
            }
            return served++ < MOST_A_SECOND;
        }
    }

    private Charts() {}

    // ------------------------------------------------------------------ les carreaux

    public static void draw(ServerPlayer player, int column, int row) {
        MinecraftServer server = player.server;
        Archipelago world = ArchipelWorld.of(server).orElse(null);
        Customer customer = CUSTOMERS.computeIfAbsent(player.getUUID(), id -> new Customer());
        if (world == null || !customer.mayAsk(server.getTickCount())) {
            return;
        }
        Conquest conquest = IsleLedger.of(server).conquest();
        double x = (column + 0.5) * ChartTile.BLOCKS;
        double z = (row + 0.5) * ChartTile.BLOCKS;
        if (!charted(player, world, conquest, x, z)) {
            WaterlineNetwork.show(player, new ChartSheet(column, row, new byte[0], List.of()));
            return;
        }
        // Un peu large : une île de trop ne coûte qu'un dessin de plus.
        Tile tile = new Tile(column, row, conquest.isles().stream()
            .filter(isle -> Math.hypot(isle.x() - x, isle.z() - z) < isle.waters() + ChartTile.BLOCKS)
            .map(Isle::id).collect(Collectors.toUnmodifiableSet()));
        ChartSheet ready = SHEETS.get(tile);
        if (ready != null) {
            WaterlineNetwork.show(player, ready);
            return;
        }
        UUID who = player.getUUID();
        if (customer.waiting >= MOST_WAITING) {
            return;
        }
        customer.waiting++;
        WORKER.submit(() -> {
            ChartSheet drawn = null;
            try {
                drawn = sheet(world, tile);
            } catch (RuntimeException e) {
                Waterline.LOGGER.error("carte : carreau {}, {} non dessiné", column, row, e);
            }
            ChartSheet sheet = drawn;
            if (server.isRunning()) {
                server.execute(() -> deliver(server, who, tile, sheet));
            }
        });
    }

    private static void deliver(MinecraftServer server, UUID who, Tile tile, ChartSheet sheet) {
        ServerPlayer player = server.getPlayerList().getPlayer(who);
        Customer customer = CUSTOMERS.get(who);
        if (customer != null && --customer.waiting == 0 && player == null) {
            CUSTOMERS.remove(who);
        }
        if (sheet != null) {
            SHEETS.put(tile, sheet);
            if (player != null) {
                WaterlineNetwork.show(player, sheet);
            }
        }
    }

    private static ChartSheet sheet(Archipelago world, Tile tile) {
        double x = (tile.column + 0.5) * ChartTile.BLOCKS;
        double z = (tile.row + 0.5) * ChartTile.BLOCKS;
        List<ChartSheet.Stranger> strangers = world.isles(x, z, 5 * ChartTile.BLOCKS).stream()
            .filter(isle -> !tile.known.contains(isle.id())
                && Math.hypot(isle.x() - x, isle.z() - z) < isle.reach() + ChartTile.BLOCKS)
            .map(isle -> new ChartSheet.Stranger(isle.x(), isle.z(), isle.radius())).toList();
        return new ChartSheet(tile.column, tile.row,
            ChartTile.draw(world, tile.column, tile.row, isle -> tile.known.contains(isle.id())), strangers);
    }

    private static boolean charted(ServerPlayer player, Archipelago world, Conquest conquest, double x, double z) {
        return Math.max(Math.abs(x), Math.abs(z)) < world.chartRadius() + ChartTile.BLOCKS
            || at(player).filter(here -> Math.hypot(here.x - x, here.z - z) < SIGHT).isPresent()
            || conquest.isles().stream()
                .anyMatch(isle -> Math.hypot(isle.x() - x, isle.z() - z) < isle.waters() + AROUND);
    }

    /** Où est le joueur sur la mer, ou vide s'il est dans une autre dimension. */
    private static Optional<Vec3> at(ServerPlayer player) {
        return player.level().dimension() == Level.OVERWORLD
            ? Optional.of(VSGameUtilsKt.toWorldCoordinates(player.level(), player.position())) : Optional.empty();
    }

    // ------------------------------------------------------------------ ce qu'on pose dessus

    /** Son écran est ouvert et veut savoir ce qui a changé. */
    public static void refresh(ServerPlayer player) {
        int now = player.server.getTickCount();
        Customer customer = CUSTOMERS.computeIfAbsent(player.getUUID(), id -> new Customer());
        if (now - customer.news >= NEWS_REST) {
            customer.news = now;
            show(player, false);
        }
    }

    public static void show(ServerPlayer player, boolean open) {
        MinecraftServer server = player.server;
        List<ChartView.Port> ports = new ArrayList<>();
        for (Harbour harbour : Harbour.values()) {
            PortLedger.of(server).where(harbour).filter(place -> place.dimension() == Level.OVERWORLD)
                .ifPresent(place -> ports.add(new ChartView.Port(harbour.title(), place.pos().getX(),
                    place.pos().getZ())));
        }
        PortLedger.of(server).relay().filter(place -> place.dimension() == Level.OVERWORLD).ifPresent(place ->
            ports.add(new ChartView.Port(Ports.RELAY, place.pos().getX(), place.pos().getZ())));
        WaterlineNetwork.show(player, new ChartView(ArchipelWorld.of(server).isPresent(),
            Isles.onChart(server, at(player).orElse(Vec3.ZERO), MOST_ISLES), ports, ships(player),
            SeaEvents.sights(player), Lookouts.lights(player), Lookouts.reports(player), Calls.zones(player), open));
    }

    /**
     * Les navires dont ce joueur est le maître. Si d'autres sont à bord sans lui, le navire se tait :
     * le montrer dirait où ils sont.
     */
    private static List<ChartView.Vessel> ships(ServerPlayer player) {
        ServerLevel level = player.server.overworld();
        String dimension = VSGameUtilsKt.getDimensionId(level);
        CrewLedger ledger = CrewLedger.of(player.server);
        Vec3 here = at(player).orElse(Vec3.ZERO);
        List<Ship> mine = new ArrayList<>();
        for (Ship ship : VSGameUtilsKt.getAllShips(level)) {
            if (dimension.equals(ship.getChunkClaimDimension())
                    && ledger.masterOf(ship.getId()).filter(player.getUUID()::equals).isPresent()
                    && (aboard(player, ship) || level.players().stream().noneMatch(other -> aboard(other, ship)))) {
                mine.add(ship);
            }
        }
        return mine.stream().sorted(Comparator.comparingDouble(ship -> {
            AABBdc hull = ship.getWorldAABB();
            return Math.hypot((hull.minX() + hull.maxX()) / 2 - here.x, (hull.minZ() + hull.maxZ()) / 2 - here.z);
        })).limit(MOST_SHIPS).map(ship -> {
            AABBdc hull = ship.getWorldAABB();
            return new ChartView.Vessel((int) Math.round((hull.minX() + hull.maxX()) / 2),
                (int) Math.round((hull.minZ() + hull.maxZ()) / 2), heading(level, ship.getId()));
        }).toList();
    }

    private static boolean aboard(ServerPlayer player, Ship ship) {
        AABBdc hull = ship.getWorldAABB();
        return at(player).filter(feet -> feet.x > hull.minX() - 3 && feet.x < hull.maxX() + 3
            && feet.z > hull.minZ() - 3 && feet.z < hull.maxZ() + 3
            && feet.y > hull.minY() - 3 && feet.y < hull.maxY() + 8).isPresent();
    }

    private static int heading(ServerLevel level, long id) {
        LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips().getById(id);
        RigAttachment rigging = ship == null ? null : ship.getAttachment(RigAttachment.class);
        if (rigging == null) {
            return -1;
        }
        Bow bow = rigging.rig().bow();
        Vector3d ahead = ship.getTransform().getShipToWorld()
            .transformDirection(new Vector3d(bow.x(), 0, bow.z()));
        return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(ahead.x, -ahead.z))), 360);
    }

    // ------------------------------------------------------------------ oublier

    /** S'il attend encore des carreaux, on le garde : sinon, revenir aussitôt lui en donnerait d'autres. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Customer customer = CUSTOMERS.get(event.getEntity().getUUID());
        if (customer != null && customer.waiting == 0) {
            CUSTOMERS.remove(event.getEntity().getUUID());
        }
    }

    /** En solo la JVM survit au monde : la carte du suivant ne doit rien devoir à celui-ci. */
    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        WORKER.stop();
        SHEETS.clear();
        CUSTOMERS.clear();
    }
}
