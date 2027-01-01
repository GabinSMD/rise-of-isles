package fr.gabinsimond.waterline.core.season;

import fr.gabinsimond.waterline.core.port.ContractKind;

/**
 * Ce qui fait progresser. À peu près quatre points par minute de jeu, quel que soit le métier : on
 * choisit ce qu'on aime, pas ce qui paie.
 */
public enum Deed {

    COURRIER("Courrier livré", "Courriers livrés", 25),
    CARGAISON("Cargaison livrée", "Cargaisons livrées", 45),
    EPAVE("Épave repêchée", "Épaves repêchées", 30),
    /** Par vente ; voir {@link #sale(int)}. */
    COMMERCE("Marchandises vendues", "Ventes de marchandises", 40),
    TRESOR("Trésor trouvé", "Trésors trouvés", 40),
    PIRATE("Pirate vaincu", "Pirates vaincus", 60),
    MONSTRE("Monstre marin vaincu", "Monstres marins vaincus", 90),
    PRISE("Marchand pillé", "Marchands pillés", 35),
    RESCAPE("Naufragé secouru", "Naufragés secourus", 40),
    COURSE("Course gagnée", "Courses gagnées", 50),
    /** Un navire de joueur. Une fois par jour : deux amis ne se coulent pas des radeaux en boucle. */
    NAVIRE("Navire coulé", "Navires coulés", 50),
    ILE("Île prise", "Îles prises", 30),
    BATAILLE("Bataille gagnée", "Batailles gagnées", 120),
    DEFENSE("Île défendue", "Îles défendues", 120);

    private static final int PER_CRATE = 4;

    private final String title;
    private final String many;
    private final int worth;

    Deed(String title, String many, int worth) {
        this.title = title;
        this.many = many;
        this.worth = worth;
    }

    public String title() {
        return title;
    }

    /** Le même, accordé : « Navire coulé », « Navires coulés ». */
    public String title(int count) {
        return count > 1 ? many : title;
    }

    public int worth() {
        return worth;
    }

    /** Vrai pour ce qui ne compte qu'une fois par jour. */
    boolean daily() {
        return this == NAVIRE;
    }

    /** Ce que vaut une vente : au poids, jusqu'à une cale de dix caisses. */
    public static int sale(int crates) {
        return Math.min(COMMERCE.worth, PER_CRATE * crates);
    }

    public static Deed of(ContractKind kind) {
        return switch (kind) {
            case COURRIER -> COURRIER;
            case CARGAISON -> CARGAISON;
            case EPAVE -> EPAVE;
        };
    }
}
