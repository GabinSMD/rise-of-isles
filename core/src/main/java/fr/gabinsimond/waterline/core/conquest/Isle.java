package fr.gabinsimond.waterline.core.conquest;

import java.util.regex.Pattern;

/**
 * Une île à prendre.
 *
 * @param id     stable d'un redémarrage à l'autre : minuscules, chiffres et tirets
 * @param x      son centre, en coordonnées du monde ; le mât peut être ailleurs sur l'île
 * @param waters rayon de ses eaux autour du centre, en blocs
 */
public record Isle(String id, String name, int x, int z, int waters) {

    private static final Pattern ID = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    public Isle {
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException("identifiant d'île invalide : " + id);
        }
        if (waters < 1) {
            throw new IllegalArgumentException("une île a des eaux autour d'elle");
        }
    }

    public boolean watersHold(double px, double pz) {
        double dx = px - x;
        double dz = pz - z;
        return dx * dx + dz * dz <= (double) waters * waters;
    }
}
