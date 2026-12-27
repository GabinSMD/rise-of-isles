package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class GunSpecTest {

    @Test
    void muzzleVelocitySpansTheSpecRange() {
        // Spec §6.3 : v₀ ≈ 150–250 m/s selon charge et longueur de tube
        assertEquals(150.0, new GunSpec(Calibre.HEAVY, 1).muzzleVelocity(1), 1e-9);
        assertEquals(250.0, new GunSpec(Calibre.HEAVY, 3).muzzleVelocity(3), 1e-9);
        assertEquals(200.0, new GunSpec(Calibre.LIGHT, 1).muzzleVelocity(3), 1e-9);
    }

    @Test
    void moreChargeAndLongerTubeBothShootFaster() {
        GunSpec shortGun = new GunSpec(Calibre.MEDIUM, 1);
        GunSpec longGun = new GunSpec(Calibre.MEDIUM, 3);
        assertTrue(shortGun.muzzleVelocity(2) > shortGun.muzzleVelocity(1));
        assertTrue(longGun.muzzleVelocity(1) > shortGun.muzzleVelocity(1));
    }

    @Test
    void aLongerTubeIsMoreAccurate() {
        assertTrue(new GunSpec(Calibre.HEAVY, 3).dispersion()
            < new GunSpec(Calibre.HEAVY, 1).dispersion());
    }

    @Test
    void reloadTimeGrowsWithCalibreWithinTheSpec() {
        // Spec §6.1 : rechargement 8 à 15 s selon calibre
        assertEquals(8 * 20, Calibre.LIGHT.reloadTicks());
        assertEquals(15 * 20, Calibre.HEAVY.reloadTicks());
        assertTrue(Calibre.MEDIUM.reloadTicks() > Calibre.LIGHT.reloadTicks());
        assertTrue(Calibre.HEAVY.shotMass() > Calibre.MEDIUM.shotMass());
    }

    @Test
    void onlyAnOverchargedLightTubeMayBurst() {
        // Spec §6.1 : surcharger un tube léger de 3 gargousses risque l'éclatement
        assertEquals(GunSpec.OVERCHARGE_BURST_CHANCE,
            new GunSpec(Calibre.LIGHT, 1).burstChance(3), 1e-12);
        assertEquals(0.0, new GunSpec(Calibre.LIGHT, 1).burstChance(2), 1e-12);
        assertEquals(0.0, new GunSpec(Calibre.HEAVY, 1).burstChance(3), 1e-12);
    }

    @Test
    void chargesOutsideOneToThreeAreRefused() {
        GunSpec gun = new GunSpec(Calibre.MEDIUM, 2);
        assertThrows(IllegalArgumentException.class, () -> gun.muzzleVelocity(0));
        assertThrows(IllegalArgumentException.class, () -> gun.muzzleVelocity(4));
    }

    @Test
    void assemblyAcceptsOneToThreeTubesOfTheSameCalibre() {
        Assembly a = GunSpec.assemble(List.of(Calibre.HEAVY, Calibre.HEAVY));
        assertEquals(new GunSpec(Calibre.HEAVY, 2), assertInstanceOf(Assembly.Ready.class, a).spec());
    }

    @Test
    void assemblyRefusesMixedCalibresTooManyTubesOrNone() {
        assertInstanceOf(Assembly.Refused.class,
            GunSpec.assemble(List.of(Calibre.HEAVY, Calibre.LIGHT)));
        assertInstanceOf(Assembly.Refused.class,
            GunSpec.assemble(List.of(Calibre.LIGHT, Calibre.LIGHT, Calibre.LIGHT, Calibre.LIGHT)));
        assertInstanceOf(Assembly.Refused.class, GunSpec.assemble(List.of()));
    }
}
