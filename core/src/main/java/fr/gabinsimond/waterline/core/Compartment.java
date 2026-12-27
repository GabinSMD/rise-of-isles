package fr.gabinsimond.waterline.core;

import java.util.Arrays;
import java.util.List;

/**
 * Un volume d'air scellé dans la coque. Géométrie immuable — le niveau d'eau vit ailleurs,
 * précisément pour que la géométrie puisse être recalculée sans perdre l'état.
 */
public final class Compartment {

    private final int[] voxels;
    private final double centroidX;
    private final double centroidY;
    private final double centroidZ;
    private final int sumpX;
    private final int sumpY;
    private final int sumpZ;
    private final List<Breach> breaches;

    Compartment(int[] voxels, double centroidX, double centroidY, double centroidZ,
                int sumpX, int sumpY, int sumpZ, List<Breach> breaches) {
        this.voxels = voxels;
        this.centroidX = centroidX;
        this.centroidY = centroidY;
        this.centroidZ = centroidZ;
        this.sumpX = sumpX;
        this.sumpY = sumpY;
        this.sumpZ = sumpZ;
        this.breaches = List.copyOf(breaches);
    }

    public int[] voxels() { return voxels; }
    public double volume() { return voxels.length; }
    public double centroidX() { return centroidX; }
    public double centroidY() { return centroidY; }
    public double centroidZ() { return centroidZ; }
    public int sumpX() { return sumpX; }
    public int sumpY() { return sumpY; }
    public int sumpZ() { return sumpZ; }
    public List<Breach> breaches() { return breaches; }

    /**
     * Cellules triées de la plus basse à la plus haute par rapport au plan d'eau.
     *
     * <p>Comme une cellule vaut 1 m³, les {@code floor(V_eau)} premières cellules de ce
     * tableau sont exactement celles qui sont mouillées. C'est ce qui donne la surface d'eau
     * intérieure, les cellules à peindre en {@code bilge_water}, et le centre de gravité de
     * l'eau embarquée — sans aucune itération numérique.
     */
    public int[] sortedByDepth(HullGrid grid, Plane sea) {
        Integer[] boxed = new Integer[voxels.length];
        for (int i = 0; i < voxels.length; i++) {
            boxed[i] = voxels[i];
        }
        // Départage par index : deux cellules à la même hauteur doivent se remplir dans un
        // ordre stable, sinon la réconciliation et le rendu deviennent non déterministes.
        Arrays.sort(boxed, (a, b) -> {
            int byHeight = Double.compare(height(grid, sea, a), height(grid, sea, b));
            return byHeight != 0 ? byHeight : Integer.compare(a, b);
        });
        int[] out = new int[boxed.length];
        for (int i = 0; i < boxed.length; i++) {
            out[i] = boxed[i];
        }
        return out;
    }

    static double height(HullGrid grid, Plane sea, int index) {
        return sea.signedDistance(
            grid.xOf(index) + 0.5, grid.yOf(index) + 0.5, grid.zOf(index) + 0.5);
    }
}
