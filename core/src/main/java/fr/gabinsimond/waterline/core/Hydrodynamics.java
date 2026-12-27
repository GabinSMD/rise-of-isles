package fr.gabinsimond.waterline.core;

/**
 * L'amortissement que l'eau oppose aux mouvements de la coque.
 *
 * <p>Sans lui, une carène est un ressort parfait : la poussée d'Archimède rappelle le navire
 * vers son tirant d'eau d'équilibre, rien ne dissipe l'énergie, et il oscille indéfiniment.
 * C'est le rebond observé en jeu — que rendre l'immersion continue atténue sans le supprimer,
 * puisque le problème n'est pas la marche d'escalier mais l'absence de frottement.
 *
 * <p>L'amortissement croît avec le <strong>volume immergé</strong>, et c'est ce qui lui donne
 * son bon comportement aux limites : un navire qui sort de l'eau cesse d'être freiné, et un
 * navire enfoncé l'est davantage. Un coefficient constant, lui, freinerait une coque en l'air.
 *
 * <p>Modèle linéaire en vitesse, et non quadratique. Le frottement réel d'une carène est
 * quadratique, mais il est ici employé à tuer une oscillation numérique plutôt qu'à modéliser
 * une traînée : le régime linéaire est inconditionnellement stable, là où le quadratique peut
 * diverger si le pas de temps grandit.
 */
public final class Hydrodynamics {

    private Hydrodynamics() {}

    /** Amortissement du pilonnement, en s⁻¹. Réglé pour tuer le rebond en une seconde environ. */
    public static final double HEAVE_DAMPING = 2.0;

    /** Amortissement du roulis et du tangage, en s⁻¹. */
    public static final double ANGULAR_DAMPING = 2.0;

    /**
     * Coefficient de traînée à l'avancement, quadratique : il borne la vitesse d'un navire
     * surtoilé. Aux allures ordinaires, c'est le frein de Valkyrien Skies qui domine, et c'est lui
     * qui arrête un navire voiles affalées.
     */
    public static final double HEADWAY_DRAG = 0.2;

    /**
     * Résistance à la dérive, en s⁻¹. C'est elle qui fait suivre à la route le cap du
     * navire ; trop faible, il vire en glissant comme sur la glace.
     */
    public static final double LEEWAY_DAMPING = 1.0;

    /**
     * Force horizontale que l'eau oppose à la marche.
     *
     * @param forwardX avant du navire dans le monde, horizontal et unitaire
     * @param length   longueur de la carène, en m : le volume divisé par elle donne la section
     * @return les composantes x et z de la force, en newtons
     */
    public static double[] resistance(double velocityX, double velocityZ,
                                      double forwardX, double forwardZ,
                                      double submergedVolume, double length,
                                      double waterDensity) {
        if (submergedVolume <= 0.0) {
            return new double[] {0.0, 0.0};
        }
        double headway = velocityX * forwardX + velocityZ * forwardZ;
        double leewayX = velocityX - headway * forwardX;
        double leewayZ = velocityZ - headway * forwardZ;

        double displaced = waterDensity * submergedVolume;
        double along = -0.5 * displaced / length * HEADWAY_DRAG * headway * Math.abs(headway);
        double across = -displaced * LEEWAY_DAMPING;
        return new double[] {
            along * forwardX + across * leewayX,
            along * forwardZ + across * leewayZ};
    }

    /**
     * Force verticale opposée au pilonnement.
     *
     * @param submergedVolume volume immergé, en m³
     * @param verticalSpeed   vitesse verticale du navire, en m/s, positive vers le haut
     * @param waterDensity    masse volumique de l'eau, en kg/m³
     * @param coefficient     {@link #HEAVE_DAMPING} ou une valeur réglée
     * @return la force, en newtons, de signe opposé à {@code verticalSpeed}
     */
    public static double heaveDamping(double submergedVolume, double verticalSpeed,
                                      double waterDensity, double coefficient) {
        if (submergedVolume <= 0.0) {
            return 0.0; // hors de l'eau : rien ne freine
        }
        return -coefficient * waterDensity * submergedVolume * verticalSpeed;
    }

    /**
     * Couple opposé à la rotation.
     *
     * <p>Le bras de levier entre dans la formule au carré : un navire large amortit son roulis
     * bien plus qu'un navire étroit, à volume immergé égal. C'est la même raison qui rend les
     * catamarans si raides.
     *
     * @param submergedVolume volume immergé, en m³
     * @param angularSpeed    vitesse angulaire autour de l'axe considéré, en rad/s
     * @param lengthScale     rayon de giration de la carène, en m
     * @param waterDensity    masse volumique de l'eau, en kg/m³
     * @param coefficient     {@link #ANGULAR_DAMPING} ou une valeur réglée
     * @return le couple, en N·m, de signe opposé à {@code angularSpeed}
     */
    public static double angularDamping(double submergedVolume, double angularSpeed,
                                        double lengthScale, double waterDensity,
                                        double coefficient) {
        if (submergedVolume <= 0.0) {
            return 0.0;
        }
        return -coefficient * waterDensity * submergedVolume * lengthScale * lengthScale
            * angularSpeed;
    }

    /**
     * Rayon de giration d'une carène assimilée à une boîte de dimensions données.
     *
     * <p>Approximation délibérée : la forme exacte de la coque changerait ce nombre de quelques
     * pour cent, ce qui est sans portée pour un terme dont le rôle est d'éteindre une
     * oscillation.
     */
    public static double gyrationRadius(int sizeX, int sizeY, int sizeZ) {
        double largest = Math.max(sizeX, Math.max(sizeY, sizeZ));
        double middle = Math.max(Math.min(sizeX, sizeY), Math.min(Math.max(sizeX, sizeY), sizeZ));
        return Math.sqrt((largest * largest + middle * middle) / 12.0);
    }
}
