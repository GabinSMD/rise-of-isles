package fr.gabinsimond.waterline.core.world;

/**
 * La place d'un port : un terrain plat, une crique et un chenal assez profonds pour un navire.
 *
 * @param x    la case du tableau
 * @param z    la case du tableau
 * @param seaX le côté de la mer, −1, 0 ou 1
 * @param seaZ le côté de la mer, −1, 0 ou 1 ; l'un des deux seulement n'est pas nul
 */
public record PortSite(int x, int z, int seaX, int seaZ) {

    /** Hauteur des pieds devant le tableau : le quai est un bloc au-dessus de l'eau. */
    public static final int Y = Archipelago.SEA_LEVEL + 1;

    /** Du tableau au mât, vers l'intérieur : hors de l'abri du port, à portée de marche. */
    static final int FLAG = 34;

    /** Le pied du mât où hisser son pavillon, à hauteur {@link #Y}, au milieu d'un plat dégagé. */
    public int flagX() {
        return x - seaX * FLAG;
    }

    public int flagZ() {
        return z - seaZ * FLAG;
    }

    /** Distance vers le large depuis le tableau, négative côté terre. */
    double outward(double px, double pz) {
        return (px - x) * seaX + (pz - z) * seaZ;
    }

    /** Écart à l'axe du chenal. */
    double aside(double px, double pz) {
        return Math.abs((px - x) * seaZ - (pz - z) * seaX);
    }
}
