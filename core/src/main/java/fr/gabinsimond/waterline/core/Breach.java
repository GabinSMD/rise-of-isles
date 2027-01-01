package fr.gabinsimond.waterline.core;

/**
 * Une voie d'eau : un groupe connexe de cellules d'ouverture étroite.
 *
 * @param voxels  indices de grille des cellules formant la brèche
 * @param area    surface en m² — c'est le {@code A} de Torricelli
 * @param anchorX cellule la plus basse, départage x puis z : clé stable pour la persistance
 * @param torn    un coup l'a ouverte, et la houle y entre ; une écoutille laissée ouverte, elle, est là pour ça
 */
public record Breach(int[] voxels, double area,
                     double centroidX, double centroidY, double centroidZ,
                     int anchorX, int anchorY, int anchorZ, boolean torn) {
}
