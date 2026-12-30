package fr.gabinsimond.waterline.core.world;

import static fr.gabinsimond.waterline.core.world.Archipelago.smooth;
import static fr.gabinsimond.waterline.core.world.Upland.lowland;

import fr.gabinsimond.waterline.core.world.terraforged.Noise;
import fr.gabinsimond.waterline.core.world.terraforged.Reliefs;

/**
 * Le relief des mondes neufs : des sommets qu'on voit de l'île voisine, des parois qui tombent dans la mer, et
 * entre eux des vallées qui mènent de la côte au cœur de l'île. Les plaines, les atolls et les marais restent bas :
 * une montagne ne paraît haute qu'à côté d'eux.
 */
final class Heights {

    /** Aucun sommet n'approche le plafond du monde. */
    private static final double CEILING = 205;

    private Heights() {}

    /** La taille des massifs d'une île. Les petites montent presque autant que les grandes : elles sont plus raides. */
    static double scale(Isle isle) {
        return 90 + 0.72 * Math.min(560, isle.radius());
    }

    /** La hauteur d'un volcan au bord de son cratère, au-dessus de la mer. */
    static double cone(Isle isle) {
        return Math.min(150, 0.42 * scale(isle));
    }

    /** Les îles qu'une rivière traverse. Une petite île n'en nourrit pas, un cratère
     * ou un lac se viderait, et le désert est sec. */
    static boolean river(Isle isle) {
        return isle.radius() >= 200 && switch (isle.kind()) {
            case VOLCAN, CALDEIRA, DESERT, ATOLL, MARAIS -> false;
            default -> true;
        };
    }

    static Upland.Recipe recipe(Isle isle, Reliefs reliefs, Noise valleys) {
        double radius = isle.radius();
        double scale = scale(isle);
        Noise plains = reliefs.plains();
        Noise edge = reliefs.plains();
        return switch (isle.kind()) {
            case MONTAGNE -> (inland, x, z) -> lowland(inland, radius, 4 * plains.compute(x, z));
            case FALAISES -> {
                Noise plateau = reliefs.plateau();
                yield (inland, x, z) -> {
                    double at = inland + 0.07 * (edge.compute(x, z) - 0.4);
                    // Des gorges à parois droites : une vallée évasée ne laisserait nulle part où bâtir.
                    double open = radius < 200 ? 1 : 1 - 0.9 * smooth(0.87, 0.93, valleys.compute(x, z));
                    // Une paroi sur la mer, une seconde au-dessus, puis le toit de l'île.
                    double walls = 0.13 * scale * smooth(0.035, 0.065, at)
                        + 0.12 * scale * smooth(0.23, 0.27, at + 0.12 * (plains.compute(x, z) - 0.4))
                        + 0.13 * scale * smooth(0.4, 0.6, at) * plateau.compute(x, z);
                    return lowland(inland, radius, 1.4 * plains.compute(x, z)) + walls * open;
                };
            }
            case LANDES -> (inland, x, z) -> lowland(inland, radius, 2.5 * plains.compute(x, z));
            case JUNGLE -> {
                Noise towers = reliefs.towers();
                yield (inland, x, z) -> lowland(inland, radius, 4 * plains.compute(x, z))
                    + 0.17 * scale * smooth(0.64, 0.75, towers.compute(x, z)) * smooth(0.1, 0.25, inland)
                    * dale(valleys.compute(x, z), 0.7);
            }
            case COLLINES -> (inland, x, z) -> lowland(inland, radius, 4 * plains.compute(x, z));
            case DESERT -> {
                Noise tables = reliefs.tables();
                Noise dunes = reliefs.dunes();
                yield (inland, x, z) -> {
                    double at = tables.compute(x, z) - 0.09
                        - 0.3 * (1 - smooth(0.12, 0.42, inland)) - 0.2 * smooth(0.7, 0.92, valleys.compute(x, z));
                    // Un long talus, la muraille, puis un toit à peine bombé.
                    double mesa = 0.1 * smooth(0.28, 0.41, at) + 0.16 * smooth(0.41, 0.43, at)
                        + 0.08 * smooth(0.53, 0.55, at) + 0.05 * smooth(0.43, 0.8, at);
                    return lowland(inland, radius, 3 * plains.compute(x, z)
                        + 17 * dunes.compute(x, z) * (1 - smooth(0.2, 0.32, at))) + scale * mesa;
                };
            }
            case AIGUILLES -> {
                Noise hills = reliefs.hills();
                yield (inland, x, z) -> lowland(inland, radius, 3.5 * plains.compute(x, z))
                    + 0.2 * scale * smooth(0.12, 0.5, inland) * hills.compute(x, z);
            }
            case CALDEIRA -> {
                Noise crest = reliefs.lowlands();
                yield (inland, x, z) -> {
                    double away = Math.hypot(x, z) / radius;
                    double ring = smooth(Archipelago.LAKE + 0.02, 0.4, away) * (1 - smooth(0.4, 0.8, away));
                    double ground = lowland(inland, radius, 8 * plains.compute(x, z));
                    ground = Archipelago.SEA_LEVEL + (ground - Archipelago.SEA_LEVEL)
                        * smooth(Archipelago.LAKE, 0.36, away);
                    // La couronne est ébréchée : c'est par là qu'on entre.
                    return ground + 0.42 * scale * Math.pow(ring, 1.3) * (0.2 + 1.2 * crest.compute(x, z));
                };
            }
            case VOLCAN -> {
                Noise foot = reliefs.lowlands();
                yield (inland, x, z) -> {
                    double away = Math.hypot(x, z) / radius;
                    double down = Math.max(0, (away - Archipelago.CRATER) / 0.56);
                    double cone = down >= 1 ? 0 : cone(isle) * Math.pow(1 - down, 1.9);
                    double ground = lowland(inland, radius, 11 * plains.compute(x, z)
                        + 4 * foot.compute(x, z));
                    return Math.max(ground, Archipelago.SEA_LEVEL + cone)
                        // Des ravines descendent du sommet en étoile.
                        - 0.3 * cone * smooth(0.12, 0.4, down)
                        * Math.pow(1 - Math.abs(Math.sin(7 * Math.atan2(z, x) + 5 * foot.compute(x, z))), 2)
                        + 20 * Math.min(1, cone / 24) * smooth(0, 0.16, down) * foot.compute(x, z);
                };
            }
            case PLAINE, ATOLL, MARAIS -> Upland.recipe(isle, reliefs);
        };
    }

