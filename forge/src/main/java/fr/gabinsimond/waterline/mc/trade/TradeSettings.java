package fr.gabinsimond.waterline.mc.trade;

import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trade.MarketRules;
import java.util.EnumMap;
import java.util.Map;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Le commerce, dans {@code serverconfig/waterline-commerce.toml} du monde. */
public final class TradeSettings {

    private static final MarketRules PLAN = MarketRules.PLAN;
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("prix");
    private static final Map<Commodity, IntValue> PRICES = new EnumMap<>(Commodity.class);

    static {
        for (Commodity one : Commodity.values()) {
            PRICES.put(one, value(one.id(), one.basePrice(), 1, 10_000,
                "Doublons la caisse " + one.of() + " à " + one.source().title() + ", quand rien n'a bougé."));
        }
    }

    private static final IntValue CROSSING = value("traversee", percent(PLAN.crossing()), 100, 1000,
        "Ce que paie le port d'en face, en pour cent du prix d'achat. À 100, traverser ne rapporte rien.");

    static {
        B.pop().push("cours");
    }

    private static final IntValue SWING = value("variation", percent(PLAN.swing()), 0, 60,
        "De combien un cours monte ou descend tout seul, au plus, en pour cent. À 0, il ne bouge pas.");
    private static final IntValue SWING_TIME = value("minutesParVague", minutes(PLAN.swingTime()), 5, 1440,
        "Temps entre un haut et un bas, au plus court.");
    private static final IntValue HALF_LIFE = value("minutesPourOublier", (int) (PLAN.halfLife() / MarketRules.MINUTE),
        1, 1440, "Après des échanges, temps pour que le prix refasse la moitié du chemin vers la normale.");

    static {
        B.pop().push("nouvelles");
    }

    private static final IntValue NEWS_TIME = value("minutes", minutes(PLAN.newsTime()), 0, 1440,
        "Durée d'une nouvelle, pénurie ou arrivage. Une autre la remplace. À 0, il n'y en a pas.");
    private static final IntValue SHORTAGE = value("penurie", percent(PLAN.shortage()), 100, 500,
        "Le prix payé par un port qui manque d'une marchandise, en pour cent.");
    private static final IntValue ARRIVAL = value("arrivage", percent(PLAN.arrival()), 10, 100,
        "Le prix demandé par un port qui en a reçu trop, en pour cent.");
    static final BooleanValue TOLD = B.comment("Annoncer chaque nouvelle à tous les joueurs, dans la discussion.")
        .define("annoncer", true);

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private TradeSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }

    private static int percent(double share) {
        return (int) Math.round(share * 100);
    }

    private static int minutes(long ticks) {
        return (int) (ticks / MarketRules.MINUTE);
    }

    public static MarketRules rules() {
        Map<Commodity, Integer> prices = new EnumMap<>(Commodity.class);
        PRICES.forEach((commodity, price) -> prices.put(commodity, price.get()));
        return new MarketRules(prices, CROSSING.get() / 100.0, HALF_LIFE.get() * MarketRules.MINUTE,
            SWING.get() / 100.0, SWING_TIME.get() * MarketRules.MINUTE, NEWS_TIME.get() * MarketRules.MINUTE,
            SHORTAGE.get() / 100.0, ARRIVAL.get() / 100.0);
    }
}
