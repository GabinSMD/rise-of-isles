package fr.gabinsimond.waterline.mc.market;

import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trade.IsleMarket;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.Names;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.market.MarketBook.Dues;
import fr.gabinsimond.waterline.mc.market.MarketBook.Offer;
import fr.gabinsimond.waterline.mc.market.MarketStands.Stand;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.season.SeasonRegistry;
import fr.gabinsimond.waterline.mc.season.Seasons;
import fr.gabinsimond.waterline.mc.tavern.Stall;
import fr.gabinsimond.waterline.mc.trade.Supply;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * La fenêtre d'un marché. Une seule, que l'on feuillette par la rangée du bas : le marchand, les lots des marins, leurs
 * commandes, les cours des autres îles, et ce que l'on a à retirer.
 *
 * <p>Chaque clic relit les comptes : deux joueurs peuvent viser le même lot.
 */
final class MarketWindow {

    private static final int ROWS = 6;
    /** Cinq rangées d'offres, et la dernière pour feuilleter. */
    private static final int SHELF = 45;
    private static final int LOAD = 4;
    private static final int HIGHEST = 9999;

    /** Combien de fournitures de port le marchand a en plus, différentes d'une île à l'autre. */
    private static final int SUPPLIES = 3;

    private final ServerPlayer player;
    private final String isle;
    private final String name;
    private final MarketBook book;

    private MarketWindow(ServerPlayer player, String isle, String name) {
        this.player = player;
        this.isle = isle;
        this.name = name;
        book = MarketBook.of(player.server);
    }

    static void open(ServerPlayer player, String isle, String name) {
        MarketWindow window = new MarketWindow(player, isle, name);
        if (MarketStands.open(player.server, isle)) {
            window.merchant();
        } else {
            window.dues();
        }
    }

    // ------------------------------------------------------------------ la rangée du bas

    private enum Tab { MARCHAND, LOTS, COMMANDES, COURS, AFFAIRES }

    private static String count(int many, String one) {
        return many == 0 ? "Aucun" + (one.equals("commande") ? "e " : " ") + one : many + " " + one + (many > 1 ? "s" : "");
    }

    private Stall stall(Tab tab) {
        Stall stall = new Stall(ROWS);
        tab(stall, tab, Tab.MARCHAND, 45, PortRegistry.CRATE_ITEM.get(), "Le marchand", "Caisses et ravitaillement",
            one -> merchant());
        tab(stall, tab, Tab.LOTS, 46, Items.CHEST, "Vendu par les marins", count(book.offers(isle, false).size(), "lot"),
            one -> offers(false, 0));
        tab(stall, tab, Tab.COMMANDES, 47, Items.WRITABLE_BOOK, "Cherché par les marins",
            count(book.offers(isle, true).size(), "commande"), one -> offers(true, 0));
        tab(stall, tab, Tab.COURS, 49, Items.FILLED_MAP, "Les autres marchés", "Où acheter, où vendre", one -> elsewhere());
        Dues due = book.dues(player.getUUID());
        tab(stall, tab, Tab.AFFAIRES, 51, PortRegistry.DOUBLOON.get(), "Mes affaires",
            due.isEmpty() ? "Rien ne vous attend" : Markets.waiting(due), one -> dues());
        if (Markets.crewOf(player) != 0 && Markets.crewOf(player) == Isles.holder(player.server, isle)) {
            stall.put(53, Stall.label(new ItemStack(Items.GOLD_INGOT), "Caisse de l'équipage : " + book.coffer(isle),
                List.of("Votre part sur les affaires des visiteurs", "Cliquez pour la vider")), one -> coffer(tab));
        }
        stall.onPick(this::pick);
        return stall;
    }

    private void tab(Stall stall, Tab open, Tab tab, int slot, Item icon, String title, String line,
                     Consumer<ServerPlayer> gesture) {
        ItemStack stack = Stall.label(new ItemStack(icon), title, List.of(line));
        if (open == tab) {
            stack.getOrCreateTag().put("Enchantments", glint());
        }
        stall.put(slot, stack, gesture);
    }

    /** Un enchantement vide : l'objet luit, et rien ne s'écrit dessous. */
    private static ListTag glint() {
        ListTag list = new ListTag();
        list.add(new CompoundTag());
        return list;
    }

    private void show(Stall stall) {
        stall.show(player, "Marché · " + name);
    }

    /** Une bataille peut commencer devant une fenêtre ouverte. */
    private boolean closed() {
        if (MarketStands.open(player.server, isle)) {
            return false;
        }
        player.closeContainer();
        Markets.tell(player, "le marchand a fermé.");
        return true;
    }

