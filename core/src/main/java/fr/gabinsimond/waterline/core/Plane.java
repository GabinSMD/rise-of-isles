package fr.gabinsimond.waterline.core;

/**
 * La surface de la mer, exprimée en coordonnées navire.
 *
 * <p>C'est ce qui permet à {@code naval-core} d'ignorer totalement la notion d'orientation :
 * le navire gîte, mais la mer reste un plan. La couche Minecraft transforme la surface du
 * monde dans le repère du navire et passe le résultat ici.
 *
 * @param nx normale unitaire, dirigée vers le haut (hors de l'eau)
 * @param d  terme constant : {@code n·p + d} est la hauteur signée au-dessus de la mer
 */
public record Plane(double nx, double ny, double nz, double d) {

    public Plane {
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (Math.abs(length - 1.0) > 1e-6) {
            throw new IllegalArgumentException("la normale du plan d'eau doit être unitaire");
        }
    }

    /** Positif au-dessus de la mer, négatif dessous. */
    public double signedDistance(double x, double y, double z) {
        return nx * x + ny * y + nz * z + d;
    }

    /** Profondeur sous la mer, nulle si le point est émergé. */
    public double depthBelow(double x, double y, double z) {
        return Math.max(0.0, -signedDistance(x, y, z));
    }

    /** Mer horizontale à l'altitude {@code waterY} : le cas d'un navire parfaitement droit. */
    public static Plane horizontal(double waterY) {
        return new Plane(0, 1, 0, -waterY);
    }
}
