package fr.gabinsimond.waterline.core;

/** Nature d'une cellule après classification de la coque. */
public enum VoxelClass {
    /** Bloc plein de la coque. */
    SOLID,
    /** Air en communication libre avec la mer. */
    EXTERIOR,
    /** Air enfermé dans la coque — candidat à devenir compartiment. */
    INTERIOR
}
