package fr.gabinsimond.waterline.core.gunnery;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * La mitraille : « tue l'équipage, n'entame pas la coque » (spec §6.5).
 *
 * <p>La seconde moitié de la phrase est {@link Munition#GRAPE}, dont le coût de casse est infini.
 * La première est ici : un cône de balles, et des dégâts qui suivent l'énergie, pour qu'une balle
 * tirée de loin blesse et qu'une balle tirée de près tue. Un boulet plein qui traverse un joueur
 * lui inflige {@link #MAX_DAMAGE} : la formule le donne, il n'y a pas de cas à part.
 */
public final class Grapeshot {

    /** Demi-angle du cône de mitraille. */
    public static final double HALF_ANGLE = Math.toRadians(6);

    /** Joules par point de dégâts Minecraft (1 point = un demi-cœur). */
    public static final double JOULES_PER_DAMAGE = 1500.0;

    /** Plafond des dégâts d'un seul projectile. */
    public static final double MAX_DAMAGE = 40.0;

    private Grapeshot() {
    }

    /** Vitesses de départ des {@code count} balles, de même norme que {@code velocity}. */
    public static List<Vec3> pellets(Vec3 velocity, int count, RandomGenerator rng) {
        Vec3 direction = velocity.normalized();
        double speed = velocity.length();
        List<Vec3> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(Muzzle.scatter(direction, HALF_ANGLE, rng).scale(speed));
        }
        return List.copyOf(out);
    }

    /** Masse d'une balle : le boulet du calibre, partagé entre les balles. */
    public static double pelletMass(Calibre calibre) {
        return calibre.shotMass() / Munition.GRAPE.pellets();
    }

    /** Dégâts infligés par un projectile d'énergie cinétique donnée, en joules. */
    public static double damage(double kineticEnergy) {
        return Math.min(MAX_DAMAGE, Math.max(0.0, kineticEnergy) / JOULES_PER_DAMAGE);
    }
}
