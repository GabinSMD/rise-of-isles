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
        return 90 + 0.72 * isle.radius();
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
            case MONTAGNE -> {
                Noise mountains = reliefs.mountains();
                yield (inland, x, z) -> {
                    double massif = smooth(0.24, 0.8, inland + 0.3 * (edge.compute(x, z) - 0.4));
                    double peaks = scale * massif * (0.16 + 0.76 * mountains.compute(x, z));
                    return lowland(inland, radius, 4 * plains.compute(x, z))
                        + cap(peaks * dale(valleys.compute(x, z), 0.9));
                };
            }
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
            case LANDES -> {
                Noise hills = reliefs.hills();
                Noise crests = reliefs.mountains();
                yield (inland, x, z) -> {
                    double massif = smooth(0.2, 0.6, inland + 0.3 * (edge.compute(x, z) - 0.4));
                    return lowland(inland, radius, 2.5 * plains.compute(x, z)) + cap(scale * massif
                        * (0.3 * hills.compute(x, z) + 0.42 * Math.pow(crests.compute(x, z), 1.6))
                        * dale(valleys.compute(x, z), 0.88));
                };
            }
            case JUNGLE -> {
                Noise hills = reliefs.dales();
                Noise towers = reliefs.towers();
                yield (inland, x, z) -> {
                    double massif = smooth(0.2, 0.5, inland + 0.3 * (edge.compute(x, z) - 0.4));
                    double tower = smooth(0.58, 0.7, towers.compute(x, z)) * smooth(0.1, 0.25, inland);
                    return lowland(inland, radius, 4 * plains.compute(x, z))
                        + scale * (0.23 * massif * hills.compute(x, z) + tower * (0.14 + 0.16 * massif))
                        * dale(valleys.compute(x, z), 0.7);
                };
            }
            case COLLINES -> {
                Noise hills = reliefs.dales();
                yield (inland, x, z) -> lowland(inland, radius, 4 * plains.compute(x, z))
                    + 0.44 * scale * smooth(0.1, 0.55, inland + 0.3 * (edge.compute(x, z) - 0.4))
                    * hills.compute(x, z) * dale(valleys.compute(x, z), 0.6);
            }
            case DESERT -> {
                Noise buttes = reliefs.torridonian();
                Noise dunes = reliefs.dunes();
                yield (inland, x, z) -> lowland(inland, radius, 4 * plains.compute(x, z) + 9 * dunes.compute(x, z))
                    + 0.5 * scale * smooth(0.2, 0.42, inland + 0.3 * (edge.compute(x, z) - 0.4))
                    * Math.max(0, buttes.compute(x, z) - 0.15);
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
                        + 20 * Math.min(1, cone / 24) * smooth(0, 0.16, down) * foot.compute(x, z);
                };
            }
            case PLAINE, ATOLL, MARAIS -> Upland.recipe(isle, reliefs);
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
