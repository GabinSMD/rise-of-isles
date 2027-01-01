package fr.gabinsimond.waterline.mc.trade;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.repute.Act;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trade.Market;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.CounterView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;

/**
 * Le comptoir d'un port : acheter ce qu'il produit, lui vendre ce qu'il n'a pas, se ravitailler.
 *
 * <p>Comme pour les contrats, l'écran et la commande passent par les mêmes gestes.
 */
public final class Counter {

    /** Une cale d'un coup : au-delà, on perdrait de vue que le prix monte à chaque caisse. */
    public static final int BULK = 8;

    private Counter() {}

    // ------------------------------------------------------------------ gestes

    public static Outcome buy(ServerPlayer player, Commodity commodity, int count) {
        Harbour port = Ports.nearby(player).orElse(null);
        if (port == null) {
            return Ports.noPort();
        }
        if (!Market.sells(port, commodity)) {
            return Ports.no(commodity.title() + " : à acheter à " + commodity.source().title() + ".");
        }
        if (count < 1 || count > BULK) {
            return Ports.no("De 1 à " + BULK + " caisses à la fois.");
        }
        Exchange exchange = Exchange.of(player.server);
        int cost = asked(player, port, exchange.total(port, commodity, count));
        if (!Goods.charge(player, cost)) {
            return Ports.no("Il faut " + cost + " doublons, vous en avez " + Goods.purse(player) + ".");
        }
        exchange.trade(port, commodity, count);
        Goods.give(player, Goods.cargo(commodity, count));
        return Ports.yes(plural(count, commodity) + " pour " + cost + " doublons. À poser à bord.");
    }

    /** Vend d'un coup toutes les caisses de cette marchandise posées sur vos navires à quai. */
    public static Outcome sell(ServerPlayer player, Commodity commodity) {
        Harbour port = Ports.nearby(player).orElse(null);
        if (port == null) {
            return Ports.noPort();
        }
        if (Market.sells(port, commodity)) {
            return Ports.no(port.title() + " en produit déjà : vendez à "
                + port.other().title() + ".");
        }
        BlockPos board = Ports.board(player.server, port);
        List<BlockPos> crates = Goods.cargoAboard(player, board, commodity);
        if (crates.isEmpty()) {
            return Ports.no("Aucune caisse de ce genre posée à bord d'un de vos navires à quai.");
        }
        Exchange exchange = Exchange.of(player.server);
        int gain = paid(player, port, exchange.total(port, commodity, crates.size()));
        Goods.unload(player.serverLevel(), crates);
        exchange.trade(port, commodity, crates.size());
        Goods.pay(player, gain);
        Seasons.award(player, Deed.COMMERCE, Deed.sale(crates.size()));
        Reputation.alone(player, Act.COMMERCE);
        Waterline.LOGGER.info("vente de {} {} à {} par {} : {} doublons", crates.size(),
            commodity.id(), port.id(), player.getScoreboardName(), gain);
        return Ports.yes(plural(crates.size(), commodity) + " : " + gain + " doublons.");
    }

    public static Outcome supply(ServerPlayer player, Supply supply) {
        if (Ports.desk(player).isEmpty()) {
            return Ports.noPort();
        }
        if (supply == Supply.CANOT && player.getInventory().contains(ItemTags.BOATS)) {
            return Ports.no("Vous avez déjà un canot.");
        }
        if (!Goods.charge(player, supply.price())) {
            return Ports.no("Il faut " + supply.price() + " doublons, vous en avez "
                + Goods.purse(player) + ".");
        }
        String name = supply.stack().getHoverName().getString();
        Goods.give(player, supply.stack());
        return Ports.yes(supply.price() == 0 ? "Un canot, offert par le port."
            : supply.stack().getCount() + " × " + name + " : " + supply.price() + " doublons.");
    }

    /** Ce que ce port demande à ce joueur : moins à qui il estime. */
    private static int asked(ServerPlayer player, Harbour port, int cost) {
        return Math.max(1, (int) Math.ceil(cost * (100 - Reputation.favour(player, port)) / 100.0));
    }

    /** Ce que ce port lui paie : plus à qui il estime. */
    private static int paid(ServerPlayer player, Harbour port, int gain) {
        return gain * (100 + Reputation.favour(player, port)) / 100;
    }

    private static String plural(int count, Commodity commodity) {
        return count + (count > 1 ? " caisses " : " caisse ") + commodity.of();
    }

    // ------------------------------------------------------------------ montrer

    public static void show(ServerPlayer player, BlockPos board, String message, boolean open) {
        Ports.Desk desk = Ports.desk(player, board).orElse(null);
        if (desk == null) {
            return;
        }
        Harbour port = desk.port();
        Exchange exchange = Exchange.of(player.server);
        int purse = Goods.purse(player);
        List<CounterView.Row> rows = new ArrayList<>();
        // Ce qu'on achète ici d'abord : c'est par là qu'on commence une traversée.
        for (Harbour source : List.of(port, port.other())) {
            for (Commodity commodity : Commodity.values()) {
                if (commodity.source() == source) {
                    rows.add(row(player, desk, commodity, exchange, purse));
                }
            }
        }
        List<CounterView.Item> items = new ArrayList<>();
        for (Supply supply : Supply.values()) {
            items.add(new CounterView.Item(supply.stack(), supply.price(), purse >= supply.price()));
        }
        WaterlineNetwork.show(player, new CounterView(board, port.title(), port.other().title(), purse, rows, items,
            exchange.note(),
            !message.isEmpty() ? message : desk.relay() ? "Ici, on lit les cours et on s'équipe. On commerce dans les ports."
                : Reputation.favour(player, port) > 0 ? "Votre nom vous vaut " + Reputation.favour(player, port) + " % ici."
                : "Vendre : posez les caisses à bord, à quai.", open));
    }

    private static CounterView.Row row(ServerPlayer player, Ports.Desk desk, Commodity commodity, Exchange exchange,
                                       int purse) {
        Harbour port = desk.port();
        boolean sold = Market.sells(port, commodity);
        int price = sold ? asked(player, port, exchange.price(port, commodity))
            : paid(player, port, exchange.price(port, commodity));
        int across = exchange.price(port.other(), commodity);
        int elsewhere = sold ? paid(player, port.other(), across) : asked(player, port.other(), across);
        int aboard = sold || desk.relay() ? 0 : Goods.cargoAboard(player, desk.board(), commodity).size();
        int whole = exchange.total(port, commodity, sold ? BULK : aboard);
        int total = sold ? asked(player, port, whole) : paid(player, port, whole);
        boolean news = exchange.news().filter(one -> one.goods() == commodity).isPresent();
        return new CounterView.Row(commodity.ordinal(), commodity.title(),
            Market.mood(exchange.glut(port, commodity)), price, total, elsewhere,
            exchange.trend(port, commodity), news, sold, aboard,
            sold ? !desk.relay() && purse >= price : aboard > 0, sold && !desk.relay() && purse >= total);
    }
}
