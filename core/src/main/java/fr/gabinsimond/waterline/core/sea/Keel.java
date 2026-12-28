package fr.gabinsimond.waterline.core.sea;

/**
 * La quille lestée d'un navire qui mène seul sa route. Leurs plans viennent d'un mod où des flotteurs les portaient :
 * hauts et étroits, ils chavireraient sous leur propre gréement. Un joueur équilibre son navire ; eux ne le peuvent pas.
 *
 * <p>Elle redresse et freine le roulis, et rien d'autre : elle ne porte pas. Troué, le navire coule comme un autre.
 */
public final class Keel {

    /** Hauteur métacentrique ajoutée, en mètres. Il en manque quatre au pirate, cinq au marchand. */
    public static final double HEIGHT = 7.0;

    /** Rayon de giration au roulis, en mètres : de quoi amortir à la mesure de l'inertie. */
    private static final double GYRATION = 8.0;

    /** Part du frein critique, ou presque : deux ou trois balancements et le navire se calme. */
    private static final double DAMPING = 0.7;

    private static final double GRAVITY = 9.81;

    private Keel() {}

    /**
     * Le couple à appliquer, en N·m, dans le repère du monde ; il n'a pas de composante verticale.
     *
     * @param mass la masse du navire, en kg
     * @param upX  la composante est de la verticale du navire, vue du monde
     * @param upZ  sa composante sud
     * @param spinX sa vitesse de rotation autour de l'axe est, en rad/s
     * @param spinZ autour de l'axe sud
     * @return {est, sud}
     */
    public static double[] righting(double mass, double upX, double upZ, double spinX, double spinZ) {
        double spring = mass * GRAVITY * HEIGHT;
        double brake = DAMPING * mass * GYRATION * Math.sqrt(GRAVITY * HEIGHT);
        // up × (0, 1, 0) = (−upZ, 0, upX) : le plus court chemin vers la verticale.
        return new double[] {-spring * upZ - brake * spinX, spring * upX - brake * spinZ};
    }
}
