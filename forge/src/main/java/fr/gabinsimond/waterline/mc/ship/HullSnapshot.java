package fr.gabinsimond.waterline.mc.ship;

import fr.gabinsimond.waterline.core.HullGrid;

/**
 * Photographie des blocs pleins d'un navire, prise sur le thread serveur.
 *
 * <p>Elle traverse la frontière de thread vers le worker : une fois construite, plus personne
 * ne la modifie. C'est ce qui rend le flood-fill hors thread serveur légitime — le worker ne
 * touche jamais au monde Minecraft, seulement à cette copie.
 *
 * @param wounds cellules d'où un coup a arraché un bloc
 */
public record HullSnapshot(HullGrid grid, long shipId, double waterY, int[] wounds) {}
