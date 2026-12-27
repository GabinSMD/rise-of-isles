package fr.gabinsimond.waterline.core;

import java.util.Locale;
import java.util.OptionalDouble;

/**
 * Un relevé de marche : ce que l'essai de navigation doit pouvoir noter.
 *
 * <p>Les axes sont ceux de Minecraft : x vers l'est, y vers le haut, z vers le sud. Une rotation
 * positive autour de y porte donc l'avant du nord vers l'<strong>ouest</strong>, c'est-à-dire sur
 * bâbord. Le lacet est rendu dans le sens du marin, positif sur tribord, pour que le relevé se
 * compare sans calcul au bord où l'on a mis la barre.
 *
 * @param forwardSpeed   erre le long de l'axe avant, en m/s, négative en marche arrière
 * @param groundSpeed    vitesse horizontale toutes directions confondues, en m/s
 * @param headingDegrees cap, 0 au nord et 90 à l'est
 * @param yawRate        vitesse de lacet en rad/s, positive vers tribord
 */
public record SailingReading(double forwardSpeed, double groundSpeed, double headingDegrees,
                             double yawRate) {

    /** Un nœud vaut 1852 m par heure. */
    private static final double KNOTS_PER_METRE_PER_SECOND = 3600.0 / 1852.0;

    /**
     * En dessous, le navire va tout droit : un tour complet prendrait plus de dix-sept heures, et
     * diviser par ce nombre afficherait le bruit du moteur physique comme un rayon.
     */
    private static final double STRAIGHT = 1e-4;

    /** En dessous, le navire est à l'arrêt : s'il pivote sur place, il ne décrit aucun cercle. */
    private static final double STOPPED = 0.01;

    /**
     * @param forwardX direction de l'avant dans le monde ; seule sa part horizontale compte
     * @param omegaY   vitesse angulaire autour de la verticale du monde, en rad/s
     */
    public static SailingReading of(double velocityX, double velocityZ,
                                    double forwardX, double forwardZ, double omegaY) {
        double norm = Math.hypot(forwardX, forwardZ);
        double fx = norm == 0.0 ? 0.0 : forwardX / norm;
        double fz = norm == 0.0 ? -1.0 : forwardZ / norm;
        double heading = (Math.toDegrees(Math.atan2(fx, -fz)) + 360.0) % 360.0;
        return new SailingReading(velocityX * fx + velocityZ * fz,
            Math.hypot(velocityX, velocityZ), heading, -omegaY);
    }

    public double knots() {
        return forwardSpeed * KNOTS_PER_METRE_PER_SECOND;
    }

    /** Rayon de giration {@code v/ω} en mètres, vide si le navire va droit ou n'avance pas. */
    public OptionalDouble turningRadius() {
        if (Math.abs(yawRate) < STRAIGHT || groundSpeed < STOPPED) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(groundSpeed / Math.abs(yawRate));
    }

    /** La ligne de {@code /naval debug}. Deux décimales au lacet : il se compte en centièmes. */
    public String describe() {
        OptionalDouble radius = turningRadius();
        String turn = Math.abs(yawRate) < STRAIGHT ? "nul"
            : String.format(Locale.ROOT, "%.2f°/s sur %s", Math.toDegrees(Math.abs(yawRate)),
                yawRate > 0 ? "tribord" : "bâbord");
        return String.format(Locale.ROOT, "erre %.2f m/s (%.1f nœuds) · cap %03d° · lacet %s · %s",
            unsignedZero(forwardSpeed), unsignedZero(knots()), Math.round(headingDegrees) % 360, turn,
            radius.isPresent()
                ? String.format(Locale.ROOT, "giration %.0f m", radius.getAsDouble())
                : "pas de giration");
    }

    /** « −0,00 » laisserait croire à un navire qui cule. */
    private static double unsignedZero(double value) {
        return Math.abs(value) < 0.005 ? 0.0 : value;
    }
}
