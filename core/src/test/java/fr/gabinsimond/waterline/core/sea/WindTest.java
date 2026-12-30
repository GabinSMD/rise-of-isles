package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WindTest {

    private static final double DEGREE = Math.PI / 180;

    @Test
    void beauTempsIlTourneDoucement() {
        for (long seed = 0; seed < 20; seed++) {
            for (double minutes = 0; minutes < 300; minutes += 1) {
                Wind now = Wind.fair(seed, minutes);
                double turned = Math.abs(Pilot.wrap(Wind.fair(seed, minutes + 1).toward() - now.toward()));
                assertTrue(turned < 37 * DEGREE, seed + " tourne de " + turned / DEGREE + "° en une minute");
                assertTrue(now.force() > 0.65 && now.force() < 1.35, "force " + now.force());
            }
        }
    }

    @Test
    void ilFinitParSoufflerDePartout() {
        Set<String> seen = new HashSet<>();
        for (double minutes = 0; minutes < 600; minutes++) {
            seen.add(Wind.fair(2017, minutes).from());
        }
        assertEquals(8, seen.size(), seen.toString());
    }

    @Test
    void laTempeteForceEtSaute() {
        Wind fair = Wind.fair(2017, 12);
        assertEquals(fair.force(), fair.storm(0, 1.4, 30).force(), 1e-9);
        assertEquals(fair.toward(), fair.storm(0, 1.4, 30).toward(), 1e-9);
        double sum = 0;
        double veered = 0;
        for (int second = 0; second < 240; second++) {
            Wind storm = fair.storm(1, 1.4, second);
            sum += storm.force();
            veered = Math.max(veered, Math.abs(Pilot.wrap(storm.toward() - fair.toward())));
        }
        assertEquals(1.4 * fair.force(), sum / 240, 0.05);
        assertTrue(veered > 40 * DEGREE && veered < 60 * DEGREE, "saute de " + veered / DEGREE);
    }

    @Test
    void onLeNommeParLaDOuIlVient() {
        assertEquals("du sud", new Wind(0, 1).from());
        assertEquals("d'ouest", new Wind(Math.PI / 2, 1).from());
        assertEquals("du nord-est", new Wind(-135 * DEGREE, 1).from());
    }

    @Test
    void ilAideDansLeDosEtNeFreineJamais() {
        Wind wind = new Wind(1, 1);
        assertEquals(1.3, wind.drive(1, 0.3), 1e-9);
        assertEquals(1, wind.drive(1 + Math.PI / 2, 0.3), 1e-9);
        assertEquals(1, wind.drive(1 + Math.PI, 0.3), 1e-9);
        for (double heading = -Math.PI; heading < Math.PI; heading += 0.05) {
            assertTrue(new Wind(1, 2.5).drive(heading, 0.3) >= 1);
            assertEquals(1, wind.drive(heading, 0), 1e-9);
        }
    }

    @Test
    void onDitDeQuelCoteIlVient() {
        Wind north = new Wind(0, 1);
        assertEquals("Vent dans le dos", north.side(-40 * DEGREE));
        assertEquals("Vent de côté", north.side(90 * DEGREE));
        assertEquals("Vent de face", north.side(Math.PI));
    }
}
