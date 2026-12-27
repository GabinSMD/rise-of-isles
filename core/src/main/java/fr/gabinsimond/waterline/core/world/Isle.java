package fr.gabinsimond.waterline.core.world;

/**
 * Une île placée dans l'archipel.
 *
 * @param name   laquelle des douze îles à conquérir, ou {@code null} pour une île sauvage
 * @param title  son nom affiché
 * @param kind   son relief
 * @param flora  sa végétation
 * @param salt   ce qui la distingue des autres dans les tirages
 * @param x      son centre
 * @param z      son centre
 * @param radius son rayon moyen, en blocs
 * @param port   où fonder son port ; sur une île sauvage, une crique où jeter l'ancre
 */
public record Isle(IsleName name, String title, IsleKind kind, Flora flora, int salt,
                   int x, int z, int radius, PortSite port) {

    static Isle named(IsleName name, int x, int z, int radius) {
        return new Isle(name, name.title(), name.kind(), name.flora(), name.ordinal(), x, z, radius, null);
    }

    Isle with(PortSite port) {
        return new Isle(name, title, kind, flora, salt, x, z, radius, port);
    }

    /** Vrai pour une île du large : ni mât, ni port, ni points pour la couronne. */
    public boolean wild() {
        return name == null;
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