    private void coffer(Tab tab) {
        // Le pavillon a pu changer depuis l'ouverture de la fenêtre.
        if (Markets.crewOf(player) == 0 || Markets.crewOf(player) != Isles.holder(player.server, isle)) {
            return;
        }
        int sum = book.empty(isle);
        if (sum > 0) {
            Goods.pay(player, sum);
            Markets.tell(player, sum + " doublons pour l'équipage.");
        }
        if (tab == Tab.AFFAIRES) {
            dues();
        } else {
            merchant();
        }
    }

    // ------------------------------------------------------------------ le marchand

    /** Les mêmes d'un jour à l'autre. Le canot, offert, reste l'affaire des ports. */
    private List<Supply> supplies() {
        List<Supply> all = new ArrayList<>(List.of(Supply.values()));
        all.remove(Supply.CANOT);
        Collections.shuffle(all, new Random(player.server.overworld().getSeed() ^ isle.hashCode()));
        return all.subList(0, SUPPLIES);
    }

    /** Des caisses se ressemblent toutes : chacune montre ce qu'elle contient. */
    private static ItemStack picture(Commodity goods, int count) {
        return new ItemStack(switch (goods) {
            case SUCRE -> Items.SUGAR;
            case FER -> Items.IRON_INGOT;
            case RHUM -> Items.HONEY_BOTTLE;
            case BOIS -> Items.OAK_LOG;
            case ETOFFES -> Items.BLUE_WOOL;
            case EPICES -> Items.BLAZE_POWDER;
        }, Math.max(1, Math.min(64, count)));
    }

    private static void sign(Stall stall, int slot, String title) {
        stall.put(slot, Stall.label(new ItemStack(Items.SPRUCE_SIGN), title, List.of()), one -> { });
    }

    private void merchant() {
        Stall stall = stall(Tab.MARCHAND);
        sign(stall, 9, "L'île vend");
        sign(stall, 27, "L'île achète");
        sign(stall, 36, "Ravitaillement");
        IsleMarket market = Markets.prices(player.server, isle);
        int purse = Goods.purse(player);
        stall.put(4, Stall.label(new ItemStack(Items.PAPER), name, market.craves().map(goods -> List.of(
            "L'île a envie " + goods.of() + ", encore " + market.minutesLeft() + " min", "Vous avez " + purse + " doublons"))
            .orElse(List.of("Vous avez " + purse + " doublons"))), one -> { });
        int sold = 11;
        int bought = 29;
        for (Commodity goods : Commodity.values()) {
            double glut = Markets.glut(player.server, market, isle, goods);
            if (market.sells(goods)) {
                for (int count : new int[] {1, LOAD}) {
                    stall.put(sold + (count == 1 ? 0 : 1), Stall.label(picture(goods, count), "Acheter : " + crates(count, goods),
                        List.of(market.total(goods, glut, count) + " doublons", "Produit sur l'île")), one -> buy(goods, count));
                }
                sold += 4;
            } else {
                int held = Goods.cargoCarried(player).getOrDefault(goods, 0) + aboard(goods).size();
                List<String> lines = new ArrayList<>(List.of(market.price(goods, glut) + " doublons la caisse"));
                market.craves().filter(goods::equals).ifPresent(craved -> lines.add("L'île en a envie : mieux payé"));
                lines.add(held == 0 ? "Vous n'en avez ni sur vous, ni à bord dans ces eaux"
                    : "Cliquez : " + crates(held, goods) + " pour " + market.total(goods, glut, held));
                stall.put(bought, Stall.label(picture(goods, held),
                    "Vendre : " + goods.title().toLowerCase(Locale.ROOT), lines), one -> sell(goods));
                bought += 2;
            }
        }
        int slot = 38;
        for (Supply supply : supplies()) {
            ItemStack stack = supply.stack();
            stall.put(slot++, Stall.label(stack, stack.getItem().getDescription().getString(),
                List.of(supply.price() + " doublons" + (stack.getCount() > 1 ? " les " + stack.getCount() : ""))),
                one -> supply(supply));
        }
        show(stall);
    }

    private static String crates(int count, Commodity goods) {
        return count + (count > 1 ? " caisses " : " caisse ") + goods.of();
    }

    private List<BlockPos> aboard(Commodity goods) {
        Isle here = IsleLedger.of(player.server).conquest().isle(isle).orElse(null);
        return here == null ? List.of() : Goods.cargoOn(player, Isles.offshore(here), goods);
    }

