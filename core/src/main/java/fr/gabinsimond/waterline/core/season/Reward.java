package fr.gabinsimond.waterline.core.season;

import java.util.Optional;

/**
 * Ce qu'un rang donne. De la décoration, jamais un avantage : un ancien ne doit pas partir devant.
 *
 * <p>Chaque pièce porte le numéro de sa saison. Le même rang, la saison d'après, en donne une autre.
 */
public enum Reward {

    PAVILLON("pavillon", "Grand pavillon", Kind.FLAG, Rank.MATELOT),
    ANNEAU_D_OR("anneau-d-or", "Anneau d'or", Kind.ITEM, Rank.MATELOT),
    SINGE("singe", "Singe de gabier", Kind.FAMILIAR, Rank.GABIER),
    /** Le vrai, qui va chercher et chaparde : il s'attrape aussi dans la jungle, le rang ne donne donc pas d'avantage. */
    SINGE_EN_CAGE("singe-en-cage", "Singe en cage", Kind.ITEM, Rank.GABIER),
    PAVILLON_GALONNE("pavillon-galonne", "Pavillon galonné", Kind.FLAG, Rank.BOSCO),
    LIVREE_SANG("livree-sang", "Livrée sang et or", Kind.LIVERY, Rank.BOSCO),
    LANTERNE("lanterne", "Lanterne de ceinture", Kind.ITEM, Rank.BOSCO),
    FLIBUSTIER("flibustier", "Tenue de flibustier", Kind.OUTFIT, Rank.LIEUTENANT),
    PISTOLETS("pistolets", "Paire de pistolets", Kind.ITEM, Rank.LIEUTENANT),
    MANTEAU("manteau", "Manteau de capitaine", Kind.COAT, Rank.CAPITAINE),
    LIVREE_NUIT("livree-nuit", "Livrée nuit d'encre", Kind.LIVERY, Rank.CAPITAINE),
    TRICORNE("tricorne", "Vieux tricorne", Kind.ITEM, Rank.CAPITAINE),
    PAVILLON_LEGENDE("pavillon-legende", "Pavillon de légende", Kind.FLAG, Rank.LEGENDE),
    PERROQUET_OR("perroquet-or", "Perroquet d'or", Kind.FAMILIAR, Rank.LEGENDE),
    LIVREE_FANTOME("livree-fantome", "Livrée fantôme", Kind.LIVERY, Rank.LEGENDE),
    EPAULETTE("epaulette", "Épaulette d'officier", Kind.ITEM, Rank.LEGENDE),
    /** À l'équipage du roi, quel que soit le rang de chacun. */
    PAVILLON_ROI("pavillon-roi", "Pavillon du roi", Kind.FLAG, null),
    /** Aucun rang ne le donne : il se gagne au bout d'une histoire, et ne porte pas de saison. */
    PAVILLON_SANS_NOM("pavillon-sans-nom", "Pavillon sans nom", Kind.FLAG, null);

    /**
     * Un pavillon se hisse, une livrée habille un navire. Un objet se remet une seule fois par saison : il s'échange,
     * se vend et se perd. Le reste se porte, une pièce de chaque sorte à la fois, et ne se perd jamais.
     */
    public enum Kind { FLAG, FAMILIAR, OUTFIT, COAT, LIVERY, ITEM;

        /** Vrai pour ce que le joueur a sur lui. */
        public boolean worn() {
            return this != FLAG && this != LIVERY && this != ITEM;
        }
    }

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

    /** Le rang qui la donne, ou vide pour celle du roi et celle de l'histoire. */
    public Optional<Rank> rank() {
        return Optional.ofNullable(rank);
    }

    /** @param king vrai si l'on a fini cette saison dans l'équipage du roi */
    public boolean earned(Rank reached, boolean king) {
        return rank == null ? king && this == PAVILLON_ROI : reached.compareTo(rank) >= 0;
    }

    /** Vrai pour ce que donne une saison ; faux pour ce qui se gagne autrement. */
    public boolean seasonal() {
        return this != PAVILLON_SANS_NOM;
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
