package fr.gabinsimond.waterline.mc.port;

import fr.gabinsimond.waterline.core.port.Contract;
import fr.gabinsimond.waterline.core.port.ContractBoard;
import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.port.Offer;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.repute.Act;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.net.BoardView;
import fr.gabinsimond.waterline.mc.net.ContractView;
import fr.gabinsimond.waterline.mc.net.ContractView.Target;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.quest.Quests;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/**
 * Ce qu'un joueur peut faire dans un port. Le tableau et la commande {@code /contrat} passent tous
 * deux par ici : le serveur décide, l'écran ne fait que demander.
 */
public final class Ports {

    /** Portée du tableau, en blocs : un peu plus que le bras, pour le pont d'un navire à quai. */
    private static final double REACH = 8.0;

    private Ports() {}

    /** @param done vrai si l'action a eu lieu ; {@code message} dit au joueur ce qui s'est passé */
    public record Outcome(boolean done, String message) {}

    /**
     * Le tableau qu'on a devant soi. Celui de l'île de départ est un relais : on y prend un contrat, on s'y ravitaille
     * et on y lit les cours, mais on livre et on commerce dans les vrais ports, sinon la traversée ne servirait à rien.
     */
    public record Desk(Harbour port, BlockPos board, boolean relay) {

        public String title() {
            return relay ? RELAY : port.title();
        }
    }

    public static final String RELAY = "L'île de départ";

    /** Le relais affiche ce que Fort-Galet afficherait : son courrier mène donc un nouveau venu à Port-Braise. */
    private static final Harbour RELAYED = Harbour.GALET;

    public static Outcome no(String message) {
        return new Outcome(false, message);
    }

    public static Outcome yes(String message) {
        return new Outcome(true, message);
    }

    // ------------------------------------------------------------------ fonder

