package fr.gabinsimond.waterline.core;

/**
 * Ce qui, dans une coque, arrête l'eau.
 *
 * <p>« Tout ce qui n'est pas de l'air » ne tient pas : une torche posée dans une brèche la
 * bouchait. « Les seuls cubes pleins » ne tient pas mieux : les escaliers et les dalles dont on
 * arrondit une carène deviendraient des trous. Un bloc arrête l'eau s'il ferme entièrement une de
 * ses faces, avec un minimum d'épaisseur.
 */
public final class Watertightness {

    private Watertightness() {}

    /**
     * Volume minimal, en m³. Une porte ou une trappe font 3/16 et passent ; un tapis en fait 1/16
     * et ne passe pas.
     */
    public static final double MINIMUM_VOLUME = 0.15;

    /**
     * @param closesAFace   la forme solide du bloc couvre entièrement au moins une de ses faces
     * @param solidVolume   volume de cette forme, de 0 à 1
     * @param openedByHand  porte ou trappe ouverte : elle laisse passer, quelle que soit sa forme
     */
    public static boolean holdsWater(boolean closesAFace, double solidVolume,
                                     boolean openedByHand) {
        return closesAFace && solidVolume >= MINIMUM_VOLUME && !openedByHand;
    }
}
