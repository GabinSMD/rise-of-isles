package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.sea.Tentacle.Posture;
import org.junit.jupiter.api.Test;

class TentacleTest {

    private static Tentacle after(Tentacle one, Posture posture, int ticks, double... aim) {
        for (int age = 0; age < ticks; age++) {
            one.step(posture, aim[0], aim[1], aim[2], age, 1);
        }
        return one;
    }

    private static double top(Tentacle one) {
        double top = -99;
        for (double u = 0; u <= 1; u += 0.05) {
            top = Math.max(top, one.at(u, 1)[1]);
        }
        return top;
    }

    @Test
    void ilNaitEtDisparaitSousLEau() {
        assertTrue(top(new Tentacle()) < -5);
        Tentacle one = after(new Tentacle(), Posture.SWAY, 80, 8, 3, 0);
        assertTrue(top(one) > 14, "dressé, il domine le pont");
        assertTrue(top(after(one, Posture.SUNK, 80, 8, 3, 0)) < -4);
    }

    @Test
    void ilFrappeOuIlVise() {
        for (double[] aim : new double[][] {{8, 3, 0}, {-5, 6, 7}, {0, 2, -14}}) {
            Tentacle one = after(new Tentacle(), Posture.REARED, 30, aim);
            after(one, Posture.STRIKE, 8, aim);
            double nearest = 99;
            for (double u = 0; u <= 1; u += 0.02) {
                double[] at = one.at(u, 1);
                nearest = Math.min(nearest, Math.hypot(Math.hypot(at[0] - aim[0], at[1] - aim[1]), at[2] - aim[2]));
            }
            assertTrue(nearest < 2.5, "à " + nearest + " blocs");
        }
    }

    @Test
    void rienNeSaute() {
        Tentacle one = after(new Tentacle(), Posture.SWAY, 60, 8, 3, 0);
        double[] end = one.at(0.7, 1);
        one.step(Posture.STRIKE, 8, 3, 0, 60, 1);
        assertArrayEquals(end, one.at(0.7, 0), 1e-9);
    }

    @Test
    void ilSAffineVersLaPointe() {
        assertEquals(Tentacle.GIRTH, Tentacle.radius(0), 1e-9);
        for (double u = 0.1; u <= 1; u += 0.1) {
            assertTrue(Tentacle.radius(u) < Tentacle.radius(u - 0.1));
        }
        assertTrue(Tentacle.radius(1) > 0.05);
    }

    @Test
    void ilSeMesureALEquipage() {
        Monster alone = Monster.facing(1, 240, 120, 2, 8);
        assertEquals(new Monster(360, 3), alone);
        assertEquals(0, alone.guards());
        assertEquals(90, alone.toll() * alone.arms(), 1e-9);
        assertEquals(new Monster(1440, 8), Monster.facing(10, 240, 120, 2, 8));
        assertEquals(alone, Monster.facing(0, 240, 120, 2, 8));
        assertEquals(2, Monster.facing(10, 240, 120, 2, 8).guards());
    }
}
