package fr.gabinsimond.waterline.core.sea;

/** Ce qu'une longue-vue apprend d'un navire : jusqu'où elle porte, et ce qui se lit selon la distance. */
public final class Sighting {

    /** Au-delà, un navire n'est plus qu'un point. */
    public static final double RANGE = 320;

    /** La main tremble : ce qu'on tolère à côté de la coque, en blocs puis par bloc de distance. */
    private static final double SHAKE = 1;
    private static final double SHAKE_AFAR = 0.015;

    private Sighting() {}

    /** Plus on est près, plus on en sait. */
    public enum Detail {
        /** Le pavillon, le cap et l'allure. */
        SILHOUETTE(RANGE),
        /** Les marins, les canons, l'eau à bord, et si la cale est pleine. */
        PONT(130),
        /** Les marchandises une à une. */
        CALE(64);

        private final double reach;

        Detail(double reach) {
            this.reach = reach;
        }

        public boolean from(double distance) {
            return distance <= reach;
        }

        public static Detail at(double distance) {
            return CALE.from(distance) ? CALE : PONT.from(distance) ? PONT : SILHOUETTE;
        }
    }

    /** L'état de la coque, du meilleur au pire. */
    public enum Trim {
        A_FLOT("À flot"),
        PREND_L_EAU("Prend l'eau"),
        ALOURDI("Cales noyées"),
        SOMBRE("Sombre"),
        EPAVE("Épave");

        private final String title;

        Trim(String title) {
            this.title = title;
        }

        public String title() {
            return title;
        }

        /**
         * @param flooded part des cales sous l'eau, de 0 à 1
         * @param awash   vrai quand la mer passe par-dessus toutes les cales
         */
        public static Trim of(double flooded, boolean awash) {
            return awash || flooded >= 0.6 ? SOMBRE : flooded >= 0.25 ? ALOURDI : flooded >= 0.03 ? PREND_L_EAU : A_FLOT;
        }
    }

    /** Ce que la ligne de flottaison dit de la cale, sans pouvoir compter les caisses. */
    public static String burden(int crates) {
        return crates == 0 ? "vide" : crates <= 5 ? "légère" : crates <= 15 ? "bien garnie" : "pleine";
    }

    /** Le côté où l'on va, « nord-est ». Le nord est −z, l'est est +x. */
    public static String course(double dx, double dz) {
        String[] names = {"nord", "nord-est", "est", "sud-est", "sud", "sud-ouest", "ouest", "nord-ouest"};
        return names[Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0), 8)];
    }

    /**
     * À quelle distance le regard entre dans cette boîte, ou {@code NaN} s'il passe à côté. Tous les tableaux sont en
     * x, y, z, dans le repère de la boîte.
     *
     * @param toward unitaire
     */
    public static double entry(double[] eye, double[] toward, double[] low, double[] high) {
        double near = 0;
        for (int axis = 0; axis < 3; axis++) {
            near = Math.max(near, Math.max(low[axis] - eye[axis], eye[axis] - high[axis]));
        }
        double slack = SHAKE + SHAKE_AFAR * near;
        double in = Double.NEGATIVE_INFINITY;
        double out = RANGE;
        for (int axis = 0; axis < 3; axis++) {
            double from = low[axis] - slack - eye[axis];
            double to = high[axis] + slack - eye[axis];
            if (Math.abs(toward[axis]) < 1e-9) {
                if (from > 0 || to < 0) {
                    return Double.NaN;
                }
                continue;
            }
            double a = from / toward[axis];
            double b = to / toward[axis];
            in = Math.max(in, Math.min(a, b));
            out = Math.min(out, Math.max(a, b));
        }
        // Une boîte qui contient l'œil est celle du navire où l'on se tient : on regarde au travers.
        return in <= 0 || in > out ? Double.NaN : in;
    }
}
