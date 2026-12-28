package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Locale;

/**
 * Ce dont un port est fait. Les pièces sont des structures Minecraft, dessinées par
 * {@code scripts/batir_ports.py} ; ici, seulement la place qu'elles prennent au sol.
 */
public enum TownPiece {

    TAVERNE(23, 25),
    ENTREPOT(23, 19),
    FORGE(15, 13),
    MAISON_A(15, 13),
    MAISON_B(17, 15),
    MAISON_C(13, 13),
    MAISON_D(15, 13),
    MAISON_E(13, 13),
    MAISON_F(17, 13),
    ETAL_A(6, 8),
    ETAL_B(6, 8),
    PUITS(9, 9),
    GIBET(9, 11),
    GRUE(9, 7),
    PHARE(15, 15),
    /** À Port-Braise seulement : une coque en chantier, et des épaves empilées sur un rocher. */
    CHANTIER(31, 17),
    NID(47, 47),
    /** À Fort-Galet seulement. */
    EGLISE(29, 17),
    FORT(57, 57),
    /** Le grand voilier amarré, un par port. */
    NAVIRE_BRAISE(47, 19),
    NAVIRE_GALET(54, 19);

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

    /** Vrai pour ce qui se bâtit à moitié dans la mer, sur ses propres fondations. */
    public boolean seaborne() {
        return this == NID || this == FORT;
    }

    /** Vrai pour ce qui se pose sur la terre ferme ou sur un rocher, et non sur le quai ou sur l'eau. */
    public boolean ashore() {
        return this != GRUE && this != NAVIRE_BRAISE && this != NAVIRE_GALET;
    }

    /** Le nom de sa structure. Certaines n'existent que dans un des deux ports. */
    public String file(Harbour harbour) {
        String name = name().toLowerCase(Locale.ROOT);
        return "port/" + switch (this) {
            case CHANTIER, NID -> name + "_braise";
            case EGLISE, FORT -> name + "_galet";
            case NAVIRE_BRAISE, NAVIRE_GALET -> name;
            default -> name + "_" + harbour.id();
        };
    }
}
