package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LoadingCycleTest {

    private static final GunSpec HEAVY = new GunSpec(Calibre.HEAVY, 2);

    private static LoadingCycle loaded(int charges, Munition munition) {
        LoadingCycle c = LoadingCycle.ready();
        for (int i = 0; i < charges; i++) {
            c = c.addCharge().next();
        }
        return c.loadShot(munition).next();
    }

    @Test
    void theFullDrillFiresTheShotThatWasLoaded() {
        LoadingCycle.Step fired = loaded(2, Munition.SOLID).fire(1000, HEAVY);
        assertTrue(fired.accepted());
        assertEquals(new LoadingCycle.Shot(2, Munition.SOLID), fired.fired());
        assertEquals(LoadingCycle.Stage.FOUL, fired.next().stage());
    }

    @Test
    void firingFoulsTheBoreAndStartsTheReload() {
        LoadingCycle after = loaded(1, Munition.SOLID).fire(1000, HEAVY).next();
        assertEquals(1000 + Calibre.HEAVY.reloadTicks(), after.readyAtTick());
        assertEquals(0, after.charges());
        assertNull(after.munition());
    }

    @Test
    void powderGoesIntoAFoulBoreOnlyAfterTheSwab() {
        LoadingCycle foul = loaded(1, Munition.SOLID).fire(0, HEAVY).next();
        LoadingCycle.Step refused = foul.addCharge();
        assertFalse(refused.accepted());
        assertSame(foul, refused.next());
        assertTrue(foul.swab().next().addCharge().accepted());
    }

    @Test
    void noMoreThanThreeCharges() {
        LoadingCycle three = LoadingCycle.ready().addCharge().next().addCharge().next()
            .addCharge().next();
        assertEquals(3, three.charges());
        assertFalse(three.addCharge().accepted());
    }

    @Test
    void noShotWithoutPowderAndNoFireWithoutShot() {
        assertFalse(LoadingCycle.ready().loadShot(Munition.SOLID).accepted());
        LoadingCycle charged = LoadingCycle.ready().addCharge().next();
        assertFalse(charged.fire(0, HEAVY).accepted());
    }

    @Test
    void aFastCrewStillWaitsForTheReload() {
        // Spec §6.1 : le rythme est volontairement lent, c'est celui d'un équipage
        LoadingCycle reloaded = loaded(1, Munition.SOLID).fire(0, HEAVY).next()
            .swab().next().addCharge().next().loadShot(Munition.SOLID).next();
        assertFalse(reloaded.fire(Calibre.HEAVY.reloadTicks() - 1, HEAVY).accepted());
        assertTrue(reloaded.fire(Calibre.HEAVY.reloadTicks(), HEAVY).accepted());
    }

    @Test
    void munitionsMatchTheSpecTable() {
        // Spec §6.5
        assertTrue(Double.isInfinite(Munition.GRAPE.solidCostFactor()), "la mitraille n'entame pas la coque");
        assertTrue(Munition.CHAIN.solidCostFactor() > Munition.HEATED.solidCostFactor());
        assertTrue(Munition.HEATED.solidCostFactor() > Munition.SOLID.solidCostFactor());
        assertTrue(Munition.CHAIN.riggingCostFactor() < Munition.SOLID.riggingCostFactor());
        assertTrue(Munition.HEATED.ignites());
        assertTrue(Munition.GRAPE.pellets() > 1);
    }

    @Test
    void loadingNothingIsAnError() {
        LoadingCycle charged = LoadingCycle.ready().addCharge().next();
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
            () -> charged.loadShot(null));
    }
}
