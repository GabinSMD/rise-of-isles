package fr.gabinsimond.waterline.core.tavern;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/** Le marché noir : ouvert la nuit, avec un étal différent à chaque fois. */
public final class BlackMarket {

    private static final long DAY = 24_000;
    /** Du coucher du soleil à l'aube, comme les monstres. */
    static final long DUSK = 13_000;
    static final long DAWN = 23_000;

    private BlackMarket() {}

    public static boolean open(long dayTime) {
        long hour = Math.floorMod(dayTime, DAY);
        return hour >= DUSK && hour < DAWN;
    }

    /** Le numéro de la nuit : tout l'étal en dépend. */
    public static long night(long dayTime) {
        return Math.floorDiv(dayTime, DAY);
    }

    /** Minutes de jeu réel avant l'ouverture, au moins une. */
    public static int minutesToDusk(long dayTime) {
        return (int) Math.max(1, Math.ceil(Math.floorMod(DUSK - dayTime, DAY) / 1200.0));
    }

    /** Ce que l'étal montre cette nuit : {@code count} numéros différents, parmi {@code size}. */
    public static List<Integer> picks(long seed, long night, int size, int count) {
        SplittableRandom dice = new SplittableRandom(new SplittableRandom(seed ^ night * 0x9E3779B97F4A7C15L).nextLong());
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            all.add(i);
        }
        List<Integer> picks = new ArrayList<>();
        while (picks.size() < count && !all.isEmpty()) {
            picks.add(all.remove(dice.nextInt(all.size())));
        }
        return picks;
    }

    /**
     * Ce que le receleur donne d'une caisse.
     *
     * @param price   ce qu'elle coûte à l'achat, en ce moment, là où on la produit
     * @param percent la part qu'il en donne : sous 100, une caisse achetée puis recelée perd toujours
     */
    public static int fence(int price, int percent) {
        return Math.max(1, price * percent / 100);
    }
}
