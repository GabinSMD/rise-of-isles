package fr.gabinsimond.waterline.core;

/**
 * Le sens de l'étrave dans le repère du navire : un pas vers le nord, l'est, le sud ou l'ouest de sa
 * construction.
 *
 * <p>C'est la barre qui le donne : le timonier se tient derrière sa roue, l'étrave est devant. Un
 * navire sans barre avance vers le nord de sa construction.
 */
public record Bow(int x, int z) {

    public static final Bow NORTH = new Bow(0, -1);

    public Bow {
        if (Math.abs(x) + Math.abs(z) != 1) {
            throw new IllegalArgumentException("pas un point cardinal : " + x + ", " + z);
        }
    }

    /** La longueur d'une coque, de l'étrave à la poupe, d'après sa boîte. */
    public int length(int sizeX, int sizeZ) {
        return x != 0 ? sizeX : sizeZ;
    }
}
