package fr.gabinsimond.waterline.core;

/**
 * Ce que le gréement et la barre font au navire.
 *
 * <p>Deux formules, et aucune règle spéciale. La poussée est proportionnelle à la surface
 * déployée ; l'accélération s'en déduit par {@code a = F/m}, et c'est de là — et de nulle part
 * ailleurs — que vient le fait qu'un gros navire demande plus de toile. Écrire en plus une règle
 * liant taille et voilure produirait deux modèles en désaccord, et c'est toujours le mauvais qui
 * l'emporte.
 *
 * <p>Le couple de barre croît avec le carré de la vitesse, parce qu'un gouvernail ne mord que si
 * l'eau défile le long de sa pelle. On le calcule en {@code v·|v|} et non en {@code v²} pour que
 * la marche arrière fasse tourner dans l'autre sens, comme un vrai bateau.
 */
public final class Propulsion {

    private Propulsion() {}

    /**
     * Newtons par mètre carré de toile déployée.
     *
     * <p>Calibré sur une mesure et non au jugé. Valkyrien Skies donne <strong>89 500 kg à une
     * coque d'essai de 171 blocs</strong>, soit environ 520 kg le bloc : un navire de taille
     * modeste pèse donc des centaines de tonnes. À 900 N/m², trois pans de toile produisaient
     * 0,030 m/s² — trente secondes pour atteindre un mètre par seconde, c'est-à-dire, vu du
     * joueur, rien du tout.
     *
     * <p>Relevé de 5 000 à 80 000 après mesure sur un vrai serveur. Valkyrien Skies freine tout
     * corps à flot, même frottement coupé, et rien dans son API ne l'arrête : le navire d'essai
     * plafonnait à 0,4 m/s à 5 000 N/m², et à 1,8 m/s à 40 000. Le but est d'approcher 3 m/s. Ce
     * frein croît avec l'enfoncement : un navire qui prend l'eau ralentit.
     *
     * <p>Reste provisoire : seul l'essai en jeu dira si une goélette correctement gréée a
     * l'allure d'une goélette. Le nombre est ici, seul, pour que le régler ne demande qu'une
     * ligne.
     */
    public static final double DEFAULT_THRUST_PER_M2 = 80_000.0;

    /**
     * Facteur du couple de barre, en N·m par radian et par (m/s)².
     *
     * <p>Réglé contre l'amortissement de {@link Hydrodynamics}, qui est ce que la barre doit
     * vaincre : le navire d'essai gréé, barre à la butée et à 3 m/s, vire alors dans un rayon
     * d'environ deux longueurs de coque. À 1 500, la valeur d'origine, ce rayon dépassait quatre
     * kilomètres : la barre ne faisait rien. Provisoire elle aussi, jusqu'à l'essai en jeu.
     */
    public static final double DEFAULT_RUDDER_COEFFICIENT = 300_000.0;

    /** Butée de barre : 45°. Au-delà, un gouvernail décroche au lieu de tourner. */
    public static final double MAX_RUDDER_ANGLE = Math.PI / 4;

    public static double thrust(double deployedArea, double thrustPerSquareMetre) {
        return deployedArea * thrustPerSquareMetre;
    }

    /**
     * Couple de lacet, positif vers tribord.
     *
     * <p>Un navire sans erre n'obéit pas à la barre : c'est une conséquence de la formule, pas un
     * cas particulier, et c'est ce qui donne son prix à l'élan.
     */
    public static double rudderTorque(double rudderAngleRadians, double forwardSpeed,
                                      double coefficient) {
        double angle = Math.max(-MAX_RUDDER_ANGLE, Math.min(MAX_RUDDER_ANGLE, rudderAngleRadians));
        return coefficient * angle * forwardSpeed * Math.abs(forwardSpeed);
    }
}
