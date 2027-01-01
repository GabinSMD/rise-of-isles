package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Où sont les îles, et sous quel climat. Une case de la grille en porte une, et tout s'y calcule depuis
 * la graine et les cases voisines : l'ordre dans lequel les joueurs découvrent le monde n'y change rien.
 */
final class Seas {

    /**
     * Le côté d'une case, en blocs. Il règle la traversée : d'une côte à la plus proche, de deux à cinq
     * minutes à 3 blocs par seconde. Assez pour naviguer, pas assez pour s'ennuyer.
     */
    private static final int CELL = 1200;
    /** La même dans un monde aux mers larges. */
    static final int WIDE_CELL = 3200;
    /** D'un des deux premiers ports à l'autre, dans ce monde-là : la première traversée reste courte. */
    private static final int WIDE_HOME = 1450;
    /**
     * Chaque île tombe au hasard dans sa case ou un peu à côté, puis les trop proches se repoussent,
     * plusieurs fois de suite : vues de haut elles ne s'alignent plus, et l'écart reste régulier.
     */
    private static final double DRIFT = 0.55;
    private static final double ELBOW = 0.95;
    private static final double PUSH = 0.3;
    private static final int PUSHES = 8;
    /** Le plus loin qu'une île finisse du milieu de sa case, en cases. */
    private static final int STRAY = 2;
    private static final int ISLET_CELL = 640;
    private static final double ISLET_ODDS = 0.4;

    /**
     * Au plus une très grande île par carré de tant de cases, n'importe où dedans : on en croise une tous les dix mille
     * blocs environ. Elle prend la place de ses voisines trop proches ;
     * les autres n'en bougent pas.
     */
    private static final int REALM = 7;
    /** Dans un monde aux mers larges, ce carré a moins de cases mais couvre autant de mer. */
    private static final int WIDE_REALM = 3;
    private static final int GREAT = 900;
    /** Plus petite, elle n'aurait plus rien d'extraordinaire. */
    static final int GREAT_LEAST = 780;
    /** Entre deux très grandes îles, de centre à centre. */
    private static final int APART = 5200;
    /** Ce qui donne une chaîne de montagnes, des gorges ou de grandes vallées, et de quoi bâtir partout. */
    private static final Set<IsleKind> VAST =
        EnumSet.of(IsleKind.MONTAGNE, IsleKind.LANDES, IsleKind.JUNGLE, IsleKind.COLLINES);

    /**
     * Les îles d'un monde neuf vont par groupes, de toutes les formes : un archipel serré, une île seule au large, ou des
     * îles simplement éparpillées. Un groupe tient à peu près dans un carré de tant de cases.
     */
    private static final int GROUP = 3;
    /** Plus petite, serrée entre ses voisines, une île ne porterait ni port ni village : elle n'existe pas. */
    private static final int LEAST = 112;

    /** En deçà, deux îles ne se ressemblent pas. */
    private static final int ALIKE = 1320;

    /**
     * Dans un monde aux mers larges, les îles à moins de tant de blocs du départ se partagent les végétations sans en
     * répéter une : une heure de voile.
     */
    private static final double DEALT = 15_500;
    /** Celles qu'aucune autre ne remplace, servies d'abord, aux îles les plus proches du départ. */
    private static final Set<Flora> RARE = EnumSet.of(Flora.SAVANES, Flora.JUNGLES, Flora.MANGROVES, Flora.DESERTS, Flora.MESAS,
        Flora.OMBRES, Flora.CERISAIES, Flora.ALPAGES, Flora.MARECAGES, Flora.MYCELIUM, Flora.LANDES, Flora.PINEDES,
        Flora.GLACES);

    /** Comment les îles d'un groupe se tiennent. */
    private enum Gathering { EPARS, ARCHIPEL, SEULE }

    /**
     * @param x    son milieu
     * @param turn vers où un archipel s'allonge
     */
    private record Group(double x, double z, Gathering gathering, double turn) {}

