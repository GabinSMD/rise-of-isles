package fr.gabinsimond.waterline.core;

/** Construit des coques de test à partir de tranches ASCII. */
final class HullFixtures {

    private HullFixtures() {}

    /**
     * layers[y] décrit la tranche horizontale à la hauteur y.
     * Dans une tranche, les lignes sont indexées par z et les caractères par x.
     * '#' = bloc plein, tout le reste = air.
     */
    static HullGrid fromSlices(int originX, int originY, int originZ, String... layers) {
        String[][] rows = new String[layers.length][];
        int sizeX = 0;
        int sizeZ = 0;
        for (int y = 0; y < layers.length; y++) {
            rows[y] = layers[y].split("\n");
            sizeZ = Math.max(sizeZ, rows[y].length);
            for (String row : rows[y]) {
                sizeX = Math.max(sizeX, row.length());
            }
        }
        HullGrid grid = new HullGrid(originX, originY, originZ, sizeX, layers.length, sizeZ);
        for (int y = 0; y < rows.length; y++) {
            for (int z = 0; z < rows[y].length; z++) {
                String row = rows[y][z];
                for (int x = 0; x < row.length(); x++) {
                    if (row.charAt(x) == '#') {
                        grid.setSolid(originX + x, originY + y, originZ + z, true);
                    }
                }
            }
        }
        return grid;
    }
}
