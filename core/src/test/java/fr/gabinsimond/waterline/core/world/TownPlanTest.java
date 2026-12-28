package fr.gabinsimond.waterline.core.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Toute graine doit donner deux vrais ports : personne ne choisit la place des maisons. */
class TownPlanTest {

    static LongStream seeds() {
        return LongStream.concat(LongStream.range(0, 16), LongStream.of(2017, -1, Long.MAX_VALUE));
    }

    private static final Set<TownPiece> BOTH = EnumSet.range(TownPiece.TAVERNE, TownPiece.PHARE);

    @ParameterizedTest
    @MethodSource("seeds")
    void bothPortsAreWhole(long seed) {
        Archipelago world = new Archipelago(seed);
        for (Harbour harbour : Harbour.values()) {
            PortSite site = world.isle(harbour).port();
            TownPlan plan = TownPlan.of(world, harbour);
            String where = harbour + " de la graine " + seed;

            Set<TownPiece> wanted = EnumSet.copyOf(BOTH);
            wanted.addAll(harbour == Harbour.BRAISE
                ? Set.of(TownPiece.CHANTIER, TownPiece.NID, TownPiece.NAVIRE_BRAISE)
                : Set.of(TownPiece.EGLISE, TownPiece.FORT, TownPiece.NAVIRE_GALET));
            wanted.removeIf(piece -> plan.find(piece).isPresent());
            assertEquals(Set.of(), wanted, where);
            assertTrue(plan.street().size() > 200, where);

            List<TownPlan.Placed> pieces = plan.pieces();
            for (TownPlan.Placed one : pieces) {
                assertTrue(one.covers(one.x(), one.z()), where + " : " + one);
                // Le pied du mât et le tableau restent libres.
                assertFalse(near(one, site.flagX(), site.flagZ(), 5), where + " : " + one);
                assertFalse(near(one, site.x(), site.z(), 3), where + " : " + one);
                boolean afloat = one.piece().name().startsWith("NAVIRE");
                for (int x = one.minX(); x <= one.maxX(); x++) {
                    for (int z = one.minZ(); z <= one.maxZ(); z++) {
                        int height = world.at(x, z).height();
                        if (afloat) {
                            assertTrue(height < one.y(), where + " : un navire échoué, " + one);
                        } else if (one.piece().seaborne()) {
                            assertTrue(height >= TownPlan.DECK - TownPlan.DEEPEST
                                && height <= one.y() + TownPlan.CUT, where + " : " + one);
                        } else if (one.piece() != TownPiece.GRUE) {
                            assertTrue(height >= Archipelago.SEA_LEVEL
                                && Math.abs(height - one.y()) <= TownPlan.STEEPEST, where + " : " + one);
                        }
                    }
                }
                for (TownPlan.Placed other : pieces) {
                    assertTrue(one == other || one.maxX() < other.minX() || other.maxX() < one.minX()
                        || one.maxZ() < other.minZ() || other.maxZ() < one.minZ(), where + " : " + one + other);
                }
            }
            everyDoorIsOnAStreet(plan, where);
            aShipCanDock(world, plan, site, where);
        }
    }

    private static boolean near(TownPlan.Placed piece, int x, int z, int gap) {
        return x >= piece.minX() - gap && x <= piece.maxX() + gap
            && z >= piece.minZ() - gap && z <= piece.maxZ() + gap;
    }

    /** Aucune maison sans rue : devant chaque façade, il y a des pavés. */
    private static void everyDoorIsOnAStreet(TownPlan plan, String where) {
        for (TownPlan.Placed one : plan.pieces()) {
            assertTrue(!one.piece().ashore() || plan.street().stream().anyMatch(cell -> near(one, cell.x(), cell.z(), 1)),
                where + " : pas de rue devant " + one);
        }
    }

    /** Du large jusqu'au bout du ponton, un couloir de neuf blocs reste libre et profond. */
    private static void aShipCanDock(Archipelago world, TownPlan plan, PortSite site, String where) {
        for (int out = TownPlan.PIER + 1; out < 200; out++) {
            for (int aside = -4; aside <= 4; aside++) {
                int x = site.x() + out * site.seaX() + aside * site.seaZ();
                int z = site.z() + out * site.seaZ() + aside * site.seaX();
                assertTrue(world.at(x, z).depth() >= 6, where + " : pas de fond en " + x + ", " + z);
                assertTrue(plan.pieces().stream().noneMatch(piece -> piece.covers(x, z)), where);
            }
        }
    }
}
