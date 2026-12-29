package fr.gabinsimond.waterline.core.guide;

/** Le premier quart d'heure d'un joueur, du ponton à la première paie. */
public enum FirstStep {

    PARLER, CONTRAT, CANOT, CARTE, LIVRER;

    /** Compté à partir de un, comme on le montre. */
    public int number() {
        return ordinal() + 1;
    }
}
