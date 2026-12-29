package fr.gabinsimond.waterline.core.world;

import java.util.Locale;
import java.util.function.Predicate;

/** La carte de l'archipel : un dessin vu du ciel, et la liste des îles pour les autres outils. */
public final class Chart {

    private static final int DEEP = 0x14324A;
    private static final int ICE = 0xB9D3DC;
    private static final int OUTLINE = 0x3B2A20;
    /** Une terre où personne n'a débarqué : sa côte se voit du large, le reste est du parchemin nu. */
    static final int BLANK = 0xC9B483;
    private static final int[] SEA = {0x3F8791, 0x2F7181, 0x24596E, 0x1B4560, 0x173B54};
    private static final int[] SEA_DEPTHS = {4, 10, 18, 27, 34};

    private Chart() {}

    /** Côté de la carte, en blocs. La mer continue sans fin au-delà. */
    public static final int SPAN = 2 * Archipelago.WORLD_RADIUS;

    /**
     * Dessine les mers autour des premiers ports, le nord en haut.
     *
     * @param size côté de l'image, en pixels
     * @return les pixels 0xRRGGBB, ligne par ligne
     */
    public static int[] paint(Archipelago world, int size) {
        return paint(world, size, -Archipelago.WORLD_RADIUS, -Archipelago.WORLD_RADIUS, SPAN);
    }

    /** Dessine un carré du monde, depuis son coin nord-ouest. */
    public static int[] paint(Archipelago world, int size, int west, int north, int span) {
        return paint(world, size, west, north, span, isle -> true);
    }

