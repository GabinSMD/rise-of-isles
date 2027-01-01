package fr.gabinsimond.waterline.core.trade;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;

/**
 * Les prix du marchand d'une île à un instant donné.
 *
 * <p>Chaque île a son caractère, tiré de la graine du monde et de son nom : elle produit deux marchandises, une de chaque
 * port, et achète les quatre autres. Ses prix de fond ne ressemblent à ceux d'aucune autre : c'est ce qui fait naviguer.
 * Par-dessus, le cours ondule et les échanges encombrent l'étal, comme au port, mais plus vite : l'étal est petit. Enfin
 * elle a une envie, une marchandise payée plus cher, qui change avec le temps.
 *
 * <p>Comme au port, une île n'achète jamais ce qu'elle vend : aucun aller-retour sur place ne rapporte.
 */
public final class IsleMarket {

    /** Un étal d'île se vide et se remplit plus vite que celui d'un port. */
    private static final double SMALL = 1.5;

    /** Prix de fond, en part du prix au port producteur : ce que l'île demande, et ce qu'elle paie. */
    private static final double[] ASKS = {1.0, 1.25};
    private static final double[] PAYS = {1.45, 2.0};

    private final MarketRules rules;
    private final double craving;
    private final long cravingTime;
    private final long seed;
    private final long now;
    private final Commodity[] sold = new Commodity[2];

    /**
     * @param craving     le prix de ce dont elle a envie : 1,3 pour 30 % de plus
     * @param cravingTime durée d'une envie en ticks, zéro pour n'en avoir aucune
     */
    public IsleMarket(MarketRules rules, double craving, long cravingTime, long seed, String isle, long now) {
        this.rules = rules;
        this.craving = craving;
        this.cravingTime = cravingTime;
        this.seed = seed ^ isle.hashCode() * 0x9E3779B97F4A7C15L;
        this.now = now;
        for (Harbour port : Harbour.values()) {
            List<Commodity> made = Arrays.stream(Commodity.values()).filter(one -> one.source() == port).toList();
            sold[port.ordinal()] = made.get(dice(1000 + port.ordinal(), 0).nextInt(made.size()));
        }
    }

    public boolean sells(Commodity goods) {
        return sold[0] == goods || sold[1] == goods;
    }

    /** Doublons pour la prochaine caisse : à l'achat si l'île la produit, à la vente sinon. */
    public int price(Commodity goods, double glut) {
        double crowd = Math.max(Market.LOWEST, Math.min(Market.HIGHEST, Math.exp(-SMALL * goods.slope() * glut)));
        double[] range = sells(goods) ? ASKS : PAYS;
        double habit = range[0] + (range[1] - range[0]) * dice(goods.ordinal(), 0).nextDouble();
        return Math.max(1, (int) Math.round(rules.prices().get(goods) * habit * crowd * course(goods, now)
            * (craves().filter(goods::equals).isPresent() ? craving : 1)));
    }

    /** Le total pour {@code count} caisses, chacune au prix laissé par la précédente. */
    public int total(Commodity goods, double glut, int count) {
        int sum = 0;
        for (int i = 0; i < count; i++) {
            sum += price(goods, after(goods, glut, i));
        }
        return sum;
    }

    public double after(Commodity goods, double glut, int count) {
        return sells(goods) ? glut - count : glut + count;
    }

    /** L'encombrement après {@code ticks} sans échange. */
    public double settle(double glut, long ticks) {
        return glut * Math.pow(0.5, Math.max(0, ticks) / rules.halfLife());
    }

    private double course(Commodity goods, long tick) {
        long lane = 100 + goods.ordinal();
        return Market.wave(rules, step -> dice(lane, step), tick);
    }

    /** Ce que l'île paie plus cher en ce moment. */
    public Optional<Commodity> craves() {
        if (cravingTime <= 0) {
            return Optional.empty();
        }
        List<Commodity> bought = Arrays.stream(Commodity.values()).filter(one -> !sells(one)).toList();
        return Optional.of(bought.get(dice(2000, turn()).nextInt(bought.size())));
    }

    /** Arrondi au-dessus : jamais « encore 0 min ». */
    public long minutesLeft() {
        return Math.max(1, ((turn() + 1) * cravingTime - shift() - now + MarketRules.MINUTE - 1) / MarketRules.MINUTE);
    }

    private long turn() {
        return Math.floorDiv(now + shift(), cravingTime);
    }

    /** Sans cela, toutes les îles changeraient d'envie à la même minute. */
    private long shift() {
        return dice(2001, 0).nextLong(cravingTime);
    }

    private SplittableRandom dice(long lane, long step) {
        return Market.dice(seed, lane, step);
    }

    // ------------------------------------------------------------------ la part de l'équipage

    /**
     * Ce qui revient à l'équipage qui tient l'île, sur une affaire faite chez lui.
     *
     * @param percent sa part, en pour cent ; arrondie en dessous
     * @param room    ce qu'il peut encore toucher aujourd'hui
     */
    public static int share(int sum, int percent, int room) {
        return Math.max(0, Math.min(room, (int) ((long) sum * percent / 100)));
    }
}
