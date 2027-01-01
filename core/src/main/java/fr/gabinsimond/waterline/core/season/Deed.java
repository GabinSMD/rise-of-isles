package fr.gabinsimond.waterline.core.season;

import fr.gabinsimond.waterline.core.port.ContractKind;

/**
 * Ce qui fait progresser. À peu près quatre points par minute de jeu, quel que soit le métier : on
 * choisit ce qu'on aime, pas ce qui paie.
 */
public enum Deed {

    COURRIER("Courrier livré", 25),
    CARGAISON("Cargaison livrée", 45),
    EPAVE("Épave repêchée", 30),
    /** Par vente ; voir {@link #sale(int)}. */
    COMMERCE("Marchandises vendues", 40),
    TRESOR("Trésor trouvé", 40),
    PIRATE("Pirate vaincu", 60),
    MONSTRE("Monstre marin vaincu", 90),
    PRISE("Marchand pillé", 35),
    RESCAPE("Naufragé secouru", 40),
    COURSE("Course gagnée", 50),
    /** Un navire de joueur. Une fois par jour : deux amis ne se coulent pas des radeaux en boucle. */
    NAVIRE("Navire coulé", 50),
    ILE("Île prise", 30),
    BATAILLE("Bataille gagnée", 120),
    DEFENSE("Île défendue", 120);

    private static final int PER_CRATE = 4;

    private final String title;
    private final int worth;

    Deed(String title, int worth) {
        this.title = title;
        this.worth = worth;
    }

    public String title() {
        return title;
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
