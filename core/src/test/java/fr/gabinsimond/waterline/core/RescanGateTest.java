package fr.gabinsimond.waterline.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RescanGateTest {

    @Test
    void staysQuietWhileNothingChanged() {
        RescanGate gate = new RescanGate(10);
        assertFalse(gate.shouldRescan(0));
        assertFalse(gate.shouldRescan(100));
    }

    @Test
    void firesOnceAfterADirtyMark() {
        RescanGate gate = new RescanGate(10);
        gate.markDirty();
        assertTrue(gate.shouldRescan(0));
        assertFalse(gate.shouldRescan(1), "le drapeau est consommé");
    }

    @Test
    void collapsesABroadsideIntoASingleRescan() {
        RescanGate gate = new RescanGate(10);
        for (int i = 0; i < 40; i++) {
            gate.markDirty(); // quarante blocs cassés dans le même tick
        }
        assertTrue(gate.shouldRescan(0));
        assertFalse(gate.shouldRescan(0));
    }

    @Test
    void refusesToFireAgainBeforeTheInterval() {
        RescanGate gate = new RescanGate(10);
        gate.markDirty();
        assertTrue(gate.shouldRescan(100));
        gate.markDirty();
        assertFalse(gate.shouldRescan(105), "trop tôt : 5 ticks seulement");
        assertTrue(gate.shouldRescan(110), "dix ticks plus tard, la voie est libre");
    }

    @Test
    void keepsTheDirtyFlagWhileItWaits() {
        RescanGate gate = new RescanGate(10);
        gate.markDirty();
        gate.shouldRescan(0);
        gate.markDirty();
        assertFalse(gate.shouldRescan(3));
        assertTrue(gate.isDirty(), "le besoin de recalcul n'est pas oublié, seulement différé");
    }

    @Test
    void survivesATickCounterThatGoesBackwards() {
        // Rechargement de monde : le compteur de ticks repart de zéro
        RescanGate gate = new RescanGate(10);
        gate.markDirty();
        assertTrue(gate.shouldRescan(1000));
        gate.markDirty();
        assertTrue(gate.shouldRescan(0), "un compteur qui recule ne doit pas bloquer le rescan");
    }
}
