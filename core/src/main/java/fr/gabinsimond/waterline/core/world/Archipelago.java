package fr.gabinsimond.waterline.core.world;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReferenceArray;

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
     * monde se traverse en quarante minutes et l'île voisine est à quelques minutes.
     */
    public static final int WORLD_RADIUS = 3300;

    /** Eau libre entre deux îles, au plus étroit. */
    public static final int STRAIT = 220;

    /** Profondeur creusée devant les quais. Le navire d'essai cale trois blocs. */
    static final int PORT_DEPTH = 11;

    private static final int CENTRES = 2680;
    private static final int CROSSING_MIN = 1300;
    private static final int CROSSING_MAX = 1750;
    /** Les fonds d'une île descendent encore sur cette distance après sa dernière terre. */
    private static final int SKIRT = 180;
    private static final int ISLETS = 28;

    /** Le cratère d'un volcan, puis le pied de son bourrelet, en rayons d'île. */
    static final double CRATER = 0.12;
    private static final double CRATER_FOOT = 0.19;
    private static final int CRATER_MARGIN = 14;

    /** Où commence le lagon d'un atoll, en rayons d'île depuis la côte. */
    static final double LAGOON = 0.42;

    /** Le lac d'une caldeira, en rayons d'île depuis le centre. */
    static final double LAKE = 0.24;

    /** Plus haut, une grotte couperait un sommet de sa montagne. */
    private static final int CAVES_TOP = SEA_LEVEL + 22;

    /** Autour du tableau et du mât, le sol est ferme et dégagé jusqu'à cette distance. */
    static final int PAD = 9;
    private static final int PAD_BLEND = 26;
    /** Autour du port, les pentes s'adoucissent : la place d'une ville. */
    private static final int TOWN = 60;
    private static final int TOWN_BLEND = 130;
    private static final int CHANNEL = 230;

    /** Un rocher ou un banc de sable, sans nom et sans maître. */
    record Islet(int x, int z, int radius, boolean rocky) {}

    private final long seed;
    private final Noise coast;
    private final Noise detail;
    private final Noise floor;
    private final Noise plants;
    private final Noise caveA;
    private final Noise caveB;
    private final List<Isle> isles;
    private final List<Islet> islets;
    private final AtomicReferenceArray<Upland> uplands =
        new AtomicReferenceArray<>(IsleName.values().length);

    public Archipelago(long seed) {
        this.seed = seed;
        coast = new Noise(seed, 1);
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
            double score = inward + 0.5 * edge / isle.radius()
                + 1.5 * landBehind(isle, isle.x() + sea[0] * (board - 100), isle.z() + sea[1] * (board - 100));
            if (score > bestScore) {
                bestScore = score;
                best = new PortSite(isle.x() + sea[0] * board, isle.z() + sea[1] * board,
                    sea[0], sea[1]);
            }
        }
        return best;
    }

    /** La part de terre autour d'un point : un port se fonde là où une ville tiendrait. */
    private double landBehind(Isle isle, int x, int z) {
        int land = 0;
        for (int dz = -90; dz <= 90; dz += 30) {
            for (int dx = -90; dx <= 90; dx += 30) {
                if (coastline(isle, x + dx, z + dz) > 0) {
                    land++;
                }
            }
        }
        return land / 49.0;
    }

    private List<Islet> scatter(Random random) {
        List<Islet> found = new ArrayList<>();
        for (int attempt = 0; attempt < 2000 && found.size() < ISLETS; attempt++) {
            double angle = random.nextDouble() * 2 * Math.PI;
            double far = Math.sqrt(random.nextDouble()) * (WORLD_RADIUS - 130);
            Islet islet = new Islet((int) Math.round(StrictMath.cos(angle) * far),
                (int) Math.round(StrictMath.sin(angle) * far), 16 + random.nextInt(28),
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
            if (length(islet.x - other.x, islet.z - other.z) < 360) {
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
        double wide = 0.55 * isle.radius();
        double shape = 0.62 * coast.fractal(x / wide, z / wide, 3) + 0.1 * coast.fractal(x / 48, z / 48, 3);
        double inland = 1 - stretched + shape;
        // Le garde-fou de la portée ne coupe que la terre : plus loin, les fonds gardent leur dessin.
        return Math.min(inland, Math.max(2.2 * (1.4 - away), -0.45));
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
                // Le cratère échappe à la pluie : son bord doit tenir la lave.
                double rim = rim(isle);
                double hole = away / (CRATER * isle.radius());
                if (hole < 1) {
                    height = rim - 17 * (1 - hole * hole);
                    if (height < rim - 8) {
                        crater = rim - 8;
                    }
                } else if (hole < 1.5) {
                    // Une crête ébréchée, qui ne descend jamais sous le bourrelet.
                    height = lerp(smooth(1.15, 1.5, hole), Math.max(height, rim), height)
                        + 9 * smooth(1, 1.1, hole) * (1 - smooth(1.15, 1.5, hole))
                        * Math.max(0, detail.at(x / 11.0, z / 11.0));
                }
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
            height = town(owner, x, z, height);
            double pad = padAt(owner, x, z);
            height = lerp(pad, height, SEA_LEVEL);
            port = pad > 0.8;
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

    static double rim(Isle isle) {
        return SEA_LEVEL + 0.27 * isle.radius();
    }

    /** Le relief d'une île, calculé à la première question qu'on lui pose. */
    private Upland upland(Isle isle) {
        int i = isle.name().ordinal();
        Upland known = uplands.get(i);
        if (known != null) {
            return known;
        }
        synchronized (isle) {
            if (uplands.get(i) == null) {
                uplands.set(i, new Upland(isle, Noise.mix(seed + 31L * i), (x, z) -> coastline(isle, x, z)));
            }
            return uplands.get(i);
        }
    }

    private double land(Isle isle, double inland, int x, int z) {
        double ground = upland(isle).at(x, z);
        return switch (isle.name().kind()) {
            case ATOLL -> inland <= LAGOON ? ground
                : WATER_TOP - 7 * smooth(0, 0.16, inland - LAGOON) + detail.at(x / 19.0, z / 19.0);
            case AIGUILLES -> ground + smooth(0.3, 0.55, inland)
                * 74 * Math.pow(Math.max(0, detail.at(x / 37.0, z / 37.0) - 0.22), 0.75);
            case CALDEIRA -> {
                double lake = LAKE - length(x - isle.x(), z - isle.z()) / isle.radius()
                    + 0.02 * detail.at(x / 23.0, z / 23.0);
                yield lake <= 0 ? ground : WATER_TOP - 1 - 15 * smooth(0, 0.14, lake);
            }
            case MARAIS -> ground + 1.3 * detail.fractal(x / 15.0, z / 15.0, 2);
            default -> ground;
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

    /**
     * Le terrain d'une ville : autour du port, ce qui est haut redescend et ce qui est raide s'adoucit,
     * sans jamais devenir plat.
     */
    private double town(Isle isle, int x, int z, double height) {
        double off = length(x - isle.port().flagX(), z - isle.port().flagZ());
        double calm = 1 - smooth(TOWN, TOWN + TOWN_BLEND, off + 40 * detail.at(x / 61.0, z / 61.0));
        if (isle.name().kind() == IsleKind.VOLCAN) {
            // Une ville au pied du cône ne l'entame pas : le cratère se viderait.
            calm *= smooth(0.2, 0.45, length(x - isle.x(), z - isle.z()) / isle.radius());
        }
        if (calm <= 0 || height <= SEA_LEVEL) {
            return height;
        }
        // Un relief de trente blocs n'en garde que cinq.
        double soft = SEA_LEVEL + 0.4 + 5.5 * (1 - Math.exp(-(height - SEA_LEVEL) / 14));
        return lerp(calm, height, soft);
    }

    /** Le sol ferme et dégagé qui va du tableau au mât ; son bord suit le terrain. */
    private double padAt(Isle isle, int x, int z) {
        double outward = isle.port().outward(x, z);
        double along = Math.max(Math.max(-PortSite.FLAG - outward, outward), 0);
        double off = length(along, isle.port().aside(x, z));
        if (off > PAD + 2 * PAD_BLEND) {
            return 0;
        }
        double pad = 1 - smooth(PAD, PAD + PAD_BLEND, off + 11 * smooth(PAD, PAD + 8, off)
            * detail.at(x / 17.0, z / 17.0));
        if (isle.name().kind() == IsleKind.VOLCAN) {
            double foot = CRATER_FOOT * isle.radius();
            pad *= smooth(foot, foot + CRATER_MARGIN, length(x - isle.x(), z - isle.z()));
        }
        return pad;
    }

    /** Une anse arrondie devant le quai, puis le chenal qui s'évase jusqu'à l'eau profonde. */
    private double basinAt(Isle isle, int x, int z) {
        double outward = isle.port().outward(x, z);
        double aside = isle.port().aside(x, z);
        if (outward < 1 || outward > CHANNEL || aside > 110) {
            return 0;
        }
        // Le quai est court ; la rive recule ensuite en arc, puis les pointes se resserrent.
        double half = 11 + 27 * smooth(0, 24, outward) - 8 * smooth(24, 52, outward)
            + Math.max(0, outward - 52) * 0.18;
        double ragged = 12 * smooth(2, 16, outward) * detail.fractal(x / 23.0, z / 23.0, 2);
        return 1 - smooth(0, 5 + 14 * smooth(1, 20, outward), aside - half + ragged);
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
            return site.outward(x, z) >= -5 && site.aside(x, z) <= 10 ? Ground.QUAI
                : kind == IsleKind.MARAIS ? Ground.BOUE : kind == IsleKind.DESERT ? Ground.SABLE : Ground.HERBE;
        }
        if (kind == null) {
            return slope >= 4 || here.height() > SEA_LEVEL + 4 ? Ground.ROCHE : Ground.SABLE;
        }
        if (slope >= (rocky(kind) ? 3 : 4)) {
            return switch (kind) {
                case VOLCAN, CALDEIRA -> Ground.BASALTE;
                case DESERT -> Ground.TERRE_CUITE;
                default -> Ground.ROCHE;
            };
        }
        if (beach(here) && kind != IsleKind.MARAIS) {
            return kind == IsleKind.CALDEIRA ? Ground.CENDRE : rocky(kind) ? Ground.GALETS : Ground.SABLE;
        }
        int rise = here.height() - SEA_LEVEL;
        double grain = detail.at(x / 27.0, z / 27.0);
        return switch (kind) {
            case MARAIS -> rise <= 0 ? Ground.BOUE : Ground.HERBE;
            case VOLCAN -> here.height() > blackLine(here.isle(), x, z) ? Ground.BASALTE : Ground.HERBE;
            case CALDEIRA -> grain + rise / 70.0 > 0.45 ? Ground.CENDRE : Ground.HERBE;
            case MONTAGNE -> snowy(here, x, z) ? Ground.NEIGE : Ground.HERBE;
            case LANDES -> grain > 0.5 ? Ground.GALETS : cover(x, z) > 0 ? Ground.PODZOL : Ground.HERBE;
            case DESERT -> rise > 11 ? slope >= 2 ? Ground.TERRE_CUITE : Ground.SABLE_ROUGE
                : rise <= 3 && grain > 0.15 ? Ground.SEL : Ground.SABLE;
            default -> Ground.HERBE;
        };
    }

    /** Une côte de galets, et la pierre à nu dès que la pente se raidit. */
    private static boolean rocky(IsleKind kind) {
        return kind == IsleKind.FALAISES || kind == IsleKind.AIGUILLES || kind == IsleKind.LANDES;
    }

    private boolean snowy(Terrain here, int x, int z) {
        return here.height() > SEA_LEVEL + 0.21 * here.isle().radius() + 9 * detail.at(x / 27.0, z / 27.0);
    }

    /** L'épaisseur de la végétation, par grandes taches : 1 pour un bois, −1 pour une clairière. */
    private int cover(int x, int z) {
        double thick = plants.fractal(x / 170.0, z / 170.0, 3);
        return thick > 0.08 ? 1 : thick < -0.1 ? -1 : 0;
    }

    /** Au-dessus, plus rien ne pousse sur un volcan. */
    private double blackLine(Isle isle, int x, int z) {
        return SEA_LEVEL + 0.11 * isle.radius() + 9 * detail.at(x / 27.0, z / 27.0);
    }

    private static boolean beach(Terrain here) {
        return here.shore() < 18 && here.height() <= SEA_LEVEL + 3
            || here.height() <= WATER_TOP;
    }

    public Clime clime(Terrain here, int x, int z) {
        IsleKind kind = here.isle() == null ? null : here.isle().name().kind();
        if (here.port() && here.height() < WATER_TOP) {
            return Clime.CHENAL;
        }
        if (here.port()) {
            // Aucun arbre ne pousse sur un rivage : le tableau et le mât restent dégagés.
            PortSite site = here.isle().port();
            if (length(x - site.x(), z - site.z()) <= 7 || length(x - site.flagX(), z - site.flagZ()) <= 7) {
                return Clime.RIVAGE;
            }
        }
        if (kind == IsleKind.MARAIS && here.height() >= WATER_TOP - 2 && here.shore() > 0) {
            return Clime.MANGROVE;
        }
        if (here.height() < WATER_TOP) {
            if (kind == IsleKind.CALDEIRA && here.shore() > 0.5 * here.isle().radius()) {
                return Clime.CHENAL; // un lac, sans corail
            }
            return here.depth() <= 14 ? Clime.LAGON : here.depth() <= 32 ? Clime.MER : Clime.LARGE;
        }
        if (kind == null) {
            return here.height() > SEA_LEVEL + 4 ? Clime.RIVAGE_ROCHEUX : Clime.RIVAGE;
        }
        if (beach(here)) {
            return rocky(kind) ? Clime.RIVAGE_ROCHEUX : Clime.RIVAGE;
        }
        int cover = cover(x, z);
        return switch (kind) {
            case VOLCAN -> here.height() > blackLine(here.isle(), x, z) ? Clime.SOMMET
                : cover > 0 ? Clime.JUNGLE_CLAIRE : Clime.SAVANE;
            case FALAISES -> pick(cover, Clime.PRAIRIE, Clime.BOULEAUX, Clime.FORET);
            case MONTAGNE -> snowy(here, x, z) ? Clime.NEIGE
                : here.height() > SEA_LEVEL + 0.07 * here.isle().radius() ? Clime.TAIGA
                : pick(cover, Clime.PRAIRIE, Clime.TAIGA, Clime.FORET);
            case CALDEIRA -> pick(cover, Clime.PRAIRIE, Clime.LANDES, Clime.FORET_SOMBRE);
            case LANDES -> pick(cover, Clime.LANDES, Clime.TAIGA, Clime.VIEUX_EPICEAS);
            case PLAINE -> pick(cover, Clime.TOURNESOLS, Clime.PRAIRIE, Clime.BOULEAUX);
            case JUNGLE -> pick(cover, Clime.BAMBOUS, Clime.JUNGLE, Clime.JUNGLE);
            case COLLINES -> pick(cover, Clime.PRAIRIE, Clime.FLEURS, Clime.CERISIERS);
            case DESERT -> here.height() > SEA_LEVEL + 11 ? Clime.MESA : Clime.DESERT;
            case ATOLL -> Clime.JUNGLE_CLAIRE;
            case MARAIS -> Clime.MANGROVE;
            case AIGUILLES -> here.height() > SEA_LEVEL + 26 ? Clime.SOMMET
                : pick(cover, Clime.LANDES, Clime.BAMBOUS, Clime.FORET_SOMBRE);
        };
    }

    private static Clime pick(int cover, Clime open, Clime between, Clime thick) {
        return cover > 0 ? thick : cover < 0 ? open : between;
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

    /** Près d'un cratère ou d'un lac, une grotte les viderait. */
    private static boolean nearCrater(Terrain here, int x, int z) {
        Isle isle = here.isle();
        if (isle == null) {
            return false;
        }
        double away = length(x - isle.x(), z - isle.z()) / isle.radius();
        return switch (isle.name().kind()) {
            case VOLCAN -> away < CRATER_FOOT + 0.03;
            case CALDEIRA -> away < LAKE + 0.09;
            default -> false;
        };
    }

    // ------------------------------------------------------------------ calcul

    private static double length(double a, double b) {
        return Math.sqrt(a * a + b * b);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    static double smooth(double from, double to, double value) {
        double t = Math.min(1, Math.max(0, (value - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }
}
