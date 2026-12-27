package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HydrodynamicsTest {

    @Test
    void dampingAlwaysOpposesTheMotion() {
        assertTrue(Hydrodynamics.heaveDamping(100.0, 2.0, 1000.0, 2.0) < 0,
            "un navire qui monte doit être freiné vers le bas");
        assertTrue(Hydrodynamics.heaveDamping(100.0, -2.0, 1000.0, 2.0) > 0,
            "un navire qui descend doit être freiné vers le haut");
    }

    @Test
    void aShipAtRestIsNotPushed() {
        assertEquals(0.0, Hydrodynamics.heaveDamping(100.0, 0.0, 1000.0, 2.0), 1e-9);
        assertEquals(0.0, Hydrodynamics.angularDamping(100.0, 0.0, 5.0, 1000.0, 2.0), 1e-9);
    }

    /** Un navire sorti de l'eau ne doit plus rien subir : sinon il freinerait en l'air. */
    @Test
    void aShipOutOfTheWaterIsNotDamped() {
        assertEquals(0.0, Hydrodynamics.heaveDamping(0.0, 5.0, 1000.0, 2.0), 1e-9);
        assertEquals(0.0, Hydrodynamics.angularDamping(0.0, 5.0, 5.0, 1000.0, 2.0), 1e-9);
    }

    @Test
    void dampingGrowsWithSubmergedVolume() {
        double shallow = Math.abs(Hydrodynamics.heaveDamping(50.0, 1.0, 1000.0, 2.0));
        double deep = Math.abs(Hydrodynamics.heaveDamping(200.0, 1.0, 1000.0, 2.0));
        assertEquals(4.0, deep / shallow, 1e-9);
    }

    /** Le bras de levier compte au carré : c'est ce qui rend un navire large raide en roulis. */
    @Test
    void angularDampingGrowsWithTheSquareOfBeam() {
        double narrow = Math.abs(Hydrodynamics.angularDamping(100.0, 1.0, 2.0, 1000.0, 2.0));
        double wide = Math.abs(Hydrodynamics.angularDamping(100.0, 1.0, 4.0, 1000.0, 2.0));
        assertEquals(4.0, wide / narrow, 1e-9);
    }

    /**
     * Un pilonnement amorti doit s'éteindre, pas s'entretenir.
     *
     * <p>Simulation grossière d'une carène rappelée par Archimède : sans amortissement elle
     * oscille indéfiniment, avec lui l'amplitude doit décroître franchement en quelques
     * secondes. C'est le test qui décrit le rebond observé en jeu.
     *
     * <p>Le seuil est posé à trois secondes, et non à une : avec ces valeurs l'amortissement
     * vaut environ 0,72 fois le critique, ce qui laisse encore un cinquième de l'amplitude au
     * bout d'une seconde. Exiger davantage reviendrait à réclamer un amortissement sur-critique,
     * c'est-à-dire un navire qui rejoint son tirant d'eau sans jamais le dépasser — plus mou
     * qu'un vrai bateau, et moins agréable à regarder.
     */
    @Test
    void heaveOscillationDiesOut() {
        double mass = 89_500.0;
        double waterplaneArea = 40.0;   // m², section au niveau de la flottaison
        double dt = 1.0 / 60.0;

        double displacement = 1.0;      // écarté d'un mètre de son équilibre
        double velocity = 0.0;
        double peakAfterOneSecond = 0.0;
        double peakAfterThreeSeconds = 0.0;

        for (int step = 0; step < 600; step++) {
            // Rappel d'Archimède : enfoncer d'un mètre ajoute waterplaneArea m³ de poussée.
            double restoring = -1000.0 * 9.81 * waterplaneArea * displacement;
            double damping = Hydrodynamics.heaveDamping(
                135.0, velocity, 1000.0, Hydrodynamics.HEAVE_DAMPING);
            velocity += (restoring + damping) / mass * dt;
            displacement += velocity * dt;
            if (step > 60) {
                peakAfterOneSecond = Math.max(peakAfterOneSecond, Math.abs(displacement));
            }
            if (step > 180) {
                peakAfterThreeSeconds = Math.max(peakAfterThreeSeconds, Math.abs(displacement));
            }
        }
        assertTrue(peakAfterOneSecond < 0.35,
            "après une seconde le rebond doit être largement retombé, amplitude restante "
                + peakAfterOneSecond + " m");
        assertTrue(peakAfterThreeSeconds < 0.05,
            "après trois secondes il doit être éteint, amplitude restante "
                + peakAfterThreeSeconds + " m");
    }

    // ---------------------------------------------------------------- marche

    private static final double VOLUME = 180.0; // le navire d'essai, à flot
    private static final double LENGTH = 18.0;

    /** Vitesse atteinte plein nord sous une poussée donnée, depuis {@code from}. */
    private static double sail(double thrust, double from, double seconds) {
        double speed = from;
        for (double t = 0; t < seconds; t += 1.0 / 60.0) {
            double drag = Hydrodynamics.resistance(
                0.0, -speed, 0.0, -1.0, VOLUME, LENGTH, 1000.0)[1];
            speed += (thrust - drag) / (VOLUME * 1000.0) / 60.0;
            speed -= (0.15 * speed + 0.12 * speed * speed) / 60.0; // frein du moteur, mesuré
        }
        return speed;
    }

    @Test
    void threeSailsReachAWalkingPaceAndSettleThere() {
        double thrust = Propulsion.thrust(3.0, Propulsion.DEFAULT_THRUST_PER_M2);
        double cruise = sail(thrust, 0.0, 300.0);
        assertEquals(2.7, cruise, 0.3, "allure de croisière");
        assertTrue(sail(thrust, 0.0, 10.0) > 2.0, "le départ se voit");
        assertEquals(cruise, sail(thrust, 6.0, 300.0), 0.1, "lancé trop vite, il y revient");
    }

    @Test
    void aShipLosesItsWayOnceTheSailsAreDown() {
        assertTrue(sail(0.0, 3.0, 20.0) < 0.3);
    }

    @Test
    void waterResistsLeewayFarMoreThanHeadway() {
        double[] ahead = Hydrodynamics.resistance(0, -1, 0, -1, VOLUME, LENGTH, 1000.0);
        double[] sideways = Hydrodynamics.resistance(1, 0, 0, -1, VOLUME, LENGTH, 1000.0);
        assertTrue(ahead[1] > 0 && ahead[0] == 0.0, "freine vers l'arrière");
        assertTrue(sideways[0] < 0 && sideways[1] == 0.0, "freine la dérive");
        assertTrue(-sideways[0] > 20 * ahead[1]);
    }

    @Test
    void nothingResistsOutOfTheWater() {
        assertArrayEquals(new double[] {0, 0},
            Hydrodynamics.resistance(3, 4, 0, -1, 0.0, LENGTH, 1000.0));
    }
}
