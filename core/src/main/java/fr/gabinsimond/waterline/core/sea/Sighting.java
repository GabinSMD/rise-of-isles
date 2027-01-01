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

    /** Cette part des cales noyée, il sombre. */
    private static final double SINKING = 0.6;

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
            return awash || flooded >= SINKING ? SOMBRE : flooded >= 0.25 ? ALOURDI : flooded >= 0.03 ? PREND_L_EAU : A_FLOT;
        }
    }

    /** Ce que la ligne de flottaison dit de la cale, sans pouvoir compter les caisses. */
    public static String burden(int crates) {
        return crates == 0 ? "vide" : crates <= 5 ? "légère" : crates <= 15 ? "bien garnie" : "pleine";
    }

    /** Au-delà, mieux vaut dire qu'il tient : d'ici là, tout aura changé. En secondes. */
    private static final double FORESEEN = 900;

    /**
     * Dans combien de secondes il sombrera si rien ne change, ou l'infini s'il tient : une cale pleine ne prend plus
     * d'eau, et une seule ne suffit pas toujours à l'emporter.
     *
     * @param water ce que chaque cale contient, en m³
     * @param room  ce qu'elle peut contenir
     * @param rate  ce qui y entre par seconde, négatif quand les pompes gagnent
     */
    public static double founders(double[] water, double[] room, double[] rate) {
        double most = 0;
        for (double one : room) {
            most += one;
        }
        for (int second = 0; second <= FORESEEN; second++) {
            double in = 0;
            for (int i = 0; i < room.length; i++) {
                in += Math.max(0, Math.min(room[i], water[i] + rate[i] * second));
            }
            if (most > 0 && in >= SINKING * most) {
                return second;
            }
        }
        return Double.POSITIVE_INFINITY;
    }

    /** « 1 min 40 », à dix secondes près : une longue-vue n'est pas une montre. */
    public static String delay(double seconds) {
        int tens = (int) Math.max(1, Math.round(seconds / 10));
        int minutes = tens / 6;
        int rest = tens % 6 * 10;
        return minutes == 0 ? rest + " s" : rest == 0 ? minutes + " min" : minutes + " min " + rest;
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
