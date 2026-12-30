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
    /** La berge d'une rivière, sur l'échelle de {@link Upland#valley}. */
    private static final double BANK = 0.95;
    /** D'où la pente descend vers elle. */
    private static final double SLOPE = 0.86;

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
    double carve(Isle isle, double inland, int x, int z, double height, double valley) {
        double carved = river(isle, ledge(isle, x, z, height), x, z, valley);
        double creek = creek(isle, inland, x, z);
        if (creek >= 1) {
            return carved;
        }
        double bed = Archipelago.WATER_TOP - (isle.kind() == IsleKind.MARAIS ? 3 : CREEK_DEPTH)
            + grain.at(x / 13.0, z / 13.0);
        double wall = Archipelago.smooth(0.55, 1, creek);
        return Math.min(carved, bed + wall * (carved - bed));
    }

    /** Au fond d'une vallée, une rivière au niveau de la mer : on la remonte en barque jusqu'au cœur de l'île. */
    private double river(Isle isle, double height, int x, int z, double valley) {
        double ragged = valley + 0.012 * grain.at(x / 9.0, z / 9.0);
        // Dans les falaises, une gorge ; ailleurs, le pré descend jusqu'à l'eau.
        double slope = isle.kind() == IsleKind.FALAISES ? 0.93 : SLOPE;
        if (ragged < slope) {
            return height;
        }
        double town = Archipelago.length(x - isle.port().flagX(), z - isle.port().flagZ());
        double here = Archipelago.smooth(110, 180, town);
        double meadow = Archipelago.SEA_LEVEL + 0.6 + 0.8 * grain.at(x / 17.0, z / 17.0);
        double bank = height + here * Archipelago.smooth(slope, BANK, ragged) * Math.min(0, meadow - height);
        double bed = Archipelago.WATER_TOP - 3.5 + grain.at(x / 13.0, z / 13.0);
        return bank + here * Archipelago.smooth(BANK, 0.972, ragged) * Math.min(0, bed - bank);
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
        if (isle.radius() >= Seas.GREAT_LEAST) {
            // Une crique reste près de la mer : sur une très grande île, elle deviendrait un fleuve qui tourne en rond.
            far *= 420.0 / isle.radius();
        }
        if (inland >= far) {
            return 0;
        }
        double town = Archipelago.length(x - isle.port().flagX(), z - isle.port().flagZ());
        return 0.085 * (1 - inland / far) * Archipelago.smooth(110, 180, town);
    }

    /** Vrai si une grotte ouverte ici viderait une crique. */
    boolean nearCreek(Isle isle, double shore, int x, int z, double valley) {
        if (valley > SLOPE) {
            return true;
        }
        double width = width(isle, shore / isle.radius() - 0.03, x, z);
        return width > 0 && Math.abs(creeks.at(x / 140.0, z / 140.0)) < width + 0.035;
    }

    /** Une pente régulière se casse par endroits en gradins : un replat où pousse un arbre, puis la roche. */
    private double ledge(Isle isle, int x, int z, double height) {
        double above = height - Archipelago.SEA_LEVEL - 8;
        double strength = switch (isle.kind()) {
            case FALAISES, AIGUILLES -> 1;
            case MONTAGNE, LANDES, JUNGLE -> 0.35; // l'eau a déjà fait le travail
            case COLLINES -> 0;
            default -> 0;
        };
        if (above <= 0 || strength == 0) {
            return height;
        }
        // Les falaises sont en gradins partout : de grandes marches, où une ville tient sur chacune.
        boolean cliffs = isle.kind() == IsleKind.FALAISES;
        double tread = cliffs ? 19 : LEDGE;
        strength *= Archipelago.smooth(0, cliffs ? 4 : 10, above)
            * (cliffs ? 1 : Archipelago.smooth(-0.1, 0.25, patches.fractal(x / 110.0, z / 110.0, 2)));
        double step = above / tread + (cliffs ? 0.2 : 0.8) * grain.at(x / 60.0, z / 60.0);
        double part = step - Math.floor(step);
        return height + strength * tread * (Archipelago.smooth(cliffs ? 0.76 : 0.55, 0.95, part) - part);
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
        // De grandes taches, au bord déchiqueté.
        if (patches.fractal(x / 52.0, z / 52.0, 2) + 0.35 * grain.at(x / 7.0, z / 7.0) < 0.12) {
            return Ground.HERBE;
        }
        return switch (clime) {
            case FORET, FORET_SOMBRE, VIEUX_BOULEAUX, TAIGA, LANDES -> Ground.HUMUS;
            case JUNGLE, JUNGLE_CLAIRE, BAMBOUS, MARECAGE -> Ground.MOUSSE;
            case SAVANE, PLATEAU_DE_SAVANE, SAVANE_VENTEUSE, MESA_BOISEE -> Ground.TERRE_SECHE;
            default -> Ground.HERBE;
        };
    }

    /** La pierre à nu d'une montagne, ou {@code null} là où la terre et la neige tiennent. */
    Ground scar(Clime clime, int x, int z, int slope) {
        double patch = patches.fractal(x / 34.0, z / 34.0, 2) + 0.45 * grain.fractal(x / 9.0, z / 9.0, 2);
        return switch (clime) {
            case SOMMET -> slope <= 1 && patch > 0.2 ? Ground.HERBE : patch < -0.22 ? Ground.EBOULIS : Ground.ROCHE_MELEE;
            // Plus c'est raide, moins la neige tient ; jamais au même endroit pour deux pentes voisines.
            case NEIGE, BOSQUET_ENNEIGE, PICS_GELES, PICS_ACERES, PICS_DE_GLACE -> slope >= 6
                || patch > 0.5 - 0.17 * slope ? patch > 0.45 && slope < 4 ? Ground.EBOULIS : Ground.ROCHE_MELEE : null;
            default -> slope >= 5 || slope == 4 && patch > -0.12 || slope == 3 && patch > 0.24
                ? Ground.ROCHE_MELEE : slope == 2 && patch > 0.52 ? Ground.EBOULIS : null;
        };
    }

    /** Une veine de roche dans une pente d'herbe. */
    boolean vein(int x, int z, int slope) {
        return slope >= 2 && grain.fractal(x / 21.0, z / 21.0, 2) > (slope > 2 ? 0.05 : 0.3);
    }

    /** L'épaisseur du bois : 0 dans une clairière, 1 au cœur d'un bosquet. */
    double stand(int x, int z) {
        return Archipelago.smooth(-0.14, 0.16, patches.fractal(x / 105.0 + 300, z / 105.0, 2));
    }

    /** Un bosquet est d'une même famille : ce tirage est le même pour tous ses arbres. */
    long family(int x, int z) {
        double bendX = x + 22 * grain.at(x / 40.0, z / 40.0);
        double bendZ = z + 22 * grain.at(x / 40.0 + 90, z / 40.0);
        return Noise.mix(seed + (long) Math.floor(bendX / 72) * 341873128712L + (long) Math.floor(bendZ / 72) * 132897987541L);
    }

    /** Vrai dans une fissure encore chaude, en haut d'un volcan. */
    boolean glows(Terrain here, int x, int z) {
        Isle isle = here.isle();
        return Archipelago.length(x - isle.x(), z - isle.z()) < 0.3 * isle.radius()
            && Math.abs(grain.at(x / 31.0, z / 31.0)) < 0.045;
    }
}
