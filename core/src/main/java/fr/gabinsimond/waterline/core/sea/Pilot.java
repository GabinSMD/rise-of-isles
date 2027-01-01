package fr.gabinsimond.waterline.core.sea;

/**
 * Le pilote d'un navire sans joueur. Il connaît les fonds de tout l'archipel, comme un vieux de la vieille : il choisit
 * un cap libre, puis tourne la barre sans zigzaguer.
 *
 * <p>Les caps sont en radians : 0 au nord (−z), positifs vers l'est (+x), entre −π et π.
 */
public final class Pilot {

    /** La profondeur d'eau en un point, en blocs. Nulle à terre. */
    @FunctionalInterface
    public interface Depths {
        int at(int x, int z);
    }

    /** Le plus gros des deux navires cale sept blocs : il en garde trois sous la quille. */
    public static final int DRAUGHT = 10;

    /** Aussi loin qu'un navire lancé met à faire demi-tour. */
    public static final int LOOKOUT = 200;

    /** Le rayon de sa giration, barre toute, en blocs. */
    private static final double RADIUS = 60;

    private static final int STEP = 10;
    private static final int HALF_BEAM = 14;
    private static final double SWING = Math.toRadians(15);

    /** Barre toute à partir de cet écart au cap voulu. */
    private static final double FULL_RUDDER = Math.toRadians(35);

    /** Combien de secondes d'avance prend la barre sur la rotation du navire. */
    private static final double ANTICIPATION = 2.5;

    /**
     * Pour tourner autour d'une proie, il faut viser plus près qu'elle : la barre ne braque qu'avec un écart au cap. Sans
     * cette avance, le pirate censé tenir 38 blocs tournait à 56, d'où ses boulets ne perçaient plus rien.
     */
    private static final double LEAD = Math.toRadians(20);

    /** La part de son allure que garde un chasseur autour d'une proie arrêtée : plus vite, il tournerait trop large. */
    private static final double CIRCLING = 0.7;

    private Pilot() {}

    public static double wrap(double angle) {
        return Math.IEEEremainder(angle, 2 * Math.PI);
    }

    /** Le cap de {@code (dx, dz)}. */
    public static double bearing(double dx, double dz) {
        return Math.atan2(dx, -dz);
    }

    /** Jusqu'où la route est libre à ce cap, en blocs, sans dépasser {@code reach}. */
    public static int clear(Depths sea, double x, double z, double heading, int reach) {
        return clear(sea, DRAUGHT, x, z, heading, heading, reach);
    }

    /** La même chose pour un navire qui doit d'abord virer jusqu'à ce cap : c'est sa courbe qu'on sonde. */
    static int clear(Depths sea, int draught, double x, double z, double now, double heading, int reach) {
        double left = wrap(heading - now);
        double bow = now;
        for (int far = STEP; far <= reach; far += STEP) {
            double turn = Math.max(-STEP / RADIUS, Math.min(STEP / RADIUS, left));
            left -= turn;
            bow += turn;
            double ahead = Math.sin(bow);
            double south = -Math.cos(bow);
            x += ahead * STEP;
            z += south * STEP;
            for (int side = -HALF_BEAM; side <= HALF_BEAM; side += HALF_BEAM) {
                if (sea.at((int) Math.floor(x - south * side), (int) Math.floor(z + ahead * side)) < draught) {
                    return far - STEP;
                }
            }
        }
        return reach;
    }

    /**
     * Le cap à prendre : celui qu'on veut s'il est libre, sinon le plus proche qui l'est. Quand tout est bouché, celui
     * qui l'est le plus loin.
     *
     * @param now le cap actuel : entre deux détours pareils, le navire garde le côté où il penche déjà
     */
    public static double course(Depths sea, double x, double z, double wanted, double now) {
        return course(sea, DRAUGHT, LOOKOUT, x, z, wanted, now);
    }

    /**
     * La même chose pour un navire qui cale moins, ou qui va jeter l'ancre.
     *
     * @param draught l'eau qu'il lui faut, en blocs
     * @param reach   jusqu'où la route doit être libre
     */
    public static double course(Depths sea, int draught, int reach, double x, double z, double wanted, double now) {
        double best = wanted;
        int farthest = -1;
        double lean = wrap(now - wanted) >= 0 ? 1 : -1;
        for (int turn = 0; turn <= 24; turn++) {
            double tried = wrap(wanted + lean * ((turn + 1) / 2) * SWING * (turn % 2 == 1 ? 1 : -1));
            int far = clear(sea, draught, x, z, now, tried, reach);
            if (far >= reach) {
                return tried;
            }
            if (far > farthest) {
                farthest = far;
                best = tried;
            }
        }
        return best;
    }

    /**
     * La barre, de −1 (bâbord toute) à 1 (tribord toute).
     *
     * @param spin la vitesse de rotation vers tribord, en rad/s
     */
    public static double rudder(double heading, double wanted, double spin) {
        double error = wrap(wanted - heading) - ANTICIPATION * spin;
        return Math.max(-1, Math.min(1, error / FULL_RUDDER));
    }

    /**
     * Le cap d'un chasseur : droit sur la proie tant qu'elle est loin, puis par son travers pour tirer, un peu rentrant
     * ou sortant selon qu'elle s'éloigne ou qu'on va la heurter.
     *
     * @param bearing le cap de la proie
     * @param away    sa distance, en blocs
     * @param range   la distance de combat
     */
    public static double chase(double heading, double bearing, double away, double range) {
        if (away > 1.8 * range) {
            return bearing;
        }
        double side = wrap(heading - bearing) >= 0 ? 1 : -1;
        double open = Math.toRadians(50) * Math.max(-1, Math.min(1, (away - range) / (0.6 * range)));
        return wrap(bearing + side * (Math.PI / 2 - open - LEAD));
    }

    /** L'allure du chasseur : la sienne pour rattraper, celle de la proie et un peu plus une fois à portée. */
    public static double pace(double away, double range, double cruise, double prey) {
        return away > 1.8 * range ? cruise : Math.min(cruise, Math.hypot(CIRCLING * cruise, prey));
    }
}
