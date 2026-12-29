package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EscortTest {

    @Test
    void starboard_is_on_the_right() {
        assertEquals(10, Escort.station(0, 0, 0, 0, 10)[0], 1e-9); // cap au nord, tribord à l'est
        assertEquals(-20, Escort.station(0, 0, 0, 20, 0)[1], 1e-9);
    }

    /** Partie de l'arrière, elle rejoint un navire qui file, puis tient sa place sans l'aborder. */
    @Test
    void a_whale_catches_up_and_keeps_its_distance() {
        for (int degrees = 0; degrees < 360; degrees += 45) {
            double heading = Math.toRadians(degrees);
            double speed = 0.3;
            double shipX = 0;
            double shipZ = 0;
            double[] at = Escort.station(0, 0, heading, -45, 34);
            double course = heading;
            double worst = 0;
            for (int tick = 0; tick < 3000; tick++) {
                shipX += speed * Math.sin(heading);
                shipZ -= speed * Math.cos(heading);
                double[] goal = Escort.station(shipX, shipZ, heading, 4, 24);
                double dx = goal[0] - at[0];
                double dz = goal[1] - at[1];
                course = Escort.turn(course, Escort.course(dx, dz, heading, 14), Math.toRadians(1.6));
                double pace = Escort.pace(speed, Escort.along(dx, dz, heading), 0.05, 0.8);
                at[0] += pace * Math.sin(course);
                at[1] -= pace * Math.cos(course);
                double off = (at[0] - shipX) * Math.cos(heading) + (at[1] - shipZ) * Math.sin(heading);
                assertTrue(off > 14, "trop près du navire : " + off);
                worst = tick > 1500 ? Math.max(worst, Math.hypot(dx, dz)) : 0;
            }
            assertTrue(worst < 5, "cap " + degrees + " : reste à " + worst);
        }
    }

    @Test
    void it_turns_the_short_way() {
        assertEquals(Math.toRadians(-178), Escort.turn(Math.toRadians(178), Math.toRadians(-170), Math.toRadians(4)), 1e-9);
    }
}
