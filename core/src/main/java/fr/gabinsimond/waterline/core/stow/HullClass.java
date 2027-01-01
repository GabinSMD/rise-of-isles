package fr.gabinsimond.waterline.core.stow;

/**
 * Ce qu'un navire peut porter de coffres, selon sa taille.
 *
 * <p>La taille est un compte de blocs, et non une masse : un navire chargé ou noyé ne doit pas gagner de place.
 */
public enum HullClass {
    EMBARCATION("une embarcation", 0, 1, 2),
    PETIT("un petit navire", 300, 2, 3),
    MOYEN("un navire moyen", 1000, 3, 5),
    GRAND("un grand navire", 2000, 5, 8),
    VAISSEAU("un vaisseau", 4000, 8, 8);

    private final String title;
    private final int blocks;
    private final int shared;
    private final int lockers;

    HullClass(String title, int blocks, int shared, int lockers) {
        this.title = title;
        this.blocks = blocks;
        this.shared = shared;
        this.lockers = lockers;
    }

    /** Avec son article, pour finir une phrase. */
    public String title() {
        return title;
    }

    /** À partir de combien de blocs on est de cette taille. */
    public int blocks() {
        return blocks;
    }

    /** Coffres d'équipage, sauf réglage contraire. */
    public int shared() {
        return shared;
    }

    /** Coffres de marin, sauf réglage contraire. Chacun n'en a qu'un par navire. */
    public int lockers() {
        return lockers;
    }

    public static HullClass of(int blocks) {
        HullClass found = EMBARCATION;
        for (HullClass one : values()) {
            if (blocks >= one.blocks) {
                found = one;
            }
        }
        return found;
    }
}
