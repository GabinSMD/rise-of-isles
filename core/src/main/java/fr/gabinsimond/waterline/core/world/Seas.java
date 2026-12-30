package fr.gabinsimond.waterline.core.world;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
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
    static final int CELL = 1200;
    /**
     * Chaque île tombe au hasard dans sa case ou un peu à côté, puis les trop proches se repoussent,
     * plusieurs fois de suite : vues de haut elles ne s'alignent plus, et l'écart reste régulier.
     */
    private static final double DRIFT = 0.55;
    private static final double ELBOW = 0.95 * CELL;
    private static final double PUSH = 0.3;
    private static final int PUSHES = 8;
    /** Le plus loin qu'une île finisse du milieu de sa case, en cases. */
    private static final int STRAY = 2;
    private static final int ISLET_CELL = 640;
    private static final double ISLET_ODDS = 0.4;

    /**
     * Une très grande île par carré de tant de cases, jamais à son bord : on en croise une tous les huit mille blocs
     * environ, et le premier port est au coin de quatre carrés. Elle prend la place de ses voisines trop proches ;
     * toutes les autres gardent leur place, leur taille et leur nom.
     */
    private static final int REALM = 7;
    private static final int GREAT = 900;
    /** Plus petite, elle n'aurait plus rien d'extraordinaire. */
    static final int GREAT_LEAST = 780;
    /** Ce qui donne une chaîne de montagnes, des gorges ou de grandes vallées, et de quoi bâtir partout. */
    private static final Set<IsleKind> VAST =
        EnumSet.of(IsleKind.MONTAGNE, IsleKind.LANDES, IsleKind.JUNGLE, IsleKind.COLLINES);

    /** Au-delà, on oublie tout et on recalcule : la mémoire ne grandit pas avec le monde. */
    private static final int KEPT = 8192;

    /**
     * Le nord est froid, le sud est chaud, et passé les glaces ou les déserts tout recommence en sens
     * inverse. Du plus froid au plus chaud, il y a une moitié de tour : jamais une banquise à côté d'une
     * jungle, toujours les climats d'entre les deux à traverser.
     */
    private static final double TURN = 20_000;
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
    private final ConcurrentHashMap<Long, Optional<Wish>> greats = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Boolean> drowned = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Isle> isles = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Optional<Archipelago.Islet>> islets = new ConcurrentHashMap<>();

    Seas(long seed, Archipelago world, boolean vast) {
        this.vast = vast;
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
        double turn = z / TURN + HOME;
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
        return vast ? Isle.reach(GREAT + 150) + CELL / 2 : CELL;
    }

    private boolean isHome(int cx, int cz) {
        int[] side = SIDES[(int) (seed & 3)];
        return cx == 0 && cz == 0 || cx == side[0] && cz == side[1];
    }

    /** Les îles dont le centre est à moins de {@code reach} blocs d'un rectangle. */
    List<Isle> isles(double west, double north, double east, double south, double reach) {
        List<Isle> found = new ArrayList<>();
        for (int cz = near(north - reach) - STRAY; cz <= near(south + reach) + STRAY; cz++) {
            for (int cx = near(west - reach) - STRAY; cx <= near(east + reach) + STRAY; cx++) {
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
        List<Archipelago.Islet> found = new ArrayList<>();
        for (int cz = cell(north - reach, ISLET_CELL); cz <= cell(south + reach, ISLET_CELL); cz++) {
            for (int cx = cell(west - reach, ISLET_CELL); cx <= cell(east + reach, ISLET_CELL); cx++) {
                islet(cx, cz).ifPresent(found::add);
            }
        }
        return found;
    }

    /** La case des îles où tombe un bloc : la première est centrée sur l'origine du monde. */
    private static int near(double block) {
        return (int) Math.floor(block / CELL + 0.5);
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
        Random random = random(cx, cz, 4);
        double drift = isHome(cx, cz) ? 0.04 : DRIFT;
        return new Point((cx + drift * (2 * random.nextDouble() - 1)) * CELL,
            (cz + drift * (2 * random.nextDouble() - 1)) * CELL);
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
                if (dx != 0 || dz != 0) {
                    Point other = place(cx + dx, cz + dz, turn - 1);
                    double gap = Math.max(1, Archipelago.length(here.x - other.x, here.z - other.z));
                    double elbow = isHome(cx + dx, cz + dz) ? 1.15 * ELBOW : ELBOW;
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
        int radius = isHome(cx, cz) ? 560 : size < 0.4 ? 200 + random.nextInt(50)
            : size < 0.75 ? 240 + random.nextInt(90)
            : size < 0.94 ? 330 + random.nextInt(90)
            : 420 + random.nextInt(100);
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
            Wish wish = wish(cell[0], cell[1]);
            double reach = Isle.reach(GREAT + random(rx, rz, 5).nextInt(150));
            for (Harbour harbour : Harbour.values()) {
                Isle home = home(harbour);
                reach = Math.min(reach, Archipelago.length(wish.x - home.x(), wish.z - home.z())
                    - Archipelago.STRAIT - home.reach());
            }
            int radius = (int) Math.floor(reach / 1.5);
            known = radius < GREAT_LEAST || faces.get(zone(wish.x, wish.z)).stream().noneMatch(f -> VAST.contains(f.kind))
                ? Optional.empty() : Optional.of(new Wish(wish.x, wish.z, radius));
            greats.put(key(rx, rz), known);
        }
        return known;
    }

    /** La case de la très grande île d'un carré : au milieu, à une case près. */
    private int[] throne(int rx, int rz) {
        Random random = random(rx, rz, 6);
        return new int[] {rx * REALM + REALM / 2 - 1 + random.nextInt(3), rz * REALM + REALM / 2 - 1 + random.nextInt(3)};
    }

    /** La très grande île de cette case, s'il y en a une. */
    private Optional<Wish> greatAt(int cx, int cz) {
        int rx = Math.floorDiv(cx, REALM);
        int rz = Math.floorDiv(cz, REALM);
        int[] cell = throne(rx, rz);
        return vast && cell[0] == cx && cell[1] == cz ? great(rx, rz) : Optional.empty();
    }

    /** Vrai si une très grande île a pris la place de celle-ci. */
    private boolean drowned(int cx, int cz) {
        if (!vast || isHome(cx, cz)) {
            return false;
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
        double reach = Isle.reach(share(cx, cz, wish));
        for (int rz = Math.floorDiv(cz, REALM) - 1; rz <= Math.floorDiv(cz, REALM) + 1; rz++) {
            for (int rx = Math.floorDiv(cx, REALM) - 1; rx <= Math.floorDiv(cx, REALM) + 1; rx++) {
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
                if (dx != 0 || dz != 0) {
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
        List<Face> choices = faces.get(zone(wish.x, wish.z));
        if (great.isPresent()) {
            choices = choices.stream().filter(face -> VAST.contains(face.kind) && face.flora != Flora.MYCELIUM).toList();
        }
        if (isHome(cx, cz)) {
            choices = choices.stream().filter(face -> SHELTERED.contains(face.kind) && face.flora != Flora.MYCELIUM
                && face.flora != Flora.MARECAGES).toList();
        }
        // On déroule la liste d'une case à l'autre au lieu de tirer au sort : deux voisines diffèrent
        // toujours, et quelques traversées suffisent pour tout voir.
        Face face = choices.get(Math.floorMod(cx + rowStep(choices.size()) * cz, choices.size()));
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

    private Archipelago.Islet drop(int cx, int cz) {
        Random random = random(cx, cz, 3);
        if (random.nextDouble() >= ISLET_ODDS) {
            return null;
        }
        Archipelago.Islet islet = new Archipelago.Islet(
            (int) Math.round((cx + 0.2 + 0.6 * random.nextDouble()) * ISLET_CELL),
            (int) Math.round((cz + 0.2 + 0.6 * random.nextDouble()) * ISLET_CELL),
            16 + random.nextInt(28), random.nextBoolean());
        for (Isle isle : isles(islet.x(), islet.z(), islet.x(), islet.z(), farthest())) {
            if (Archipelago.crowds(islet, isle)) {
                return null;
            }
        }
        return islet;
    }
}
