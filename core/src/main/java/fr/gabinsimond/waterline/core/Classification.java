package fr.gabinsimond.waterline.core;

/**
 * Résultat de la classification d'une coque.
 *
 * @param classes    nature de chaque cellule, indexée comme {@link HullGrid#index}
 * @param breachMask cellules intérieures touchant l'extérieur : les voies d'eau
 */
public record Classification(VoxelClass[] classes, boolean[] breachMask) {

    public VoxelClass classAt(HullGrid grid, int x, int y, int z) {
        int i = grid.index(x, y, z);
        return i < 0 ? VoxelClass.EXTERIOR : classes[i];
    }

    public boolean isBreachAt(HullGrid grid, int x, int y, int z) {
        int i = grid.index(x, y, z);
        return i >= 0 && breachMask[i];
    }
}
