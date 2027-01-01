package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le monde de jeu : une mer sans fin, semée d'îles à prendre ({@link Seas}). Tout vient de la graine, et chaque colonne se calcule seule : le générateur du jeu
 * et le dessinateur de cartes posent les mêmes questions et reçoivent les mêmes réponses.
 */
public final class Archipelago {

    /** Celui de Minecraft : la première case d'air au-dessus de l'eau. */
    public static final int SEA_LEVEL = 63;

    /** Le dernier bloc d'eau. */
    public static final int WATER_TOP = SEA_LEVEL - 1;

    /** Ce que montre la carte, du centre au bord : les mers autour des deux premiers ports. */
    private static final int WORLD_RADIUS = 3300;
    private static final int WIDE_RADIUS = 8800;

    /** Eau libre entre deux îles, au plus étroit. */
    public static final int STRAIT = 220;

    /** La nature d'un monde créé avant la 0.38.0 : ses îles ne doivent plus bouger d'un bloc. */
    public static final int BEFORE = 0;

    /** Criques, pitons, corniches et sous-bois : ce que reçoit tout monde neuf. */
    public static final int WILD = 1;

    /** Le même monde, où une île sur trois environ est plantée par un mod invité : voir {@link #guest}. */
    public static final int GUESTS = 2;

    /** Comme {@link #WILD}, mais les îles sont plus loin les unes des autres : la mer laisse la place de se battre. */
    public static final int WIDE = 3;

    /** Le même monde, avec les îles d'un mod invité. */
    public static final int WIDE_GUESTS = 4;

    /** Profondeur creusée devant les quais. Le navire d'essai cale trois blocs. */
    static final int PORT_DEPTH = 11;

    /** Les fonds d'une île descendent encore sur cette distance après sa dernière terre. */
    private static final int SKIRT = 180;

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

    /** Une île et son relief, calculé à la première question qu'on lui pose. */
    private static final class Spot {
        final Isle isle;
        volatile Upland upland;
        volatile List<Crags.Stack> stacks;

        Spot(Isle isle) {
            this.isle = isle;
        }
    }

    /** Ce qui peut toucher un carré de mer : le reste du monde n'a pas à être regardé. */
    private record Patch(List<Spot> spots, List<Islet> islets) {}

    private static final int PATCH = 256;
    private static final int PATCHES = 8192;
    /** Le relief d'une grande île pèse trois mégaoctets : on garde celui des dernières visitées. */
    private static final int UPLANDS = 48;

    private final long seed;
    private final int nature;
    private final Crags crags;
    private final Noise coast;
    private final Noise detail;
    private final Noise floor;
    private final Noise plants;
    private final Noise caveA;
    private final Noise caveB;
    private final Seas seas;
    private final List<Isle> isles;
    private final ConcurrentHashMap<Long, Patch> patches = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Isle, Spot> found = new ConcurrentHashMap<>();
    private final ArrayDeque<Spot> raised = new ArrayDeque<>();
    /** Où l'île de départ est bâtie, ou {@code null}. */
    private volatile StartSite start;

    /** Un monde neuf. */
    public Archipelago(long seed) {
        this(seed, WIDE);
    }

    /** @param nature {@link #BEFORE}, {@link #WILD}, {@link #GUESTS}, {@link #WIDE} ou {@link #WIDE_GUESTS} : gardée avec la sauvegarde, elle ne change jamais */
    public Archipelago(long seed, int nature) {
        this.seed = seed;
        this.nature = nature;
        crags = nature >= WILD ? new Crags(seed) : null;
        coast = new Noise(seed, 1);
        detail = new Noise(seed, 3);
        floor = new Noise(seed, 4);
        plants = new Noise(seed, 5);
        caveA = new Noise(seed, 6);
        caveB = new Noise(seed, 7);
        seas = new Seas(seed, this, nature >= WILD, nature >= WIDE);
        isles = seas.isles(0, 0, 0, 0, chartRadius()).stream()
            .filter(isle -> Math.max(Math.abs(isle.x()), Math.abs(isle.z())) + isle.reach() < chartRadius())
            .sorted(Comparator.comparingDouble(isle -> length(isle.x(), isle.z()))).toList();
    }

    public long seed() {
        return seed;
    }

    /** Vrai pour un monde aux forêts et aux rochers d'ici, faux pour un monde d'avant. */
    public boolean wild() {
        return crags != null;
    }

