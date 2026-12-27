package fr.gabinsimond.waterline.core;

import java.util.Arrays;

/**
 * Répartit un volume d'eau dans un compartiment.
 *
 * <p>Comme une cellule vaut exactement 1 m³, il n'y a rien à résoudre numériquement : on trie
 * les cellules par hauteur par rapport au plan d'eau et les {@code floor(V)} premières sont
 * mouillées. Le résultat sert à trois choses d'un coup — la contre-pression dans la formule
 * de débit, les cellules à peindre en {@code bilge_water}, et le centre de gravité de l'eau
 * embarquée qui fait gîter le navire.
 */
public final class WaterSurface {

    private WaterSurface() {}

    /**
     * @param wetVoxels     cellules sous la nappe, de la plus basse à la plus haute
     * @param dryVoxels     cellules restées en l'air
     * @param surfaceHeight hauteur signée du dessus de la nappe par rapport au plan d'eau,
     *                      {@link Double#NEGATIVE_INFINITY} si le compartiment est sec
     */
    public record Result(int[] wetVoxels, int[] dryVoxels, double surfaceHeight) {}

    public static Result solve(HullGrid grid, Compartment compartment, Plane sea, double waterVolume) {
        int[] sorted = compartment.sortedByDepth(grid, sea);
        int capacity = sorted.length;
        double held = Math.max(0.0, Math.min(waterVolume, capacity));
        int wetCount = (int) Math.floor(held);
        double part = held - wetCount;

        int[] wet = Arrays.copyOfRange(sorted, 0, wetCount);
        int[] dry = Arrays.copyOfRange(sorted, wetCount, capacity);

        return new Result(wet, dry, surfaceHeight(grid, sea, sorted, held, wetCount, part));
    }

    /**
     * Hauteur du dessus de la nappe, <strong>continue</strong> en fonction du volume.
     *
     * <p>La prendre au sommet de la dernière cellule mouillée la ferait sauter d'un mètre entier
     * chaque fois qu'une cellule se remplit. Or cette hauteur pilote la contre-pression du débit :
     * un saut d'un mètre fait changer de signe la différence de charge, l'eau ressort, la cellule
     * se vide, et le modèle se met à battre autour de son équilibre au lieu de s'y poser. C'est
     * ce battement qui faisait clignoter un bloc d'eau en jeu, une fois par seconde, sans fin.
     *
     * <p>Le niveau est donc interpolé entre le sommet de la dernière cellule pleine et celui de
     * la suivante, au prorata du volume restant.
     */
    private static double surfaceHeight(HullGrid grid, Plane sea, int[] sorted, double held,
                                        int wetCount, double part) {
        if (held <= 0.0 || sorted.length == 0) {
            return Double.NEGATIVE_INFINITY; // compartiment sec
        }
        if (wetCount >= sorted.length) {
            return top(grid, sea, sorted[sorted.length - 1]); // plein à ras bord
        }
        double next = top(grid, sea, sorted[wetCount]);
        double previous = wetCount == 0 ? next - 1.0 : top(grid, sea, sorted[wetCount - 1]);
        return previous + part * (next - previous);
    }

    private static double top(HullGrid grid, Plane sea, int cell) {
        return Compartment.height(grid, sea, cell) + 0.5;
    }
}
