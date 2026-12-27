/**
 * Le relief de ReTerraForged, un générateur de terrain libre : ses bruits, ses recettes de plaines,
 * de collines et de montagnes, et son érosion par la pluie.
 *
 * <p>Adapté de <a href="https://github.com/racoonman2/ReTerraForged">ReTerraForged</a> (branche
 * 1.20.1, commit 29239f1), Copyright (c) 2023 ReTerraForged, licence MIT : voir
 * {@code META-INF/LICENSE-ReTerraForged.txt}. Changé ici : plus aucun lien avec Minecraft, un
 * tableau de hauteurs à la place de ses cellules, et {@code StrictMath} pour que la même graine rende
 * le même relief sur toute machine.
 */
package fr.gabinsimond.waterline.core.world.terraforged;