    /**
     * L'île de départ vient d'être bâtie : les pilotes la contournent. Le relief, lui, ne la connaît pas, et aucune
     * autre île ne bouge.
     */
    public void settle(StartSite site) {
        start = site;
    }

    /** Du centre de la carte à son bord, en blocs. La mer continue sans fin au-delà. */
    public int chartRadius() {
        return nature >= WIDE ? WIDE_RADIUS : WORLD_RADIUS;
    }

    /** Les îles que montre la carte, de la plus proche du centre à la plus lointaine. */
    public List<Isle> isles() {
        return isles;
    }

    /** Vrai pour la nature d'un monde qui accueille les plantes d'un mod invité. */
    public static boolean invites(int nature) {
        return nature == GUESTS || nature == WIDE_GUESTS;
    }

    /**
     * Vrai si les plantes de cette île viennent d'un mod invité, quand le monde en accueille un. Jamais les deux
     * premiers ports, ni les terres dont le mod n'a pas l'équivalent : mangroves, mesas et champignons.
     */
    public boolean guest(Isle isle) {
        return invites(nature) && switch (isle.flora()) {
            case MANGROVES, MESAS, MYCELIUM -> false;
            default -> Math.floorMod(Noise.mix(seed + isle.salt()), 5) < 2
                && !isle.equals(seas.home(Harbour.BRAISE)) && !isle.equals(seas.home(Harbour.GALET));
        };
    }

    /** L'île où est fondé un des deux premiers ports. */
    public Isle isle(Harbour harbour) {
        return seas.home(harbour);
    }

    /** Les îles dont le centre est à moins de {@code reach} blocs d'un point, à peu près. */
    public List<Isle> isles(double x, double z, double reach) {
        return seas.isles(x, z, x, z, reach);
    }

    /** L'île dont ce point occupe les eaux ou les terres. */
    public Optional<Isle> watersAt(double x, double z) {
        return isles(x, z, seas.farthest()).stream().filter(isle -> isle.holds(x, z)).findFirst();
    }

    private Patch patch(int x, int z) {
        int px = Math.floorDiv(x, PATCH);
        int pz = Math.floorDiv(z, PATCH);
        long key = (long) px << 32 | pz & 0xFFFFFFFFL;
        Patch known = patches.get(key);
        if (known == null) {
            if (patches.size() > PATCHES) {
                patches.clear();
                found.clear();
            }
            known = survey(px * PATCH, pz * PATCH);
            patches.put(key, known);
        }
        return known;
    }

    private Patch survey(int west, int north) {
        double x = west + PATCH / 2.0;
        double z = north + PATCH / 2.0;
        double corner = PATCH * 0.71;
        List<Spot> spots = new ArrayList<>();
        for (Isle isle : seas.isles(x, z, x, z, seas.farthest())) {
            if (touches(isle, x, z, corner)) {
                spots.add(found.computeIfAbsent(isle, Spot::new));
            }
        }
        List<Islet> near = new ArrayList<>(seas.islets(x, z, x, z, 400));
        near.removeIf(islet -> length(islet.x - x, islet.z - z) > islet.radius * 2 + 90 + corner);
        return new Patch(List.copyOf(spots), List.copyOf(near));
    }

    /** Ses fonds, et son chenal qui va un peu plus loin. */
    private static boolean touches(Isle isle, double x, double z, double corner) {
        return length(x - isle.x(), z - isle.z()) <= isle.reach() + SKIRT + 60 + corner;
    }

    // ------------------------------------------------------------------ accoster

    static double distance(Isle a, Isle b) {
        return length(a.x() - b.x(), a.z() - b.z());
    }

