package fr.gabinsimond.waterline.core.world;

import java.math.BigInteger;

/**
 * Un nom inventé pour chaque île, tiré de la graine. Deux îles n'ont jamais le même, aussi loin qu'on
 * aille : le numéro d'une case choisit les syllabes, sans hasard qui puisse retomber deux fois au même
 * endroit.
 */
final class IsleNames {

    // Une attaque finit par une consonne, un milieu et une fin commencent par une voyelle : la coupe
    // ne laisse pas de doute, et deux tirages différents ne s'écrivent jamais pareil.
    private static final String[] HEADS = {
        "Kar", "Mor", "Tor", "Val", "Bel", "San", "Tam", "Lan", "Mar", "Cor", "Bar", "Ker", "Pal", "Dor",
        "Fal", "Sar", "Bon", "Gal", "Mal", "Ram", "Tal", "Vir", "Nav", "Zan", "Jor", "Per", "Bal"};
    private static final String[] MIDDLES = {
        "am", "av", "or", "el", "in", "ag", "ist", "ud", "ab", "ir", "ol", "an", "ém", "ur", "ac", "id",
        "od", "al", "ét"};
    private static final String[] TAILS = {
        "a", "oa", "ie", "ique", "os", "elle", "ac", "éa", "ane", "ote", "ec", "ine", "our", "ette", "in",
        "as", "ona", "ère", "ou", "ès", "ande", "o", "ille"};
    private static final int WORDS = HEADS.length * MIDDLES.length * TAILS.length;

    private final long shift;
    private final long step;

    IsleNames(long seed) {
        shift = Math.floorMod(Noise.mix(seed ^ 0x4E4F4D53L), (long) WORDS);
        // Sans diviseur commun avec WORDS, le pas visite tous les mots avant de revenir au premier.
        int far = WORDS / 4 + (int) Math.floorMod(Noise.mix(shift), (long) WORDS / 2);
        while (!BigInteger.valueOf(far).gcd(BigInteger.valueOf(WORDS)).equals(BigInteger.ONE)) {
            far++;
        }
        step = far;
    }

    String of(int cx, int cz, IsleKind kind) {
        String word = word(number(cx, cz));
        return switch (kind) {
            case VOLCAN, MONTAGNE -> "Mont " + word;
            case FALAISES -> "Cap " + word;
            case ATOLL -> "Atoll " + word;
            case MARAIS -> "Bayou " + word;
            case AIGUILLES -> "Roche " + word;
            case CALDEIRA, PLAINE, JUNGLE -> "Île " + word;
            default -> word;
        };
    }

    private String word(long number) {
        int pick = (int) Math.floorMod(number % WORDS * step + shift, (long) WORDS);
        String word = HEADS[pick % HEADS.length]
            + MIDDLES[pick / HEADS.length % MIDDLES.length]
            + TAILS[pick / HEADS.length / MIDDLES.length];
        // Très loin, les mots simples sont épuisés : on en accole deux.
        return number < WORDS ? word : word + "-" + word(number / WORDS - 1);
    }

    /** Le numéro d'une case, en tournant autour du centre du monde. */
    static long number(int cx, int cz) {
        long ring = Math.max(Math.abs((long) cx), Math.abs((long) cz));
        if (ring == 0) {
            return 0;
        }
        long inner = (2 * ring - 1) * (2 * ring - 1);
        long side = 2 * ring;
        if (cz == -ring && cx < ring) {
            return inner + cx + ring;
        }
        if (cx == ring && cz < ring) {
            return inner + side + cz + ring;
        }
        if (cz == ring && cx > -ring) {
            return inner + 2 * side + ring - cx;
        }
        return inner + 3 * side + ring - cz;
    }
}
