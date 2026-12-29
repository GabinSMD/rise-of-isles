package fr.gabinsimond.waterline.mc.shipyard;

import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.shipyard.Blueprint;
import fr.gabinsimond.waterline.core.shipyard.Slipway;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.net.ShipyardView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.PortBoardBlock;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Desk;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.rig.KeelAttachment;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.sea.Shipwright;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le chantier naval d'un port. On y achète un plan une fois pour toutes, puis on fait construire le navire autant de fois
 * qu'on le perd. Il attend à l'ancre devant le quai, prêt à partir, et il est à qui l'a payé.
 */
public final class Shipyard {

    /** Le charpentier travaille à l'écart du quai : on traite partout dans la ville. En blocs, jusqu'au tableau. */
    private static final double TOWN = 160;

    /** Un peu moins que la portée du port : le navire neuf y est à l'abri comme tout navire à quai. */
    private static final double BERTH = Goods.DOCKSIDE - 2;

    private Shipyard() {}

    /** Le port où se tient ce joueur. L'île de départ n'a pas de chantier : les navires n'y accostent pas. */
    private static Optional<Desk> port(ServerPlayer player) {
        return Ports.nearest(player).filter(desk -> !desk.relay()
            && desk.board().closerToCenterThan(player.position(), TOWN));
    }

    private static Outcome away() {
        return Ports.no("Les chantiers navals sont dans les ports.");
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
        if (port(player).isEmpty()) {
            return away();
        }
        show(player, "", true);
        return Ports.yes("");
    }

    /** @param open faux pour rafraîchir un écran déjà là, sans le rouvrir à qui l'a fermé */
    public static void show(ServerPlayer player, String footer, boolean open) {
        ShipyardLedger ledger = ShipyardLedger.of(player.server);
        WaterlineNetwork.show(player, new ShipyardView(port(player).map(Desk::title).orElse(""), Goods.purse(player),
            Arrays.stream(Blueprint.values()).map(plan -> new ShipyardView.Row(plan, price(plan), labour(plan),
                ledger.owns(player.getUUID(), plan))).toList(), footer, open));
    }

    // ------------------------------------------------------------------ acheter

    public static Outcome buy(ServerPlayer player, Blueprint plan) {
        ShipyardLedger ledger = ShipyardLedger.of(player.server);
        if (port(player).isEmpty()) {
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
        Desk desk = port(player).orElse(null);
        if (desk == null) {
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
            return Ports.no("Votre dernier navire est encore à quai. Emmenez-le d'abord.");
        }
        ServerShip ship = launch(level, desk.board(), plan).orElse(null);
        if (ship == null) {
            return Ports.no("Plus une place le long du quai. Revenez quand un navire sera parti.");
        }
        Goods.charge(player, cost);
        CrewLedger.of(player.server).take(ship.getId(), player.getUUID());
        ledger.built(player.getUUID(), ship.getId());
        Waterline.LOGGER.info("chantier : {} fait construire « {} » (navire {}) pour {} doublons",
            player.getScoreboardName(), plan.id(), ship.getId(), cost);
        return Ports.yes("À l'ancre " + where(player, ship) + ". Main vide, clic sur la coque pour monter.");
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

    private static String where(ServerPlayer player, ServerShip ship) {
        var box = ship.getWorldAABB();
        int dx = (int) ((box.minX() + box.maxX()) / 2 - player.getX());
        int dz = (int) ((box.minZ() + box.maxZ()) / 2 - player.getZ());
        return "à " + Math.round(Math.hypot(dx, dz)) + " blocs, " + WreckSite.direction(dx, dz);
    }

    /** Met le navire à l'eau à la première place libre, à l'ancre : sans elle, ses voiles l'emmèneraient seul. */
    private static Optional<ServerShip> launch(ServerLevel level, BlockPos board, Blueprint plan) {
        StructureTemplate template = level.getStructureManager()
            .get(new ResourceLocation(Waterline.MOD_ID, plan.structure())).orElse(null);
        if (template == null) {
            Waterline.LOGGER.error("chantier : le plan « {} » manque", plan.id());
            return Optional.empty();
        }
        Vec3i size = template.getSize();
        BlockState sign = level.getBlockState(board);
        Direction sea = sign.hasProperty(PortBoardBlock.FACING) ? sign.getValue(PortBoardBlock.FACING) : Direction.NORTH;
        for (Slipway.Berth berth : Slipway.berths(size.getX(), size.getZ(), sea.getStepX(), sea.getStepZ(), BERTH)) {
            Shipwright.Launched done = Shipwright.launch(level, plan.structure(), plan.waterline(),
                board.getX() + 0.5 + berth.x(), board.getZ() + 0.5 + berth.z(), Rotation.values()[berth.quarters()],
                (places, dice) -> { }).orElse(null);
            if (done != null) {
                ServerShip ship = done.ship();
                ship.getOrPutAttachment(KeelAttachment.class, KeelAttachment::new);
                ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new).setRudderSize(plan.rudder());
                ship.setStatic(true);
                return Optional.of(ship);
            }
        }
        return Optional.empty();
    }
}
