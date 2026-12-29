package fr.gabinsimond.waterline.core.world;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce que la mer et le vent ont fait aux îles : des criques où cacher un navire, des pitons au large des
 * côtes, des corniches sur les pentes. Seuls les mondes {@link Archipelago#WILD} en ont.
 */
final class Crags {

    /** Un piton dressé dans la mer, coiffé de verdure. */
    record Stack(int x, int z, int radius, int tall) {}

    /** Un piton au plus par carré de cette taille. */
    private static final int CELL = 46;
    /** Au-delà, la mer est au navire. */
    private static final int OFFSHORE = 62;
    private static final int CREEK_DEPTH = 6;
    private static final int LEDGE = 9;

    private final long seed;
    private final Noise creeks;
    private final Noise patches;
    private final Noise grain;

    Crags(long seed) {
        this.seed = seed;
        creeks = new Noise(seed, 8);
        patches = new Noise(seed, 9);
        grain = new Noise(seed, 10);
    }

    // ------------------------------------------------------------------ à terre

    /** La terre, une fois creusée et cassée en corniches. */
    double carve(Isle isle, double inland, int x, int z, double height) {
        double carved = ledge(isle, x, z, height);
        double creek = creek(isle, inland, x, z);
        if (creek >= 1) {
            return carved;
        }
        double bed = Archipelago.WATER_TOP - (isle.kind() == IsleKind.MARAIS ? 3 : CREEK_DEPTH)
            + grain.at(x / 13.0, z / 13.0);
        double wall = Archipelago.smooth(0.55, 1, creek);
        return Math.min(carved, bed + wall * (carved - bed));
    }

    /** L'écart au milieu de la crique la plus proche : 0 au milieu, 1 au bord, davantage au sec. */
    private double creek(Isle isle, double inland, int x, int z) {
        double width = width(isle, inland, x, z);
        return width < 0.004 ? 9 : Math.abs(creeks.at(x / 140.0, z / 140.0)) / width;
    }

    /** La largeur des criques à cette distance de la côte, à l'échelle de leur bruit ; nulle s'il n'y en a pas. */
    private static double width(Isle isle, double inland, int x, int z) {
        double far = switch (isle.kind()) {
            case FALAISES, MONTAGNE, LANDES, AIGUILLES, JUNGLE -> 0.34;
            case MARAIS -> 0.6;
            default -> 0;
        };
        if (inland >= far) {
            return 0;
        }
        double town = Archipelago.length(x - isle.port().flagX(), z - isle.port().flagZ());
        return 0.085 * (1 - inland / far) * Archipelago.smooth(110, 180, town);
    }

    /** Vrai si une grotte ouverte ici viderait une crique. */
    boolean nearCreek(Isle isle, double shore, int x, int z) {
        double width = width(isle, shore / isle.radius() - 0.03, x, z);
        return width > 0 && Math.abs(creeks.at(x / 140.0, z / 140.0)) < width + 0.035;
    }

    /** Une pente régulière se casse par endroits en gradins : un replat où pousse un arbre, puis la roche. */
    private double ledge(Isle isle, int x, int z, double height) {
        double above = height - Archipelago.SEA_LEVEL - 8;
        double strength = switch (isle.kind()) {
            case MONTAGNE, LANDES, FALAISES, AIGUILLES -> 1;
            case JUNGLE, COLLINES -> 0.6;
            default -> 0;
        };
        if (above <= 0 || strength == 0) {
            return height;
        }
        strength *= Archipelago.smooth(0, 10, above)
            * Archipelago.smooth(-0.1, 0.25, patches.fractal(x / 110.0, z / 110.0, 2));
        double step = above / LEDGE + 0.8 * grain.at(x / 60.0, z / 60.0);
        double part = step - Math.floor(step);
        return height + strength * LEDGE * (Archipelago.smooth(0.55, 0.95, part) - part);
    }

    // ------------------------------------------------------------------ au large

    List<Stack> stacks(Isle isle, Upland.Coast coast) {
        double often = switch (isle.kind()) {
            case FALAISES, AIGUILLES, JUNGLE -> 0.5;
            case MONTAGNE, LANDES, CALDEIRA, DESERT -> 0.32;
            case COLLINES -> 0.15;
            default -> 0;
        };
        List<Stack> stacks = new ArrayList<>();
        int reach = isle.reach();
        for (int cx = Math.floorDiv(isle.x() - reach, CELL); often > 0 && cx * CELL < isle.x() + reach; cx++) {
            for (int cz = Math.floorDiv(isle.z() - reach, CELL); cz * CELL < isle.z() + reach; cz++) {
                long draw = Noise.mix(seed + cx * 0x632BE59BD9B4E019L + cz * 0x8CB92BA72F3D8DD7L);
                if ((draw & 1023) >= often * 1024) {
                    continue;
                }
                int radius = 4 + (int) (draw >>> 10 & 7) * 5 / 7;
                int x = cx * CELL + 8 + (int) (draw >>> 16 & 31);
                int z = cz * CELL + 8 + (int) (draw >>> 24 & 31);
                int tall = radius * 2 + (int) (draw >>> 32 & 15) + (isle.kind() == IsleKind.JUNGLE ? 8 : 0);
                double off = -coast.inland(x, z) * isle.radius();
                PortSite port = isle.port();
                boolean fairway = port.outward(x, z) > -60 && port.aside(x, z) < 110;
                if (off > radius + 7 && off < OFFSHORE && !fairway
                        && Archipelago.length(x - isle.x(), z - isle.z()) + 1.5 * radius + 4 < reach) {
                    stacks.add(new Stack(x, z, radius, tall));
                }
            }
        }
        return List.copyOf(stacks);
    }

    /** Le fond de la mer, ou le piton qui en sort. */
    double stack(List<Stack> stacks, int x, int z, double height) {
        for (Stack stack : stacks) {
            double away = Archipelago.length(x - stack.x, z - stack.z) / stack.radius;
            if (away > 1.5) {
                continue;
            }
            double edge = away + 0.3 * grain.at(x / 6.0, z / 6.0);
            double top = Archipelago.WATER_TOP + stack.tall * (1 - 0.35 * edge * edge);
            height = Math.max(height, top + Archipelago.smooth(0.75, 1.2, edge) * (height - top));
        }
        return height;
    }

    // ------------------------------------------------------------------ le sol

    /** Sous les arbres, l'herbe laisse la place par taches. */
    Ground litter(Clime clime, int x, int z) {
        if (grain.fractal(x / 14.0, z / 14.0, 2) < 0.2) {
            return Ground.HERBE;
        }
        return switch (clime) {
            case FORET, FORET_SOMBRE, VIEUX_BOULEAUX, TAIGA, LANDES -> Ground.HUMUS;
            case JUNGLE, JUNGLE_CLAIRE, BAMBOUS, MARECAGE -> Ground.MOUSSE;
            case SAVANE, PLATEAU_DE_SAVANE, SAVANE_VENTEUSE, MESA_BOISEE -> Ground.TERRE_SECHE;
            default -> Ground.HERBE;
        };
    }

    /** Vrai dans une fissure encore chaude, en haut d'un volcan. */
    boolean glows(Terrain here, int x, int z) {
        Isle isle = here.isle();
        return Archipelago.length(x - isle.x(), z - isle.z()) < 0.3 * isle.radius()
            && Math.abs(grain.at(x / 31.0, z / 31.0)) < 0.045;
    }
}