    /**
     * Le massif d'une île, que l'eau sculpte ensuite : voir {@link Erosion}.
     *
     * @param lift où la terre se soulève, de 0 à 1
     * @param top la hauteur du plus haut sommet, en blocs
     * @param steepest la pente la plus raide qui tienne, en blocs par bloc
     */
    record Massif(Upland.Recipe lift, double top, double steepest) {}

    /** Le massif de cette île, ou {@code null} si son relief ne vient pas de l'eau. */
    static Massif massif(Isle isle, Reliefs reliefs, Noise valleys) {
        double foot = switch (isle.kind()) {
            case MONTAGNE -> 0.12;
            case JUNGLE, LANDES, COLLINES -> 0.16;
            default -> -1;
        };
        if (foot < 0) {
            return null;
        }
        Noise edge = reliefs.plains();
        Noise blocks = reliefs.lowlands();
        Upland.Recipe lift = (inland, x, z) -> {
            // La plaine garde un côté de l'île : le massif y vient mourir en pente douce.
            double in = inland - foot - (isle.kind() == IsleKind.JUNGLE ? 0.5 : 0.4) * edge.compute(x, z);
            double valley = valleys.compute(x, z);
            return valley > 0.92 || in <= 0 ? 0
                : (0.25 + 0.75 * smooth(0, 0.45, in)) * (0.35 + 0.65 * blocks.compute(x, z)) * (1 - 0.75 * smooth(0.7, 0.92, valley));
        };
        double radius = isle.radius();
        return switch (isle.kind()) {
            case MONTAGNE -> new Massif(lift, Math.min(240, 90 + 0.66 * radius), 1.7);
            case JUNGLE -> new Massif(lift, Math.min(150, 24 + 0.42 * radius), 2);
            case LANDES -> new Massif(lift, Math.min(200, 24 + 0.42 * radius), 1.6);
            default -> new Massif(lift, Math.min(196, 16 + 0.32 * radius), 1.1);
        };
    }

    /** Ce que la vallée laisse au relief : tout sur les hauteurs, presque rien au fond. */
    private static double dale(double valley, double deep) {
        return 1 - deep * smooth(0.6, 0.93, valley);
    }

    /** Un sommet trop haut s'arrondit au lieu de se faire couper. */
    private static double cap(double rise) {
        return rise < CEILING * 0.6 ? rise
            : CEILING * (0.6 + 0.4 * (1 - Math.exp(-(rise / CEILING - 0.6) / 0.4)));
    }
}