    private void buy(Commodity goods, int count) {
        if (closed()) {
            return;
        }
        IsleMarket market = Markets.prices(player.server, isle);
        double glut = Markets.glut(player.server, market, isle, goods);
        int cost = market.total(goods, glut, count);
        if (!Goods.charge(player, cost)) {
            Markets.tell(player, "il faut " + cost + " doublons, vous en avez " + Goods.purse(player) + ".");
        } else {
            settled(market, goods, glut, count);
            Goods.give(player, Goods.cargo(goods, count));
            Markets.tithe(player.server, isle, player.getUUID(), cost);
            Waterline.LOGGER.info("marché de {} : {} achète {} {}, {} doublons", isle, player.getScoreboardName(), count,
                goods.id(), cost);
        }
        merchant();
    }

    private void sell(Commodity goods) {
        if (closed()) {
            return;
        }
        List<BlockPos> aboard = aboard(goods);
        int carried = Goods.takeCargo(player, goods, Integer.MAX_VALUE);
        int count = carried + aboard.size();
        if (count > 0) {
            IsleMarket market = Markets.prices(player.server, isle);
            double glut = Markets.glut(player.server, market, isle, goods);
            int gain = market.total(goods, glut, count);
            Goods.unload(player.serverLevel(), aboard);
            settled(market, goods, glut, count);
            Goods.pay(player, gain);
            Markets.tithe(player.server, isle, player.getUUID(), gain);
            Seasons.award(player, Deed.COMMERCE, Deed.sale(count));
            Markets.tell(player, crates(count, goods) + " : " + gain + " doublons.");
            Waterline.LOGGER.info("marché de {} : {} vend {} {}, {} doublons", isle, player.getScoreboardName(), count,
                goods.id(), gain);
        }
        merchant();
    }

    private void settled(IsleMarket market, Commodity goods, double glut, int count) {
        book.glut(isle, goods.id(), market.after(goods, glut, count), player.server.overworld().getGameTime());
    }

    private void supply(Supply supply) {
        if (closed()) {
            return;
        }
        if (Goods.charge(player, supply.price())) {
            Goods.give(player, supply.stack());
        } else {
            Markets.tell(player, "il faut " + supply.price() + " doublons, vous en avez " + Goods.purse(player) + ".");
        }
        merchant();
    }

    // ------------------------------------------------------------------ entre marins

    private void offers(boolean wanted, int page) {
        Stall stall = stall(wanted ? Tab.COMMANDES : Tab.LOTS);
        List<Offer> all = book.offers(isle, wanted);
        int first = Math.min(page, Math.max(0, (all.size() - 1) / SHELF)) * SHELF;
        for (int i = first; i < Math.min(all.size(), first + SHELF); i++) {
            Offer offer = all.get(i);
            stall.put(i - first, picture(offer), one -> deal(offer.id(), wanted, page));
        }
        if (all.isEmpty()) {
            stall.put(22, Stall.label(new ItemStack(Items.PAPER), wanted ? "Personne ne cherche rien" : "Rien à vendre",
                List.of("Cliquez un objet de votre sac", wanted ? "pour en commander de pareils" : "pour le mettre en vente")),
                one -> { });
        }
        if (first > 0) {
            stall.put(48, Stall.label(new ItemStack(Items.ARROW), "Page précédente", List.of()), one -> offers(wanted, page - 1));
        }
        if (first + SHELF < all.size()) {
            stall.put(50, Stall.label(new ItemStack(Items.ARROW), "Page suivante", List.of()), one -> offers(wanted, page + 1));
        }
        show(stall);
    }

    private ItemStack picture(Offer offer) {
        ItemStack goods = offer.goods().copy();
        String called = goods.getHoverName().getString();
        List<String> lines = new ArrayList<>();
        // Un pavé peut s'appeler « Diamant » : son vrai nom se dit aussi.
        if (goods.hasCustomHoverName()) {
            lines.add("En vrai : " + goods.getItem().getName(goods).getString());
        }
        if (goods.is(PortRegistry.CRATE_ITEM.get())) {
            lines.add(Goods.inside(goods));
        }
        boolean mine = offer.owner().equals(player.getUUID());
        String who = Names.sailor(player.server, offer.owner());
        lines.add(offer.wanted() ? "Payé " + offer.price() + " doublons" : offer.price() + " doublons le lot");
        lines.add((offer.wanted() ? "Commandé par " : "Vendu par ") + who);
        lines.add(mine ? "Cliquez pour retirer" : offer.wanted() ? "Cliquez pour livrer" : "Cliquez pour acheter");
        return Stall.label(goods, (offer.wanted() ? "Cherche " : "") + goods.getCount() + " × " + called, lines);
    }

