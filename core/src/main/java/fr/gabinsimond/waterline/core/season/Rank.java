package fr.gabinsimond.waterline.core.season;

/**
 * Le rang d'une saison, de Mousse à Légende.
 *
 * <p>Compté pour un marin qui joue quatre heures par semaine : il finit Légende en huit semaines, et
 * tient son premier pavillon dès le premier soir.
 */
public enum Rank {

    MOUSSE("Mousse", 0),
    MATELOT("Matelot", 100),
    GABIER("Gabier", 300),
    BOSCO("Bosco", 650),
    LIEUTENANT("Lieutenant", 1200),
    CAPITAINE("Capitaine", 2000),
    LEGENDE("Légende", 3200);

    private final String title;
    private final int needs;

    Rank(String title, int needs) {
        this.title = title;
        this.needs = needs;
    }

    public String title() {
        return title;
    }

    /** L'expérience de la saison à partir de laquelle on porte ce rang. */
    public int needs() {
        return needs;
    }

    public static Rank of(int experience) {
        Rank rank = MOUSSE;
        for (Rank one : values()) {
            if (experience >= one.needs) {
                rank = one;
            }
        }
        return rank;
    }

    /** Le rang suivant. Le dernier se suit lui-même. */
    public Rank next() {
        return values()[Math.min(ordinal() + 1, values().length - 1)];
    }
}
