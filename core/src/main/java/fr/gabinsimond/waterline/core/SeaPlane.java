package fr.gabinsimond.waterline.core;

/**
 * Traduit la surface de la mer du repère monde vers le repère navire.
 *
 * <p>C'est la seule chose que {@code naval-core} a besoin de savoir de l'orientation du
 * navire, et elle tient dans une ligne de matrice. La hauteur d'un point au-dessus de la mer
 * vaut {@code y_monde − waterY} ; or {@code y_monde} est le produit de la deuxième ligne de
 * {@code shipToWorld} par le point exprimé en coordonnées navire. La distance signée au plan
 * d'eau est donc affine en coordonnées navire — c'est un plan, et rien d'autre.
 *
 * <p>La ligne est normalisée pour respecter le contrat de {@link Plane}, dont la normale doit
 * être unitaire. Conséquence assumée : les distances rendues sont en <em>unités navire</em>,
 * pas en mètres monde. C'est la convention de tout {@code naval-core}, qui compte des voxels
 * de 1 m³ du tri de {@link WaterSurface} au comptage de la poussée ; sur un navire mis à
 * l'échelle, mesurer la seule profondeur en mètres monde ferait diverger Torricelli
 * d'Archimède. La mise à l'échelle n'est donc pas modélisée — les navires VS2 sont à
 * l'échelle 1, où les deux repères coïncident.
 */
public final class SeaPlane {

    private SeaPlane() {}

    /**
     * Construit le plan d'eau à partir de la <strong>ligne</strong> de {@code shipToWorld} qui
     * produit le y monde.
     *
     * <p><b>Ligne, jamais colonne.</b> JOML nomme ses éléments {@code m<colonne><ligne>} : la
     * ligne cherchée est donc {@code (m01, m11, m21)} avec la translation {@code m31}, et non
     * {@code (m10, m11, m12)}, qui est l'image de l'axe Y du navire. Sur un navire d'aplomb les
     * deux coïncident, ce qui laisse passer l'erreur en essai ; dès qu'il gîte, elles divergent,
     * la normale vient d'une ligne et le décalage d'une autre, et le plan devient absurde. Aucune
     * cellule n'est alors jugée immergée, le solveur ne rend aucune force, et le navire coule
     * sans qu'une seule exception soit levée.
     *
     * <p>C'est pourquoi ces paramètres ne portent plus de noms de coefficients : un nom en
     * {@code m1x} appelle à lui passer {@code m10, m11, m12}, et c'est exactement ce qui est
     * arrivé.
     *
     * @param rowX         coefficient x de la ligne
     * @param rowY         coefficient y de la ligne
     * @param rowZ         coefficient z de la ligne
     * @param translationY translation y de la même ligne
     * @param waterY       altitude de la surface de l'eau, en coordonnées monde
     */
    public static Plane fromShipToWorld(double rowX, double rowY, double rowZ,
                                        double translationY, double waterY) {
        double length = Math.sqrt(rowX * rowX + rowY * rowY + rowZ * rowZ);
        if (length < 1e-9) {
            throw new IllegalArgumentException(
                "ligne de transformation dégénérée : navire sans orientation");
        }
        return new Plane(rowX / length, rowY / length, rowZ / length,
            (translationY - waterY) / length);
    }
}
