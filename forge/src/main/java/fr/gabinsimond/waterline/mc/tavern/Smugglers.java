package fr.gabinsimond.waterline.mc.tavern;

import fr.gabinsimond.waterline.core.repute.Act;
import fr.gabinsimond.waterline.core.tavern.BlackMarket;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.trade.Exchange;
import fr.gabinsimond.waterline.mc.trinket.TrinketRegistry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Le marché noir, ouvert la nuit. Le receleur prend les caisses qu'on porte sur soi, sans navire à quai et sans demander
 * d'où elles viennent, mais il paie moins que le producteur. L'autre moitié de l'étal est rare, et ne sert qu'à décorer.
 */
public final class Smugglers {

    /** @param price en doublons, avant le réglage du serveur */
    private record Rarity(Item item, String name, int price) {}

    /** Rien ici ne se porte au combat, ne se transforme ni n'appelle un monstre : pas de crâne de wither. */
    private static final List<Rarity> RARITIES = Stream.concat(Stream.of(
        new Rarity(Items.SKELETON_SKULL, "Crâne d'un mutin", 60),
        new Rarity(Items.DRAGON_HEAD, "Figure de proue maudite", 300),
        new Rarity(Items.GLOBE_BANNER_PATTERN, "Carton au globe, pour pavillon", 80),
        new Rarity(Items.SKULL_BANNER_PATTERN, "Carton à tête de mort, pour pavillon", 100),
        new Rarity(Items.MUSIC_DISC_WARD, "Rengaine d'un navire perdu", 90),
        new Rarity(Items.MUSIC_DISC_MELLOHI, "Valse du vieux bal", 90),
        new Rarity(Items.MUSIC_DISC_OTHERSIDE, "Chanson venue d'ailleurs", 150),
        new Rarity(Items.BELL, "Cloche de quart", 70),
        new Rarity(Items.OCHRE_FROGLIGHT, "Lanterne ambrée", 45),
        new Rarity(Items.VERDANT_FROGLIGHT, "Lanterne verte", 45),
        new Rarity(Items.PEARLESCENT_FROGLIGHT, "Lanterne nacrée", 45),
        new Rarity(Items.CREEPER_HEAD, "Trophée d'une île sauvage", 80),
        new Rarity(Items.PIGLIN_HEAD, "Masque de contrebandier", 130)),
        Trinket.rarities().stream().map(one -> new Rarity(TrinketRegistry.item(one), one.title(), one.price()))).toList();

    private static final int SHOWN = 5;

    private Smugglers() {}

    /** @return ce qu'il répond le jour, ou vide si l'étal est ouvert */
    public static Optional<String> open(ServerPlayer player) {
        long time = player.server.overworld().getDayTime();
        if (!BlackMarket.open(time)) {
            return Optional.of("Rien à vendre au soleil. Reviens à la nuit, dans "
                + BlackMarket.minutesToDusk(time) + " min.");
        }
        stall(player);
        return Optional.empty();
    }

    /** Une nuit peut finir devant un étal ouvert. */
    private static boolean shut(ServerPlayer player) {
        if (BlackMarket.open(player.server.overworld().getDayTime())) {
            return false;
        }
        player.closeContainer();
        Tavern.tell(player, "L'aube se lève : le marché noir a plié.");
        return true;
    }

    private static void stall(ServerPlayer player) {
        long night = BlackMarket.night(player.server.overworld().getDayTime());
        TavernLedger ledger = TavernLedger.of(player.server);
        Stall stall = new Stall();
        List<Integer> picks = BlackMarket.picks(player.serverLevel().getSeed(), night, RARITIES.size(), SHOWN);
        for (int i = 0; i < picks.size(); i++) {
            Rarity one = RARITIES.get(picks.get(i));
            int left = Math.max(0, TavernSettings.STOCK.get() - ledger.sold(night, one.name));
            stall.put(2 + i, Stall.label(new ItemStack(one.item), one.name, List.of(price(one) + " doublons",
                left == 0 ? "Plus rien cette nuit" : "Reste " + left + " cette nuit", "Vous avez " + Goods.purse(player))),
                who -> buy(who, one, night));
        }
        int slot = 18;
        for (Map.Entry<Commodity, Integer> held : Goods.cargoCarried(player).entrySet()) {
            Commodity goods = held.getKey();
            stall.put(slot++, Stall.label(new ItemStack(PortRegistry.CRATE_ITEM.get(), Math.min(64, held.getValue())),
                goods.title(), List.of(worth(player, goods) + " doublons la caisse", "Cliquez pour tout vendre")),
                who -> fence(who, goods, night));
        }
        if (slot == 18) {
            stall.put(22, Stall.label(new ItemStack(Items.PAPER), "Rien à receler",
                List.of("Je prends les caisses de marchandises,", "sans demander d'où elles viennent.")), who -> {});
        }
        stall.show(player, "Marché noir");
    }

    private static int price(Rarity one) {
        return Math.max(1, one.price * TavernSettings.PRICES.get() / 100);
    }

    private static int worth(ServerPlayer player, Commodity goods) {
        return BlackMarket.fence(Exchange.of(player.server).price(goods.source(), goods), TavernSettings.SHARE.get());
    }

    private static void buy(ServerPlayer player, Rarity one, long night) {
        TavernLedger ledger = TavernLedger.of(player.server);
        if (shut(player)) {
            return;
        }
        if (ledger.sold(night, one.name) >= TavernSettings.STOCK.get()) {
            Tavern.tell(player, "Trop tard, un autre l'a pris.");
        } else if (!Goods.charge(player, price(one))) {
            Tavern.tell(player, "Il faut " + price(one) + " doublons, vous en avez " + Goods.purse(player) + ".");
        } else {
            ledger.sell(night, one.name);
            Goods.give(player, Stall.label(new ItemStack(one.item), one.name, List.of("Marché noir")));
            Waterline.LOGGER.info("marché noir : {} achète {}", player.getScoreboardName(), one.name);
        }
        stall(player);
    }

    private static void fence(ServerPlayer player, Commodity goods, long night) {
        if (shut(player)) {
            return;
        }
        TavernLedger ledger = TavernLedger.of(player.server);
        int room = TavernSettings.CRATES.get() - ledger.fenced(night, player.getUUID());
        if (room <= 0) {
            Tavern.tell(player, "J'en ai assez de toi pour cette nuit.");
            return;
        }
        int taken = Goods.takeCargo(player, goods, room);
        if (taken > 0) {
            int gain = taken * worth(player, goods);
            ledger.fence(night, player.getUUID(), taken);
            Goods.pay(player, gain);
            Reputation.alone(player, Act.RECEL);
            Tavern.tell(player, taken + (taken > 1 ? " caisses " : " caisse ") + goods.of() + " : " + gain
                + " doublons, et on ne s'est jamais vus.");
            Waterline.LOGGER.info("marché noir : {} recèle {} {}, {} doublons", player.getScoreboardName(), taken,
                goods.id(), gain);
        }
        stall(player);
    }
}
