package fr.gabinsimond.waterline.core.trade;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.LongFunction;

/**
 * Les prix des deux ports à un instant donné.
 *
 * <p>Trois choses les font bouger. L'<b>encombrement</b> d'un étal, en caisses : vendre fait baisser
 * le prix, acheter le fait monter, le temps efface les deux. Refaire dix fois la même route rapporte
 * donc de moins en moins. Le <b>cours</b>, qui monte et descend seul, et une <b>nouvelle</b> à la
 * fois, pénurie ou arrivage : même seul sur le serveur, on trouve chaque soir une autre bonne route.
 *
 * <p>Cours et nouvelles se calculent depuis la graine du monde et l'heure : rien à sauvegarder, et un
 * redémarrage ne change aucun prix.
 *
 * <p>Un port n'achète jamais ce qu'il produit : aucun aller-retour au même quai ne rapporte.
 */
public final class Market {

    /** L'encombrement ne fait pas sortir le prix de cette fourchette : ni ruine ni jackpot. */
    static final double LOWEST = 0.5;
    static final double HIGHEST = 2.0;

    /** En deçà, un cours est dit stable. */
    private static final double STEADY = 0.02;

    private final MarketRules rules;
    private final long seed;
    private final long now;
    private final Fair fair;

    public Market(MarketRules rules, long seed, long now) {
        this(rules, seed, now, null);
    }

    /** @param fair la foire en cours, ou null */
    public Market(MarketRules rules, long seed, long now, Fair fair) {
        this.rules = rules;
        this.seed = seed;
        this.now = now;
        this.fair = fair;
    }

    public static boolean sells(Harbour port, Commodity commodity) {
        return commodity.source() == port;
    }

    // ------------------------------------------------------------------ prix

    /** Doublons pour la prochaine caisse, à l'achat dans le port producteur, à la vente ailleurs. */
    public int price(Harbour port, Commodity commodity, double glut) {
        double crowd = Math.max(LOWEST, Math.min(HIGHEST, Math.exp(-commodity.slope() * glut)));
        double base = rules.prices().get(commodity) * (sells(port, commodity) ? 1.0 : rules.crossing());
        return Math.max(1, (int) Math.round(base * crowd * course(port, commodity, now)
            * (fair != null && fair.lifts(port, commodity) ? fair.factor() : 1.0)
            * news().filter(news -> news.port() == port && news.goods() == commodity)
                .map(news -> news.shortage() ? rules.shortage() : rules.arrival()).orElse(1.0)));
    }

    /** Le total pour {@code count} caisses, chacune au prix laissé par la précédente. */
    public int total(Harbour port, Commodity commodity, double glut, int count) {
        int sum = 0;
        for (int i = 0; i < count; i++) {
            sum += price(port, commodity, after(port, commodity, glut, i));
        }
        return sum;
    }

    /** L'encombrement après {@code count} caisses échangées dans le seul sens que ce port accepte. */
    public static double after(Harbour port, Commodity commodity, double glut, int count) {
        return sells(port, commodity) ? glut - count : glut + count;
    }

    /** L'encombrement après {@code ticks} sans échange. */
    public double settle(double glut, long ticks) {
        return glut * Math.pow(0.5, Math.max(0, ticks) / rules.halfLife());
    }

    // ------------------------------------------------------------------ cours

    /** Autour de 1 : des hauteurs tirées au sort à intervalle fixe, et une pente douce entre elles. */
    double course(Harbour port, Commodity commodity, long tick) {
        long lane = 1 + port.ordinal() * 64L + commodity.ordinal();
        return wave(rules, step -> dice(seed, lane, step), tick);
    }

    /** @param dice les dés d'un pas donné, toujours les mêmes ; le pas −1 donne le départ */
    static double wave(MarketRules rules, LongFunction<SplittableRandom> dice, long tick) {
        // Chaque cours a son propre départ : sans cela, tous tourneraient à la même minute.
        long at = tick + dice.apply(-1).nextLong(rules.swingTime());
        long step = Math.floorDiv(at, rules.swingTime());
        double part = (double) Math.floorMod(at, rules.swingTime()) / rules.swingTime();
        double ease = part * part * (3 - 2 * part);
        double height = dice.apply(step).nextDouble(-1, 1) * (1 - ease) + dice.apply(step + 1).nextDouble(-1, 1) * ease;
        return 1 + rules.swing() * height;
    }

    /** 1 si le cours monte dans les dix prochaines minutes, -1 s'il baisse, 0 s'il ne bouge guère. */
    public int trend(Harbour port, Commodity commodity) {
        double change = course(port, commodity, now + 10 * MarketRules.MINUTE) - course(port, commodity, now);
        return change > STEADY ? 1 : change < -STEADY ? -1 : 0;
    }

    /** La nouvelle du moment. Une seule à la fois : elle doit se retenir. */
    public Optional<MarketNews> news() {
        if (rules.newsTime() <= 0) {
            return Optional.empty();
        }
        long turn = Math.floorDiv(now, rules.newsTime());
        SplittableRandom dice = dice(seed, 0, turn);
        Commodity goods = Commodity.values()[dice.nextInt(Commodity.values().length)];
        Harbour port = dice.nextBoolean() ? goods.source() : goods.source().other();
        return Optional.of(new MarketNews(port, goods, (turn + 1) * rules.newsTime()));
    }

    static SplittableRandom dice(long seed, long lane, long step) {
        // Deux tirages de suite brassent la graine : des pas voisins ne se ressemblent pas.
        return new SplittableRandom(new SplittableRandom(seed ^ lane * 0x9E3779B97F4A7C15L).nextLong()
            ^ step * 0xC2B2AE3D27D4EB4FL).split();
    }

    /** L'état de l'étal, en clair. Vide quand il n'y a rien à en dire. */
    public static String mood(double glut) {
        return glut >= 5 ? "Étal plein, prix bas." : glut <= -5 ? "Étal vidé, prix haut." : "";
    }
}
