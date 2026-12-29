package fr.gabinsimond.waterline.mc.nature;

import fr.gabinsimond.waterline.core.nature.Harvest;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.port.Goods;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

/** Vendre sa cueillette au marchand d'un port, en lui parlant. */
public final class Gatherings {

    private static final String DAY = "waterline_cueillette_jour";
    private static final String PAID = "waterline_cueillette_payee";

    private Gatherings() {}

    /** Vrai si ce joueur a de quoi en parler. */
    public static boolean any(ServerPlayer player) {
        return !carried(player).isEmpty();
    }

    private static Map<Harvest, Integer> carried(ServerPlayer player) {
        Map<Harvest, Integer> sack = new EnumMap<>(Harvest.class);
        for (Harvest one : Harvest.values()) {
            int count = player.getInventory().countItem(NatureRegistry.item(one));
            if (count > 0) {
                sack.put(one, count);
            }
        }
        return sack;
    }

    /** Ce qui suit le joueur même après sa mort. */
    private static CompoundTag kept(ServerPlayer player) {
        CompoundTag all = player.getPersistentData();
        if (!all.contains(Player.PERSISTED_NBT_TAG)) {
            all.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return all.getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static long today(ServerPlayer player) {
        return player.server.overworld().getGameTime() / 24_000;
    }

    private static int paid(ServerPlayer player) {
        CompoundTag kept = kept(player);
        return kept.getLong(DAY) == today(player) ? kept.getInt(PAID) : 0;
    }

    public static Harvest.Sale offer(ServerPlayer player, Harbour port) {
        return Harvest.sale(port, carried(player), NatureSettings.PURSE.get() - paid(player));
    }

    /** Ce que le marchand répond avant d'acheter. */
    public static String haggle(ServerPlayer player, Harbour port, Harvest.Sale sale) {
        if (sale.doubloons() > 0) {
            return sale.taken().entrySet().stream().map(one -> one.getValue() + " " + one.getKey().title())
                .collect(Collectors.joining(", ")) + " : je vous en donne " + sale.doubloons() + " doublons.";
        }
        boolean lots = carried(player).values().stream().anyMatch(count -> count >= Harvest.LOT);
        return lots ? "J'ai assez acheté pour aujourd'hui. Revenez demain."
            : "Je prends par lots de " + Harvest.LOT + ". Il vous en manque un peu.";
    }

    public static String sell(ServerPlayer player, Harbour port) {
        Harvest.Sale sale = offer(player, port); // recompté : le sac a pu changer pendant qu'on parlait
        if (sale.doubloons() == 0) {
            return haggle(player, port, sale);
        }
        int before = paid(player);
        sale.taken().forEach((one, count) -> take(player.getInventory(), NatureRegistry.item(one), count));
        CompoundTag kept = kept(player);
        kept.putLong(DAY, today(player));
        kept.putInt(PAID, before + sale.doubloons());
        Goods.pay(player, sale.doubloons());
        Waterline.LOGGER.info("cueillette de {} vendue à {} : {} doublons", player.getScoreboardName(), port.id(),
            sale.doubloons());
        return "Marché conclu : " + sale.doubloons() + " doublons.";
    }

    private static void take(Inventory bag, Item item, int count) {
        int left = count;
        for (int slot = 0; slot < bag.getContainerSize() && left > 0; slot++) {
            if (bag.getItem(slot).is(item)) {
                left -= bag.removeItem(slot, left).getCount();
            }
        }
    }
}
