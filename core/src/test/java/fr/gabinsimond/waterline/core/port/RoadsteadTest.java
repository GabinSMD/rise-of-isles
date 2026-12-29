package fr.gabinsimond.waterline.core.port;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import org.junit.jupiter.api.Test;

class RoadsteadTest {

    /** Une île de 120 blocs sur 80, en « C » : une baie étroite s'ouvre à l'ouest. */
    private static Roadstead isle() {
        BitSet land = new BitSet();
        for (int z = 0; z < 20; z++) {
            for (int x = 0; x < 30; x++) {
                if (x >= 20 || z < 7 || z >= 13) {
                    land.set(z * 30 + x);
                }
            }
        }
        return new Roadstead(100, -50, 30, 20, land, 24, 90);
    }

    private final Roadstead rade = isle();

    @Test
    void measuresFromTheShoreAndNotFromTheBox() {
        assertEquals(0, rade.offshore(150, -40));
        assertEquals(10, rade.offshore(230, 0), 4);
        assertTrue(rade.shallow(240, 0));
        assertFalse(rade.shallow(250, 0));
        assertTrue(rade.holds(330, 0));
        assertFalse(rade.holds(340, 0));
        assertFalse(rade.holds(5000, 0));
        assertTrue(rade.offshore(150, -10) > 4, "la baie est de l'eau");
    }

    @Test
    void aBayIsLeftByItsMouth() {
        double x = 172;
        double z = -10;
        for (int step = 0; step < 60 && rade.shallow(x, z); step++) {
            double[] sea = rade.seaward(x, z);
            x += 4 * sea[0];
            z += 4 * sea[1];
            assertTrue(rade.offshore(x, z) > 0, "à terre en " + x + ", " + z);
        }
        assertFalse(rade.shallow(x, z));
        assertTrue(x < 100, "sorti par l'ouest : " + x);
    }

    @Test
    void theEbbCarriesAnyShipOutAndNeverPullsIn() {
        double speed = -4; // il fonce vers la terre
        double gone = 0;
        for (int step = 0; step < 600; step++) {
            double push = Roadstead.ebb(speed);
            assertTrue(push >= 0);
            speed += push / 60;
            gone += speed / 60;
        }
        assertTrue(gone > 5, "parti de " + gone);
        assertEquals(2.5, speed, 0.2);
    }

    @Test
    void theBowComesRoundToTheOpenSea() {
        double heading = Math.toRadians(170); // presque face à la terre
        double spin = 0;
        for (int step = 0; step < 60 * 30; step++) {
            // Une rotation positive porte le nord vers l'ouest.
            spin += Roadstead.swing(-Math.sin(heading), -Math.cos(heading), 0, -1, spin) / 60;
            heading += spin / 60;
        }
        assertEquals(0, Math.toDegrees(heading), 3);
    }
}