    private void deal(int id, boolean wanted, int page) {
        Offer offer = book.offers(isle, wanted).stream().filter(one -> one.id() == id).findFirst().orElse(null);
        if (offer == null) {
            Markets.tell(player, "trop tard, l'affaire est faite.");
        } else if (offer.owner().equals(player.getUUID())) {
            book.take(id);
            if (wanted) {
                Goods.pay(player, offer.price());
            } else {
                Goods.give(player, offer.goods().copy());
            }
        } else if (closed()) {
            return;
        } else if (wanted) {
            deliver(offer);
        } else {
            purchase(offer);
        }
        offers(wanted, page);
    }

    private void purchase(Offer offer) {
        if (!Goods.charge(player, offer.price())) {
            Markets.tell(player, "il faut " + offer.price() + " doublons, vous en avez " + Goods.purse(player) + ".");
            return;
        }
        book.take(offer.id());
        int share = Markets.tithe(player.server, isle, offer.owner(), offer.price());
        book.owe(offer.owner(), offer.price() - share, ItemStack.EMPTY);
        Goods.give(player, offer.goods().copy());
        concluded(offer, " a acheté votre lot : " + (offer.price() - share) + " doublons vous attendent.");
    }

    private void deliver(Offer offer) {
        ItemStack goods = offer.goods();
        if (held(goods) < goods.getCount()) {
            Markets.tell(player, "il en faut " + goods.getCount() + ", exactement pareils.");
            return;
        }
        withdraw(goods);
        book.take(offer.id());
        int share = Markets.tithe(player.server, isle, player.getUUID(), offer.price());
        Goods.pay(player, offer.price() - share);
        book.owe(offer.owner(), 0, goods);
        concluded(offer, " a livré votre commande. Elle vous attend.");
    }

    private void concluded(Offer offer, String news) {
        Waterline.LOGGER.info("marché de {} : {} et {}, {} {} pour {} doublons", isle, player.getScoreboardName(),
            offer.owner(), offer.goods().getCount(), offer.goods().getItem(), offer.price());
        ServerPlayer other = player.server.getPlayerList().getPlayer(offer.owner());
        if (other != null) {
            Markets.tell(other, player.getScoreboardName() + news + " Sur " + name + ", ou dans n'importe quel marché.");
        }
    }

    private int held(ItemStack goods) {
        Inventory bag = player.getInventory();
        int found = 0;
        for (int slot = 0; slot < bag.items.size(); slot++) {
            found += ItemStack.isSameItemSameTags(bag.getItem(slot), goods) ? bag.getItem(slot).getCount() : 0;
        }
        return found;
    }

    /** Prend cette quantité dans le sac. À n'appeler qu'après avoir compté. */
    private void withdraw(ItemStack goods) {
        Inventory bag = player.getInventory();
        int left = goods.getCount();
        for (int slot = 0; slot < bag.items.size() && left > 0; slot++) {
            if (ItemStack.isSameItemSameTags(bag.getItem(slot), goods)) {
                left -= bag.removeItem(slot, left).getCount();
            }
        }
    }

    // ------------------------------------------------------------------ rédiger une offre

    private void pick(ServerPlayer who, int slot) {
        ItemStack stack = slot < player.getInventory().items.size() ? player.getInventory().getItem(slot) : ItemStack.EMPTY;
        if (stack.isEmpty() || closed()) {
            return;
        }
        if (stack.is(PortRegistry.DOUBLOON.get()) || Goods.entrusted(stack)
                || stack.is(SeasonRegistry.FLAG_ITEM.get())) {
            Markets.tell(player, "ceci ne se vend pas.");
            return;
        }
        draft(stack.copy(), 10);
    }

