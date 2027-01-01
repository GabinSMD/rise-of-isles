package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LaneTest {

    private static final Lane BEND = new Lane(List.of(new double[] {0, 0}, new double[] {100, 0}, new double[] {100, 50}));

    @Test
    void suitLesTronconsLUnApresLAutre() {
        assertEquals(150, BEND.length(), 1e-9);
        Lane.Mark east = BEND.at(40, 0);
        assertEquals(40, east.x(), 1e-9);
        assertEquals(Math.PI / 2, east.heading(), 1e-9);
        Lane.Mark south = BEND.at(120, 0);
        assertEquals(100, south.x(), 1e-9);
        assertEquals(20, south.z(), 1e-9);
        assertEquals(50, BEND.at(999, 0).z(), 1e-9, "jamais au-delà du port");
    }

    @Test
    void chacunTientSaDroite() {
        assertEquals(30, BEND.at(40, 30).z(), 1e-9, "vers l'est, tribord est au sud");
        Lane back = new Lane(List.of(new double[] {100, 0}, new double[] {0, 0}));
        assertEquals(-30, back.at(40, 30).z(), 1e-9);
    }

    @Test
    void retrouveSaPlaceApresUnDetour() {
        assertEquals(60, BEND.nearest(60, 35), 1e-9);
        assertEquals(130, BEND.nearest(140, 30), 1e-9);
        assertEquals(0, BEND.nearest(-20, 5), 1e-9);
    }

    @Test
    void ditDeQuelBordOnEst() {
        assertEquals(46, BEND.aside(40, 46), 1e-9, "vers l'est, tribord est au sud");
        assertEquals(-46, BEND.aside(40, -46), 1e-9);
        Lane west = new Lane(List.of(new double[] {100, 0}, new double[] {0, 0}));
        assertEquals(-46, west.aside(40, 46), 1e-9);
    }

    /** Sur la vraie carte, une route de port à port, tenue à droite, garde de l'eau sous la quille presque partout. */
    @Test
    void lesRoutesDesPortsSontNavigables() {
        for (long seed : new long[] {2017, 1, 42}) {
            Archipelago world = new Archipelago(seed);
            List<Isle> stops = new ArrayList<>(List.of(world.isle(Harbour.BRAISE), world.isle(Harbour.GALET)));
            world.isles().stream().filter(isle -> !stops.contains(isle)).limit(4).toList().forEach(stops::add);
            for (Isle from : stops) {
                for (Isle to : stops) {
                    if (from == to) {
                        continue;
                    }
                    double x = from.port().x() + from.port().seaX() * 110.0;
                    double z = from.port().z() + from.port().seaZ() * 110.0;
                    long before = System.nanoTime();
                    List<double[]> route = Route.plot(world::sounding, Pilot.DRAUGHT, x, z,
                        to.port().x() + to.port().seaX() * 110.0, to.port().z() + to.port().seaZ() * 110.0);
                    long took = (System.nanoTime() - before) / 1_000_000;
                    assertFalse(route.isEmpty(), from.title() + " vers " + to.title() + ", graine " + seed);
                    List<double[]> whole = new ArrayList<>(List.of(new double[] {x, z}));
                    whole.addAll(route);
                    Lane lane = new Lane(whole);
                    int shoal = 0;
                    int marks = 0;
                    for (double along = 0; along <= lane.length(); along += 10) {
                        Lane.Mark at = lane.at(along, 26);
                        marks++;
                        shoal += world.sounding((int) at.x(), (int) at.z()) < Pilot.DRAUGHT ? 1 : 0;
                    }
                    System.out.printf("graine %d, %s vers %s : %.0f blocs, %d ms, haut-fond %d/%d%n", seed, from.title(),
                        to.title(), lane.length(), took, shoal, marks);
                    assertTrue(shoal <= marks / 5, from.title() + " vers " + to.title());
                }
            }
        }
    }
}