    /**
     * Pose un quai et son tableau, et inscrit le port. S'il existait déjà, il déménage.
     *
     * @param board  la case du tableau, à hauteur des pieds
     * @param facing le côté de la mer
     */
    public static Outcome found(ServerLevel level, Harbour harbour, BlockPos board,
                                Direction facing) {
        if (!level.getBlockState(board).canBeReplaced()) {
            return no("La place du tableau est prise : reculez d'un bloc.");
        }
        PortLedger ledger = PortLedger.of(level.getServer());
        GlobalPos place = GlobalPos.of(level.dimension(), board.immutable());
        GlobalPos old = ledger.where(harbour).orElse(null);

        Direction side = facing.getClockWise();
        for (int along = -1; along <= 3; along++) {
            for (int across = -3; across <= 3; across++) {
                BlockPos plank = board.below().relative(facing, along).relative(side, across);
                // Un quai ne remplace que l'air, l'eau et l'herbe : jamais ce qu'on a bâti.
                if (level.getBlockState(plank).canBeReplaced()) {
                    level.setBlockAndUpdate(plank, Blocks.SPRUCE_PLANKS.defaultBlockState());
                }
            }
        }
        for (int across : new int[] {-3, 3}) {
            BlockPos post = board.relative(side, across);
            if (level.getBlockState(post).isAir() && level.getBlockState(post.above()).isAir()) {
                level.setBlockAndUpdate(post, Blocks.SPRUCE_FENCE.defaultBlockState());
                level.setBlockAndUpdate(post.above(), Blocks.LANTERN.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(board, PortRegistry.BOARD.get().defaultBlockState()
            .setValue(PortBoardBlock.FACING, facing));

        // Inscrire d'abord, démonter ensuite : l'ancien tableau ne fermera pas le nouveau port.
        ledger.found(harbour, place);
        if (old != null && !old.equals(place)) {
            ServerLevel before = level.getServer().getLevel(old.dimension());
            if (before != null && before.getBlockState(old.pos()).is(PortRegistry.BOARD.get())) {
                before.setBlockAndUpdate(old.pos(), Blocks.AIR.defaultBlockState());
            }
        }
        return yes(harbour.title() + (old == null ? " fondé" : " déplacé") + " en "
            + board.getX() + ", " + board.getY() + ", " + board.getZ());
    }

    /** Pose le tableau de l'île de départ. */
    public static void relay(ServerLevel level, BlockPos board, Direction facing) {
        level.setBlockAndUpdate(board, PortRegistry.BOARD.get().defaultBlockState()
            .setValue(PortBoardBlock.FACING, facing));
        PortLedger.of(level.getServer()).relay(GlobalPos.of(level.dimension(), board.immutable()));
    }

    // ------------------------------------------------------------------ le port du joueur

    private static List<Desk> desks(MinecraftServer server, ResourceKey<Level> dimension) {
        PortLedger ledger = PortLedger.of(server);
        List<Desk> desks = new ArrayList<>();
        for (Harbour harbour : Harbour.values()) {
            ledger.where(harbour).filter(place -> place.dimension().equals(dimension))
                .ifPresent(place -> desks.add(new Desk(harbour, place.pos(), false)));
        }
        ledger.relay().filter(place -> place.dimension().equals(dimension))
            .ifPresent(place -> desks.add(new Desk(RELAYED, place.pos(), true)));
        return desks;
    }

    /** Le tableau le plus proche, port ou relais, si loin soit-il. */
    public static Optional<Desk> nearest(ServerPlayer player) {
        return desks(player.server, player.level().dimension()).stream()
            .min(Comparator.comparingDouble(desk -> desk.board().distToCenterSqr(player.position())));
    }

    /** Le tableau à portée du joueur, port ou relais. */
    public static Optional<Desk> desk(ServerPlayer player) {
        return nearest(player).filter(desk -> withinReach(player, desk.board()));
    }

    public static Optional<Desk> desk(ServerPlayer player, BlockPos board) {
        return desks(player.server, player.level().dimension()).stream()
            .filter(desk -> desk.board().equals(board)).findFirst();
    }

    /** Le port dont le tableau est à portée du joueur. */
    public static Optional<Harbour> nearby(ServerPlayer player) {
        PortLedger ledger = PortLedger.of(player.server);
        for (Harbour harbour : Harbour.values()) {
            GlobalPos place = ledger.where(harbour).orElse(null);
            if (place != null && place.dimension().equals(player.level().dimension())
                    && place.pos().closerToCenterThan(player.position(), REACH)) {
                return Optional.of(harbour);
            }
        }
        return Optional.empty();
    }

    /** Le tableau d'un port fondé. */
    public static BlockPos board(MinecraftServer server, Harbour harbour) {
        return PortLedger.of(server).where(harbour).orElseThrow().pos();
    }

    public static boolean withinReach(ServerPlayer player, BlockPos board) {
        return board.closerToCenterThan(player.position(), REACH);
    }

    /** Le tableau d'un port de ce monde qui répond à la condition, ou vide. */
    public static Optional<BlockPos> boardWithin(ServerLevel level, Predicate<BlockPos> near) {
        PortLedger ledger = PortLedger.of(level.getServer());
        for (Harbour harbour : Harbour.values()) {
            GlobalPos place = ledger.where(harbour).orElse(null);
            if (place != null && place.dimension().equals(level.dimension())
                    && near.test(place.pos())) {
                return Optional.of(place.pos());
            }
        }
        return Optional.empty();
    }

    public static Outcome noPort() {
        return no("Aucun tableau de port à portée.");
    }

    /** Distance de traversée, ou vide si l'autre port n'existe pas dans ce monde. */
    private static Optional<Double> crossing(ServerPlayer player, Desk here) {
        return PortLedger.of(player.server).where(here.port().other())
            .filter(to -> to.dimension().equals(player.level().dimension()))
            .map(to -> Math.sqrt(here.board().distSqr(to.pos())));
    }

    // ------------------------------------------------------------------ accepter

    public static Outcome accept(ServerPlayer player, ContractKind kind) {
        Desk desk = desk(player).orElse(null);
        if (desk == null) {
            return noPort();
        }
        Harbour here = desk.port();
        PortLedger ledger = PortLedger.of(player.server);
        PortLedger.Entry current = ledger.contractOf(player.getUUID()).orElse(null);
        if (current != null) {
            return no("Un contrat à la fois : « " + current.contract().title() + " » est en cours.");
        }
        Optional<Double> crossing = crossing(player, desk);
        if (kind != ContractKind.EPAVE && crossing.isEmpty()) {
            return no(here.other().title() + " n'est pas encore fondé.");
        }

        Offer offer = ContractBoard.offer(kind, here, crossing.orElse(0.0),
            ledger.honouredBy(player.getUUID()));
        Contract contract = Contract.accept(ledger.nextId(), offer);
        List<BlockPos> wreck = List.of();
        if (kind == ContractKind.EPAVE) {
            wreck = sink(player.serverLevel(), desk.board(), contract);
            if (wreck.isEmpty()) {
                return no("Aucun petit fond autour d'ici : pas d'épave ce soir.");
            }
        } else {
            Goods.give(player, Goods.stack(contract, contract.quantity()));
        }
        ledger.write(player.getUUID(), contract, wreck);
        Waterline.LOGGER.info("contrat {} accepté par {} : {} à {}", contract.id(),
            player.getScoreboardName(), kind.id(), desk.title());
        return yes("Contrat accepté.\n" + goal(player, ledger.contractOf(player.getUUID()).get()));
    }

    /** Pose les caisses d'une épave sur un petit fond. Rend une liste vide s'il n'y en a pas. */
    private static List<BlockPos> sink(ServerLevel level, BlockPos port, Contract contract) {
        int[][] scatter = {{0, 0}, {2, 1}, {-1, 2}, {1, -2}};
        for (WreckSite.Spot spot : WreckSite.candidates(port.getX(), port.getZ(), contract.id())) {
            List<BlockPos> crates = new ArrayList<>();
            for (int[] offset : scatter) {
                BlockPos bed = seabed(level, spot.x() + offset[0], spot.z() + offset[1]);
                if (bed != null) {
                    crates.add(bed);
                }
            }
            if (crates.size() < WreckSite.CRATES) {
                continue;
            }
            for (BlockPos pos : crates) {
                level.setBlockAndUpdate(pos, PortRegistry.CRATE.get().defaultBlockState());
                if (level.getBlockEntity(pos) instanceof CrateBlockEntity crate) {
                    crate.assign(contract.id(), Goods.mark(contract));
                }
            }
            return crates;
        }
        return List.of();
    }

    /** La case d'eau posée sur le fond, ou {@code null} si on ne peut pas y plonger. */
    private static BlockPos seabed(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int bottom = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        BlockPos bed = new BlockPos(x, bottom, z);
        // Toute la colonne doit être de l'eau : ni glace, ni ponton, ni nénuphar au-dessus.
        for (int y = bottom; y < surface; y++) {
            BlockState state = level.getBlockState(bed.atY(y));
            if (!state.getFluidState().is(Fluids.WATER) || !state.canBeReplaced()) {
                return null;
            }
        }
        return WreckSite.divable(surface - bottom) ? bed : null;
    }

    // ------------------------------------------------------------------ livrer, abandonner

    public static Outcome deliver(ServerPlayer player) {
        PortLedger ledger = PortLedger.of(player.server);
        PortLedger.Entry entry = ledger.contractOf(player.getUUID()).orElse(null);
        if (entry == null) {
            return no("Aucun contrat en cours.");
        }
        Contract contract = entry.contract();
        Harbour here = nearby(player).orElse(null);
        if (here != contract.to()) {
            return no("À livrer à " + contract.to().title() + ".");
        }

        ServerLevel level = player.serverLevel();
        BlockPos board = ledger.where(here).orElseThrow().pos();
        int brought = 0;
        if (contract.kind() != ContractKind.COURRIER) {
            brought += Goods.takeAboard(level, board, contract, contract.missing());
        }
        // Une cargaison se livre par navire : dans un sac, elle ne pèserait rien.
        if (contract.kind() != ContractKind.CARGAISON) {
            brought += Goods.takeCarried(player, contract, contract.missing() - brought);
        }
        if (brought == 0) {
            return no(contract.kind() == ContractKind.CARGAISON
                ? "Les caisses doivent être posées à bord d'un navire à quai."
                : "Rien à livrer sur vous pour ce contrat.");
        }

        Contract after = contract.deliver(brought);
        if (!after.complete()) {
            ledger.write(player.getUUID(), after, entry.wreck());
            return yes(after.delivered() + " sur " + after.quantity() + ". Il en manque "
                + after.missing() + ".");
        }
        ledger.honour(player.getUUID());
        Goods.pay(player, after.reward());
        Deed deed = Deed.of(after.kind());
        Seasons.award(player, deed, deed.worth());
        Reputation.alone(player, Act.CONTRAT);
        Quests.delivered(player, after);
        HarbourLink.tell("contrat-honore", player.getScoreboardName() + " a honoré un contrat pour "
            + after.to().title() + ".", player.getUUID(), null);
        Waterline.LOGGER.info("contrat {} honoré par {} : {} doublons", after.id(),
            player.getScoreboardName(), after.reward());
        return yes("Contrat honoré : " + after.reward() + " doublons.");
    }

    /** Renonce, sans pénalité. Les marchandises encore sur le joueur et au fond disparaissent. */
    public static Outcome abandon(ServerPlayer player) {
        PortLedger ledger = PortLedger.of(player.server);
        PortLedger.Entry entry = ledger.contractOf(player.getUUID()).orElse(null);
        if (entry == null) {
            return no("Aucun contrat en cours.");
        }
        Contract contract = entry.contract();
        Goods.takeCarried(player, contract, Integer.MAX_VALUE);
        ledger.where(contract.from()).map(GlobalPos::dimension).map(player.server::getLevel)
            .ifPresent(level -> {
                for (BlockPos pos : entry.wreck()) {
                    if (level.getBlockEntity(pos) instanceof CrateBlockEntity crate
                            && crate.contract() == contract.id()) {
                        level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
                    }
                }
            });
        ledger.drop(player.getUUID());
        return yes("Contrat abandonné. Le port ne vous en tient pas rigueur.");
    }

    // ------------------------------------------------------------------ dire

    public static Outcome status(ServerPlayer player) {
        return PortLedger.of(player.server).contractOf(player.getUUID())
            .map(entry -> yes("« " + entry.contract().title() + " », "
                + entry.contract().delivered() + " sur " + entry.contract().quantity() + ". "
                + goal(player, entry)))
            .orElseGet(() -> no("Aucun contrat en cours. Les ports en affichent toujours trois."));
    }

    /** Ce qu'il reste à faire, avec le cap à suivre depuis l'endroit où se tient le joueur. */
    private static String goal(ServerPlayer player, PortLedger.Entry entry) {
        return target(player, entry).map(to -> to.name() + " : "
            + WreckSite.direction(to.x() - player.getBlockX(), to.z() - player.getBlockZ())
            + " (" + to.x() + ", " + to.z() + ").")
            .orElseGet(() -> entry.contract().to().title() + " n'a plus de quai.");
    }

    /** Où aller maintenant pour ce contrat : la prochaine caisse au fond, sinon le port d'arrivée. */
    private static Optional<Target> target(ServerPlayer player, PortLedger.Entry entry) {
        return sunken(player, entry).map(pos -> new Target("Caisse au fond", pos.getX(), pos.getZ()))
            .or(() -> quay(player, entry.contract().to()));
    }

    private static Optional<BlockPos> sunken(ServerPlayer player, PortLedger.Entry entry) {
        ServerLevel level = player.serverLevel();
        return entry.wreck().stream().filter(pos -> !level.isLoaded(pos)
            || level.getBlockEntity(pos) instanceof CrateBlockEntity).findFirst();
    }

    private static Optional<Target> quay(ServerPlayer player, Harbour harbour) {
        return PortLedger.of(player.server).where(harbour)
            .filter(place -> place.dimension().equals(player.level().dimension()))
            .map(place -> new Target(harbour.title(), place.pos().getX(), place.pos().getZ()));
    }

    // ------------------------------------------------------------------ montrer

    public static void open(ServerPlayer player, BlockPos board) {
        show(player, board, "", true);
    }

    /** Ce que l'écran a demandé, puis le tableau remis à jour. */
    public static void act(ServerPlayer player, BlockPos board, Outcome outcome) {
        show(player, board, outcome.message(), false);
    }

    private static void show(ServerPlayer player, BlockPos board, String message, boolean open) {
        PortLedger ledger = PortLedger.of(player.server);
        Desk desk = desk(player, board).orElse(null);
        if (desk == null) {
            player.displayClientMessage(Component.literal(
                "Ce tableau n'appartient à aucun port."), true);
            return;
        }
        Harbour here = desk.port();
        PortLedger.Entry entry = ledger.contractOf(player.getUUID()).orElse(null);
        Optional<Double> crossing = crossing(player, desk);
        List<BoardView.Sheet> sheets = new ArrayList<>();
        for (ContractKind kind : ContractKind.values()) {
            if (entry != null && entry.contract().kind() == kind) {
                sheets.add(current(player, desk, entry));
                continue;
            }
            Offer offer = ContractBoard.offer(kind, here, crossing.orElse(0.0),
                ledger.honouredBy(player.getUUID()));
            boolean reachable = kind == ContractKind.EPAVE || crossing.isPresent();
            sheets.add(new BoardView.Sheet(offer.title(),
                reachable ? describe(offer) : here.other().title() + " n'est pas encore fondé.",
                reachable ? "environ " + offer.minutes() + " min" : "",
                offer.reward(), kind == ContractKind.CARGAISON ? "Navire" : "Seul",
                "Accepter", entry == null && reachable));
        }
        String footer = !message.isEmpty() ? message
            : entry != null ? goal(player, entry) : "Rien n'expire : prenez votre temps.";
        WaterlineNetwork.show(player, new BoardView(board, desk.title(),
            player.server.getPlayerCount(), sheets, footer, entry != null, open));
    }

    private static BoardView.Sheet current(ServerPlayer player, Desk desk, PortLedger.Entry entry) {
        Contract c = entry.contract();
        boolean arrived = !desk.relay() && desk.port() == c.to();
        int ready = ready(player, desk.board(), arrived, c);
        String text = arrived && ready == 0 && c.kind() == ContractKind.CARGAISON
            ? "Amenez le navire à moins de " + (int) Goods.DOCKSIDE + " blocs du tableau."
            : arrived
            ? "Prêt à livrer : " + Math.min(ready, c.missing()) + " sur " + c.missing() + "."
            : "À livrer à " + c.to().title() + ".";
        return new BoardView.Sheet(c.title(), text, "Livré " + c.delivered() + "/" + c.quantity(),
            c.reward(), "", "Livrer", arrived && ready > 0);
    }

    /** Ce que le joueur livrerait maintenant : sur lui, et à bord des navires à quai s'il est arrivé. */
    private static int ready(ServerPlayer player, BlockPos board, boolean arrived, Contract c) {
        int ready = c.kind() == ContractKind.CARGAISON ? 0 : Goods.carried(player, c);
        return arrived && c.kind() != ContractKind.COURRIER
            ? ready + Goods.aboard(player.serverLevel(), board, c).size() : ready;
    }

    /** L'écran du contrat, où que soit le joueur. */
    public static void showContract(ServerPlayer player, String message, boolean open) {
        PortLedger ledger = PortLedger.of(player.server);
        int honoured = ledger.honouredBy(player.getUUID());
        PortLedger.Entry entry = ledger.contractOf(player.getUUID()).orElse(null);
        if (entry == null) {
            Optional<Target> nearest = Arrays.stream(Harbour.values())
                .flatMap(harbour -> quay(player, harbour).stream())
                .min(Comparator.comparingDouble(to ->
                    Math.hypot(to.x() - player.getX(), to.z() - player.getZ())));
            WaterlineNetwork.show(player, new ContractView(Optional.empty(), "Aucun contrat",
                "Chaque port en affiche toujours trois sur son tableau : du courrier, une "
                    + "cargaison et une épave.", 0, 0, 0, honoured, nearest, false,
                !message.isEmpty() ? message : "Prenez-en un, rien n'expire.", open));
            return;
        }
        Contract c = entry.contract();
        boolean arrived = nearby(player).filter(here -> here == c.to()).isPresent();
        int ready = arrived ? Math.min(c.missing(),
            ready(player, ledger.where(c.to()).orElseThrow().pos(), true, c)) : 0;
        WaterlineNetwork.show(player, new ContractView(Optional.of(c.kind()), c.title(),
            advice(player, entry, arrived, ready), c.delivered(), c.quantity(), c.reward(),
            honoured, target(player, entry), ready > 0,
            !message.isEmpty() ? message : "Rien n'expire : prenez votre temps.", open));
    }

    /** Ce qu'il reste à faire pour le contrat en cours, ou rien sans contrat. */
    public static String errand(ServerPlayer player) {
        PortLedger ledger = PortLedger.of(player.server);
        PortLedger.Entry entry = ledger.contractOf(player.getUUID()).orElse(null);
        if (entry == null) {
            return "";
        }
        Contract c = entry.contract();
        boolean arrived = nearby(player).filter(here -> here == c.to()).isPresent();
        return advice(player, entry, arrived, arrived ? Math.min(c.missing(),
            ready(player, ledger.where(c.to()).orElseThrow().pos(), true, c)) : 0);
    }

    /** Où mène le contrat en cours. */
    public static Optional<Target> heading(ServerPlayer player) {
        return PortLedger.of(player.server).contractOf(player.getUUID())
            .flatMap(entry -> target(player, entry));
    }

    private static String advice(ServerPlayer player, PortLedger.Entry entry, boolean arrived,
                                 int ready) {
        Contract c = entry.contract();
        if (ready > 0) {
            return "Prêt à livrer : " + ready + " sur " + c.missing() + ".";
        }
        return switch (c.kind()) {
            case COURRIER -> "Portez les lettres au tableau de " + c.to().title() + ".";
            case CARGAISON -> arrived
                ? "Amenez le navire à moins de " + (int) Goods.DOCKSIDE + " blocs du tableau."
                : "Posez les caisses à bord d'un navire et menez-le à " + c.to().title() + ".";
            case EPAVE -> sunken(player, entry).isPresent()
                ? "Repêchez les caisses au fond, repérables à leurs bulles, puis rapportez-les à "
                    + c.to().title() + "."
                : "Rapportez les caisses à " + c.to().title() + ".";
        };
    }

    private static String describe(Offer offer) {
        return switch (offer.kind()) {
            case COURRIER -> offer.quantity() + " lettres à porter à " + offer.to().title() + ".";
            case CARGAISON -> offer.quantity() + " caisses lourdes à livrer à "
                + offer.to().title() + ".";
            case EPAVE -> offer.quantity() + " caisses à repêcher par petit fond.";
        };
    }
}
