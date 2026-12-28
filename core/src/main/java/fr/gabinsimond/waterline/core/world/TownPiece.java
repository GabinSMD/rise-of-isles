package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Locale;

/**
 * Ce dont un port est fait. Les pièces sont des structures Minecraft, dessinées par
 * {@code scripts/batir_ports.py} ; ici, seulement la place qu'elles prennent au sol.
 */
public enum TownPiece {

    TAVERNE(13, 17),
    ENTREPOT(13, 13),
    FORGE(10, 9),
    MAISON_A(9, 9),
    MAISON_B(11, 9),
    MAISON_C(8, 10),
    ETAL_A(4, 6),
    ETAL_B(4, 6),
    PUITS(5, 5),
    GRUE(9, 3),
    PHARE(9, 9),
    /** À Port-Braise seulement. */
    CHANTIER(19, 11),
    /** À Fort-Galet seulement. */
    BATTERIE(11, 11),
    /** Le grand voilier amarré, un par port. */
    NAVIRE_BRAISE(50, 11),
    NAVIRE_GALET(37, 15);

    private final int depth;
    private final int width;

    TownPiece(int depth, int width) {
        this.depth = depth;
        this.width = width;
    }

    /** De la façade au mur du fond, l'axe x de la structure. */
    public int depth() {
        return depth;
    }

    /** Le long de la façade, l'axe z de la structure. */
    public int width() {
        return width;
    }

    /** Le nom de sa structure. Les quatre dernières n'existent que dans un des deux ports. */
    public String file(Harbour harbour) {
        String name = name().toLowerCase(Locale.ROOT);
        return "port/" + switch (this) {
            case CHANTIER -> "chantier_braise";
            case BATTERIE -> "batterie_galet";
            case NAVIRE_BRAISE, NAVIRE_GALET -> name;
            default -> name + "_" + harbour.id();
        };
    }
}
