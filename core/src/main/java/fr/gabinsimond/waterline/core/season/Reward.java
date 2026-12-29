package fr.gabinsimond.waterline.core.season;

import java.util.Optional;

/**
 * Ce qu'un rang donne. De la décoration, jamais un avantage : un ancien ne doit pas partir devant.
 *
 * <p>Chaque pièce porte le numéro de sa saison. Le même rang, la saison d'après, en donne une autre.
 */
public enum Reward {

    PAVILLON("pavillon", "Pavillon de saison", Kind.FLAG, Rank.MATELOT),
    PERROQUET("perroquet", "Perroquet", Kind.FAMILIAR, Rank.GABIER),
    PAVILLON_GALONNE("pavillon-galonne", "Pavillon galonné", Kind.FLAG, Rank.BOSCO),
    PERROQUET_BANDEAU("perroquet-bandeau", "Perroquet à bandana", Kind.FAMILIAR, Rank.LIEUTENANT),
    PAVILLON_SABRES("pavillon-sabres", "Pavillon aux sabres", Kind.FLAG, Rank.CAPITAINE),
    PAVILLON_LEGENDE("pavillon-legende", "Pavillon de légende", Kind.FLAG, Rank.LEGENDE),
    PERROQUET_OR("perroquet-or", "Perroquet d'or", Kind.FAMILIAR, Rank.LEGENDE),
    /** À l'équipage du roi, quel que soit le rang de chacun. */
    PAVILLON_ROI("pavillon-roi", "Pavillon du roi", Kind.FLAG, null);

    public enum Kind { FLAG, FAMILIAR }

    private final String id;
    private final String title;
    private final Kind kind;
    private final Rank rank;

    Reward(String id, String title, Kind kind, Rank rank) {
        this.id = id;
        this.title = title;
        this.kind = kind;
        this.rank = rank;
    }

    /** Le nom tapé dans une commande et écrit dans la sauvegarde. */
    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public Kind kind() {
        return kind;
    }

    /** Le rang qui la donne, ou vide pour celle du roi. */
    public Optional<Rank> rank() {
        return Optional.ofNullable(rank);
    }

    /** @param king vrai si l'on a fini cette saison dans l'équipage du roi */
    public boolean earned(Rank reached, boolean king) {
        return rank == null ? king : reached.compareTo(rank) >= 0;
    }

    public static Optional<Reward> byId(String id) {
        for (Reward one : values()) {
            if (one.id.equals(id)) {
                return Optional.of(one);
            }
        }
        return Optional.empty();
    }
}
