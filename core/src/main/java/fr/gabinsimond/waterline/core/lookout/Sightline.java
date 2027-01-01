package fr.gabinsimond.waterline.core.lookout;

/** De quelle distance un phare voit un navire, et ce qu'il en distingue. */
public final class Sightline {

    /** Un navire de cette longueur, en blocs, se voit de toute la portée du phare. */
    private static final double GREAT = 50;

    /** Le plus petit navire se voit encore de cette part de la portée. */
    private static final double LEAST = 0.4;

    /** Ce qui reste de la portée, toile rentrée, et dans une tempête. */
    private static final double DISCREET = 0.5;

    private Sightline() {}

    public enum Size {
        PETIT("Petit navire"), MOYEN("Navire"), GRAND("Grand navire");

        private final String title;

        Size(String title) {
            this.title = title;
        }

        public String title() {
            return title;
        }

        public static Size of(double length) {
            return length < 30 ? PETIT : length < 47 ? MOYEN : GRAND;
        }
    }

    /**
     * @param range  la portée du phare pour un grand navire
     * @param length la longueur du navire
     * @param furled vrai s'il porte au plus la moitié de sa toile
     * @param storm  vrai dans une tempête
     */
    public static double reach(double range, double length, boolean furled, boolean storm) {
        return range * Math.max(LEAST, Math.min(1, length / GREAT)) * (furled ? DISCREET : 1) * (storm ? DISCREET : 1);
    }

    /** Vrai d'assez près pour reconnaître le pavillon. */
    public static boolean readsFlag(double distance, double reach) {
        return distance <= reach / 2;
    }

    /** « du Croc », « des Cendres », « de Port-Braise », « d'Orval » : un nom après « le phare ». */
    public static String of(String name) {
        if (name.startsWith("Le ")) {
            return "du " + name.substring(3);
        }
        if (name.startsWith("Les ")) {
            return "des " + name.substring(4);
        }
        return !name.isEmpty() && "AEIOUYÉÈÊÎÔH".indexOf(name.charAt(0)) >= 0 ? "d'" + name : "de " + name;
    }
}
