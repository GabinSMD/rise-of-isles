package fr.gabinsimond.waterline.core;

/**
 * Une toile, et ce qu'elle porte réellement.
 *
 * <p>Trois facteurs se multiplient, et chacun a sa raison d'être. La surface vient du nombre de
 * blocs. L'intégrité descend sous le boulet ramé — c'est ce qui rend l'artillerie antipersonnel
 * utile contre un navire qu'on veut ralentir plutôt que couler. Le coefficient de matériau tient
 * la laine vanilla à distance du vrai gréement : elle dépanne un radeau, elle ne concurrence pas
 * une voilure.
 *
 * @param area                surface en m², un bloc valant 1 m²
 * @param integrity           de 0 (en lambeaux) à 1 (intacte)
 * @param materialCoefficient {@link #CANVAS} ou {@link #WOOL}
 * @param hoisted             une toile affalée ne porte rien du tout
 */
public record SailPanel(double area, double integrity, double materialCoefficient,
                        boolean hoisted) {

    /** Canevas dédié : la référence. */
    public static final double CANVAS = 1.0;

    /** Laine vanilla : voile de fortune, moitié moins efficace. */
    public static final double WOOL = 0.5;

    public SailPanel {
        if (!(area >= 0.0)) {
            throw new IllegalArgumentException("surface négative ou indéfinie : " + area);
        }
        if (!(integrity >= 0.0 && integrity <= 1.0)) {
            throw new IllegalArgumentException("intégrité hors de [0,1] : " + integrity);
        }
        if (!(materialCoefficient >= 0.0)) {
            throw new IllegalArgumentException(
                "coefficient de matériau négatif : " + materialCoefficient);
        }
    }

    public double effectiveArea() {
        return hoisted ? area * integrity * materialCoefficient : 0.0;
    }
}
