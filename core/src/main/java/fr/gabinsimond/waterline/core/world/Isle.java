package fr.gabinsimond.waterline.core.world;

/**
 * Une île de l'archipel. Toutes sont à prendre.
 *
 * @param id     tiré de sa case, le même pour toujours : minuscules, chiffres et tirets
 * @param title  son nom affiché ; aucune autre ne le porte
 * @param kind   son relief
 * @param flora  sa végétation
 * @param salt   ce qui la distingue des autres dans les tirages
 * @param x      son centre
 * @param z      son centre
 * @param radius son rayon moyen, en blocs
 * @param port   où accoster, où fonder un port, et où se dresse son mât
 */
public record Isle(String id, String title, IsleKind kind, Flora flora, int salt,
                   int x, int z, int radius, PortSite port) {

    Isle with(PortSite port) {
        return new Isle(id, title, kind, flora, salt, x, z, radius, port);
    }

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
