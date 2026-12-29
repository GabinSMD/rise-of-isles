package fr.gabinsimond.waterline.core.trade;

import java.util.EnumMap;
import java.util.Map;

/**
 * Tout ce qu'un serveur peut régler dans le commerce. Les durées sont en ticks de jeu.
 *
 * @param prices    doublons la caisse, au port producteur
 * @param crossing  ce que l'autre port paie en plus : 1,8 pour 80 % de mieux
 * @param halfLife  temps pour qu'un étal encombré le soit moitié moins
 * @param swing     de combien les cours bougent seuls, de part et d'autre : 0,15 pour 15 %
 * @param swingTime temps entre deux creux ou bosses d'un cours, au plus court
 * @param newsTime  durée d'une nouvelle, zéro pour n'en avoir aucune
 * @param shortage  le prix d'une marchandise qui manque : 1,5 pour moitié plus cher
 * @param arrival   le prix d'une marchandise arrivée en nombre : 0,7 pour 30 % de moins
 */
public record MarketRules(Map<Commodity, Integer> prices, double crossing, double halfLife,
                          double swing, long swingTime, long newsTime, double shortage,
                          double arrival) {

    public static final long MINUTE = 60 * 20;

    public static final MarketRules PLAN = new MarketRules(planned(), 1.8, 40 * MINUTE, 0.15,
        30 * MINUTE, 45 * MINUTE, 1.5, 0.7);

    private static Map<Commodity, Integer> planned() {
        Map<Commodity, Integer> prices = new EnumMap<>(Commodity.class);
        for (Commodity commodity : Commodity.values()) {
            prices.put(commodity, commodity.basePrice());
        }
        return prices;
    }
}
