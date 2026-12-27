package fr.gabinsimond.waterline.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Traduit l'état d'inondation en forces applicables au moteur physique.
 *
 * <p>Deux forces par compartiment, à deux points distincts :
 * <ul>
 *   <li>la poussée d'Archimède, au centre de l'air <em>immergé</em> ;
 *   <li>le poids de l'eau embarquée, au centre de l'eau — qui s'accumule en bas.
 * </ul>
 *
 * <p>C'est l'écart entre ces deux points qui fait naître le couple de gîte. Aucune ligne de
 * code ne calcule un angle : noyer les compartiments d'un bord rend les forces asymétriques
 * et le navire penche tout seul. C'est exactement ce que VS2 et Eureka ne peuvent pas faire,
 * puisqu'ils appliquent une poussée unique sans point d'application.
 *
 * <h2>Ce qui déplace l'eau</h2>
 *
 * <p><strong>Toute l'enveloppe immergée</strong> : le bois de la coque autant que l'air qu'elle
 * enferme. Un canot plein flotte, et l'ignorer était une faute de modèle, pas un réglage — une
 * coque dont la structure fait l'essentiel du volume ne recevait presque aucune poussée et
 * coulait à pic. Valkyrien Skies a sa propre poussée, sans rapport avec l'eau embarquée : la
 * couche Minecraft la coupe quand celle-ci prend le relais, sinon les deux s'ajoutent.
 *
 * <h2>Pourquoi une immersion fractionnaire</h2>
 *
 * <p>Une cellule à cheval sur la flottaison ne déplace que la part d'elle-même qui est sous
 * l'eau. Compter tout ou rien fait basculer une couche entière de cellules d'un coup dès que la
 * coque monte d'un mètre : la poussée s'effondre par paliers, le navire retombe, la couche
 * revient, et il rebondit sans fin. Le modèle continu supprime la marche d'escalier à sa
 * source, et rend l'équilibre stable au lieu d'osciller autour.
 *
 * <p>Les cellules <em>mouillées</em> comptent elles aussi dans le déplacement. Cela peut
 * surprendre, mais c'est ce que dit l'hydrostatique : embarquer de l'eau ne change pas le volume
 * de la carène, cela ajoute du poids. Les en retirer <em>et</em> compter leur poids ferait
 * payer l'inondation deux fois, et un compartiment à demi noyé coûterait autant qu'un
 * compartiment plein.
 */
public final class BuoyancySolver {

    private BuoyancySolver() {}

    /**
     * Part du volume d'un bloc de structure qui déplace de l'eau.
     *
     * <p><strong>C'est une règle de jeu, pas de la physique</strong>, et il vaut mieux le dire
     * que l'habiller. Valkyrien Skies donne 500 kg à un mètre cube de coque, soit la moitié de
     * l'eau : du bois, et du bois flotte. Le créditer de tout son volume rend donc <em>tout</em>
     * assemblage insubmersible — un pont seul flotte, une épave entièrement noyée flotte, et un
     * bloc isolé flotte. Un mod dont l'argument est de couler des navires ne peut pas vivre
     * avec ça.
     *
     * <p>À 0,4, un mètre cube de structure déplace 400 kg pour 500 de masse : il coule seul.
     * Ce qui porte un navire est alors <strong>l'air qu'il enferme</strong>, et l'inondation le
     * lui retire. C'est la thèse du mod, rendue effective par un seul nombre.
     *
     * <p>Conséquence à connaître avant de bâtir : une coque pleine ne flotte pas. Il faut un
     * volume intérieur clos — donc un pont.
     */
    public static final double HULL_DISPLACEMENT = 0.4;

    public static List<BuoyantForce> solve(HullGrid grid, List<Compartment> compartments,
                                           double[] waterVolumes, Plane sea,
                                           double waterDensity, double gravity) {
        return solve(grid, compartments, waterVolumes, sea, waterDensity, gravity,
            HULL_DISPLACEMENT);
    }

    public static List<BuoyantForce> solve(HullGrid grid, List<Compartment> compartments,
                                           double[] waterVolumes, Plane sea,
                                           double waterDensity, double gravity,
                                           double hullDisplacement) {
        if (waterVolumes.length != compartments.size()) {
            throw new IllegalArgumentException("un volume d'eau par compartiment est attendu");
        }
        List<BuoyantForce> forces = new ArrayList<>();

        // Déplacement de la coque elle-même.
        double submergedSolid = 0;
        double hx = 0;
        double hy = 0;
        double hz = 0;
        for (int index : grid.solidIndices()) {
            double x = grid.xOf(index) + 0.5;
            double y = grid.yOf(index) + 0.5;
            double z = grid.zOf(index) + 0.5;
            double part = submergedFraction(sea.signedDistance(x, y, z));
            if (part > 0.0) {
                submergedSolid += part;
                hx += part * x;
                hy += part * y;
                hz += part * z;
            }
        }
        if (submergedSolid > 0) {
            forces.add(new BuoyantForce(
                waterDensity * gravity * submergedSolid * hullDisplacement,
                hx / submergedSolid, hy / submergedSolid, hz / submergedSolid));
        }

        for (int i = 0; i < compartments.size(); i++) {
            Compartment c = compartments.get(i);
            WaterSurface.Result surface = WaterSurface.solve(grid, c, sea, waterVolumes[i]);

            // Poussée : toutes les cellules du compartiment situées sous la mer, mouillées
            // comprises. Le volume de la carène ne diminue pas quand on embarque de l'eau.
            double submerged = 0;
            double ax = 0;
            double ay = 0;
            double az = 0;
            for (int[] group : new int[][] {surface.dryVoxels(), surface.wetVoxels()}) {
                for (int index : group) {
                    double x = grid.xOf(index) + 0.5;
                    double y = grid.yOf(index) + 0.5;
                    double z = grid.zOf(index) + 0.5;
                    double part = submergedFraction(sea.signedDistance(x, y, z));
                    if (part > 0.0) {
                        submerged += part;
                        ax += part * x;
                        ay += part * y;
                        az += part * z;
                    }
                }
            }
            if (submerged > 0) {
                forces.add(new BuoyantForce(
                    waterDensity * gravity * submerged,
                    ax / submerged, ay / submerged, az / submerged));
            }

            // Poids de l'eau embarquée, au centre des cellules mouillées
            int wet = surface.wetVoxels().length;
            if (wet > 0) {
                double wx = 0;
                double wy = 0;
                double wz = 0;
                for (int index : surface.wetVoxels()) {
                    wx += grid.xOf(index) + 0.5;
                    wy += grid.yOf(index) + 0.5;
                    wz += grid.zOf(index) + 0.5;
                }
                forces.add(new BuoyantForce(
                    -waterDensity * gravity * wet,
                    wx / wet, wy / wet, wz / wet));
            }
        }
        return forces;
    }

    /**
     * Part d'une cellule de 1 m³ située sous le plan d'eau.
     *
     * <p>La distance est mesurée depuis le centre de la cellule : à −0,5 elle est tout juste
     * entièrement immergée, à +0,5 tout juste émergée, et entre les deux la part varie
     * linéairement. C'est exact pour une cellule alignée sous un plan horizontal, et une
     * approximation honnête sous un plan incliné — l'erreur y est au plus celle d'une demi-
     * cellule, contre une cellule entière avec un seuil.
     */
    private static double submergedFraction(double signedDistanceToSea) {
        return Math.max(0.0, Math.min(1.0, 0.5 - signedDistanceToSea));
    }
}
