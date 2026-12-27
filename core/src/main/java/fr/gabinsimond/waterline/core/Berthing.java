package fr.gabinsimond.waterline.core;

/**
 * Où va chaque bloc d'un navire qu'on rend au monde.
 *
 * <p>Transformer chaque bloc par la matrice du navire puis arrondir ne marche que si le navire est
 * exactement aligné sur la grille : de travers, deux blocs tombent dans la même cellule et l'un
 * des deux disparaît. À 30° de cap, le navire d'essai perdait environ 35 blocs sur 340. Ici le
 * navire est ramené au quart de tour le plus proche, autour d'un seul bloc de référence. La
 * correspondance est donc entière et sans collision, par construction.
 *
 * @param quarterTurns quarts de tour dans le sens des aiguilles d'une montre, vu de dessus, 0 à 3
 */
public record Berthing(int quarterTurns, int shipX, int shipY, int shipZ,
                       int worldX, int worldY, int worldZ) {

    /** Écart de cap toléré, en degrés. Au-delà, le navire tournerait à vue d'œil. */
    public static final double MAX_HEADING_ERROR = 10.0;

    /** Gîte ou assiette tolérée, en degrés. */
    public static final double MAX_HEEL = 5.0;

    public record Cell(int x, int y, int z) {}

    /**
     * Cap du navire par rapport à sa construction, en degrés dans [0, 360[.
     *
     * @param xAxisX composante x, dans le monde, de l'axe x du navire
     * @param xAxisZ composante z, dans le monde, de l'axe x du navire
     */
    public static double turnDegrees(double xAxisX, double xAxisZ) {
        double degrees = Math.toDegrees(Math.atan2(xAxisZ, xAxisX));
        return degrees < 0 ? degrees + 360.0 : degrees;
    }

    public static int nearestQuarter(double turnDegrees) {
        return Math.floorMod((int) Math.round(turnDegrees / 90.0), 4);
    }

    /** Écart au quart de tour le plus proche, de 0 à 45. */
    public static double headingError(double turnDegrees) {
        return Math.abs(turnDegrees - 90.0 * Math.round(turnDegrees / 90.0));
    }

    /** Angle entre la verticale du navire et celle du monde. */
    public static double heelDegrees(double upY) {
        return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, upY))));
    }

    public Cell toWorld(int x, int y, int z) {
        int dx = x - shipX;
        int dz = z - shipZ;
        int rx = dx;
        int rz = dz;
        for (int i = 0; i < quarterTurns; i++) {
            int previous = rx;
            rx = -rz;
            rz = previous;
        }
        return new Cell(worldX + rx, worldY + y - shipY, worldZ + rz);
    }
}
