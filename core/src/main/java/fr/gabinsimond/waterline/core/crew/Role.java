package fr.gabinsimond.waterline.core.crew;

/** Ce qu'un joueur est dans son équipage, du plus haut au plus bas. Rien à voir avec son rang de saison. */
public enum Role {
    CAPITAINE("capitaine"),
    QUARTIER_MAITRE("quartier-maître"),
    MATELOT("matelot");

    private final String title;

    Role(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }

    /** Vrai si ce rôle vaut au moins celui-là. */
    public boolean atLeast(Role other) {
        return compareTo(other) <= 0;
    }
}