    /** @param known les îles déjà découvertes ; des autres, on ne dessine que la côte */
    static int[] paint(Archipelago world, int size, int west, int north, int span,
                       Predicate<Isle> known) {
        double step = (double) span / size;
        Terrain[] cells = new Terrain[(size + 2) * (size + 2)];
        for (int row = -1; row <= size; row++) {
            for (int column = -1; column <= size; column++) {
                cells[(row + 1) * (size + 2) + column + 1] =
                    world.at(at(west, column, step), at(north, row, step));
            }
        }
        int[] pixels = new int[size * size];
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                int i = (row + 1) * (size + 2) + column + 1;
                pixels[row * size + column] = colour(world, cells, i, size + 2, step,
                    at(west, column, step), at(north, row, step), known);
            }
        }
        return pixels;
    }

    private static int at(int origin, int pixel, double step) {
        return origin + (int) Math.floor((pixel + 0.5) * step);
    }

    private static int colour(Archipelago world, Terrain[] cells, int i, int width, double step,
                              int x, int z, Predicate<Isle> known) {
        Terrain here = cells[i];
        boolean secret = secret(here, known);
        if (!secret && here.height() < Archipelago.WATER_TOP && !here.lava()) {
            Clime sea = world.clime(here, x, z);
            if (sea == Clime.BANQUISE || sea == Clime.LARGE_GELE) {
                return ICE;
            }
            for (int band = 0; band < SEA.length; band++) {
                if (here.depth() <= SEA_DEPTHS[band]) {
                    return SEA[band];
                }
            }
            return DEEP;
        }
        if (secret && here.height() < Archipelago.WATER_TOP && here.shore() > 0 && world.wild()) {
            return BLANK; // l'entrée d'une crique : sa côte s'interrompt
        }
        for (int next : new int[] {i - 1, i + 1, i - width, i + width}) {
            if (cells[next].height() < Archipelago.WATER_TOP && !cells[next].lava() && !secret(cells[next], known)) {
                return OUTLINE;
            }
        }
        if (secret) {
            return BLANK;
        }
        int rise = 0;
        for (int next : new int[] {i - 1, i + 1, i - width, i + width}) {
            rise = Math.max(rise, Math.abs(cells[next].height() - here.height()));
        }
        int base = switch (world.ground(here, x, z, (int) Math.round(rise / step))) {
            case SABLE -> 0xDCC487;
            case GALETS -> 0xB3AC9C;
            case ROCHE -> 0x93887C;
            case BASALTE, COULEE -> 0x57505A;
            case BOUE -> 0x6B6243;
            case NEIGE -> 0xEEF2F4;
            case CENDRE -> 0x7A7672;
            case SEL -> 0xEDE6D6;
            case TERRE_CUITE -> 0xB0603A;
            case SABLE_ROUGE -> 0xC8743A;
            case MYCELIUM -> 0x8B6F86;
            case LAVE -> 0xF08A2C;
            case QUAI -> 0xB98B52;
            default -> switch (world.clime(here, x, z)) {
                case JUNGLE -> 0x3F7A35;
                case JUNGLE_CLAIRE -> 0x5E9440;
                case FORET -> 0x4F8440;
                case FORET_SOMBRE -> 0x33582E;
                case BOULEAUX -> 0x74A05A;
                case TOURNESOLS -> 0x9DB84C;
                case FLEURS -> 0x86AD5C;
                case CERISIERS -> 0xDFA0BC;
                case TAIGA -> 0x4A7558;
                case VIEUX_EPICEAS -> 0x3D5F45;
                case LANDES -> 0x7F9A74;
                case BAMBOUS -> 0x7DB043;
                case SAVANE -> 0xA7A152;
                case PLATEAU_DE_SAVANE, SAVANE_VENTEUSE -> 0xB5A862;
                case MANGROVE -> 0x55703A;
                case MARECAGE -> 0x5C6B45;
                case MESA_BOISEE -> 0x9C7F43;
                case VIEUX_BOULEAUX -> 0x6C9656;
                case ALPAGE -> 0x83BB6D;
                case VIEUX_PINS -> 0x486B48;
                case COLLINES_VENTEUSES -> 0x8A9F86;
                case PLAINE_ENNEIGEE, RIVAGE_ENNEIGE -> 0xE3EAEC;
                case TAIGA_ENNEIGEE -> 0xB4C8C2;
                default -> 0x7DA64F;
            };
        };
        if (here.lava()) {
            return base;
        }
        // La lumière vient du nord-ouest, comme sur toutes les cartes.
        double slope = (cells[i + 1].height() - cells[i - 1].height()
            + cells[i + width].height() - cells[i - width].height()) / (2 * step);
        return shade(base, 1 + Math.max(-0.32, Math.min(0.26, 0.3 * slope)));
    }

    /** Dans les terres d'une île inconnue, lacs et lagons compris : ils diraient déjà ce qu'elle est. */
    private static boolean secret(Terrain cell, Predicate<Isle> known) {
        return cell.isle() != null && !known.test(cell.isle())
            && (cell.shore() > 0 || cell.height() >= Archipelago.WATER_TOP || cell.lava());
    }

    private static int shade(int rgb, double light) {
        int r = (int) Math.min(255, (rgb >> 16 & 255) * light);
        int g = (int) Math.min(255, (rgb >> 8 & 255) * light);
        int b = (int) Math.min(255, (rgb & 255) * light);
        return r << 16 | g << 8 | b;
    }

    /** Les îles, au format que lisent le site, le launcher et le panel. */
    public static String json(Archipelago world) {
        StringBuilder out = new StringBuilder("{\n  \"graine\": \"" + world.seed()
            + "\",\n  \"rayon\": " + Archipelago.WORLD_RADIUS + ",\n  \"iles\": [");
        String separator = "\n";
        for (Isle isle : world.isles()) {
            PortSite port = isle.port();
            out.append(separator).append(String.format(Locale.ROOT,
                "    { \"id\": \"%s\", \"nom\": \"%s\", \"visage\": \"%s\", \"climat\": \"%s\", "
                    + "\"x\": %d, \"z\": %d, \"rayon\": %d, \"eaux\": %d, "
                    + "\"port\": { \"x\": %d, \"y\": %d, \"z\": %d } }",
                isle.id(), isle.title(), lower(isle.kind()), lower(isle.flora().zone()),
                isle.x(), isle.z(), isle.radius(), isle.waters(),
                port.x(), PortSite.Y, port.z()));
            separator = ",\n";
        }
        return out.append("\n  ]\n}\n").toString();
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
