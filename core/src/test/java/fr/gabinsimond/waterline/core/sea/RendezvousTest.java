package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Zone;
import fr.gabinsimond.waterline.core.world.Archipelago;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RendezvousTest {

    private static final double NEAREST = 350;
    private static final double FARTHEST = 1100;

    @Test
    void uneCourseALaLongueurPromise() {
        Spot from = new Spot(200, -90);
        for (int seed = 0; seed < 50; seed++) {
            // La mer n'est libre que d'un côté : l'arrivée s'y trouve.
            Spot goal = Rendezvous.across(from, 700, (x, z) -> x > 300, new Random(seed)).orElseThrow();
            double away = goal.away(200, -90);
            assertTrue(goal.x() > 300 && away > 628 && away < 772, "à " + away);
        }
        assertTrue(Rendezvous.across(from, 700, (x, z) -> false, new Random(1)).isEmpty());
    }

    @Test
    void uneRoutePasseParLeMilieuSansRevenirSurSesPas() {
        Spot middle = new Spot(200, -90);
        for (int seed = 0; seed < 50; seed++) {
            List<Spot> ends = Rendezvous.through(middle, 1800, (x, z) -> true, new Random(seed)).orElseThrow();
            Spot from = ends.get(0);
            Spot to = ends.get(1);
            assertTrue(from.away(to.x(), to.z()) > 1440, "à " + from.away(to.x(), to.z()));
            assertTrue(from.away(200, -90) < 991 && to.away(200, -90) < 991);
        }
        assertTrue(Rendezvous.through(middle, 1800, (x, z) -> x > 900, new Random(1)).isEmpty(), "d'un seul côté");
        assertEquals(new Zone(15, 5, 160), Rendezvous.shift(new Zone(10, 10, 160), new Spot(0, 0), new Spot(5, -5)));
    }

    @Test
    void unMarinSeulAUneTraverseeRaisonnable() {
        for (int seed = 0; seed < 50; seed++) {
            Spot spot = Rendezvous.between(List.of(new double[] {900, -400}), NEAREST, FARTHEST,
                (x, z) -> true, new Random(seed)).orElseThrow();
            double away = spot.away(900, -400);
            assertTrue(away >= NEAREST && away <= FARTHEST + 1, "à " + away);
        }
    }

    @Test
    void deuxCampsFontAPeuPresLaMemeRoute() {
        for (int seed = 0; seed < 50; seed++) {
            Spot spot = Rendezvous.between(List.of(new double[] {-900, 0}, new double[] {900, 0}), NEAREST, FARTHEST,
                (x, z) -> true, new Random(seed)).orElseThrow();
            double gap = Math.abs(spot.away(-900, 0) - spot.away(900, 0));
            assertTrue(gap < 500, "l'un a " + gap + " blocs d'avance");
        }
    }

    @Test
    void unMarinPartiAuBoutDuMondeNAttirePasTousLesAutres() {
        List<double[]> sailors = List.of(new double[] {0, 0}, new double[] {300, 0}, new double[] {60_000, 0});
        Spot spot = Rendezvous.between(sailors, NEAREST, FARTHEST, (x, z) -> true, new Random(3)).orElseThrow();
        assertTrue(spot.away(150, 0) <= FARTHEST + 1);
    }

    @Test
    void personneEnMerOuNullePartOuAller() {
        assertEquals(Optional.empty(), Rendezvous.between(List.of(), NEAREST, FARTHEST, (x, z) -> true, new Random(1)));
        assertEquals(Optional.empty(), Rendezvous.between(List.of(new double[] {0, 0}), NEAREST, FARTHEST,
            (x, z) -> false, new Random(1)));
    }

    @Test
    void leCercleSeResserreSansJamaisPerdreLEpave() {
        for (int seed = 0; seed < 300; seed++) {
            Random dice = new Random(seed);
            Spot spot = new Spot(dice.nextInt(2000) - 1000, dice.nextInt(2000) - 1000);
            Zone zone = Rendezvous.around(spot, 260, dice);
            for (int radius : new int[] {140, 60}) {
                assertTrue(zone.holds(spot.x(), spot.z()));
                Zone next = Rendezvous.narrow(zone, spot, radius, dice);
                assertTrue(Math.hypot(next.x() - zone.x(), next.z() - zone.z()) <= zone.radius() - radius + 1,
                    "le petit cercle sort du grand");
                zone = next;
            }
            assertTrue(zone.holds(spot.x(), spot.z()));
        }
    }

    /** Les hauts-fonds où une épave montre son mât existent près de partout, dans toutes les sortes de mondes. */
    @Test
    void tousLesMondesOntDesHautsFonds() {
        for (int nature : new int[] {Archipelago.BEFORE, Archipelago.WILD, Archipelago.WIDE}) {
            for (long seed : new long[] {2017, 7, 99}) {
                Archipelago world = new Archipelago(seed, nature);
                Random dice = new Random(seed);
                int found = 0;
                for (int i = 0; i < 20; i++) {
                    double[] at = {dice.nextInt(9000) - 4500, dice.nextInt(9000) - 4500};
                    if (Rendezvous.between(List.of(at), NEAREST, FARTHEST,
                            (x, z) -> Shoal.wrecks(world::sounding, x, z), dice).isPresent()) {
                        found++;
                    }
                }
                assertTrue(found >= 18, "nature " + nature + ", graine " + seed + " : " + found + " sur 20");
            }
        }
    }
}
