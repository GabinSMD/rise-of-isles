package fr.gabinsimond.waterline.core.gunnery;

/**
 * Ce qu'on met dans le tube, et ce que chacune fait aux blocs (spec §6.5).
 *
 * <p>Le multiplicateur de coût est le levier unique qui traduit le tableau de la spec : il
 * multiplie l'énergie nécessaire pour casser un bloc. Un coût infini signifie « ne casse jamais
 * ce genre de bloc ».
 */
public enum Munition {
    /** Boulet plein : la référence. */
    SOLID(1.0, 1.0, 1, false, false, 1),
    /** Boulet ramé : peu de pénétration, ravage gréement et voiles. */
    CHAIN(6.0, 0.1, 2, true, false, 1),
    /** Mitraille : tue l'équipage, n'entame pas la coque. */
    GRAPE(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 1, false, false, 9),
    /** Boulet rouge : perce moins, met le feu où il s'arrête. */
    HEATED(1.6, 1.0, 1, false, true, 1);

    private final double solidCostFactor;
    private final double riggingCostFactor;
    private final int sailNotches;
    private final boolean sweepsSideways;
    private final boolean ignites;
    private final int pellets;

    Munition(double solidCostFactor, double riggingCostFactor, int sailNotches,
             boolean sweepsSideways, boolean ignites, int pellets) {
        this.solidCostFactor = solidCostFactor;
        this.riggingCostFactor = riggingCostFactor;
        this.sailNotches = sailNotches;
        this.sweepsSideways = sweepsSideways;
        this.ignites = ignites;
        this.pellets = pellets;
    }

    /** Multiplicateur du coût de casse d'un bloc de coque. */
    public double solidCostFactor() {
        return solidCostFactor;
    }

    /** Multiplicateur du coût de casse d'un mât ou d'une vergue. */
    public double riggingCostFactor() {
        return riggingCostFactor;
    }

    /** Crans d'intégrité retirés à une toile traversée. */
    public int sailNotches() {
        return sailNotches;
    }

    /** Déchire aussi les toiles de part et d'autre de sa trajectoire. */
    public boolean sweepsSideways() {
        return sweepsSideways;
    }

    /** Met le feu au bloc où il s'arrête. */
    public boolean ignites() {
        return ignites;
    }

    /** Nombre de projectiles par coup. */
    public int pellets() {
        return pellets;
    }
}