    /** Au-delà, on oublie tout et on recalcule : la mémoire ne grandit pas avec le monde. */
    private static final int KEPT = 8192;

    /**
     * Le nord est froid, le sud est chaud, et passé les glaces ou les déserts tout recommence en sens
     * inverse. Du plus froid au plus chaud, il y a une moitié de tour : jamais une banquise à côté d'une
     * jungle, toujours les climats d'entre les deux à traverser.
     */
    private static final double TURN = 20_000;
    /** Dans un monde aux mers larges, chaque climat a autant d'îles à montrer : il lui faut plus de place. */
    private static final double WIDE_TURN = 24_000;
    /** Le premier port est au milieu des mers tempérées. */
    private static final double HOME = 0.3125;
    /** Les limites des climats ondulent, sur cette distance et de cette force. */
    private static final double WAVE = 2600;
    private static final double SWAY = 0.16;

    /** Les reliefs où l'on débarque et bâtit sans peine. */
    private static final Set<IsleKind> SHELTERED = EnumSet.of(IsleKind.COLLINES, IsleKind.PLAINE, IsleKind.FALAISES);
    private static final int[][] SIDES = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};

    /** Une île qu'une case voudrait porter, avant de regarder ses voisines. */
    private record Wish(int x, int z, int radius) {
        double reach() {
            return Isle.reach(radius);
        }
    }

    /** Un centre d'île, en blocs. */
    private record Point(double x, double z) {}

    /** Un relief et ce qui y pousse. */
    private record Face(Flora flora, IsleKind kind) {}

    private final long seed;
    private final IsleNames names;
    private final Map<Zone, List<Face>> faces = new EnumMap<>(Zone.class);
    private final Noise climate;
    private final Archipelago world;
    private final List<ConcurrentHashMap<Long, Point>> places = new ArrayList<>();
    /** Vrai dans un monde qui a de très grandes îles. */
    private final boolean vast;
    private final boolean wide;
    private final int cell;
    private final int realm;
    private final ConcurrentHashMap<Long, Optional<Wish>> greats = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Face> settled = new ConcurrentHashMap<>();
    private volatile Map<Long, Face> dealt;
    private final ConcurrentHashMap<Long, Boolean> absent = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Boolean> drowned = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Isle> isles = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Optional<Archipelago.Islet>> islets = new ConcurrentHashMap<>();

    Seas(long seed, Archipelago world, boolean vast, boolean wide) {
        this.vast = vast;
        this.wide = wide;
        cell = wide ? WIDE_CELL : CELL;
        realm = wide ? WIDE_REALM : REALM;
        this.seed = Noise.mix(seed ^ 0x57494C44L);
        this.world = world;
        climate = new Noise(seed, 8);
        names = new IsleNames(seed);
        for (int turn = 0; turn <= PUSHES; turn++) {
            places.add(new ConcurrentHashMap<>());
        }
        for (Flora flora : Flora.values()) {
            for (IsleKind kind : flora.kinds()) {
                faces.computeIfAbsent(flora.zone(), zone -> new ArrayList<>()).add(new Face(flora, kind));
            }
        }
        faces.values().forEach(some -> Collections.shuffle(some, new Random(this.seed)));
    }

    /** La chaleur en ce point, de −1 au milieu des glaces à 1 au milieu des déserts. */
    double warmth(double x, double z) {
        double turn = z / (wide ? WIDE_TURN : TURN) + HOME;
        return 4 * Math.abs(turn - Math.floor(turn + 0.5)) - 1 + SWAY * climate.fractal(x / WAVE, z / WAVE, 2);
    }

    Zone zone(double x, double z) {
        double warmth = warmth(x, z);
        return warmth < -0.5 ? Zone.GLACE : warmth < 0 ? Zone.FROID : warmth < 0.5 ? Zone.TEMPERE : Zone.CHAUD;
    }

    /** L'île où se fonde un des deux premiers ports. Ils sont voisins : c'est la première traversée. */
    Isle home(Harbour harbour) {
        int[] side = SIDES[(int) (seed & 3)];
        return harbour == Harbour.BRAISE ? isle(0, 0) : isle(side[0], side[1]);
    }

    /** Le plus loin du centre d'une île qu'on soit encore dans ses eaux ou sur ses fonds. */
    int farthest() {
        return vast ? Isle.reach(GREAT + 150) + CELL / 2 : cell;
    }

    private boolean isHome(int cx, int cz) {
        int[] side = SIDES[(int) (seed & 3)];
        return cx == 0 && cz == 0 || cx == side[0] && cz == side[1];
    }

    /** Les îles dont le centre est à moins de {@code reach} blocs d'un rectangle. */
    List<Isle> isles(double west, double north, double east, double south, double reach) {
        List<Isle> found = new ArrayList<>();
        int stray = wide ? STRAY + 3 : vast ? STRAY + 1 : STRAY;
        for (int cz = near(north - reach) - stray; cz <= near(south + reach) + stray; cz++) {
            for (int cx = near(west - reach) - stray; cx <= near(east + reach) + stray; cx++) {
                Point place = place(cx, cz, PUSHES);
                if (place.x >= west - reach && place.x <= east + reach
                        && place.z >= north - reach && place.z <= south + reach && !drowned(cx, cz)) {
                    found.add(isle(cx, cz));
                }
            }
        }
        return found;
    }

    List<Archipelago.Islet> islets(double west, double north, double east, double south, double reach) {
        int mesh = mesh();
        List<Archipelago.Islet> found = new ArrayList<>();
        for (int cz = cell(north - reach, mesh); cz <= cell(south + reach, mesh); cz++) {
            for (int cx = cell(west - reach, mesh); cx <= cell(east + reach, mesh); cx++) {
                islet(cx, cz).ifPresent(found::add);
            }
        }
        return found;
    }

    /** La case des îles où tombe un bloc : la première est centrée sur l'origine du monde. */
    private int near(double block) {
        return (int) Math.floor(block / cell + 0.5);
    }

    private static int cell(double block, int size) {
        return (int) Math.floor(block / size);
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    private Random random(int cx, int cz, int channel) {
        return new Random(Noise.mix(Noise.mix(seed + channel + cx * 0x632BE59BD9B4E019L)
            + cz * 0x8CB92BA72F3D8DD7L));
    }

    private Isle isle(int cx, int cz) {
        Isle known = isles.get(key(cx, cz));
        if (known == null) {
            if (isles.size() > KEPT) {
                isles.clear();
            }
            known = raise(cx, cz);
            isles.put(key(cx, cz), known);
        }
        return known;
    }

    /** Où est l'île d'une case, après que ses voisines l'ont poussée {@code turn} fois. */
    private Point place(int cx, int cz, int turn) {
        ConcurrentHashMap<Long, Point> settled = places.get(turn);
        Point known = settled.get(key(cx, cz));
        if (known == null) {
            if (settled.size() > KEPT) {
                settled.clear();
            }
            known = turn == 0 ? fall(cx, cz) : pushed(cx, cz, turn);
            settled.put(key(cx, cz), known);
        }
        return known;
    }

    private Point fall(int cx, int cz) {
        Point thrown = thrown(cx, cz);
        Group group = group(cx, cz);
        if (group == null || group.gathering != Gathering.ARCHIPEL) {
            return thrown;
        }
        // Un archipel se resserre autour de son milieu, en chapelet plutôt qu'en rond, et laisse la mer libre autour de lui.
        double cos = StrictMath.cos(group.turn);
        double sin = StrictMath.sin(group.turn);
        double tight = wide ? 0.35 : 1;
        double along = 0.7 * tight * ((thrown.x - group.x) * cos + (thrown.z - group.z) * sin);
        double aside = 0.3 * tight * ((thrown.z - group.z) * cos - (thrown.x - group.x) * sin);
        return new Point(group.x + along * cos - aside * sin, group.z + along * sin + aside * cos);
    }

    private Point thrown(int cx, int cz) {
        Random random = random(cx, cz, 4);
        double drift = isHome(cx, cz) ? 0.04 : vast ? 0.75 : DRIFT;
        double step = wide && isHome(cx, cz) ? WIDE_HOME : cell;
        return new Point((cx + drift * (2 * random.nextDouble() - 1)) * step,
            (cz + drift * (2 * random.nextDouble() - 1)) * step);
    }

    /** Le groupe d'une case : celui dont le milieu est le plus près. Rien autour des deux premiers ports, ni avant la 0.38.0. */
    private Group group(int cx, int cz) {
        if (!vast) {
            return null;
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (isHome(cx + dx, cz + dz)) {
                    return null;
                }
            }
        }
        Point here = thrown(cx, cz);
        return group(here.x, here.z);
    }

    /** Le groupe dont ce point de mer est le plus près. */
    private Group group(double px, double pz) {
        int cx = near(px);
        int cz = near(pz);
        Group best = null;
        double nearest = Double.MAX_VALUE;
        for (int gz = Math.floorDiv(cz, GROUP) - 2; gz <= Math.floorDiv(cz, GROUP) + 2; gz++) {
            for (int gx = Math.floorDiv(cx, GROUP) - 2; gx <= Math.floorDiv(cx, GROUP) + 2; gx++) {
                Random random = random(gx, gz, 7);
                double x = (gx + random.nextDouble()) * GROUP * cell;
                double z = (gz + random.nextDouble()) * GROUP * cell;
                double kind = random.nextDouble();
                double away = Archipelago.length(px - x, pz - z);
                if (away < nearest) {
                    nearest = away;
                    best = new Group(x, z, kind < 0.4 ? Gathering.ARCHIPEL : kind < 0.6 ? Gathering.SEULE : Gathering.EPARS,
                        random.nextDouble() * Math.PI);
                }
            }
        }
        return best;
    }

    /** Vrai si cette case reste vide : une île seule l'est parce que celles d'à côté n'existent pas. */
    private boolean absent(int cx, int cz) {
        if (!vast) {
            return false;
        }
        Boolean known = absent.get(key(cx, cz));
        if (known == null) {
            if (absent.size() > KEPT) {
                absent.clear();
            }
            known = crowded(cx, cz);
            absent.put(key(cx, cz), known);
        }
        return known;
    }

    private boolean crowded(int cx, int cz) {
        Group group = group(cx, cz);
        if (group == null || group.gathering == Gathering.ARCHIPEL) {
            return false;
        }
        if (group.gathering == Gathering.EPARS) {
            // Des trous dans la mer, au hasard : sans eux, les îles se tiendraient toutes à la même distance.
            return random(cx, cz, 10).nextDouble() < 0.25;
        }
        Point here = thrown(cx, cz);
        double mine = Archipelago.length(here.x - group.x, here.z - group.z);
        for (int dz = -4; dz <= 4; dz++) {
            for (int dx = -4; dx <= 4; dx++) {
                if ((dx != 0 || dz != 0) && group.equals(group(cx + dx, cz + dz))) {
                    Point other = thrown(cx + dx, cz + dz);
                    if (Archipelago.length(other.x - group.x, other.z - group.z) < mine) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** La place que cette île réclame autour d'elle. */
    private double elbow(int cx, int cz) {
        Group group = group(cx, cz);
        if (group == null) {
            return ELBOW * cell;
        }
        return cell * switch (group.gathering) {
            case ARCHIPEL -> (wide ? 0.29 : 0.5) + (wide ? 0.08 : 0.12) * random(cx, cz, 8).nextDouble();
            case EPARS -> wide ? 0.6 + 0.35 * random(cx, cz, 8).nextDouble() : 0.5 + 0.5 * random(cx, cz, 8).nextDouble();
            case SEULE -> wide ? 1.1 : 1.5;
        };
    }

    private Point pushed(int cx, int cz, int turn) {
        Point here = place(cx, cz, turn - 1);
        // Les deux premières ne bougent pas : ce sont les autres qui leur laissent de la mer.
        if (isHome(cx, cz)) {
            return here;
        }
        double x = here.x;
        double z = here.z;
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if ((dx != 0 || dz != 0) && !absent(cx + dx, cz + dz)) {
                    Point other = place(cx + dx, cz + dz, turn - 1);
                    double gap = Math.max(1, Archipelago.length(here.x - other.x, here.z - other.z));
                    double elbow = isHome(cx + dx, cz + dz) ? wide ? 0.7 * cell : 1.15 * ELBOW * cell
                        : vast ? (elbow(cx, cz) + elbow(cx + dx, cz + dz)) / 2 : ELBOW * cell;
                    if (gap < elbow) {
                        x += PUSH * (elbow - gap) * (here.x - other.x) / gap;
                        z += PUSH * (elbow - gap) * (here.z - other.z) / gap;
                    }
                }
            }
        }
        return new Point(x, z);
    }

    private Wish wish(int cx, int cz) {
        Point place = place(cx, cz, PUSHES);
        Random random = random(cx, cz, 1);
        double size = random.nextDouble();
        // Les deux premières prennent plus que leur part : tout le monde y passe, et y bâtira.
        int radius = isHome(cx, cz) ? wide ? 340 : 560 : size < 0.4 ? 200 + random.nextInt(50)
            : size < 0.75 ? 240 + random.nextInt(90)
            : size < 0.94 ? 330 + random.nextInt(90)
            : 420 + random.nextInt(100);
        Group group = group(cx, cz);
        if (group != null && group.gathering == Gathering.ARCHIPEL) {
            // De petites îles autour d'une ou deux plus grandes.
            radius = size < 0.8 ? 125 + random.nextInt(75) : 200 + random.nextInt(110);
        } else if (group != null && group.gathering == Gathering.SEULE) {
            radius = 300 + random.nextInt(260);
        }
        return new Wish((int) Math.round(place.x), (int) Math.round(place.z), radius);
    }

    /** La très grande île d'un carré de cases, ou rien si les premiers ports ne lui laissent pas la place. */
    private Optional<Wish> great(int rx, int rz) {
        Optional<Wish> known = greats.get(key(rx, rz));
        if (known == null) {
            if (greats.size() > KEPT) {
                greats.clear();
            }
            int[] cell = throne(rx, rz);
            if (isHome(cell[0], cell[1])) {
                greats.put(key(rx, rz), Optional.empty());
                return Optional.empty();
            }
            Wish wish = wish(cell[0], cell[1]);
            double reach = Isle.reach(GREAT + random(rx, rz, 5).nextInt(150));
            for (Harbour harbour : Harbour.values()) {
                Isle home = home(harbour);
                reach = Math.min(reach, Archipelago.length(wish.x - home.x(), wish.z - home.z())
                    - Archipelago.STRAIT - home.reach());
            }
            int radius = (int) Math.floor(reach / 1.5);
            known = radius < GREAT_LEAST || random(rx, rz, 5).nextInt(5) == 0 || rivalled(rx, rz, wish) || faces.get(zone(wish.x, wish.z)).stream().noneMatch(f -> VAST.contains(f.kind))
                ? Optional.empty() : Optional.of(new Wish(wish.x, wish.z, radius));
            greats.put(key(rx, rz), known);
        }
        return known;
    }

    /** Vrai si le carré d'à côté a mis la sienne trop près : une seule des deux reste. */
    private boolean rivalled(int rx, int rz, Wish wish) {
        long rank = random(rx, rz, 9).nextLong();
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int[] cell = throne(rx + dx, rz + dz);
                Wish other = wish(cell[0], cell[1]);
                if ((dx != 0 || dz != 0) && Archipelago.length(wish.x - other.x, wish.z - other.z) < APART
                        && random(rx + dx, rz + dz, 9).nextLong() < rank) {
                    return true;
                }
            }
        }
        return false;
    }

    /** La case de la très grande île d'un carré : n'importe laquelle, sinon elles s'aligneraient. */
    private int[] throne(int rx, int rz) {
        Random random = random(rx, rz, 6);
        return new int[] {rx * realm + random.nextInt(realm), rz * realm + random.nextInt(realm)};
    }

    /** La très grande île de cette case, s'il y en a une. */
    private Optional<Wish> greatAt(int cx, int cz) {
        int rx = Math.floorDiv(cx, realm);
        int rz = Math.floorDiv(cz, realm);
        int[] cell = throne(rx, rz);
        return vast && cell[0] == cx && cell[1] == cz && !isHome(cx, cz) ? great(rx, rz) : Optional.empty();
    }

    /** Vrai si une très grande île a pris la place de celle-ci. */
    private boolean drowned(int cx, int cz) {
        if (!vast || isHome(cx, cz)) {
            return false;
        }
        if (absent(cx, cz) && greatAt(cx, cz).isEmpty()) {
            return true;
        }
        Boolean known = drowned.get(key(cx, cz));
        if (known == null) {
            if (drowned.size() > KEPT) {
                drowned.clear();
            }
            known = greatAt(cx, cz).isEmpty() && swallowed(cx, cz);
            drowned.put(key(cx, cz), known);
        }
        return known;
    }

    private boolean swallowed(int cx, int cz) {
        Wish wish = wish(cx, cz);
        int radius = share(cx, cz, wish);
        if (radius < LEAST) {
            return true;
        }
        double reach = Isle.reach(radius);
        for (int rz = Math.floorDiv(cz, realm) - 1; rz <= Math.floorDiv(cz, realm) + 1; rz++) {
            for (int rx = Math.floorDiv(cx, realm) - 1; rx <= Math.floorDiv(cx, realm) + 1; rx++) {
                Wish great = great(rx, rz).orElse(null);
                if (great != null && Archipelago.length(wish.x - great.x, wish.z - great.z)
                        < great.reach() + Archipelago.STRAIT + reach) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Le rayon que ses voisines laissent à une île. */
    private int share(int cx, int cz, Wish wish) {
        // Deux voisines se partagent la mer entre elles, chacune selon ce qu'elle voulait.
        double reach = wish.reach();
        for (int dz = -3; dz <= 3; dz++) {
            for (int dx = -3; dx <= 3; dx++) {
                if ((dx != 0 || dz != 0) && !absent(cx + dx, cz + dz)) {
                    Wish other = wish(cx + dx, cz + dz);
                    double gap = Archipelago.length(wish.x - other.x, wish.z - other.z);
                    reach = Math.min(reach, (gap - Archipelago.STRAIT) * wish.reach()
                        / (wish.reach() + other.reach()));
                }
            }
        }
        return (int) Math.floor(reach / 1.5);
    }

    private Isle raise(int cx, int cz) {
        Wish wish = wish(cx, cz);
        Optional<Wish> great = greatAt(cx, cz);
        int radius = great.isPresent() ? great.get().radius : share(cx, cz, wish);
        Random random = random(cx, cz, 2);
        Face face = vast ? unlike(cx, cz) : face(cx, cz);
        Flora flora = face.flora;
        IsleKind kind = face.kind;
        int salt = random.nextInt() >>> 8;
        Isle isle = make(cx, cz, kind, flora, salt, wish, radius);
        PortSite cove = world.harbour(isle);
        if (cove == null) {
            // Un volcan trop près de sa côte pour garder sa lave : ce seront des collines.
            isle = make(cx, cz, IsleKind.COLLINES, flora, salt, wish, radius);
            cove = world.harbour(isle);
        }
        return isle.with(cove);
    }

    /** Ce que cette case peut porter, sous son climat. */
    private List<Face> choices(int cx, int cz) {
        Wish wish = wish(cx, cz);
        List<Face> choices = faces.get(zone(wish.x, wish.z));
        if (greatAt(cx, cz).isPresent()) {
            choices = choices.stream().filter(face -> VAST.contains(face.kind) && face.flora != Flora.MYCELIUM).toList();
        }
        if (isHome(cx, cz)) {
            choices = choices.stream().filter(face -> SHELTERED.contains(face.kind) && face.flora != Flora.MYCELIUM
                && face.flora != Flora.MARECAGES).toList();
        }
        return choices;
    }

    private Face face(int cx, int cz) {
        List<Face> choices = choices(cx, cz);
        // On déroule la liste d'une case à l'autre au lieu de tirer au sort : deux voisines diffèrent
        // toujours, et quelques traversées suffisent pour tout voir.
        return choices.get(Math.floorMod(cx + rowStep(choices.size()) * cz, choices.size()));
    }

    /**
     * Dans un archipel, deux îles de cases éloignées se touchent presque : la suivante de la liste, tant qu'une voisine
     * servie avant elle est déjà ainsi. L'ordre est tiré au sort, le même pour tous.
     */
    private Face unlike(int cx, int cz) {
        Face known = settled.get(key(cx, cz));
        if (known != null) {
            return known;
        }
        Face face = face(cx, cz);
        if (!isHome(cx, cz)) {
            Face given = wide ? dealt().get(key(cx, cz)) : null;
            if (given != null) {
                return given;
            }
            Set<Face> taken = new HashSet<>();
            long turn = random(cx, cz, 11).nextLong();
            Wish wish = wish(cx, cz);
            for (int dz = -4; dz <= 4; dz++) {
                for (int dx = -4; dx <= 4; dx++) {
                    boolean before = random(cx + dx, cz + dz, 11).nextLong() < turn
                        || wide && dealt().containsKey(key(cx + dx, cz + dz));
                    if ((dx != 0 || dz != 0) && before && !drowned(cx + dx, cz + dz)) {
                        Wish other = wish(cx + dx, cz + dz);
                        if (Archipelago.length(wish.x - other.x, wish.z - other.z) < (double) ALIKE * cell / CELL) {
                            taken.add(unlike(cx + dx, cz + dz));
                        }
                    }
                }
            }
            List<Face> choices = choices(cx, cz);
            for (int next = choices.indexOf(face), left = choices.size(); left > 0 && taken.contains(face); left--) {
                next = (next + 1) % choices.size();
                face = choices.get(next);
            }
        }
        if (settled.size() > KEPT) {
            settled.clear();
        }
        settled.put(key(cx, cz), face);
        return face;
    }

    /** Ce qui pousse sur les îles proches du départ : tous les climats y sont, le plus près possible. */
    private Map<Long, Face> dealt() {
        Map<Long, Face> known = dealt;
        if (known == null) {
            known = deal();
            dealt = known;
        }
        return known;
    }

    private Map<Long, Face> deal() {
        Isle one = home(Harbour.BRAISE);
        Isle two = home(Harbour.GALET);
        double x = (one.x() + two.x()) / 2.0;
        double z = (one.z() + two.z()) / 2.0;
        record Spot(int cx, int cz, double away) {}
        List<Spot> spots = new ArrayList<>();
        int around = (int) Math.ceil(DEALT / cell) + STRAY + 3;
        for (int cz = -around; cz <= around; cz++) {
            for (int cx = -around; cx <= around; cx++) {
                Point place = place(cx, cz, PUSHES);
                double away = Archipelago.length(place.x - x, place.z - z);
                if (away <= DEALT && !isHome(cx, cz) && !drowned(cx, cz)) {
                    spots.add(new Spot(cx, cz, away));
                }
            }
        }
        spots.sort(Comparator.comparingDouble(Spot::away));
        List<Flora> left = new ArrayList<>(List.of(Flora.values()));
        Collections.shuffle(left, new Random(Noise.mix(seed + 12)));
        left.removeAll(List.of(one.flora(), two.flora()));
        left.sort(Comparator.comparing(flora -> !RARE.contains(flora)));
        Map<Long, Face> given = new HashMap<>();
        for (Spot spot : spots) {
            List<Face> choices = choices(spot.cx, spot.cz);
            for (Flora flora : left) {
                List<Face> some = choices.stream().filter(face -> face.flora == flora).toList();
                if (!some.isEmpty()) {
                    given.put(key(spot.cx, spot.cz), some.get(random(spot.cx, spot.cz, 13).nextInt(some.size())));
                    left.remove(flora);
                    break;
                }
            }
        }
        return given;
    }

    /**
     * De combien on avance dans une liste en changeant de rangée, quand on avance d'un en changeant de
     * colonne. On garde le pas qui éloigne le plus deux îles pareilles : elles se répartissent alors sur
     * toute la mer, et chacune a la sienne à portée de voile.
     */
    private static int rowStep(int faces) {
        int best = 1;
        int farthest = 0;
        for (int step = 1; step < faces; step++) {
            int nearest = Integer.MAX_VALUE;
            for (int dz = 0; dz <= 5; dz++) {
                for (int dx = -5; dx <= 5; dx++) {
                    if ((dx != 0 || dz != 0) && Math.floorMod(dx + step * dz, faces) == 0) {
                        nearest = Math.min(nearest, dx * dx + dz * dz);
                    }
                }
            }
            if (nearest > farthest) {
                farthest = nearest;
                best = step;
            }
        }
        return best;
    }

    private Isle make(int cx, int cz, IsleKind kind, Flora flora, int salt, Wish wish, int radius) {
        return new Isle("ile-" + digits(cx) + "-" + digits(cz), names.of(cx, cz, kind), kind, flora,
            salt, wish.x, wish.z, radius, null);
    }

    /** Un nombre sans signe moins, qui se lirait comme un tiret. */
    private static String digits(int cell) {
        return cell < 0 ? "m" + -(long) cell : String.valueOf(cell);
    }

    private Optional<Archipelago.Islet> islet(int cx, int cz) {
        Optional<Archipelago.Islet> known = islets.get(key(cx, cz));
        if (known == null) {
            if (islets.size() > KEPT) {
                islets.clear();
            }
            known = Optional.ofNullable(drop(cx, cz));
            islets.put(key(cx, cz), known);
        }
        return known;
    }

    /** Le pas des îlots : il en tient davantage dans un archipel, et moins au large. */
    private int mesh() {
        return vast ? 340 : ISLET_CELL;
    }

    private Archipelago.Islet drop(int cx, int cz) {
        Random random = random(cx, cz, 3);
        double odds = ISLET_ODDS;
        boolean among = false;
        if (vast) {
            double x = (cx + 0.5) * mesh();
            double z = (cz + 0.5) * mesh();
            Group group = group(x, z);
            among = group.gathering == Gathering.ARCHIPEL && Archipelago.length(x - group.x, z - group.z) < (wide ? 2000 : 1500);
            odds = among ? 0.6 : 0.05;
        }
        if (random.nextDouble() >= odds) {
            return null;
        }
        Archipelago.Islet islet = new Archipelago.Islet(
            (int) Math.round((cx + 0.2 + 0.6 * random.nextDouble()) * mesh()),
            (int) Math.round((cz + 0.2 + 0.6 * random.nextDouble()) * mesh()),
            16 + random.nextInt(28), random.nextBoolean());
        for (Isle isle : isles(islet.x(), islet.z(), islet.x(), islet.z(), farthest())) {
            if (Archipelago.crowds(islet, isle, among ? -40 : 90)) {
                return null;
            }
        }
        return islet;
    }
}
