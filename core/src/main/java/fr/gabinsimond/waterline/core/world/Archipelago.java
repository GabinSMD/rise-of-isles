package fr.gabinsimond.waterline.core.world;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * Le monde de jeu : douze îles à prendre, des îlots, et la mer entre elles. Tout vient de la graine,
 * et chaque colonne se calcule seule : le générateur du jeu et le dessinateur de cartes posent les
 * mêmes questions et reçoivent les mêmes réponses.
 */
public final class Archipelago {

    /** Celui de Minecraft : la première case d'air au-dessus de l'eau. */
    public static final int SEA_LEVEL = 63;

    /** Le dernier bloc d'eau. */
    public static final int WATER_TOP = SEA_LEVEL - 1;

    /**
     * Du centre au bord du monde. À 3 blocs par seconde, la vitesse mesurée du navire d'essai, le
     * monde se traverse en vingt minutes et l'île voisine est à quelques minutes.
     */
    public static final int WORLD_RADIUS = 1650;

    /** Eau libre entre deux îles, au plus étroit. */
    public static final int STRAIT = 160;

    /** Profondeur creusée devant les quais. Le navire d'essai cale trois blocs. */
    static final int PORT_DEPTH = 11;

    private static final int CENTRES = 1320;
    private static final int CROSSING_MIN = 620;
    private static final int CROSSING_MAX = 860;
    /** Les fonds d'une île descendent encore sur cette distance après sa dernière terre. */
    private static final int SKIRT = 180;
    private static final int ISLETS = 16;

    /** Le cratère d'un volcan, puis le pied de son bourrelet, en rayons d'île. */
    private static final double CRATER = 0.17;
    private static final double CRATER_FOOT = 0.29;
    private static final int CRATER_MARGIN = 14;

    /** Plus haut, une grotte couperait un sommet de sa montagne. */
    private static final int CAVES_TOP = SEA_LEVEL + 22;

    private static final int PAD_BACK = 41;
    private static final int PAD_SIDE = 30;
    private static final int PAD_BLEND = 26;
    private static final int CHANNEL = 230;

    /** Un rocher ou un banc de sable, sans nom et sans maître. */
    record Islet(int x, int z, int radius, boolean rocky) {}

    private final long seed;
    private final Noise coast;
    private final Noise relief;
    private final Noise detail;
    private final Noise floor;
    private final Noise plants;
    private final Noise caveA;
    private final Noise caveB;
    private final List<Isle> isles;
    private final List<Islet> islets;

    public Archipelago(long seed) {
        this.seed = seed;
        coast = new Noise(seed, 1);
        relief = new Noise(seed, 2);
        detail = new Noise(seed, 3);
        floor = new Noise(seed, 4);
        plants = new Noise(seed, 5);
        caveA = new Noise(seed, 6);
        caveB = new Noise(seed, 7);
        Random random = new Random(Noise.mix(seed));
        isles = List.copyOf(place(random));
        islets = List.copyOf(scatter(random));
    }

    public long seed() {
        return seed;
    }

    /** Les douze îles, dans l'ordre de {@link IsleName}. */
    public List<Isle> isles() {
        return isles;
    }

    public Isle isle(IsleName name) {
        return isles.get(name.ordinal());
    }

    List<Islet> islets() {
        return islets;
    }

