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
 * <p>La vitesse de pointe et la giration viennent de {@link HullSpeed}.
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
     * <p>Porté à 130 000 le 29 décembre 2026 : c'est désormais {@link HullSpeed} qui décide de la vitesse de pointe. La
     * toile n'a plus qu'à suffire, pour que chaque navire du chantier atteigne l'allure de sa coque.
     */
    public static final double DEFAULT_THRUST_PER_M2 = 130_000.0;

    /** Avec quelle vigueur la barre ramène la giration à celle qu'on demande, en s⁻¹. */
    private static final double RUDDER_GRIP = 3.0;

    /**
     * Ce que l'eau et le moteur physique reprennent à la giration, en s⁻¹. Mesuré sur les cinq navires le 29 décembre 2026 :
     * de 7,5 pour le trois-mâts à 10,8 pour la pinasse, dont 2 viennent de {@link Hydrodynamics#ANGULAR_DAMPING}.
     */
    static final double YAW_DAMPING = 9.5;

    /** Butée de barre : 45°. Au-delà, un gouvernail décroche au lieu de tourner. */
    public static final double MAX_RUDDER_ANGLE = Math.PI / 4;

    public static double thrust(double deployedArea, double thrustPerSquareMetre) {
        return deployedArea * thrustPerSquareMetre;
    }

    /**
     * Couple de lacet, positif vers tribord.
     *
     * <p>La barre demande une giration, et l'eau la donne : le même geste vire autant quelle que soit la coque, à sa
     * taille près. Barre au milieu, elle tient le cap.
     *
     * <p>Un navire sans erre n'obéit pas à la barre, et c'est ce qui donne son prix à l'élan.
     *
     * @param turn    giration à la butée et à pleine allure, voir {@link HullSpeed#turn}
     * @param bite    voir {@link HullSpeed#bite}
     * @param spin    giration du moment, en rad/s, positive vers tribord
     * @param inertia moment d'inertie autour de la verticale, en kg·m²
     */
    public static double rudderTorque(double rudderAngleRadians, double forwardSpeed, double turn, double bite,
                                      double spin, double inertia) {
        double angle = Math.max(-MAX_RUDDER_ANGLE, Math.min(MAX_RUDDER_ANGLE, rudderAngleRadians));
        double wanted = turn * bite * angle / MAX_RUDDER_ANGLE * Math.signum(forwardSpeed);
        // Le second terme rend d'avance ce que l'eau va prendre.
        return inertia * (RUDDER_GRIP * bite * (wanted - spin) + YAW_DAMPING * wanted);
    }
}
