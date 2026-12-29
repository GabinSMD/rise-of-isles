package fr.gabinsimond.waterline.core.sea;

/**
 * Nager de conserve avec un navire : la place à tenir, et l'allure pour la tenir. Mêmes caps que {@link Pilot}.
 */
public final class Escort {

    private Escort() {}

    /**
     * Un point qui suit le navire.
     *
     * @param ahead blocs devant son milieu, ou derrière si c'est négatif
     * @param abeam blocs sur tribord, ou sur bâbord si c'est négatif
     */
    public static double[] station(double x, double z, double heading, double ahead, double abeam) {
        double sin = Math.sin(heading);
        double cos = Math.cos(heading);
        return new double[] {x + ahead * sin + abeam * cos, z - ahead * cos + abeam * sin};
    }

    /** Le nouveau cap, sans virer de plus de {@code most} d'un coup. */
    public static double turn(double now, double wanted, double most) {
        double off = Pilot.wrap(wanted - now);
        return Pilot.wrap(now + Math.max(-most, Math.min(most, off)));
    }

    /** Le cap à prendre : droit sur sa place quand elle est loin, celui du navire quand on y est. */
    public static double course(double gapX, double gapZ, double heading, double near) {
        double gap = Math.hypot(gapX, gapZ);
        if (gap < 1e-6) {
            return heading;
        }
        double pull = Math.min(1, gap / near);
        return Pilot.wrap(heading + pull * Pilot.wrap(Pilot.bearing(gapX, gapZ) - heading) * (behind(gapX, gapZ, heading) ? 0.4 : 1));
    }

    /** Vrai quand la place est derrière : mieux vaut l'attendre que faire demi-tour. */
    private static boolean behind(double gapX, double gapZ, double heading) {
        return along(gapX, gapZ, heading) < 0 && Math.hypot(gapX, gapZ) < 40;
    }

    /** La part de l'écart dans le sens de la marche. */
    public static double along(double gapX, double gapZ, double heading) {
        return gapX * Math.sin(heading) - gapZ * Math.cos(heading);
    }

    /** L'allure : celle du navire, plus de quoi combler l'écart, entre deux bornes. */
    public static double pace(double shipSpeed, double along, double least, double most) {
        return Math.max(least, Math.min(most, shipSpeed + along * 0.02));
    }
}
