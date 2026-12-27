package fr.gabinsimond.waterline.core.gunnery;

/**
 * Le calibre d'une pièce, que donne le type de ses tubes (spec §6.1).
 *
 * <p>Il ne change pas la vitesse de départ : la spec la lie à la charge et à la longueur seules.
 * Il pèse par la masse du boulet, donc par l'énergie, et par le temps de rechargement.
 */
public enum Calibre {
    /** 6 livres. */
    LIGHT(2.7, 8 * 20),
    /** 12 livres. */
    MEDIUM(5.4, 11 * 20),
    /** 24 livres. */
    HEAVY(10.9, 15 * 20);

    private final double shotMass;
    private final int reloadTicks;

    Calibre(double shotMass, int reloadTicks) {
        this.shotMass = shotMass;
        this.reloadTicks = reloadTicks;
    }

    /** Masse du boulet, en kg. */
    public double shotMass() {
        return shotMass;
    }

    /** Rechargement après un coup, en ticks (spec §6.1 : 8 à 15 s). */
    public int reloadTicks() {
        return reloadTicks;
    }
}
