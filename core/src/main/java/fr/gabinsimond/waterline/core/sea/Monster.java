package fr.gabinsimond.waterline.core.sea;

/**
 * La mesure d'un monstre marin, selon ceux qu'il trouve à bord. Un joueur seul doit pouvoir en venir à bout, au sabre
 * s'il n'a pas de canon ; un équipage entier ne doit pas s'ennuyer.
 *
 * @param life     la vie du corps
 * @param arms     les tentacules à chaque assaut
 */
public record Monster(int life, int arms) {

    /** Trancher tous les tentacules d'un assaut coûte au corps cette part de sa vie. Quatre assauts, et c'est fini. */
    private static final double TOLL = 0.25;

    public static Monster facing(int hands, int life, int lifePerHand, int arms, int most) {
        int crew = Math.max(1, hands);
        return new Monster(life + lifePerHand * crew, Math.max(1, Math.min(most, arms + crew)));
    }

    /** Ce que perd le corps quand on lui tranche un tentacule. */
    public double toll() {
        return life * TOLL / arms;
    }

    /** Les tentacules qui restent à l'attaque pendant que la tête est dehors : aucun face à un joueur seul. */
    public int guards() {
        return Math.min(2, Math.max(0, (arms - 3) / 2));
    }
}
