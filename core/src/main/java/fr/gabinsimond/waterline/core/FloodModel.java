package fr.gabinsimond.waterline.core;

/**
 * Fait avancer l'inondation d'un compartiment d'un pas de temps.
 *
 * <p>L'inondation et la vidange ne sont pas deux cas : le débit d'une brèche est piloté par
 * la différence de charge entre la mer et l'eau embarquée. Charge positive, l'eau entre ;
 * négative, elle sort. Un seul chemin de code, donc un seul chemin à tester.
 *
 * <p>La spirale de la mort en découle sans être écrite : à mesure que le navire s'enfonce,
 * les brèches restées sèches passent sous la flottaison et la charge croît sur toutes les
 * autres.
 */
public final class FloodModel {

    /**
     * La houle, en blocs : un trou de boulet ouvert un peu au-dessus de l'eau embarque quand même. Sans elle, les
     * coups à la flottaison ne pesaient presque rien, et la pinasse criblée de 290 boulets restait au sec.
     */
    private static final double SWELL = 1.5;

    /** En m³/s. Sans ce plancher, une bordée du trois-mâts suffisait à couler la pinasse, qui n'a qu'une cale. */
    private static final double SMALLEST_PUMP = 0.7;

    /** La part du plus gros débit d'une cale que ses pompes peuvent rendre : criblée, elle se remplit toujours. */
    private static final double PUMPS_SHARE = 0.6;

    /**
     * La part de ce débit qu'un matelot retient à la pompe tant que la mer entre, et ce qu'il sort en une seconde, en m³.
     * Sans cette retenue, un seul charpentier tenait à flot une petite cale éventrée : elle ne coulait plus jamais.
     */
    private static final double HAND_SHARE = 0.25;
    private static final double HAND = 1.25;

    /**
     * Passé cette part de la cale, l'eau noie les pompes du bord tant qu'elle entre encore. Sans ce seuil, un combat à
     * forces égales traînait plus de dix minutes sans vainqueur, l'eau montant à peine plus vite qu'elles ne la sortaient.
     */
    private static final double PUMPS_DROWN = 1 / 3.0;

    /** En m³. Les cales plus petites y échappent : une seule grosse bordée y fait entrer le tiers et coulait la yole. */
    private static final double SMALL_HOLD = 100;

    private FloodModel() {}

    /** Toutes les brèches grandes ouvertes : le cas du navire qu'on ne répare pas. */
    public static double tick(HullGrid grid, Compartment compartment, Plane sea,
                              double waterVolume, double dtSeconds, FloodConfig cfg) {
        return tick(grid, compartment, sea, waterVolume, dtSeconds, cfg, Breach::area);
    }

    /**
     * @param effectiveArea surface réellement ouverte de chaque brèche, en m². C'est ici que
     *                      se branche le colmatage : un kit posé réduit la surface, un
     *                      bouchage complet renvoie 0 et l'inondation s'arrête.
     */
    public static double tick(HullGrid grid, Compartment compartment, Plane sea,
                              double waterVolume, double dtSeconds, FloodConfig cfg,
                              java.util.function.ToDoubleFunction<Breach> effectiveArea) {
        double drained = pumps(compartment.volume(), cfg);
        if (compartment.breaches().isEmpty()) {
            return clamp(pump(waterVolume, drained, dtSeconds), compartment.volume());
        }

        WaterSurface.Result surface = WaterSurface.solve(grid, compartment, sea, waterVolume);
        double net = 0.0;

        for (Breach breach : compartment.breaches()) {
            double breachHeight =
                sea.signedDistance(breach.centroidX(), breach.centroidY(), breach.centroidZ());

            // profondeur sous la mer, nulle si la brèche est émergée
            double outsideHead = Math.max(0.0, -breachHeight);
            if (breach.torn()) {
                outsideHead = Math.max(outsideHead, (SWELL - breachHeight) / 2);
            }

            // profondeur sous la nappe intérieure, nulle si la brèche est au-dessus
            double insideHead = surface.surfaceHeight() == Double.NEGATIVE_INFINITY
                ? 0.0
                : Math.max(0.0, surface.surfaceHeight() - breachHeight);

            double head = outsideHead - insideHead;
            double area = effectiveArea.applyAsDouble(breach);
            if (head == 0.0 || area <= 0.0) {
                continue;
            }
            double speed = Math.sqrt(2 * cfg.gravity() * Math.abs(head));
            double flow = cfg.dischargeCoefficient() * area * speed * cfg.rateMultiplier();
            net += Math.signum(head) * flow;
        }

        double most = compartment.volume() / cfg.fillSeconds();
        if (net > 0 && compartment.volume() > SMALL_HOLD && waterVolume > PUMPS_DROWN * compartment.volume()) {
            drained = 0;
        }
        return clamp(waterVolume + (Math.max(-most, Math.min(most, net)) - drained) * dtSeconds, compartment.volume());
    }

    /** Ce que sortent les pompes du bord, en m³/s. Celles d'une petite cale sont fortes pour elle, jamais assez. */
    private static double pumps(double volume, FloodConfig cfg) {
        return cfg.drainSeconds() <= 0 ? 0
            : Math.min(Math.max(volume / cfg.drainSeconds(), SMALLEST_PUMP), PUMPS_SHARE * volume / cfg.fillSeconds());
    }

    /** Retire de l'eau à la main. Une pompe ne peut jamais créer de volume négatif. */
    public static double pump(double waterVolume, double rateCubicMetresPerSecond, double dtSeconds) {
        return Math.max(0.0, waterVolume - rateCubicMetresPerSecond * dtSeconds);
    }

    /** Ce que sort vraiment un coup de pompe : tout dans une cale rebouchée, moins dans une petite cale encore ouverte. */
    public static double stroke(double volume, Compartment compartment, Plane sea, FloodConfig cfg) {
        boolean open = compartment.breaches().stream().anyMatch(breach -> breach.torn()
            || sea.signedDistance(breach.centroidX(), breach.centroidY(), breach.centroidZ()) < 0);
        return open ? volume * Math.min(1, HAND_SHARE * compartment.volume() / cfg.fillSeconds() / HAND) : volume;
    }

    private static double clamp(double value, double capacity) {
        return Math.max(0.0, Math.min(value, capacity));
    }
}
