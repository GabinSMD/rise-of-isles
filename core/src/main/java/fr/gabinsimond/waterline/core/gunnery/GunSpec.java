package fr.gabinsimond.waterline.core.gunnery;

import java.util.List;
import java.util.Objects;

/**
 * Une pièce assemblée : un calibre et une longueur (spec §6.1, « affût + 1 à 3 tubes alignés »).
 *
 * @param calibre le calibre commun à tous les tubes
 * @param tubes   nombre de tubes, de 1 à {@link #MAX_TUBES}
 */
public record GunSpec(Calibre calibre, int tubes) {

    /** Spec §6.3 : v₀ de 150 à 250 m/s. */
    public static final double MIN_MUZZLE_VELOCITY = 150.0;
    public static final double MAX_MUZZLE_VELOCITY = 250.0;

    public static final int MAX_TUBES = 3;
    public static final int MAX_CHARGES = 3;

    /** Ce que gagne chaque gargousse ou chaque tube au-delà du premier, en m/s. */
    public static final double VELOCITY_STEP = 25.0;

    /** Spec §6.1 : surcharger un tube léger de 3 gargousses risque l'éclatement. */
    public static final double OVERCHARGE_BURST_CHANCE = 0.10;

    /** Demi-angle de dispersion selon le nombre de tubes, en degrés : tube long = plus précis. */
    private static final double[] DISPERSION_DEGREES = {1.5, 1.0, 0.5};

    public GunSpec {
        Objects.requireNonNull(calibre, "calibre");
        if (tubes < 1 || tubes > MAX_TUBES) {
            throw new IllegalArgumentException("une pièce porte de 1 à 3 tubes : " + tubes);
        }
    }

    /** Vitesse de départ en m/s : {@code 150 + 25·(charges − 1) + 25·(tubes − 1)}. */
    public double muzzleVelocity(int charges) {
        requireCharges(charges);
        return MIN_MUZZLE_VELOCITY + VELOCITY_STEP * (charges - 1) + VELOCITY_STEP * (tubes - 1);
    }

    /** Demi-angle du cône de dispersion, en radians. */
    public double dispersion() {
        return Math.toRadians(DISPERSION_DEGREES[tubes - 1]);
    }

    /** Probabilité que la pièce éclate au coup. */
    public double burstChance(int charges) {
        requireCharges(charges);
        return calibre == Calibre.LIGHT && charges == MAX_CHARGES ? OVERCHARGE_BURST_CHANCE : 0.0;
    }

    /**
     * Assemble une pièce à partir des tubes alignés devant l'affût, culasse d'abord.
     * Les refus sont rédigés pour être affichés tels quels.
     */
    public static Assembly assemble(List<Calibre> tubesFromBreech) {
        if (tubesFromBreech.isEmpty()) {
            return new Assembly.Refused("aucun tube devant l'affût");
        }
        if (tubesFromBreech.size() > MAX_TUBES) {
            return new Assembly.Refused("une pièce porte au plus 3 tubes");
        }
        Calibre first = tubesFromBreech.get(0);
        for (Calibre c : tubesFromBreech) {
            if (c != first) {
                return new Assembly.Refused("tous les tubes d'une pièce doivent être du même calibre");
            }
        }
        return new Assembly.Ready(new GunSpec(first, tubesFromBreech.size()));
    }

    private static void requireCharges(int charges) {
        if (charges < 1 || charges > MAX_CHARGES) {
            throw new IllegalArgumentException("de 1 à 3 gargousses : " + charges);
        }
    }
}
