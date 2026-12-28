package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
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
    static final int STEEPEST = 6;

    /** Jusqu'où un bâtiment s'écarte de la place voulue pour trouver un bon sol. */
    private static final int REACH = 90;

    /** Un ouvrage bâti sur la mer descend jusqu'à cette profondeur, comptée depuis le quai. */
    static final int DEEPEST = 14;

    /** Ce qu'un ouvrage bâti sur la mer peut entailler de colline. */
    static final int CUT = 9;

    /** Combien de façons de ranger la ville on essaie. */
    private static final int ATTEMPTS = 8;

    /** Un pas de rue qui monte d'un bloc coûte autant que ce nombre de pas à plat. */
    private static final int CLIMB = 6;

    /** Eau sous un navire amarré, comptée depuis la surface. */
    private static final int MOORING = 6;

    /** La quille d'un navire amarré : ses six premières couches sont sous l'eau. */
    private static final int MOORED = Archipelago.WATER_TOP - 5;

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

    /** Quel essai c'est : chacun range le bourg un peu autrement. */
    private final int attempt;
    /** Les ouvrages restés sans place, et les portes sans rue. */
    private int faults;

    private TownPlan(Archipelago world, PortSite site, int attempt) {
        this.attempt = attempt;
        this.world = world;
        this.site = site;
        quarter = site.seaX() == 1 ? 0 : site.seaZ() == 1 ? 1 : site.seaX() == -1 ? 2 : 3;
    }

    public static TownPlan of(Archipelago world, Harbour harbour) {
        // Sur une île étroite, un ouvrage peut rester sans place ou sans rue : on recommence autrement.
        TownPlan best = null;
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            TownPlan plan = new TownPlan(world, world.isle(harbour).port(), attempt);
            plan.draw(harbour);
            if (best == null || plan.faults < best.faults) {
                best = plan;
            }
            if (best.faults == 0) {
                break;
            }
        }
        return best;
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

        // Les grandes pièces d'abord : les maisons trouvent toujours un coin de terre ensuite.
        int side = offshore(harbour == Harbour.BRAISE ? TownPiece.NID : TownPiece.FORT, 0);
        build(TownPiece.TAVERNE, -44, -46, 1);
        build(TownPiece.ENTREPOT, -50, 4, 3);
        if (harbour == Harbour.BRAISE) {
            beacon(attempt < ATTEMPTS / 2 ? side : -side);
            slipway(side);
        } else {
            build(TownPiece.EGLISE, -100, -17, 0);
            beacon(attempt < ATTEMPTS / 2 ? side : -side);
        }
        // Puis le bourg, de part et d'autre de la grand-rue, autour du mât et derrière.
        build(TownPiece.ETAL_A, -20, -16, 1);
        build(TownPiece.ETAL_B, -36, 6, 3);
        build(TownPiece.PUITS, -60, -7, 0);
        build(TownPiece.GIBET, -14, 34, 0);
        build(TownPiece.FORGE, -72, 6, 3);
        build(TownPiece.MAISON_F, -36, 40, 3);
        build(TownPiece.MAISON_A, -30, -74, 1);
        build(TownPiece.MAISON_D, -70, 40, 3);
        build(TownPiece.MAISON_B, -64, -32, 1);
        build(TownPiece.MAISON_C, -86, 8, 0);
        build(TownPiece.MAISON_E, -90, -32, 1);

        moor(harbour == Harbour.BRAISE ? TownPiece.NAVIRE_BRAISE : TownPiece.NAVIRE_GALET, MOORED, side);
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
        place(TownPiece.GRUE, 2, 6, 0, DECK);
    }

    /** Pose un bâtiment au plus près de la place voulue, là où le sol le porte. */
    private void build(TownPiece piece, int minU, int minV, int turn) {
        if (attempt % 2 == 1) {
            minV = -minV - (turn % 2 == 1 ? piece.depth() : piece.width());  // le bourg en miroir
        }
        minU -= 12 * (attempt / 2);
        // Si rien ne convient de ce côté, la façade regarde ailleurs, puis on se serre.
        for (int other = 0; other < 8; other++) {
            if (settleNear(piece, minU, minV, (turn + other) % 4, other < 4 ? 2 : 1)) {
                return;
            }
        }
        faults++;
    }

    private boolean settleNear(TownPiece piece, int minU, int minV, int turn, int gap) {
        Plot best = null;
        double bestScore = Double.MAX_VALUE;
        for (int du = -REACH; du <= REACH; du += 2) {
            for (int dv = -REACH; dv <= REACH; dv += 2) {
                Plot plot = plot(piece, minU + du, minV + dv, turn);
                int slope = free(plot, gap) ? slope(plot) : -1;
                double score = Math.hypot(du, dv) + 5 * slope;
                if (slope >= 0 && slope <= STEEPEST && score < bestScore) {
                    bestScore = score;
                    best = plot;
                }
            }
        }
        if (best == null) {
            return false;
        }
        settle(piece, best, turn);
        return true;
    }

    /** Le phare va sur l'autre pointe, ou les pieds dans l'eau, ou à défaut du même côté que le grand ouvrage. */
    private void beacon(int taken) {
        if (!cape(TownPiece.PHARE, -taken, 2) && offshore(TownPiece.PHARE, -taken) == 0
                && !cape(TownPiece.PHARE, 0, 2) && offshore(TownPiece.PHARE, 0) == 0) {
            faults++;
        }
    }

    /**
     * Pose un ouvrage sur une pointe, le plus au large possible.
     *
     * @param side −1 ou 1 pour imposer un bord, 0 pour laisser choisir
     * @return faux si aucune pointe ne convient
     */
    private boolean cape(TownPiece piece, int side, int turn) {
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
            return false;
        }
        settle(piece, best, turn);
        return true;
    }

    /**
     * Pose un grand ouvrage à cheval sur le rivage, la porte vers la ville et les fondations dans la mer.
     *
     * @param side −1 ou 1 pour imposer un bord, 0 pour laisser choisir
     * @return le bord retenu, −1 ou 1 ; 0 s'il n'a sa place nulle part
     */
    private int offshore(TownPiece piece, int side) {
        Plot best = null;
        double bestScore = -Double.MAX_VALUE;
        for (int u = -piece.depth(); u <= 60; u += 3) {
            for (int v = -110; v <= 110 - piece.width(); v += 3) {
                if (side != 0 && Integer.signum(v) != side) {
                    continue;
                }
                Plot plot = plot(piece, u, v, 2);
                // Le chenal reste ouvert, et la ville garde le quai.
                if (plot.maxU > 0 && plot.minV < 34 && plot.maxV > -34 || !free(plot, 3)) {
                    continue;
                }
                double score = footing(plot) - 0.7 * Math.abs(v + piece.width() / 2.0);
                if (score > bestScore) {
                    bestScore = score;
                    best = plot;
                }
            }
        }
        if (best == null) {
            return 0;
        }
        settle(piece, best, 2, seat(best));
        return best.minV > 0 ? 1 : -1;
    }

    /** Ce que vaut une place à cheval sur le rivage : moitié terre, moitié mer. −∞ si rien n'y tient. */
    private double footing(Plot plot) {
        int land = 0;
        int all = 0;
        int seat = seat(plot);
        for (int u = plot.minU; u <= plot.maxU; u += 2) {
            for (int v = plot.minV; v <= plot.maxV; v += 2) {
                int height = height(u, v);
                if (height < DECK - DEEPEST || height > seat + CUT) {
                    return Double.NEGATIVE_INFINITY;
                }
                land += height >= DECK ? 1 : 0;
                all++;
            }
        }
        int door = height(plot.minU - 1, (plot.minV + plot.maxV) / 2);
        if (door < DECK || Math.abs(door - seat) > STEEPEST) {
            return Double.NEGATIVE_INFINITY;
        }
        return -60 * Math.abs((double) land / all - 0.5);
    }

    /** Le niveau d'un tel ouvrage : celui du terrain devant sa porte, sans jamais descendre dans l'eau. */
    private int seat(Plot plot) {
        int door = height(plot.minU - 1, (plot.minV + plot.maxV) / 2);
        return Math.max(DECK, Math.min(door, DECK + 4));
    }

    /** Le chantier : une cale à terre, l'eau à quelques pas de l'étrave. */
    private void slipway(int landmark) {
        Plot best = null;
        double bestScore = Double.MAX_VALUE;
        for (int u = -44; u <= 40; u++) {
            for (int v = -120; v <= 104; v += 2) {
                Plot plot = plot(TownPiece.CHANTIER, u, v, 0);
                int middle = v + TownPiece.CHANTIER.width() / 2;
                if (Math.abs(middle) < 18 || height(plot.maxU + 9, middle) >= Archipelago.WATER_TOP
                        || !free(plot, 2)) {
                    continue;
                }
                int slope = slope(plot);
                double score = Math.abs(middle) + 5 * slope + (Integer.signum(middle) == landmark ? 6 : 0);
                if (slope >= 0 && slope <= STEEPEST && score < bestScore) {
                    bestScore = score;
                    best = plot;
                }
            }
        }
        if (best != null) {
            settle(TownPiece.CHANTIER, best, 0);
        } else if (!cape(TownPiece.CHANTIER, 0, 0)) {
            build(TownPiece.CHANTIER, -30, 40, 0);
        }
    }

    /** Amarre le grand voilier d'un côté du ponton ; l'autre côté reste à qui arrive. */
    private void moor(TownPiece piece, int y, int landmark) {
        for (int off = 15; off <= 32; off++) {
            for (int u = 10; u <= 40; u += 2) {
                for (int side : landmark > 0 ? new int[] {-1, 1} : new int[] {1, -1}) {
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
        for (Placed placed : pieces) {
            if (placed.piece().ashore()) {
                lane(placed);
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

    /**
     * De la porte à la rue la plus proche, par le chemin le plus doux : on contourne les maisons et les
     * buttes, et les ruelles serpentent comme dans une vieille ville.
     */
    private void lane(Placed placed) {
        int dx = switch (placed.quarter()) { case 0 -> 1; case 2 -> -1; default -> 0; };
        int dz = switch (placed.quarter()) { case 1 -> 1; case 3 -> -1; default -> 0; };
        Cell door = new Cell(
            dx > 0 ? placed.maxX() + 1 : dx < 0 ? placed.minX() - 1 : (placed.minX() + placed.maxX()) / 2,
            dz > 0 ? placed.maxZ() + 1 : dz < 0 ? placed.minZ() - 1 : (placed.minZ() + placed.maxZ()) / 2);
        record Step(Cell cell, double cost) {}
        PriorityQueue<Step> queue = new PriorityQueue<>(Comparator.comparingDouble(Step::cost));
        Map<Cell, Double> costs = new HashMap<>();
        Map<Cell, Cell> from = new HashMap<>();
        queue.add(new Step(door, 0));
        costs.put(door, 0.0);
        while (!queue.isEmpty()) {
            Step step = queue.poll();
            Cell cell = step.cell;
            if (step.cost > costs.get(cell)) {
                continue;
            }
            if (street.contains(cell)) {
                for (Cell at = cell; at != null; at = from.get(at)) {
                    paveAround(at);
                }
                return;
            }
            for (int[] way : WAYS) {
                Cell next = new Cell(cell.x + way[0], cell.z + way[1]);
                if (!walkable(next)) {
                    continue;
                }
                double cost = step.cost + 1 + CLIMB * Math.abs(height(next) - height(cell))
                    + Math.floorMod(next.x / 4 * 31 + next.z / 4 * 17, 5) * 0.2;
                if (cost < costs.getOrDefault(next, LANE)) {
                    costs.put(next, cost);
                    from.put(next, cell);
                    queue.add(new Step(next, cost));
                }
            }
        }
        faults++;
    }

    private static final int[][] WAYS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Au-delà de ce prix, une ruelle n'arrive nulle part. */
    private static final double LANE = 2000;

    private boolean walkable(Cell cell) {
        return height(cell) >= DECK && pieces.stream().noneMatch(piece -> piece.covers(cell.x, cell.z));
    }

    private void paveAround(Cell cell) {
        for (int x = cell.x; x <= cell.x + 1; x++) {
            for (int z = cell.z; z <= cell.z + 1; z++) {
                Cell at = new Cell(x, z);
                if (walkable(at) && Math.hypot(x - site.flagX(), z - site.flagZ()) >= 3) {
                    street.add(at);
                }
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

    /** Une maison se pose au niveau de sa porte : on y entre toujours de plain-pied. */
    private void settle(TownPiece piece, Plot plot, int turn) {
        int u = (plot.minU + plot.maxU) / 2;
        int v = (plot.minV + plot.maxV) / 2;
        settle(piece, plot, turn, switch (turn) {
            case 0 -> height(plot.maxU, v);
            case 1 -> height(u, plot.maxV);
            case 2 -> height(plot.minU, v);
            default -> height(u, plot.minV);
        });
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
        return height(world(u, v));
    }

    private int height(Cell at) {
        return heights.computeIfAbsent(at, cell -> world.at(cell.x, cell.z).height());
    }

    /** La pièce de ce genre, s'il y en a une. */
    public Optional<Placed> find(TownPiece piece) {
        return pieces.stream().filter(placed -> placed.piece() == piece).findFirst();
    }
}