    /** L'île dont ce point occupe les eaux ou les terres. */
    public Optional<Isle> watersAt(double x, double z) {
        for (Isle isle : isles) {
            if (isle.holds(x, z)) {
                return Optional.of(isle);
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ placer

    private List<Isle> place(Random random) {
        while (true) {
            Map<IsleName, Isle> placed = new EnumMap<>(IsleName.class);
            for (IsleName name : IsleName.values()) {
                Isle isle = tryPlace(random, name, placed);
                if (isle == null) {
                    break;
                }
                placed.put(name, isle);
            }
            if (placed.size() < IsleName.values().length) {
                continue;
            }
            List<Isle> settled = new ArrayList<>();
            for (Isle isle : placed.values()) {
                PortSite port = harbour(isle);
                if (port != null) {
                    settled.add(new Isle(isle.name(), isle.x(), isle.z(), isle.radius(), port));
                }
            }
            if (settled.size() == placed.size()) {
                return settled;
            }
        }
    }

    private static Isle tryPlace(Random random, IsleName name, Map<IsleName, Isle> placed) {
        IsleRank rank = name.rank();
        for (int attempt = 0; attempt < 400; attempt++) {
            int radius = rank.smallest + random.nextInt(rank.largest - rank.smallest + 1);
            double angle = random.nextDouble() * 2 * Math.PI;
            double far = Math.sqrt(random.nextDouble()) * (CENTRES - radius);
            // Les deux premiers ports restent au milieu : on y arrive, et on en part partout.
            if (name == IsleName.BRAISE) {
                far *= 0.35;
            }
            Isle isle = new Isle(name, (int) Math.round(StrictMath.cos(angle) * far),
                (int) Math.round(StrictMath.sin(angle) * far), radius, null);
            if (fits(isle, placed)) {
                return isle;
            }
        }
        return null;
    }

    private static boolean fits(Isle isle, Map<IsleName, Isle> placed) {
        for (Isle other : placed.values()) {
            if (distance(isle, other) < isle.reach() + other.reach() + STRAIT) {
                return false;
            }
        }
        if (isle.name() == IsleName.GALET) {
            double crossing = distance(isle, placed.get(IsleName.BRAISE));
            return crossing >= CROSSING_MIN && crossing <= CROSSING_MAX;
        }
        return true;
    }

    static double distance(Isle a, Isle b) {
        return length(a.x() - b.x(), a.z() - b.z());
    }

    /**
     * La place du port, ou {@code null} si aucune des quatre côtes ne convient.
     *
     * <p>Il s'ouvre vers le milieu du monde quand la côte le permet : c'est là que sont les
     * autres.
     */
    private PortSite harbour(Isle isle) {
        PortSite best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int[] sea : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            // Les abords du port débordent de la côte : la portée de l'île les contient aussi.
            int edge = isle.reach() - 28;
            while (edge > 0 && coastline(isle, isle.x() + sea[0] * edge, isle.z() + sea[1] * edge) <= 0) {
                edge--;
            }
            // En retrait de la côte : les deux pointes abritent la crique.
            int board = edge - 16;
            // Le terrain du port ne mord jamais sur un cratère : la côte doit en être assez loin.
            if (isle.name().kind() == IsleKind.VOLCAN
                    && board - PortSite.FLAG - 4 < CRATER_FOOT * isle.radius() + CRATER_MARGIN) {
                continue;
            }
            double inward = -(isle.x() * sea[0] + isle.z() * sea[1]) / (double) CENTRES;
            double score = inward + 0.5 * edge / isle.radius();
            if (score > bestScore) {
                bestScore = score;
                best = new PortSite(isle.x() + sea[0] * board, isle.z() + sea[1] * board,
                    sea[0], sea[1]);
            }
        }
        return best;
    }

    private List<Islet> scatter(Random random) {
        List<Islet> found = new ArrayList<>();
        for (int attempt = 0; attempt < 2000 && found.size() < ISLETS; attempt++) {
            double angle = random.nextDouble() * 2 * Math.PI;
            double far = Math.sqrt(random.nextDouble()) * (WORLD_RADIUS - 130);
            Islet islet = new Islet((int) Math.round(StrictMath.cos(angle) * far),
                (int) Math.round(StrictMath.sin(angle) * far), 13 + random.nextInt(20),
                random.nextBoolean());
            if (isolated(islet, found)) {
                found.add(islet);
            }
        }
        return found;
    }

    private boolean isolated(Islet islet, List<Islet> others) {
        for (Isle isle : isles) {
            if (length(islet.x - isle.x(), islet.z - isle.z()) < isle.reach() + 90) {
                return false;
            }
            double outward = isle.port().outward(islet.x, islet.z);
            if (outward > 0 && outward < 600 && isle.port().aside(islet.x, islet.z) < 110) {
                return false; // jamais devant la sortie d'un port
            }
        }
        for (Islet other : others) {
            if (length(islet.x - other.x, islet.z - other.z) < 260) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ le relief

    /**
     * Position par rapport à la côte, en rayons d'île : 0 sur le rivage, 1 au centre, négatif en mer.
     */
    private double coastline(Isle isle, double x, double z) {
        double dx = x - isle.x();
        double dz = z - isle.z();
        double away = length(dx, dz) / isle.radius();
        // Une île est plus longue que large, chacune à sa façon.
        double turn = isle.name().ordinal() * 2.4 + (seed & 1023) * 0.0061;
        double along = (dx * StrictMath.cos(turn) + dz * StrictMath.sin(turn)) / isle.radius();
        double stretched = Math.sqrt(Math.max(0, 1.28 * away * away - 0.56 * along * along));
        double shape = 0.62 * coast.fractal(x / 95, z / 95, 2) + 0.24 * coast.fractal(x / 34, z / 34, 2);
        double inland = 1 - stretched + shape;
        // Le garde-fou de la portée ne coupe que la terre : plus loin, les fonds gardent leur dessin.
        return Math.min(inland, Math.max(6 * (1.42 - away), -0.3));
    }

    /** La colonne en ce point. */
    public Terrain at(int x, int z) {
        double height = SEA_LEVEL - 40 + 8 * floor.fractal(x / 170.0, z / 170.0, 2)
            + 2 * floor.at(x / 33.0, z / 33.0);
        double shore = -1000;
        Isle owner = null;
        double crater = Double.NaN;
        boolean port = false;

        for (Isle isle : isles) {
            double away = length(x - isle.x(), z - isle.z());
            if (away > isle.reach() + SKIRT) {
                continue;
            }
            double inland = coastline(isle, x, z);
            double local = inland >= 0 ? land(isle, inland, x, z) : seabed(isle, inland, x, z);
            if (local > height) {
                height = local;
            }
            if (inland * isle.radius() > shore) {
                shore = inland * isle.radius();
                owner = isle;
            }
            if (isle.name().kind() == IsleKind.VOLCAN) {
                // Le cône naît du cratère, pas de la côte : aussi tordue soit-elle, il reste rond.
                double rim = rim(isle);
                double hole = away / (CRATER * isle.radius());
                double down = (away / isle.radius() - CRATER) / 0.62;
                if (hole < 1) {
                    height = rim - 17 * (1 - hole * hole);
                    if (height < rim - 8) {
                        crater = rim - 8;
                    }
                } else if (down < 1) {
                    double cone = SEA_LEVEL + (rim - SEA_LEVEL) * Math.pow(1 - down, 1.7);
                    height = Math.max(height, cone + 5 * smooth(0.1, 0.4, down) * (1 - down)
                        * detail.fractal(x / 19.0, z / 19.0, 2));
                }
                // Une crête ébréchée, qui ne descend jamais sous le bourrelet.
                height += 9 * smooth(0.8, 1.05, hole) * (1 - smooth(1.05, 1.6, hole))
                    * Math.max(0, detail.at(x / 11.0, z / 11.0));
            }
        }
        for (Islet islet : islets) {
            double away = length(x - islet.x, z - islet.z);
            if (away < islet.radius * 2 + 90) {
                double inland = 1 - away / islet.radius + 0.5 * coast.fractal(x / 24.0, z / 24.0, 2);
                double local = inland < 0
                    ? WATER_TOP - 1 - 48 * smooth(0, 90, -inland * islet.radius)
                    : WATER_TOP + Math.min(2, inland * 6)
                        + (islet.rocky ? 26 * Math.pow(inland, 1.5) * (0.7 + detail.at(x / 9.0, z / 9.0)) : 0);
                height = Math.max(height, local);
                if (inland * islet.radius > shore) {
                    shore = inland * islet.radius;
                    owner = null;
                }
            }
        }
        if (owner != null) {
            double pad = padAt(owner, x, z);
            height = lerp(pad, height, SEA_LEVEL);
            port = pad > 0.55;
        }
        for (Isle isle : isles) {
            double basin = basinAt(isle, x, z);
            if (basin > 0) {
                height = Math.min(height, lerp(basin, height, WATER_TOP - PORT_DEPTH));
                port |= basin > 0.55;
            }
        }
        if (owner != null && owner.name().kind() == IsleKind.ATOLL) {
            height = Math.min(height, pass(owner, x, z, height));
        }
        int top = (int) Math.floor(height + 0.5);
        boolean lava = !Double.isNaN(crater);
        return new Terrain(top, owner, shore, port, lava, lava ? (int) crater : WATER_TOP);
    }

    private static double rim(Isle isle) {
        return SEA_LEVEL + 0.42 * isle.radius();
    }

    private double land(Isle isle, double inland, int x, int z) {
        double radius = isle.radius();
        double beach = WATER_TOP + 2.4 * Math.min(1, inland * radius / 9);
        double broad = relief.fractal(x / 74.0, z / 74.0, 3);
        double fine = detail.fractal(x / 23.0, z / 23.0, 2);
        return switch (isle.name().kind()) {
            case VOLCAN -> beach + 7 * smooth(0.06, 0.3, inland)
                + 9 * smooth(0.1, 0.5, inland) * Math.max(-0.6, broad) + 2.5 * smooth(0.05, 0.3, inland) * fine;
            case FALAISES -> beach + (13 + 0.07 * radius) * smooth(0.03, 0.12, inland + 0.06 * fine)
                + 15 * smooth(0.46, 0.54, inland + 0.3 * broad)
                + 5 * smooth(0.12, 0.5, inland) * (broad + 0.4 * fine);
            case JUNGLE -> beach + 0.46 * radius * Math.pow(smooth(0.04, 1.05, inland), 1.3)
                * (0.55 + 0.9 * (1 - Math.min(1, 2.2 * Math.abs(broad)))) + 3 * smooth(0.05, 0.3, inland) * fine;
            case COLLINES -> beach + smooth(0.05, 0.45, inland) * (9 + 17 * broad + 2.5 * fine);
            case SAVANE -> beach + smooth(0.05, 0.4, inland) * (4 + 7 * broad + 1.5 * fine);
            case ATOLL -> {
                // L'anneau, puis le lagon : la mer reprend au-delà d'une bande de sable.
                double inner = 0.40 - inland;
                yield inner >= 0 ? WATER_TOP + 2.4 * Math.min(1, Math.min(inland, inner) * radius / 9)
                        + 2.5 * smooth(0.06, 0.18, Math.min(inland, inner)) * (1 + fine)
                    : WATER_TOP - 6 * smooth(0, 0.18, -inner) + fine;
            }
            case MARAIS -> WATER_TOP + 0.6 + 2.6 * detail.fractal(x / 15.0, z / 15.0, 2)
                + 2 * smooth(0.5, 0.9, inland);
            case AIGUILLES -> beach + smooth(0.04, 0.2, inland) * (3 + 3 * fine)
                + smooth(0.08, 0.35, inland)
                * 62 * Math.pow(Math.max(0, detail.at(x / 29.0, z / 29.0) - 0.12), 0.75);
        };
    }

    private double seabed(Isle isle, double inland, int x, int z) {
        double off = -inland * isle.radius();
        double steep = switch (isle.name().kind()) {
            case FALAISES, AIGUILLES -> 3 * smooth(0, 6, off);
            default -> 0;
        };
        double depth = 0.6 + steep + 7 * smooth(2, 40, off) + 42 * smooth(58, 168, off)
            + 1.4 * smooth(4, 14, off) * detail.at(x / 13.0, z / 13.0);
        return WATER_TOP - depth;
    }

    /** Le plat est entier autour du tableau et du mât ; au-delà, son bord suit le terrain. */
    private double padAt(Isle isle, int x, int z) {
        double outward = isle.port().outward(x, z);
        double back = Math.max(Math.max(-PAD_BACK - outward, outward), 0);
        double side = Math.max(isle.port().aside(x, z) - PAD_SIDE, 0);
        double off = length(back, side);
        double pad = off == 0 ? 1
            : 1 - smooth(0, PAD_BLEND, off + 13 * detail.at(x / 21.0, z / 21.0));
        if (isle.name().kind() == IsleKind.VOLCAN) {
            double foot = CRATER_FOOT * isle.radius();
            pad *= smooth(foot, foot + CRATER_MARGIN, length(x - isle.x(), z - isle.z()));
        }
        return pad;
    }

    /** La crique, ses deux pointes, puis le chenal qui s'évase jusqu'à l'eau profonde. */
    private double basinAt(Isle isle, int x, int z) {
        double outward = isle.port().outward(x, z);
        double aside = isle.port().aside(x, z);
        if (outward < 1 || outward > CHANNEL || aside > 80) {
            return 0;
        }
        double half = outward < 26 ? 34 : outward < 46 ? lerp((outward - 26) / 20, 34, 26)
            : 26 + (outward - 46) * 0.15;
        // Des rives découpées, sauf au pied du quai.
        double ragged = 9 * smooth(1, 12, outward) * detail.at(x / 17.0, z / 17.0);
        return 1 - smooth(0, 7, aside - half + ragged);
    }

    /** L'atoll s'ouvre aussi à l'opposé de son port, pour un canot. */
    private double pass(Isle isle, int x, int z, double height) {
        PortSite port = isle.port();
        if (port.outward(x, z) > port.outward(isle.x(), isle.z())) {
            return height;
        }
        double aside = port.aside(x, z) + 6 * detail.at(x / 17.0, z / 17.0);
        return lerp(1 - smooth(7, 14, aside), height, WATER_TOP - 5);
    }

    // ------------------------------------------------------------------ l'habillage

    /** @param slope le plus grand écart de hauteur avec les quatre colonnes voisines */
    public Ground ground(Terrain here, int x, int z, int slope) {
        IsleKind kind = here.isle() == null ? null : here.isle().name().kind();
        if (here.lava()) {
            return Ground.LAVE;
        }
        if (here.height() < WATER_TOP) {
            if (kind == IsleKind.MARAIS && here.depth() < 5) {
                return Ground.BOUE;
            }
            return here.depth() < 22 + 12 * detail.at(x / 19.0, z / 19.0) ? Ground.FOND_SABLE
                : Ground.FOND_VASE;
        }
        if (here.port()) {
            PortSite site = here.isle().port();
            return site.outward(x, z) >= -7 && site.aside(x, z) <= 26 ? Ground.QUAI
                : Ground.HERBE;
        }
        boolean rocky = kind == IsleKind.FALAISES || kind == IsleKind.AIGUILLES;
        if (slope >= (rocky ? 3 : 4)) {
            return kind == IsleKind.VOLCAN ? Ground.BASALTE : Ground.ROCHE;
        }
        if (kind == null) {
            return here.height() > SEA_LEVEL + 4 ? Ground.ROCHE : Ground.SABLE;
        }
        if (kind == IsleKind.MARAIS) {
            return here.height() <= SEA_LEVEL ? Ground.BOUE : Ground.HERBE;
        }
        if (kind == IsleKind.VOLCAN && here.height() > blackLine(here.isle(), x, z)) {
            return Ground.BASALTE;
        }
        if (beach(here)) {
            return rocky ? Ground.GALETS : Ground.SABLE;
        }
        return Ground.HERBE;
    }

    /** Au-dessus, plus rien ne pousse sur un volcan. */
    private double blackLine(Isle isle, int x, int z) {
        return SEA_LEVEL + 0.17 * isle.radius() + 9 * detail.at(x / 27.0, z / 27.0);
    }

    private static boolean beach(Terrain here) {
        return here.shore() < 14 && here.height() <= SEA_LEVEL + 3
            || here.height() <= SEA_LEVEL;
    }

    public Clime clime(Terrain here, int x, int z) {
        IsleKind kind = here.isle() == null ? null : here.isle().name().kind();
        if (here.port()) {
            return here.height() < WATER_TOP ? Clime.CHENAL : Clime.RIVAGE;
        }
        if (kind == IsleKind.MARAIS && here.height() >= WATER_TOP - 2 && here.shore() > 0) {
            return Clime.MANGROVE;
        }
        if (here.height() < WATER_TOP) {
            return here.depth() <= 14 ? Clime.LAGON : here.depth() <= 32 ? Clime.MER : Clime.LARGE;
        }
        if (kind == null) {
            return here.height() > SEA_LEVEL + 4 ? Clime.RIVAGE_ROCHEUX : Clime.RIVAGE;
        }
        boolean rocky = kind == IsleKind.FALAISES || kind == IsleKind.AIGUILLES;
        if (beach(here)) {
            return rocky ? Clime.RIVAGE_ROCHEUX : Clime.RIVAGE;
        }
        boolean dense = plants.fractal(x / 60.0, z / 60.0, 2) > 0;
        return switch (kind) {
            case VOLCAN -> here.height() > blackLine(here.isle(), x, z) ? Clime.SOMMET
                : dense ? Clime.JUNGLE_CLAIRE : Clime.SAVANE;
            case FALAISES, COLLINES -> dense ? Clime.FORET : Clime.PRAIRIE;
            case JUNGLE -> dense ? Clime.JUNGLE : Clime.JUNGLE_CLAIRE;
            case SAVANE -> Clime.SAVANE;
            case ATOLL -> Clime.JUNGLE_CLAIRE;
            case MARAIS -> Clime.MANGROVE;
            case AIGUILLES -> here.height() > SEA_LEVEL + 14 ? Clime.SOMMET : Clime.JUNGLE_CLAIRE;
        };
    }

    /**
     * Vrai dans une grotte. Elles ne s'ouvrent que sur les pentes : jamais sous l'eau, sous une plage
     * ni sous un port, où elles videraient la mer ou avaleraient un quai.
     */
    public boolean hollow(Terrain here, int x, int y, int z) {
        if (here.port() || here.lava() || here.height() < SEA_LEVEL + 5 || here.shore() < 16
                || y < -40 || y > Math.min(here.height(), CAVES_TOP) || nearCrater(here, x, z)) {
            return false;
        }
        double a = caveA.at(x / 34.0, y / 22.0, z / 34.0);
        if (Math.abs(a) > 0.085) {
            return false;
        }
        return Math.abs(caveB.at(x / 34.0, y / 22.0, z / 34.0)) < 0.085;
    }

    private static boolean nearCrater(Terrain here, int x, int z) {
        Isle isle = here.isle();
        return isle != null && isle.name().kind() == IsleKind.VOLCAN
            && length(x - isle.x(), z - isle.z()) < (CRATER_FOOT + 0.03) * isle.radius();
    }

    // ------------------------------------------------------------------ calcul

    private static double length(double a, double b) {
        return Math.sqrt(a * a + b * b);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double smooth(double from, double to, double value) {
        double t = Math.min(1, Math.max(0, (value - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }
}
