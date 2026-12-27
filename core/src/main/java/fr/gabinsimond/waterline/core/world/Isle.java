package fr.gabinsimond.waterline.core.world;

/**
 * Une île placée dans l'archipel.
 *
 * @param x      son centre
 * @param z      son centre
 * @param radius son rayon moyen, en blocs
 * @param port   où fonder son port
 */
public record Isle(IsleName name, int x, int z, int radius, PortSite port) {

    /** Aucune terre de l'île ne dépasse ce rayon. */
    public int reach() {
        return reach(radius);
    }

    static int reach(int radius) {
        return radius * 3 / 2;
    }

    /** Le rayon de ses eaux. Celles de deux îles ne se touchent jamais. */
    public int waters() {
        return reach() + Archipelago.STRAIT / 2;
    }

    public boolean holds(double px, double pz) {
        return Math.hypot(px - x, pz - z) <= waters();
    }
}
