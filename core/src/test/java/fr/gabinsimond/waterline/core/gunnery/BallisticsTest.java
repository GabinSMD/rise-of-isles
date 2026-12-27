package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BallisticsTest {

    private static final double DT = Ballistics.TICK_SECONDS / Ballistics.SUBSTEPS_PER_TICK;

    /** Tir depuis le niveau de la mer ; rend la distance horizontale au retour à y = 0. */
    private static double rangeOnFlatSea(double speed, double elevationDegrees) {
        double el = Math.toRadians(elevationDegrees);
        Ballistics.State s = new Ballistics.State(Vec3.ZERO,
            new Vec3(speed * Math.cos(el), speed * Math.sin(el), 0));
        for (int i = 0; i < 200_000; i++) {
            Ballistics.State next = Ballistics.step(s, DT, Ballistics.AIR_DRAG);
            if (next.position().y() < 0) {
                return next.position().x();
            }
            s = next;
        }
        throw new AssertionError("le boulet ne retombe jamais");
    }

    @Test
    void withoutDragTheFlightIsAParabola() {
        Ballistics.State s = new Ballistics.State(Vec3.ZERO, new Vec3(10, 10, 0));
        for (int i = 0; i < 200; i++) {
            s = Ballistics.step(s, 0.005, 0.0);
        }
        assertEquals(10.0, s.position().x(), 1e-9);
        assertEquals(10.0 - 0.5 * 9.81, s.position().y(), 0.05);
    }

    @Test
    void rangeAtFullElevationFallsInTheSpecWindow() {
        // Spec §6.3 : v₀ 150–250 m/s, portée 100–300 blocs
        double slow = rangeOnFlatSea(150, 20);
        double fast = rangeOnFlatSea(250, 20);
        assertTrue(slow >= 100 && slow <= 300, "150 m/s porte à " + slow);
        assertTrue(fast >= 100 && fast <= 300, "250 m/s porte à " + fast);
        assertTrue(fast > slow);
    }

    @Test
    void elevationBuysRange() {
        assertTrue(rangeOnFlatSea(200, 20) > rangeOnFlatSea(200, 2));
    }

    @Test
    void dragBleedsSpeedFast() {
        // C'est ce qui fait de la pénétration une affaire de distance
        Ballistics.State s = new Ballistics.State(new Vec3(0, 100, 0), new Vec3(250, 0, 0));
        while (s.position().x() < 100) {
            s = Ballistics.step(s, DT, Ballistics.AIR_DRAG);
        }
        assertTrue(s.velocity().length() < 125, "vitesse à 100 m : " + s.velocity().length());
    }

    @Test
    void dragOpposesMotion() {
        Ballistics.State s = new Ballistics.State(Vec3.ZERO, new Vec3(0, 0, -200));
        Ballistics.State next = Ballistics.step(s, DT, Ballistics.AIR_DRAG);
        assertTrue(next.velocity().z() > -200);
    }
}
