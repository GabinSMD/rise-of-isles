package fr.gabinsimond.waterline.core;

import java.util.TreeSet;

/**
 * Ce qui change entre l'eau posée dans le monde et l'eau que le calcul réclame.
 *
 * <p>Une cale de 27 voxels dont le niveau monte d'un cran ne demande qu'une pose de bloc, pas
 * vingt-sept. Repeindre l'ensemble à chaque demi-seconde ferait clignoter le rendu, saturerait
 * la synchronisation client et rendrait le mod injouable en flotte — pour un résultat identique.
 *
 * <p>Les cellules sont désignées par des <strong>coordonnées navire empaquetées</strong>, jamais
 * par des index de grille. Un index ne veut rien dire hors de sa grille, et les bornes suivent
 * l'AABB du navire : elles bougent dès qu'un bloc apparaît en bordure. Mémoriser des index ferait
 * désigner à la peinture précédente des cellules qui ne sont plus les mêmes, et l'eau serait
 * effacée à un endroit pour être posée à un autre.
 *
 * <p>Le résultat est trié : un plan reproductible se teste, se journalise et n'introduit pas de
 * différence de comportement entre deux exécutions.
 *
 * @param toFill  cellules à remplir de {@code bilge_water}
 * @param toClear cellules à vider
 */
public record PaintPlan(long[] toFill, long[] toClear) {

    private static final long XZ_MASK = 0x3FFFFFF;  // 26 bits, ±33 554 432
    private static final long Y_MASK = 0xFFF;       // 12 bits, −2 048 à 2 047

    public static PaintPlan between(long[] wanted, long[] painted) {
        TreeSet<Long> want = toSet(wanted);
        TreeSet<Long> have = toSet(painted);

        TreeSet<Long> fill = new TreeSet<>(want);
        fill.removeAll(have);

        TreeSet<Long> clear = new TreeSet<>(have);
        clear.removeAll(want);

        return new PaintPlan(toArray(fill), toArray(clear));
    }

    public boolean isEmpty() {
        return toFill.length == 0 && toClear.length == 0;
    }

    /**
     * Empaquette une coordonnée navire en un seul {@code long}.
     *
     * <p>Répartition 26/12/26 bits, celle de Minecraft lui-même : elle couvre ±33 554 432 en x
     * et z, et −2 048 à 2 047 en y. Ce n'est pas un luxe. Les coordonnées d'un navire
     * Valkyrien Skies sont celles de son <strong>chantier</strong>, pas des écarts au centre de
     * la coque : elles se comptent en dizaines de millions. Un encodage dimensionné sur la
     * taille d'un navire — quelques centaines de blocs — déborde donc silencieusement, et le
     * peintre pose son eau à des positions fantaisistes qu'il relit ensuite avec succès,
     * puisqu'il relit la mauvaise case. C'est exactement la panne qu'a révélée l'essai en jeu.
     *
     * <p>Le signe est propagé à la relecture par décalage arithmétique : les coordonnées
     * négatives sont la règle et non l'exception.
     */
    public static long pack(int x, int y, int z) {
        return ((long) x & XZ_MASK) << 38 | ((long) y & Y_MASK) << 26 | ((long) z & XZ_MASK);
    }

    public static int unpackX(long packed) {
        return (int) (packed >> 38);
    }

    public static int unpackY(long packed) {
        return (int) (packed << 26 >> 52);
    }

    public static int unpackZ(long packed) {
        return (int) (packed << 38 >> 38);
    }

    private static TreeSet<Long> toSet(long[] values) {
        TreeSet<Long> set = new TreeSet<>();
        for (long value : values) {
            set.add(value);
        }
        return set;
    }

    private static long[] toArray(TreeSet<Long> set) {
        return set.stream().mapToLong(Long::longValue).toArray();
    }
}
