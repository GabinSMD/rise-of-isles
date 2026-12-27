package fr.gabinsimond.waterline.core.world;

/**
 * Une colonne du monde.
 *
 * @param height la hauteur du dernier bloc plein
 * @param isle   l'île dont cette colonne fait partie, fonds compris ; {@code null} au large et sur
 *               les îlots sans nom
 * @param shore  à peu près la distance à la côte, en blocs : positive à terre, négative en mer
 * @param port   vrai sur le terrain plat, la crique et le chenal d'un port
 * @param lava   vrai dans un cratère : la lave y monte jusqu'à {@code surface}
 * @param surface hauteur du dernier bloc de liquide, ou {@link Archipelago#WATER_TOP}
 */
public record Terrain(int height, Isle isle, double shore, boolean port, boolean lava, int surface) {

    public boolean submerged() {
        return height < surface;
    }

    /** Hauteur d'eau, nulle à terre. */
    public int depth() {
        return lava ? 0 : Math.max(0, Archipelago.WATER_TOP - height);
    }
}
