package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TrailTest {

    @Test
    void leCorpsPasseOuLaTeteEstPassee() {
        Trail trail = new Trail(20);
        for (int x = 0; x <= 10; x++) {
            trail.lead(x, 0, 0);
        }
        for (int z = 1; z <= 10; z++) {
            trail.lead(10, 0, z);
        }
        assertArrayEquals(new double[] {10, 0, 10}, trail.at(0), 1e-9);
        assertArrayEquals(new double[] {10, 0, 0}, trail.at(10), 1e-9);
        assertArrayEquals(new double[] {5, 0, 0}, trail.at(15), 1e-9);
        assertEquals(1, trail.stride(), 1e-9);
    }

    @Test
    void auDelaDeSonCheminIlPendVersLeFond() {
        Trail trail = new Trail(20);
        trail.lead(0, 0, 0);
        trail.lead(4, 0, 0);
        assertArrayEquals(new double[] {0, -6, 0}, trail.at(10), 1e-9);
    }

    @Test
    void ilOublieCeQuiEstTropLoinMaisJamaisSonCorps() {
        Trail trail = new Trail(20);
        for (int x = 0; x <= 1000; x++) {
            trail.lead(x, 0, 0);
            trail.lead(x, 0, 0); // immobile, il ne se tasse pas
        }
        assertArrayEquals(new double[] {980, 0, 0}, trail.at(20), 1e-9);
        assertTrue(trail.at(60)[1] < -30);
        assertEquals(0, trail.stride(), 1e-9);
    }

    @Test
    void leBondPasseParLaCible() {
        Leap leap = new Leap(new double[] {-14, 0, 0}, new double[] {1, 5, 2}, new double[] {14, -4, 3});
        assertArrayEquals(new double[] {-14, 0, 0}, leap.at(0), 1e-9);
        assertArrayEquals(new double[] {1, 5, 2}, leap.at(.5), 1e-9);
        assertArrayEquals(new double[] {14, -4, 3}, leap.at(1), 1e-9);
        double t = 0;
        int ticks = 0;
        while (t < 1) {
            t += leap.pace(t, 1);
            ticks++;
        }
        assertTrue(ticks > 28 && ticks < 40, "un bloc par tour de jeu : " + ticks);
    }
}
