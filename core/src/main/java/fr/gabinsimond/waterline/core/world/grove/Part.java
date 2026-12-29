package fr.gabinsimond.waterline.core.world.grove;

/** Ce qu'est une case d'un arbre ou d'un rocher. L'essence dit de quel bloc elle est faite. */
public enum Part {
    TRONC_X, TRONC_Y, TRONC_Z,
    /** Du bois tout en écorce : une souche, un contrefort. Descend jusqu'au sol s'il est au pied. */
    ECORCE,
    FEUILLES,
    /** Une noix de coco, contre le haut du tronc. */
    FRUIT,
    /** Un tapis de mousse, sur un tronc couché. */
    MOUSSE,
    ROCHE;

    public boolean trunk() {
        return compareTo(ECORCE) <= 0;
    }
}
