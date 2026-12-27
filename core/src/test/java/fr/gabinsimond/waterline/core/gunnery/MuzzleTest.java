package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class MuzzleTest {

    private static final Vec3 EAST = new Vec3(1, 0, 0);

    @Test
    void aStillShipAddsNothing() {
        Vec3 v = Muzzle.launchVelocity(EAST, 200, Vec3.ZERO, Vec3.ZERO, new Vec3(3, 1, 0));
        assertEquals(0.0, v.minus(new Vec3(200, 0, 0)).length(), 1e-9);
    }

    @Test
    void theShipsWayIsAddedToTheShot() {
        Vec3 v = Muzzle.launchVelocity(EAST, 200, new Vec3(0, 0, -4), Vec3.ZERO, Vec3.ZERO);
        assertEquals(-4.0, v.z(), 1e-9);
    }

    @Test
    void rollingLiftsTheMuzzleOnTheRisingSide() {
        // Spec §6.3 : + vitesse du navire au point de bouche (ω × r).
        // Roulis autour de z à 0,2 rad/s, pièce à 3 m sur tribord (+x) : ω × r = (0, 0,6, 0)
        Vec3 v = Muzzle.launchVelocity(EAST, 200, Vec3.ZERO, new Vec3(0, 0, 0.2), new Vec3(3, 0, 0));
        assertEquals(0.6, v.y(), 1e-9);
    }

    @Test
    void scatterStaysInsideTheCone() {
        double half = Math.toRadians(1.5);
        Random rng = new Random(42);
        for (int i = 0; i < 1000; i++) {
            Vec3 d = Muzzle.scatter(EAST, half, rng);
            assertEquals(1.0, d.length(), 1e-9);
            assertTrue(Math.acos(Math.min(1.0, d.dot(EAST))) <= half + 1e-9);
        }
    }

    @Test
    void scatterIsReproducibleFromASeed() {
        Vec3 a = Muzzle.scatter(EAST, 0.05, new Random(7));
        Vec3 b = Muzzle.scatter(EAST, 0.05, new Random(7));
        assertEquals(a, b);
    }

    @Test
    void aZeroConeDoesNotScatter() {
        assertEquals(0.0, Muzzle.scatter(EAST, 0.0, new Random(1)).minus(EAST).length(), 1e-12);
    }
}
