package fr.gabinsimond.waterline.core;

/**
 * L'allure qu'une coque peut prendre, d'après sa seule masse : un petit navire est vif, un grand est lent.
 *
 * <p>La toile pousse, mais elle ne décide pas de la vitesse de pointe. Sans cela, il suffisait d'empiler des voiles pour
 * aller à cent nœuds, et le trois-mâts filait plus vite que le cotre. Ici, une voilure trop petite n'atteint pas
 * l'allure de la coque, une voilure trop grande n'y ajoute rien.
 *
 * <p>Rien ne dépend du nom du navire : ceux des joueurs suivent la même règle que ceux du chantier.
 */
public final class HullSpeed {

    /** Le navire de référence est la pinasse : 124 tonnes à vide. */
    private static final double REFERENCE = 124_000;

    /** Son allure, en m/s, et la plus vive qu'on laisse à une barque. */
    private static final double SPEED = 5.8;
    private static final double FASTEST = 6.5;

    /** Un navire dix fois plus lourd va 1,6 fois moins vite. */
    private static final double SPEED_FALL = 0.2;

    /** Sa giration, barre à la butée, en degrés par seconde, et la plus vive qu'on laisse à une barque. */
    private static final double TURN = 16;
    private static final double NIMBLEST = 22;

    /** Un navire dix fois plus lourd vire 2,5 fois moins vite. */
    private static final double TURN_FALL = 0.4;

    /** La toile se règle sur cette marge autour de l'allure visée, en m/s. */
    private static final double BAND = 0.6;

    /** Part de l'allure à partir de laquelle la barre mord à plein. */
    private static final double STEERAGE = 0.6;

    private HullSpeed() {}

    /**
     * L'allure de la coque, en m/s.
     *
     * @param dry masse du navire sans sa cargaison ni l'eau embarquée, en kg
     */
    public static double top(double dry) {
        return dry <= 0 ? 0 : Math.min(FASTEST, SPEED * Math.pow(dry / REFERENCE, -SPEED_FALL));
    }

    /**
     * Ce que la charge laisse de cette allure, de 0 à 1. La cargaison ne coûte jamais plus que {@code most} : on ne punit
     * pas un marchand de remplir sa cale. L'eau, elle, coûte tout son poids.
     */
    public static double laden(double dry, double cargo, double water, double most) {
        if (dry <= 0) {
            return 1;
        }
        return Math.max(1 - most, 1 - Math.max(0, cargo) / dry) * dry / (dry + Math.max(0, water));
    }

    /** La part de la toile qui pousse encore à cette vitesse, de 0 à 1. */
    public static double throttle(double speed, double top) {
        return Math.max(0, Math.min(1, (top - speed) / BAND + 0.5));
    }

    /** Giration barre à la butée et à pleine allure, en rad/s. */
    public static double turn(double dry) {
        return dry <= 0 ? 0 : Math.toRadians(Math.min(NIMBLEST, TURN * Math.pow(dry / REFERENCE, -TURN_FALL)));
    }

    /** Ce que mord la barre, de 0 à l'arrêt à 1 près de l'allure de la coque : un navire sans erre ne gouverne pas. */
    public static double bite(double speed, double top) {
        return top <= 0 ? 0 : Math.min(1, Math.abs(speed) / (STEERAGE * top));
    }
}
