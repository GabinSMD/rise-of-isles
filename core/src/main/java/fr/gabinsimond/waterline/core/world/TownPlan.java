package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Le plan d'un port : où va chaque bâtiment, où passent les rues, où s'avance le ponton. Tout se lit
 * dans le relief de l'île, sans rien y changer : un port se bâtit donc aussi dans un monde déjà ouvert.
 *
 * <p>On raisonne dans le repère du port : {@code u} va vers le large depuis le tableau, {@code v} suit
 * la côte. Seul {@link #world} connaît les quatre orientations possibles.
 */
public final class TownPlan {

    /** Le sol du quai et du ponton : un bloc au-dessus de l'eau. */
    public static final int DECK = PortSite.Y - 1;

    /** Du tableau au bout du ponton. */
    public static final int PIER = 29;
    private static final int PIER_HALF = 2;
    private static final int QUAY = 4;
    private static final int QUAY_HALF = 12;

    /** Autour du mât, l'île se dispute : on n'y bâtit pas. */
    private static final int MAST_CLEAR = 6;

    /** Un bâtiment se pose de travers au-delà, en blocs entre le point haut et le point bas. */
    static final int STEEPEST = 4;

    /** Jusqu'où un bâtiment s'écarte de la place voulue pour trouver un bon sol. */
    private static final int REACH = 36;

    /** Eau sous un navire amarré, comptée depuis la surface. */
    private static final int MOORING = 5;

    /**
     * Une pièce à sa place, dans le monde.
     *
     * @param x       la case (0, 0) de la structure, autour de laquelle elle tourne
     * @param y       la hauteur de sa couche 0
     * @param quarter quarts de tour vers la droite
     */
    public record Placed(TownPiece piece, int x, int y, int z, int quarter,
                         int minX, int minZ, int maxX, int maxZ) {

        public boolean covers(int px, int pz) {
            return px >= minX && px <= maxX && pz >= minZ && pz <= maxZ;
        }
    }

    /** Une case du monde vue de haut. */
    public record Cell(int x, int z) {}

    /** Un rectangle dans le repère du port. */
    private record Plot(int minU, int minV, int maxU, int maxV) {
        boolean near(Plot other, int gap) {
            return minU - gap <= other.maxU && maxU + gap >= other.minU
                && minV - gap <= other.maxV && maxV + gap >= other.minV;
        }
    }

    private final Archipelago world;
    private final PortSite site;
    private final int quarter;
    private final Map<Cell, Integer> heights = new HashMap<>();
    private final List<Placed> pieces = new ArrayList<>();
    private final List<Plot> taken = new ArrayList<>();
    private final Set<Cell> street = new HashSet<>();
    private final Set<Cell> deck = new HashSet<>();
    private final List<Cell> piles = new ArrayList<>();
    private final List<Cell> deckLamps = new ArrayList<>();
    private final List<Cell> streetLamps = new ArrayList<>();

    private TownPlan(Archipelago world, PortSite site) {
        this.world = world;
        this.site = site;
        quarter = site.seaX() == 1 ? 0 : site.seaZ() == 1 ? 1 : site.seaX() == -1 ? 2 : 3;
    }

    public static TownPlan of(Archipelago world, Harbour harbour) {
        TownPlan plan = new TownPlan(world, world.isle(harbour).port());
        plan.draw(harbour);
        return plan;
    }

    public List<Placed> pieces() {
        return List.copyOf(pieces);
    }

    /** Les cases de rue, là où il y a de la terre et rien de bâti. */
    public Set<Cell> street() {
        return Set.copyOf(street);
    }

    /** Le plancher du quai et du ponton, au-dessus de l'eau, à hauteur {@link #DECK}. */
    public Set<Cell> deck() {
        return Set.copyOf(deck);
    }

    /** Sous ces cases du plancher, un pieu descend jusqu'au fond. */
    public List<Cell> piles() {
        return List.copyOf(piles);
    }

    public List<Cell> deckLamps() {
        return List.copyOf(deckLamps);
    }

    public List<Cell> streetLamps() {
        return List.copyOf(streetLamps);
    }

    /** Où l'on débarque en arrivant : sur le ponton, le port et son tableau devant soi. */
    public static Cell landing(PortSite site) {
        return new Cell(site.x() + 14 * site.seaX(), site.z() + 14 * site.seaZ());
    }

    // ------------------------------------------------------------------ le dessin

    private void draw(Harbour harbour) {
        taken.add(new Plot(-3, -QUAY_HALF, PIER, QUAY_HALF));       // le quai et le ponton
        taken.add(new Plot(-30, -3, 0, 3));                        // la grand-rue
        taken.add(new Plot(-PortSite.FLAG - MAST_CLEAR, -MAST_CLEAR,
            -PortSite.FLAG + MAST_CLEAR, MAST_CLEAR));             // le pied du mât
        waterfront();

        // De part et d'autre de la grand-rue, puis autour du mât, puis derrière.
        build(TownPiece.TAVERNE, -21, -17, 1);
        build(TownPiece.ENTREPOT, -17, 5, 3);
        build(TownPiece.FORGE, -28, 5, 3);
        build(TownPiece.ETAL_A, -29, -9, 1);
        build(TownPiece.ETAL_B, -37, 9, 3);
        build(TownPiece.PUITS, -46, -2, 0);
        build(TownPiece.MAISON_A, -39, -18, 1);
        build(TownPiece.MAISON_B, -48, 9, 3);
        build(TownPiece.MAISON_C, -59, -13, 0);
        build(TownPiece.MAISON_A, -60, 2, 0);
        build(TownPiece.MAISON_B, -18, -32, 1);
        build(TownPiece.MAISON_C, -17, 23, 3);

        int side = cape(TownPiece.PHARE, 0, 2);
        if (harbour == Harbour.BRAISE) {
            slipway(side);
            moor(TownPiece.NAVIRE_BRAISE, 60, side);
        } else {
            // Sur l'autre pointe si elle porte, sinon à côté du phare.
            if (side == 0 || cape(TownPiece.BATTERIE, -side, 0) == 0) {
                cape(TownPiece.BATTERIE, 0, 0);
            }
            moor(TownPiece.NAVIRE_GALET, 59, side);
        }
        streets();
    }

    private void waterfront() {
        for (int u = 1; u <= PIER; u++) {
            int half = u <= QUAY ? QUAY_HALF : PIER_HALF;
            for (int v = -half; v <= half; v++) {
                Cell cell = world(u, v);
                if (height(u, v) >= DECK) {
                    continue; // la rive est déjà là
                }
                deck.add(cell);
                boolean edge = u <= QUAY ? u == QUAY && Math.abs(v) % 4 == 0 : Math.abs(v) == half && u % 5 == 4;
                if (edge) {
                    piles.add(cell);
                }
            }
        }
        for (int u : new int[] {9, 19, PIER}) {
            deckLamps.add(world(u, u == 9 || u == PIER ? -PIER_HALF : PIER_HALF));
        }
        deckLamps.add(world(PIER, PIER_HALF));
        // La grue se tient sur le quai, son bras vers l'eau.
        place(TownPiece.GRUE, 2, 8, 0, DECK);
    }

    /** Pose un bâtiment au plus près de la place voulue, là où le sol le porte. */
    private void build(TownPiece piece, int minU, int minV, int turn) {
        Plot best = null;
        double bestScore = Double.MAX_VALUE;
        for (int du = -REACH; du <= REACH; du += 2) {
            for (int dv = -REACH; dv <= REACH; dv += 2) {
                Plot plot = plot(piece, minU + du, minV + dv, turn);
                int slope = free(plot, 2) ? slope(plot) : -1;
                double score = Math.hypot(du, dv) + 5 * slope;
                if (slope >= 0 && slope <= STEEPEST && score < bestScore) {
                    bestScore = score;
                    best = plot;
                }
            }
        }
        if (best != null) {
            settle(piece, best, turn);
        }
    }

    /**
     * Pose un ouvrage sur une pointe, le plus au large possible.
     *
     * @param side −1 ou 1 pour imposer un bord, 0 pour laisser choisir
     * @return le bord retenu, 0 si aucune pointe ne convient
     */
    private int cape(TownPiece piece, int side, int turn) {
        Plot best = null;
        double bestScore = -Double.MAX_VALUE;
        for (int u = -50; u <= 66; u += 2) {
            for (int v = -70; v <= 60; v += 2) {
                if (side != 0 && Integer.signum(v) != side || Math.abs(v + piece.width() / 2) < 20) {
                    continue;
                }
                Plot plot = plot(piece, u, v, turn);
                int slope = free(plot, 2) ? slope(plot) : -1;
                double score = u - 0.5 * Math.abs(v + piece.width() / 2) - 3 * slope;
                if (slope >= 0 && slope <= STEEPEST && score > bestScore) {
                    bestScore = score;
                    best = plot;
                }
            }
        }
        if (best == null) {
            return 0;
        }
        settle(piece, best, turn);
        return best.minV > 0 ? 1 : -1;
    }

    /** Le chantier : une cale à terre, l'eau à quelques pas de l'étrave. */
    private void slipway(int lighthouse) {
        Plot best = null;
        double bestScore = Double.MAX_VALUE;
        for (int u = -24; u <= 34; u++) {
            for (int v = -76; v <= 66; v += 2) {
                Plot plot = plot(TownPiece.CHANTIER, u, v, 0);
                int middle = v + TownPiece.CHANTIER.width() / 2;
                if (Math.abs(middle) < 18 || height(plot.maxU + 9, middle) >= Archipelago.WATER_TOP
                        || !free(plot, 2)) {
                    continue;
                }
                int slope = slope(plot);
                double score = Math.abs(middle) + 5 * slope + (Integer.signum(middle) == lighthouse ? 6 : 0);
                if (slope >= 0 && slope <= STEEPEST && score < bestScore) {
                    bestScore = score;
                    best = plot;
                }
            }
        }
        if (best != null) {
            settle(TownPiece.CHANTIER, best, 0);
        }
    }

    /** Amarre le grand voilier d'un côté du ponton ; l'autre côté reste à qui arrive. */
    private void moor(TownPiece piece, int y, int lighthouse) {
        for (int off = 15; off <= 24; off++) {
            for (int u = 10; u <= 34; u += 2) {
                for (int side : lighthouse > 0 ? new int[] {-1, 1} : new int[] {1, -1}) {
                    Plot plot = plot(piece, u, side > 0 ? off : -off - piece.width() + 1, 0);
                    if (free(plot, 0) && afloat(plot)) {
                        settle(piece, plot, 0, y);
                        return;
                    }
                }
            }
        }
    }

    private boolean afloat(Plot plot) {
        for (int u = plot.minU; u <= plot.maxU; u++) {
            for (int v = plot.minV; v <= plot.maxV; v++) {
                if (height(u, v) > Archipelago.WATER_TOP - MOORING) {
                    return false;
                }
            }
        }
        return true;
    }

    private void streets() {
        for (int u = -PortSite.FLAG + 5; u <= 0; u++) {
            for (int v = -2; v <= 2; v++) {
                pave(u, v);
            }
        }
        // Le tour du mât, puis la ruelle du puits.
        for (int u = -PortSite.FLAG - 6; u <= -PortSite.FLAG + 6; u++) {
            for (int v = -6; v <= 6; v++) {
                double off = Math.hypot(u + PortSite.FLAG, v);
                if (off >= 4 && off <= 6.2) {
                    pave(u, v);
                }
            }
        }
        List<Plot> built = List.copyOf(taken);
        for (int i = 0; i < pieces.size(); i++) {
            Placed placed = pieces.get(i);
            Plot plot = built.get(3 + i);
            if (placed.piece() != TownPiece.GRUE && !placed.piece().name().startsWith("NAVIRE")) {
                lane(plot, Math.floorMod(placed.quarter() - quarter, 4));
            }
        }
        for (int u = -8; u >= -26; u -= 9) {
            for (int v : new int[] {-3, 3}) {
                if (height(u, v) >= DECK) {
                    streetLamps.add(world(u, v));
                }
            }
        }
    }

    /** De la porte à la grand-rue, en deux lignes droites. */
    private void lane(Plot plot, int turn) {
        int u = turn == 0 ? plot.maxU + 1 : turn == 2 ? plot.minU - 1 : (plot.minU + plot.maxU) / 2;
        int v = turn == 1 ? plot.maxV + 1 : turn == 3 ? plot.minV - 1 : (plot.minV + plot.maxV) / 2;
        // Ce qui est au bord de l'eau rejoint le quai ; ce qui est derrière le mât, la place du puits.
        int knee = u > -3 ? -3 : u < -40 ? -41 : u;
        for (int step = Integer.signum(knee - u); u != knee; u += step) {
            pave(u, v);
            pave(u, v + 1);
        }
        for (int step = -Integer.signum(v); v != 0; v += step) {
            pave(u, v);
            pave(u + 1, v);
        }
        if (knee == -41) {
            for (; u <= -PortSite.FLAG - 5; u++) {
                pave(u, 0);
                pave(u, 1);
            }
        }
    }

    private void pave(int u, int v) {
        Cell cell = world(u, v);
        if (height(u, v) >= DECK && Math.hypot(u + PortSite.FLAG, v) >= 3
                && pieces.stream().noneMatch(p -> p.covers(cell.x, cell.z))) {
            street.add(cell);
        }
    }

    // ------------------------------------------------------------------ mesurer et poser

    private static Plot plot(TownPiece piece, int minU, int minV, int turn) {
        boolean across = turn % 2 == 1;
        return new Plot(minU, minV, minU + (across ? piece.width() : piece.depth()) - 1,
            minV + (across ? piece.depth() : piece.width()) - 1);
    }

    private boolean free(Plot plot, int gap) {
        return taken.stream().noneMatch(other -> plot.near(other, gap));
    }

    /** L'écart de hauteur sous une pièce, ou −1 si elle aurait un pied dans l'eau. */
    private int slope(Plot plot) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int u = plot.minU; u <= plot.maxU; u++) {
            for (int v = plot.minV; v <= plot.maxV; v++) {
                int height = height(u, v);
                if (height < DECK) {
                    return -1;
                }
                low = Math.min(low, height);
                high = Math.max(high, height);
            }
        }
        return high - low;
    }

    private void settle(TownPiece piece, Plot plot, int turn) {
        int[] heights = new int[(plot.maxU - plot.minU + 1) * (plot.maxV - plot.minV + 1)];
        int n = 0;
        for (int u = plot.minU; u <= plot.maxU; u++) {
            for (int v = plot.minV; v <= plot.maxV; v++) {
                heights[n++] = height(u, v);
            }
        }
        Arrays.sort(heights);
        settle(piece, plot, turn, heights[n / 2]);
    }

    private void settle(TownPiece piece, Plot plot, int turn, int y) {
        place(piece, plot.minU, plot.minV, turn, y);
    }

    private void place(TownPiece piece, int minU, int minV, int turn, int y) {
        Plot plot = plot(piece, minU, minV, turn);
        taken.add(plot);
        Cell origin = switch (turn) {
            case 0 -> world(plot.minU, plot.minV);
            case 1 -> world(plot.maxU, plot.minV);
            case 2 -> world(plot.maxU, plot.maxV);
            default -> world(plot.minU, plot.maxV);
        };
        Cell a = world(plot.minU, plot.minV);
        Cell b = world(plot.maxU, plot.maxV);
        pieces.add(new Placed(piece, origin.x, y, origin.z, (turn + quarter) % 4,
            Math.min(a.x, b.x), Math.min(a.z, b.z), Math.max(a.x, b.x), Math.max(a.z, b.z)));
    }

    private Cell world(int u, int v) {
        return new Cell(site.x() + u * site.seaX() - v * site.seaZ(),
            site.z() + u * site.seaZ() + v * site.seaX());
    }

    private int height(int u, int v) {
        return heights.computeIfAbsent(world(u, v), cell -> world.at(cell.x, cell.z).height());
    }

    /** La pièce de ce genre, s'il y en a une. */
    public Optional<Placed> find(TownPiece piece) {
        return pieces.stream().filter(placed -> placed.piece() == piece).findFirst();
    }
}
