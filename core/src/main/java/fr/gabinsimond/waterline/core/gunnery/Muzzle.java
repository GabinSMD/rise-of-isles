package fr.gabinsimond.waterline.core.gunnery;

import java.util.random.RandomGenerator;

/** Ce qui sort de la bouche : la vitesse de départ et sa dispersion. */
public final class Muzzle {

    /** Au-delà, la direction est presque verticale et {@code UP} ne sert plus d'auxiliaire. */
    private static final double NEARLY_VERTICAL = 0.9;

    private Muzzle() {
    }

    /**
     * Vitesse de départ du boulet (spec §6.3) : vecteur de bouche, plus la vitesse du navire au
     * point de bouche, {@code v + ω × r}. Le terme {@code ω × r} est ce qui rend le roulis
     * dangereux : une pièce de flanc monte ou descend de quelques mètres par seconde au coup.
     *
     * @param direction               direction de tir, pas forcément unitaire
     * @param muzzleSpeed             v₀ de la pièce, en m/s
     * @param shipVelocity            vitesse du centre de masse du navire
     * @param shipOmega               vitesse angulaire du navire, en rad/s
     * @param muzzleFromCentreOfMass  position de la bouche relative au centre de masse
     */
    public static Vec3 launchVelocity(Vec3 direction, double muzzleSpeed, Vec3 shipVelocity,
                                      Vec3 shipOmega, Vec3 muzzleFromCentreOfMass) {
        return direction.normalized().scale(muzzleSpeed)
            .plus(shipVelocity)
            .plus(shipOmega.cross(muzzleFromCentreOfMass));
    }

    /**
     * Une direction tirée uniformément sur la calotte de demi-angle {@code halfAngle} autour de
     * {@code direction}. Unitaire. Un cône nul rend la direction elle-même.
     */
    public static Vec3 scatter(Vec3 direction, double halfAngle, RandomGenerator rng) {
        Vec3 d = direction.normalized();
        if (halfAngle <= 0.0) {
            return d;
        }
        Vec3 aux = Math.abs(d.dot(Vec3.UP)) > NEARLY_VERTICAL ? new Vec3(1, 0, 0) : Vec3.UP;
        Vec3 a = d.cross(aux).normalized();
        Vec3 b = d.cross(a);
        double cosTheta = 1.0 - rng.nextDouble() * (1.0 - Math.cos(halfAngle));
        double sinTheta = Math.sqrt(Math.max(0.0, 1.0 - cosTheta * cosTheta));
        double phi = 2.0 * Math.PI * rng.nextDouble();
        Vec3 side = a.scale(Math.cos(phi)).plus(b.scale(Math.sin(phi)));
        return d.scale(cosTheta).plus(side.scale(sinTheta)).normalized();
    }
}
