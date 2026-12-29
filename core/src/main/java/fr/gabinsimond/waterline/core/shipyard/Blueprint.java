package fr.gabinsimond.waterline.core.shipyard;

import java.util.Arrays;
import java.util.Optional;

/**
 * Les plans que vend le chantier naval, du premier navire d'un marin seul au vaisseau d'un équipage entier.
 *
 * <p>Le plan s'achète une fois et ne se perd pas. Chaque construction se paie, canons compris : le chantier ne doit pas
 * vendre des pièces moins cher que le comptoir.
 */
public enum Blueprint {
    PINASSE("La pinasse", "Petite et vive. De quoi partir seul dès ce soir.",
        30, 20, 4, 0, 1, 3, 2.5),
    COTRE("Le cotre", "Une grande voile, trois pièces par bord. Fait pour la chasse.",
        150, 300, 7, 6, 3, 6, 14),
    BRICK("Le brick", "Deux mâts et une cale profonde. Le gagne-pain des marchands.",
        250, 150, 8, 0, 2, 5, 17),
    TROIS_MATS("Le trois-mâts", "Dix pièces par bord. Il lui faut un équipage.",
        800, 1000, 7, 20, 6, 12, 35);

    private final String title;
    private final String pitch;
    private final int price;
    private final int labour;
    private final int waterline;
    private final int guns;
    private final int fewest;
    private final int most;
    private final double rudder;

    Blueprint(String title, String pitch, int price, int labour, int waterline, int guns, int fewest, int most,
              double rudder) {
        this.title = title;
        this.pitch = pitch;
        this.price = price;
        this.labour = labour;
        this.waterline = waterline;
        this.guns = guns;
        this.fewest = fewest;
        this.most = most;
        this.rudder = rudder;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public String title() {
        return title;
    }

    public String pitch() {
        return pitch;
    }

    /** Ce que coûte le plan, une fois pour toutes, en doublons. */
    public int price() {
        return price;
    }

    /** Ce que coûte chaque navire construit d'après lui : le bois, les bras et les canons. */
    public int labour() {
        return labour;
    }

    /** Où l'eau lui arrive, en blocs depuis la quille. */
    public int waterline() {
        return waterline;
    }

    public int guns() {
        return guns;
    }

    /** Combien de marins il faut pour le mener, et combien y trouvent de quoi faire. */
    public String hands() {
        return fewest + " à " + most + " marins";
    }

    /** La taille de son gouvernail : plus un navire est lourd, plus il lui en faut. 1 pour le navire d'essai. */
    public double rudder() {
        return rudder;
    }

    /** Sa structure, dans les données du mod. */
    public String structure() {
        return "chantier/" + id();
    }

    public static Optional<Blueprint> byId(String id) {
        return Arrays.stream(values()).filter(one -> one.id().equals(id)).findFirst();
    }
}
