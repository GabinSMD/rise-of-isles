package fr.gabinsimond.waterline.core.repute;

import java.time.Duration;

/** Ce qui fait un nom, en bien ou en mal. */
public enum Act {

    MARINE("Navire royal vaincu", -18),
    MARCHAND("Marchand pillé", -12),
    INNOCENT("Marin honnête attaqué", -10),
    RECEL("Marchandises recelées", -3, Duration.ofMinutes(20)),
    LARCIN("Poches d'un honnête marin", -2, Duration.ofMinutes(20)),
    PIRATE("Pirate vaincu", 10),
    HORS_LA_LOI("Hors-la-loi vaincu", 10),
    MONSTRE("Monstre marin vaincu", 6),
    CONTRAT("Contrat honoré", 3, Duration.ZERO),
    COMMERCE("Commerce honnête", 2, Duration.ofMinutes(10)),
    GRACE("Grâce achetée", 0),
    /** Un opérateur corrige. */
    ORDRE("Décision de l'équipe", 0);

    private final String title;
    private final int weight;
    private final boolean petty;
    private final long pause;

    Act(String title, int weight) {
        this(title, weight, false, 0);
    }

    /** Un petit geste. @param pause avant que le même compte de nouveau */
    Act(String title, int weight, Duration pause) {
        this(title, weight, true, pause.toMillis());
    }

    Act(String title, int weight, boolean petty, long pause) {
        this.title = title;
        this.weight = weight;
        this.petty = petty;
        this.pause = pause;
    }

    public String title() {
        return title;
    }

    public int weight() {
        return weight;
    }

    /** Vrai pour ce qui ne mène ni au héros ni à la terreur : il faut des faits d'armes. */
    boolean petty() {
        return petty;
    }

    long pause() {
        return pause;
    }
}
