package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class GrapeshotTest {

    @Test
    void pelletsFanOutInsideTheCone() {
        Vec3 v = new Vec3(150, 0, 0);
        List<Vec3> pellets = Grapeshot.pellets(v, Munition.GRAPE.pellets(), new Random(3));
        assertEquals(Munition.GRAPE.pellets(), pellets.size());
        for (Vec3 p : pellets) {
            assertEquals(150.0, p.length(), 1e-9);
            double angle = Math.acos(Math.min(1.0, p.normalized().dot(v.normalized())));
            assertTrue(angle <= Grapeshot.HALF_ANGLE + 1e-9);
        }
    }

    @Test
    void aPelletIsAFractionOfTheShot() {
        assertEquals(Calibre.HEAVY.shotMass() / Munition.GRAPE.pellets(),
            Grapeshot.pelletMass(Calibre.HEAVY), 1e-12);
    }

    @Test
    void closeRangeGrapeHurtsMoreThanLongRange() {
        double m = Grapeshot.pelletMass(Calibre.HEAVY);
        double close = Grapeshot.damage(0.5 * m * 150 * 150);
        double far = Grapeshot.damage(0.5 * m * 50 * 50);
        assertTrue(close > far && far > 0);
    }

    @Test
    void damageIsCapped() {
        assertEquals(Grapeshot.MAX_DAMAGE, Grapeshot.damage(1e9), 1e-12);
        assertEquals(0.0, Grapeshot.damage(0.0), 1e-12);
    }
}
