package fr.gabinsimond.waterline.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Le bassin et le navire gréé de l'essai de navigation, en pure géométrie.
 *
 * <p>La coque d'essai historique flotte à deux blocs du fond : elle s'échoue, donc elle ne gîte
 * pas, n'avance pas et n'obéit pas à la barre. La gréer telle quelle n'aurait pas suffi : large
 * de cinq blocs seulement, elle chavire dès qu'on lui plante un mât. Cette classe calcule donc
 * une autre coque, et c'est parce que le calcul est pur que sa flottaison et sa stabilité se
 * prouvent sous JUnit avant qu'un joueur ne se déplace.
 *
 * <p>L'avant du navire est le nord, −z : c'est la convention de poussée du gréement.
 */
public final class SeaTrial {

    private SeaTrial() {}

    /** Ce que la couche Minecraft doit poser dans une cellule. */
    public enum Part { HULL, MAST, YARD, SAIL, HELM, RUDDER, ANCHOR }

    public record Cell(int x, int y, int z, Part part) {}

    /** Pavé de blocs, bornes comprises. */
    public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

        public int sizeX() { return maxX - minX + 1; }
        public int sizeY() { return maxY - minY + 1; }
        public int sizeZ() { return maxZ - minZ + 1; }

        public boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    // ---------------------------------------------------------------- le navire

    /**
     * Neuf blocs de large pour quatre de haut : c'est la largeur qui tient un navire droit. À
     * cinq blocs, la coque gréée chavire ; à sept, elle se redresse à peine.
     */
    public static final int BEAM = 9;
    public static final int LENGTH = 13;
    public static final int HULL_HEIGHT = 4;

    /** Trois pans sous une seule vergue : un clic les hisse tous. */
    public static final int SAILS = 3;

    /** Le mât dépasse la vergue d'un bloc. */
    private static final int MAST_HEIGHT = SAILS + 2;

    /** Blocs de coque sous l'eau au lancement, au plus près de l'équilibre calculé (2,5). */
    public static final int LAUNCH_DRAFT = 3;

    // ---------------------------------------------------------------- le bassin

    /**
     * Dix blocs d'eau : il en reste sept sous la quille au lancement, assez pour qu'une cale
     * noyée fasse gîter ou plonger le navire sans qu'il touche.
     */
    public static final int WATER_DEPTH = 10;

    /**
     * Longueur de la course : le navire d'essai approche 3 m/s en une trentaine de blocs, il en reste
     * une soixantaine pour virer, affaler et s'arrêter. La portée de vue du serveur de test (8
     * tronçons, 128 blocs) borne le reste.
     */
    public static final int WATER_LENGTH = 112;

    /** Cinq largeurs de coque : la place d'abattre d'un bord sans toucher. */
    public static final int WATER_WIDTH = 49;

    /** Eau libre entre le gouvernail et le quai sud. */
    private static final int STERN_CLEARANCE = 2;

    /**
     * @param stone    le pavé de pierre dans lequel l'eau est creusée
     * @param water    l'eau
     * @param headroom l'espace à dégager au-dessus de l'eau pour le gréement
     * @param berth    la part immergée de l'emprise du navire, à remettre en eau une fois
     *                 qu'il est parti dans son chantier
     * @param ship     les blocs du navire, dans l'ordre de pose
     */
    public record Layout(Box stone, Box water, Box headroom, Box berth, List<Cell> ship) {
        public Layout {
            ship = List.copyOf(ship);
        }
    }

    /**
     * Le plan complet pour un joueur dont les pieds sont en {@code (bx, by, bz)}.
     *
     * <p>Le bassin s'étend vers le nord, à partir du bloc devant lui, et l'eau affleure le sol :
     * le joueur reste sur le quai.
     */
    public static Layout at(int bx, int by, int bz) {
        int west = bx - WATER_WIDTH / 2;
        int east = west + WATER_WIDTH - 1;
        int south = bz - 2; // bz − 1 est le quai
        int north = south - WATER_LENGTH + 1;
        int surface = by - 1;
        int floor = surface - WATER_DEPTH + 1;

        Box water = new Box(west, floor, north, east, surface, south);
        Box stone = new Box(west - 1, floor - 1, north - 1, east + 1, surface, south + 1);

        int keel = surface - LAUNCH_DRAFT + 1;
        int x0 = bx - BEAM / 2;
        int rudderZ = south - STERN_CLEARANCE;
        int z0 = rudderZ - LENGTH;

        int mastTop = keel + HULL_HEIGHT + MAST_HEIGHT - 1;
        Box headroom = new Box(west, by, north, east, mastTop, south);
        Box berth = new Box(x0, keel, z0, x0 + BEAM - 1, surface, rudderZ);
        return new Layout(stone, water, headroom, berth, ship(x0, keel, z0));
    }

    /** Coque pontée, cloison étanche au milieu, et gréement dans l'axe. */
    private static List<Cell> ship(int x0, int y0, int z0) {
        List<Cell> cells = new ArrayList<>();
        int bulkhead = LENGTH / 2;
        for (int y = 0; y < HULL_HEIGHT; y++) {
            for (int z = 0; z < LENGTH; z++) {
                for (int x = 0; x < BEAM; x++) {
                    boolean shell = x == 0 || x == BEAM - 1 || y == 0 || y == HULL_HEIGHT - 1
                        || z == 0 || z == LENGTH - 1;
                    if (shell || z == bulkhead) {
                        cells.add(new Cell(x0 + x, y0 + y, z0 + z, Part.HULL));
                    }
                }
            }
        }

        int axis = x0 + BEAM / 2;
        int deck = y0 + HULL_HEIGHT;
        int mastZ = z0 + bulkhead;
        for (int i = 0; i < MAST_HEIGHT; i++) {
            cells.add(new Cell(axis, deck + i, mastZ, Part.MAST));
        }
        // La toile pend devant le mât, et la vergue reste à portée de main depuis le pont.
        cells.add(new Cell(axis, deck + SAILS, mastZ - 1, Part.YARD));
        for (int i = 0; i < SAILS; i++) {
            cells.add(new Cell(axis, deck + i, mastZ - 1, Part.SAIL));
        }
        cells.add(new Cell(axis, deck, z0 + 1, Part.ANCHOR));
        cells.add(new Cell(axis, deck, z0 + LENGTH - 3, Part.HELM));
        cells.add(new Cell(axis, y0 + 1, z0 + LENGTH, Part.RUDDER));
        return cells;
    }
}