    /**
     * La place du port, ou {@code null} si aucune des quatre côtes ne convient.
     */
    PortSite harbour(Isle isle) {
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
            if (isle.kind() == IsleKind.VOLCAN
                    && board - PortSite.FLAG - 4 < CRATER_FOOT * isle.radius() + CRATER_MARGIN) {
                continue;
            }
            double score = 0.5 * edge / isle.radius()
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

    /** Vrai si l'îlot gênerait l'île : trop près de sa côte, ou devant la sortie de son port. */
    static boolean crowds(Islet islet, Isle isle, int sea) {
        double outward = isle.port().outward(islet.x, islet.z);
        return length(islet.x - isle.x(), islet.z - isle.z()) < isle.reach() + sea
            || outward > 0 && outward < 600 && isle.port().aside(islet.x, islet.z) < 110;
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
        double turn = isle.salt() * 2.4 + (seed & 1023) * 0.0061;
        double along = (dx * StrictMath.cos(turn) + dz * StrictMath.sin(turn)) / isle.radius();
        double stretched = Math.sqrt(Math.max(0, 1.28 * away * away - 0.56 * along * along));
        double wide = 0.55 * isle.radius();
        double shape = 0.62 * coast.fractal(x / wide, z / wide, 3) + 0.1 * coast.fractal(x / 48, z / 48, 3);
        double inland = 1 - stretched + shape;
        // Le garde-fou de la portée ne coupe que la terre : plus loin, les fonds gardent leur dessin.
        return Math.min(inland, Math.max(2.2 * (1.4 - away), -0.45));
    }

    /** Vrai pour un bloc du sol naturel ou en dessous ; ce qui dépasse a poussé ou a été bâti. */
    public boolean inGround(int x, int y, int z) {
        return y <= at(x, z).height();
    }

    /** La colonne en ce point. */
    public Terrain at(int x, int z) {
        double height = SEA_LEVEL - 40 + 8 * floor.fractal(x / 170.0, z / 170.0, 2)
            + 2 * floor.at(x / 33.0, z / 33.0);
        double shore = -1000;
        Isle owner = null;
        double crater = Double.NaN;
        boolean port = false;

        Patch patch = patch(x, z);
        for (Spot spot : patch.spots) {
            Isle isle = spot.isle;
            double away = length(x - isle.x(), z - isle.z());
            if (away > isle.reach() + SKIRT) {
                continue;
            }
            double inland = coastline(isle, x, z);
            double local = inland >= 0 ? land(spot, inland, x, z) : seabed(isle, inland, x, z);
            if (crags != null) {
                local = inland >= 0 ? crags.carve(isle, inland, x, z, local, upland(spot).valley(x, z))
                    : crags.stack(stacks(spot), x, z, local);
            }
            if (local > height) {
                height = local;
            }
            if (inland * isle.radius() > shore) {
                shore = inland * isle.radius();
                owner = isle;
            }
            if (isle.kind() == IsleKind.VOLCAN) {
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
        for (Islet islet : patch.islets) {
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
        for (Spot spot : patch.spots) {
            double basin = basinAt(spot.isle, x, z);
            if (basin > 0) {
                height = Math.min(height, lerp(basin, height, WATER_TOP - PORT_DEPTH));
                port |= basin > 0.55;
            }
        }
        if (owner != null && owner.kind() == IsleKind.ATOLL) {
            height = Math.min(height, pass(owner, x, z, height));
        }
        int top = (int) Math.floor(height + 0.5);
        boolean lava = !Double.isNaN(crater);
        return new Terrain(top, owner, shore, port, lava, lava ? (int) crater : WATER_TOP);
    }

    /**
     * La profondeur pour un pilote, en blocs : nulle dès qu'on touche au trait de côte. Contrairement à {@link #at},
     * elle ne calcule jamais le relief d'une île, qui prend une fraction de seconde.
     */
    public int sounding(int x, int z) {
        StartSite built = start;
        if (built != null && built.covers(x, z)) {
            return 0;
        }
        for (Spot spot : patch(x, z).spots) {
            if (length(x - spot.isle.x(), z - spot.isle.z()) <= spot.isle.reach() + SKIRT
                    && coastline(spot.isle, x, z) >= 0) {
                return 0;
            }
        }
        return at(x, z).depth();
    }

    private double rim(Isle isle) {
        return SEA_LEVEL + (wild() ? Heights.cone(isle) : 0.27 * isle.radius());
    }

    private List<Crags.Stack> stacks(Spot spot) {
        List<Crags.Stack> known = spot.stacks;
        if (known == null) {
            // Entre les deux premiers ports, la place est à l'île de départ. Deux fils peuvent chercher
            // ensemble les pitons d'une île : ils trouvent les mêmes.
            boolean home = spot.isle.equals(seas.home(Harbour.BRAISE)) || spot.isle.equals(seas.home(Harbour.GALET));
            known = home ? List.of() : crags.stacks(spot.isle, (x, z) -> coastline(spot.isle, x, z));
            spot.stacks = known;
        }
        return known;
    }

    private double valley(Isle isle, int x, int z) {
        for (Spot spot : patch(x, z).spots) {
            if (spot.isle.equals(isle)) {
                return upland(spot).valley(x, z);
            }
        }
        return 0;
    }

    private Upland upland(Spot spot) {
        Upland known = spot.upland;
        if (known != null) {
            return known;
        }
        synchronized (spot) {
            if (spot.upland != null) {
                return spot.upland;
            }
            Isle isle = spot.isle;
            known = new Upland(isle, Noise.mix(seed + 31L * isle.salt()), (x, z) -> coastline(isle, x, z), wild());
            spot.upland = known;
        }
        synchronized (raised) {
            raised.add(spot);
            if (raised.size() > UPLANDS) {
                raised.remove().upland = null;
            }
        }
        return known;
    }

    private double land(Spot spot, double inland, int x, int z) {
        Isle isle = spot.isle;
        double ground = upland(spot).at(x, z);
        return switch (isle.kind()) {
            case ATOLL -> inland <= LAGOON ? ground
                : WATER_TOP - 7 * smooth(0, 0.16, inland - LAGOON) + detail.at(x / 19.0, z / 19.0);
            case AIGUILLES -> ground + smooth(0.3, 0.55, inland)
                * (wild() ? 118 : 74) * Math.pow(Math.max(0, detail.at(x / 37.0, z / 37.0) - 0.22), 0.75);
            case CALDEIRA -> {
                double lake = LAKE - length(x - isle.x(), z - isle.z()) / isle.radius()
                    + 0.02 * detail.at(x / 23.0, z / 23.0);
                yield lake <= 0 ? ground : WATER_TOP - 1 - 15 * smooth(0, 0.14, lake);
            }
            case MARAIS -> ground + 1.3 * detail.fractal(x / 15.0, z / 15.0, 2);
            default -> ground;
        };
    }

    /** L'épaisseur du bois en ce point d'un monde neuf : 0 dans une clairière, 1 au cœur d'un bosquet. */
    public double stand(Terrain here, int x, int z) {
        double stand = crags.stand(x, z);
        if (here.isle() == null || rocky(here.isle().kind())) {
            return stand;
        }
        // Une pente ne se défriche pas : la forêt la couvre d'un bord à l'autre.
        return Math.max(stand, 0.8 * smooth(9, 24, here.height() - SEA_LEVEL));
    }

    /** Le même tirage pour tous les arbres d'un bosquet. */
    public long family(int x, int z) {
        return crags.family(x, z);
    }

    private double seabed(Isle isle, double inland, int x, int z) {
        double off = -inland * isle.radius();
        double steep = switch (isle.kind()) {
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
        // Au pied de reliefs plus hauts, une ville prend plus de place avant la pente.
        double town = crags != null ? TOWN + 40 : TOWN;
        double calm = 1 - smooth(town, town + TOWN_BLEND, off + 40 * detail.at(x / 61.0, z / 61.0));
        if (isle.kind() == IsleKind.VOLCAN) {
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
        if (isle.kind() == IsleKind.VOLCAN) {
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
        IsleKind kind = here.isle() == null ? null : here.isle().kind();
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
            if (site.outward(x, z) >= -5 && site.aside(x, z) <= 10) {
                return Ground.QUAI;
            }
            return kind == IsleKind.MARAIS ? Ground.BOUE : here.isle().flora().baked() ? Ground.SABLE
                : here.isle().flora() == Flora.MYCELIUM ? Ground.MYCELIUM : Ground.HERBE;
        }
        if (kind == null) {
            return slope >= 4 || here.height() > SEA_LEVEL + 4 ? Ground.ROCHE : Ground.SABLE;
        }
        if (crags != null && !rocky(kind) && kind != IsleKind.VOLCAN && kind != IsleKind.CALDEIRA
                && !here.isle().flora().baked() && here.height() > SEA_LEVEL + 6) {
            Ground bare = crags.scar(clime(here, x, z), x, z, slope);
            if (bare != null) {
                return bare;
            }
        } else if (slope >= (rocky(kind) ? 3 : 4)) {
            return switch (kind) {
                case VOLCAN, CALDEIRA -> Ground.BASALTE;
                default -> here.isle().flora().baked() ? Ground.TERRE_CUITE : Ground.ROCHE;
            };
        }
        if (crags != null && here.shore() > 24 && crags.vein(x, z, slope)) {
            return kind == IsleKind.VOLCAN || kind == IsleKind.CALDEIRA ? Ground.BASALTE
                : here.isle().flora().baked() ? Ground.TERRE_CUITE : Ground.ROCHE;
        }
        if (beach(here) && kind != IsleKind.MARAIS) {
            return kind == IsleKind.CALDEIRA ? Ground.CENDRE : rocky(kind) ? Ground.GALETS : Ground.SABLE;
        }
        int rise = here.height() - SEA_LEVEL;
        double grain = detail.at(x / 27.0, z / 27.0);
        if (kind == IsleKind.MARAIS && rise <= 0) {
            return Ground.BOUE;
        }
        if (kind == IsleKind.CALDEIRA && grain + rise / 70.0 > 0.45) {
            return Ground.CENDRE;
        }
        if (kind == IsleKind.LANDES && grain > 0.5) {
            return Ground.GALETS;
        }
        Clime clime = clime(here, x, z);
        return switch (clime) {
            case SOMMET -> kind == IsleKind.VOLCAN ? crags != null && crags.glows(here, x, z) ? Ground.COULEE : Ground.BASALTE
                : here.isle().flora().baked() ? Ground.TERRE_CUITE : Ground.ROCHE;
            case DESERT -> rise <= 3 && grain > 0.15 ? Ground.SEL : Ground.SABLE;
            case MESA, MESA_ERODEE -> slope >= 2 ? Ground.TERRE_CUITE : Ground.SABLE_ROUGE;
            case BOSQUET_ENNEIGE, NEIGE, PICS_GELES, PICS_ACERES, PICS_DE_GLACE -> Ground.NEIGE;
            case COLLINES_DE_GRAVIER -> Ground.GALETS;
            case VIEUX_EPICEAS, VIEUX_PINS -> Ground.PODZOL;
            case CHAMPIGNONS -> Ground.MYCELIUM;
            default -> crags != null ? crags.litter(clime, x, z) : Ground.HERBE;
        };
    }

    /** Une côte de galets, et la pierre à nu dès que la pente se raidit. */
    private static boolean rocky(IsleKind kind) {
        return kind == IsleKind.FALAISES || kind == IsleKind.AIGUILLES || kind == IsleKind.LANDES;
    }

    /** La hauteur d'un point, en rayons d'île, brouillée pour qu'aucune limite ne soit une ligne. */
    private double rise(Terrain here, int x, int z) {
        double blocks = here.height() - SEA_LEVEL - 9 * detail.at(x / 27.0, z / 27.0);
        return blocks / (wild() ? Heights.scale(here.isle()) : here.isle().radius());
    }

    /** Ce qui pousse sur une pente, ou {@code null} si elle est trop basse pour changer de climat. */
    private Clime upSlope(Terrain here, int x, int z) {
        Isle isle = here.isle();
        double rise = rise(here, x, z);
        return switch (isle.kind()) {
            case VOLCAN -> here.height() > blackLine(isle, x, z) ? Clime.SOMMET : null;
            case AIGUILLES -> here.height() > SEA_LEVEL + 26 && !isle.flora().baked() ? Clime.SOMMET : null;
            case DESERT -> here.height() > SEA_LEVEL + 11 ? Clime.MESA : null;
            case MONTAGNE -> wild() ? switch (isle.flora().zone()) {
                // La forêt monte à mi-pente, puis s'éclaircit sous la neige.
                case CHAUD -> rise > 0.44 ? Clime.SOMMET : null;
                case GLACE -> rise > 0.31 ? Clime.PICS_GELES : rise > 0.23 ? Clime.NEIGE
                    : rise > 0.08 ? Clime.BOSQUET_ENNEIGE : null;
                default -> rise > 0.34 ? Clime.PICS_ACERES : rise > 0.29 ? Clime.NEIGE
                    : rise > 0.22 ? Clime.BOSQUET_ENNEIGE : rise > 0.06 ? Clime.TAIGA : null;
            } : switch (isle.flora().zone()) {
                case CHAUD -> rise > 0.24 ? Clime.SOMMET : null;
                case GLACE -> rise > 0.24 ? Clime.PICS_GELES : rise > 0.14 ? Clime.NEIGE
                    : rise > 0.08 ? Clime.BOSQUET_ENNEIGE : null;
                default -> rise > 0.3 ? Clime.PICS_ACERES : rise > 0.21 ? Clime.NEIGE
                    : rise > 0.16 ? Clime.BOSQUET_ENNEIGE : rise > 0.07 ? Clime.TAIGA : null;
            };
            default -> null;
        };
    }

    /** L'épaisseur de la végétation, par grandes taches : 1 pour un bois, −1 pour une clairière. */
    private int cover(int x, int z) {
        double thick = plants.fractal(x / 170.0, z / 170.0, 3);
        return thick > 0.08 ? 1 : thick < -0.1 ? -1 : 0;
    }

    /** Au-dessus, plus rien ne pousse sur un volcan. */
    private double blackLine(Isle isle, int x, int z) {
        return SEA_LEVEL + (wild() ? 0.2 * Heights.scale(isle) : 0.11 * isle.radius()) + 9 * detail.at(x / 27.0, z / 27.0);
    }

    private static boolean beach(Terrain here) {
        return here.shore() < 18 && here.height() <= SEA_LEVEL + 3
            || here.height() <= WATER_TOP;
    }

    public Clime clime(Terrain here, int x, int z) {
        IsleKind kind = here.isle() == null ? null : here.isle().kind();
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
            return here.isle().flora().at(0);
        }
        if (crags != null && kind != null && here.height() < WATER_TOP && here.shore() > 24 && kind != IsleKind.CALDEIRA
                && kind != IsleKind.ATOLL) {
            return here.isle().flora().zone() == Zone.GLACE ? Clime.CHENAL_GELE : Clime.CHENAL;
        }
        if (here.height() < WATER_TOP) {
            if (kind == IsleKind.CALDEIRA && here.shore() > 0.5 * here.isle().radius()) {
                return here.isle().flora().zone() == Zone.GLACE ? Clime.CHENAL_GELE
                    : Clime.CHENAL; // un lac, sans corail
            }
            return sea(here.depth(), x, z);
        }
        if (kind == null) {
            return here.height() > SEA_LEVEL + 4 ? Clime.RIVAGE_ROCHEUX
                : seas.zone(x, z) == Zone.GLACE ? Clime.RIVAGE_ENNEIGE : Clime.RIVAGE;
        }
        if (beach(here)) {
            return here.isle().flora().zone() == Zone.GLACE ? Clime.RIVAGE_ENNEIGE
                : rocky(kind) ? Clime.RIVAGE_ROCHEUX : Clime.RIVAGE;
        }
        Clime high = upSlope(here, x, z);
        return high != null ? high : here.isle().flora().at(cover(x, z));
    }

    /** La mer selon son climat et sa profondeur. Les glaces laissent toujours des passes. */
    private Clime sea(int depth, int x, int z) {
        return switch (seas.zone(x, z)) {
            case CHAUD -> depth <= 14 ? Clime.LAGON : depth <= 32 ? Clime.MER : Clime.LARGE;
            case TEMPERE -> depth <= 32 ? Clime.MER_TEMPEREE : Clime.LARGE_TEMPERE;
            case FROID -> depth <= 32 ? Clime.MER_FROIDE : Clime.LARGE_FROID;
            case GLACE -> {
                // Quelques plaques au bord, puis de plus en plus serrées vers le cœur des glaces.
                double cold = smooth(-0.5, -0.8, seas.warmth(x, z));
                boolean ice = plants.at(x / 210.0, z / 210.0) > lerp(cold, 0.6, 0.25);
                yield depth <= 32 ? ice ? Clime.BANQUISE : Clime.MER_FROIDE
                    : ice ? Clime.LARGE_GELE : Clime.LARGE_FROID;
            }
        };
    }

    /** Ce qui vit dans les grottes à cette profondeur, ou {@code null} si c'est comme à la surface. */
    public Clime under(Terrain here, int x, int y, int z) {
        if (y > here.height() - 12 || y > SEA_LEVEL - 8 || here.isle() == null) {
            return null;
        }
        double damp = plants.at(x / 230.0 + 500, z / 230.0);
        if (y < -8 && Math.abs(damp) < 0.07) {
            return Clime.ABIMES;
        }
        return damp > 0.2 ? Clime.GROTTE_LUXURIANTE : damp < -0.2 ? Clime.GROTTE_A_CONCRETIONS : null;
    }

    /**
     * Vrai dans une grotte. Elles ne s'ouvrent que sur les pentes : jamais sous l'eau, sous une plage
     * ni sous un port, où elles videraient la mer ou avaleraient un quai.
     */
    public boolean hollow(Terrain here, int x, int y, int z) {
        if (here.port() || here.lava() || here.height() < SEA_LEVEL + 5 || here.shore() < 16
                || y < -40 || y > Math.min(here.height(), CAVES_TOP) || nearCrater(here, x, z)
                || crags != null && here.isle() != null && crags.nearCreek(here.isle(), here.shore(), x, z, valley(here.isle(), x, z))) {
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
        return switch (isle.kind()) {
            case VOLCAN -> away < CRATER_FOOT + 0.03;
            case CALDEIRA -> away < LAKE + 0.09;
            default -> false;
        };
    }

    // ------------------------------------------------------------------ calcul

    static double length(double a, double b) {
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
