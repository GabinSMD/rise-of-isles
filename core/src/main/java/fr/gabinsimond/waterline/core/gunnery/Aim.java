package fr.gabinsimond.waterline.core.gunnery;

/**
 * Le pointage d'une pièce, relatif au navire (spec §6.2) : site et azimut, toujours bornés.
 *
 * <p>Quand le navire roule, son « haut » s'incline et la ligne de visée monte et descend avec
 * lui : le geste « tirer au bon moment du roulis » ne demande aucune ligne de code de plus.
 *
 * @param elevation site en radians, positif vers le haut
 * @param azimuth   azimut en radians, positif vers la droite du canonnier
 */
public record Aim(double elevation, double azimuth) {

    /**
     * Site de −20° à +20°. La spec §6.2 s'arrêtait à −5° : à moins de vingt blocs, aucun coup
     * n'atteignait alors la flottaison, et vider ses soutes ne coulait personne.
     */
    public static final double MIN_ELEVATION = Math.toRadians(-20);
    public static final double MAX_ELEVATION = Math.toRadians(20);

    /** Spec §6.2 : azimut de ±15°. */
    public static final double MAX_AZIMUTH = Math.toRadians(15);

    /** Dans l'axe de la pièce. */
    public static final Aim LEVEL = new Aim(0.0, 0.0);

    public Aim {
        if (!(elevation >= MIN_ELEVATION && elevation <= MAX_ELEVATION)) {
            throw new IllegalArgumentException("site hors de l'arc : " + elevation);
        }
        if (!(Math.abs(azimuth) <= MAX_AZIMUTH)) {
            throw new IllegalArgumentException("azimut hors de l'arc : " + azimuth);
        }
    }

    /** Le pointage demandé, ramené dans l'arc de la spec. */
    public static Aim clamped(double elevation, double azimuth) {
        return new Aim(
            Math.max(MIN_ELEVATION, Math.min(MAX_ELEVATION, elevation)),
            Math.max(-MAX_AZIMUTH, Math.min(MAX_AZIMUTH, azimuth)));
    }

    /**
     * Direction de tir, unitaire, dans le repère où {@code forward} et {@code up} sont exprimés.
     *
     * @param forward l'axe de la pièce, de la culasse vers la bouche
     * @param up      le haut <b>du navire</b>, qui penche quand il roule
     */
    public Vec3 direction(Vec3 forward, Vec3 up) {
        Vec3 f = forward.normalized();
        Vec3 u = up.normalized();
        Vec3 right = f.cross(u).normalized();
        Vec3 h = f.scale(Math.cos(azimuth)).plus(right.scale(Math.sin(azimuth)));
        return h.scale(Math.cos(elevation)).plus(u.scale(Math.sin(elevation))).normalized();
    }
}