    private void draft(ItemStack goods, int price) {
        Stall stall = stall(null);
        stall.put(4, Stall.label(goods.copy(), goods.getCount() + " × " + goods.getHoverName().getString(),
            List.of("Réglez le nombre et le prix du lot")), one -> { });
        int most = goods.getMaxStackSize();
        int[] steps = {-100, -10, -1, 1, 10, 100};
        int[] places = {10, 11, 12, 14, 15, 16};
        for (int i = 0; i < steps.length; i++) {
            int next = Math.max(1, Math.min(HIGHEST, price + steps[i]));
            step(stall, places[i], steps[i], "doublon", one -> draft(goods, next));
        }
        stall.put(13, Stall.label(new ItemStack(PortRegistry.DOUBLOON.get()), price + " doublons", List.of("Pour le lot entier")),
            one -> { });
        if (most > 1) {
            int[] counts = {-8, -1, 1, 8};
            int[] spots = {20, 21, 23, 24};
            for (int i = 0; i < counts.length; i++) {
                int next = Math.max(1, Math.min(most, goods.getCount() + counts[i]));
                step(stall, spots[i], counts[i], "objet", one -> draft(goods.copyWithCount(next), price));
            }
            stall.put(22, Stall.label(goods.copy(), goods.getCount() + " dans le lot", List.of()), one -> { });
        }
        int share = MarketSettings.SHARE.get();
        stall.put(30, Stall.label(new ItemStack(Items.CHEST), "Mettre en vente", List.of(
            "Vous en avez " + held(goods), "L'équipage de l'île prend " + share + " %, au plus")), one -> post(goods, price, false));
        stall.put(32, Stall.label(new ItemStack(Items.WRITABLE_BOOK), "En commander autant", List.of(
            "Vous payez " + price + " doublons d'avance", "Rendus si personne ne livre")), one -> post(goods, price, true));
        show(stall);
    }

    private static void step(Stall stall, int slot, int step, String what, Consumer<ServerPlayer> gesture) {
        int size = Math.abs(step);
        stall.put(slot, Stall.label(new ItemStack(step > 0 ? Items.LIME_DYE : Items.RED_DYE, Math.min(64, size)),
            (step > 0 ? "+" : "−") + size + " " + what + (size > 1 ? "s" : ""), List.of()), gesture);
    }

    private void post(ItemStack goods, int price, boolean wanted) {
        if (closed()) {
            return;
        }
        if (book.count(isle, player.getUUID()) >= MarketSettings.OFFERS.get()) {
            Markets.tell(player, "pas plus de " + MarketSettings.OFFERS.get() + " offres par marin ici.");
        } else if (wanted ? !Goods.charge(player, price) : held(goods) < goods.getCount()) {
            Markets.tell(player, wanted ? "il faut " + price + " doublons, vous en avez " + Goods.purse(player) + "."
                : "vous n'en avez que " + held(goods) + ".");
        } else {
            if (!wanted) {
                withdraw(goods);
            }
            book.post(isle, player.getUUID(), wanted, goods, price);
            offers(wanted, Integer.MAX_VALUE / SHELF);
            return;
        }
        draft(goods, price);
    }

    // ------------------------------------------------------------------ ailleurs, et ce qui m'attend

    private void elsewhere() {
        Stall stall = stall(Tab.COURS);
        int slot = 0;
        for (Map.Entry<Isle, Stand> one : Markets.nearest(player)) {
            if (slot == SHELF) {
                break;
            }
            boolean here = one.getKey().id().equals(isle);
            List<String> lines = new ArrayList<>(List.of(here ? "Vous y êtes" : Markets.way(player, one.getValue())));
            lines.addAll(Markets.quote(player.server, one.getKey().id()));
            stall.put(slot++, Stall.label(new ItemStack(here ? Items.COMPASS : Items.MAP), one.getKey().name(), lines), who -> { });
        }
        show(stall);
    }

    private void dues() {
        Stall stall = stall(Tab.AFFAIRES);
        Dues due = book.dues(player.getUUID());
        if (due.isEmpty()) {
            stall.put(22, Stall.label(new ItemStack(Items.PAPER), "Rien ne vous attend",
                List.of("Ce que vous vendez ou commandez", "arrive ici, dans tous les marchés")), one -> { });
        } else {
            stall.put(4, Stall.label(new ItemStack(PortRegistry.DOUBLOON.get()), "Tout retirer",
                List.of(due.doubloons + " doublons", count(due.goods.size(), "lot"))), one -> settle());
            for (int i = 0; i < Math.min(due.goods.size(), 36); i++) {
                stall.put(9 + i, due.goods.get(i).copy(), one -> settle());
            }
        }
        List<Offer> mine = new ArrayList<>(book.offers(isle, false));
        mine.addAll(book.offers(isle, true));
        mine.removeIf(offer -> !offer.owner().equals(player.getUUID()));
        // Une île sans pavillon n'a plus d'onglets utiles : on reprend ses lots d'ici.
        for (int i = 0; i < mine.size() && due.isEmpty() && i < 27; i++) {
            Offer offer = mine.get(i);
            stall.put(i, picture(offer), one -> {
                deal(offer.id(), offer.wanted(), 0);
                dues();
            });
        }
        show(stall);
    }

    private void settle() {
        Dues due = book.settle(player.getUUID());
        if (due.doubloons > 0) {
            Goods.pay(player, due.doubloons);
        }
        due.goods.forEach(stack -> Goods.give(player, stack.copy()));
        dues();
    }
}
