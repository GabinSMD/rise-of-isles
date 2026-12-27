package fr.gabinsimond.waterline.core.world;

/** Ce qui pousse et ce qui vit quelque part. Chacun est un biome de Minecraft : voir {@code mc.world}. */
public enum Clime {
    // les rivages
    RIVAGE, RIVAGE_ROCHEUX, RIVAGE_ENNEIGE,
    // les terres chaudes
    JUNGLE, JUNGLE_CLAIRE, BAMBOUS, SAVANE, PLATEAU_DE_SAVANE, SAVANE_VENTEUSE, MANGROVE,
    DESERT, MESA, MESA_ERODEE, MESA_BOISEE,
    // les terres tempérées
    FORET, PRAIRIE, TOURNESOLS, BOULEAUX, VIEUX_BOULEAUX, FLEURS, CERISIERS, FORET_SOMBRE, ALPAGE,
    MARECAGE, CHAMPIGNONS,
    // les terres froides
    TAIGA, VIEUX_EPICEAS, VIEUX_PINS, LANDES, COLLINES_VENTEUSES, COLLINES_DE_GRAVIER,
    // la neige et les sommets
    PLAINE_ENNEIGEE, TAIGA_ENNEIGEE, PICS_DE_GLACE, BOSQUET_ENNEIGE, NEIGE, PICS_GELES, PICS_ACERES, SOMMET,
    // les eaux
    CHENAL, CHENAL_GELE, LAGON, MER, LARGE, MER_TEMPEREE, LARGE_TEMPERE, MER_FROIDE, LARGE_FROID,
    BANQUISE, LARGE_GELE,
    // sous terre
    GROTTE_LUXURIANTE, GROTTE_A_CONCRETIONS, ABIMES;

    /** Vrai sous terre. */
    public boolean buried() {
        return compareTo(GROTTE_LUXURIANTE) >= 0;
    }

    /** Vrai sur l'eau. */
    public boolean wet() {
        return compareTo(CHENAL) >= 0 && !buried();
    }
}
