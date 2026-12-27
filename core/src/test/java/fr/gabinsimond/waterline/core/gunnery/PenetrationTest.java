package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PenetrationTest {

    private static final Penetration.Config CFG = Penetration.Config.defaults();
    private static final Material OAK_PLANKS = Material.solid(2.0);

    private static Penetration.Projectile heavy(Munition m) {
        return new Penetration.Projectile(Calibre.HEAVY.shotMass(), m);
    }

    /** Une rangée de {@code n} planches de chêne en x = 0 … n−1, y = z = 0. */
    private static BlockMedium planks(int n) {
        return (x, y, z) -> (y == 0 && z == 0 && x >= 0 && x < n) ? OAK_PLANKS : Material.AIR;
    }

    /** Tir horizontal vers l'est à travers la rangée. */
    private static Penetration.Result shoot(double speed, Penetration.Projectile p, BlockMedium m) {
        return Penetration.traverse(new Vec3(-2.5, 0.5, 0.5), new Vec3(20.5, 0.5, 0.5),
            new Vec3(speed, 0, 0), p, m, CFG);
    }

    @Test
    void aHeavyShotAtPointBlankPiercesHullAndBulkheads() {
        // 340 kJ, 40 kJ la planche : huit planches, arrêté dans la neuvième
        Penetration.Result r = shoot(250, heavy(Munition.SOLID), planks(12));
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
        assertEquals(8, r.broken().size());
        assertTrue(r.broken().size() >= 2, "spec §6.4 : la coque et une cloison");
    }

    @Test
    void whatPassesThroughKeepsTheEnergyItDidNotSpend() {
        Penetration.Result r = shoot(250, heavy(Munition.SOLID), planks(3));
        assertEquals(Penetration.Outcome.FLYING, r.outcome());
        double e = 0.5 * Calibre.HEAVY.shotMass() * 250 * 250 - 3 * 40_000;
        assertEquals(Math.sqrt(2 * e / Calibre.HEAVY.shotMass()), r.velocity().length(), 1e-9);
        assertEquals(20.5, r.position().x(), 1e-9);
    }

    @Test
    void atAHundredMetresTheSameShotPiercesOnePlank() {
        // 91 m/s après 100 m de vol (tâche 5) : 44 kJ
        Penetration.Result r = shoot(90, heavy(Munition.SOLID), planks(12));
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 0, 0)), r.broken());
        assertEquals(1.0, r.position().x(), 1e-9, "arrêté à l'entrée de la deuxième planche");
    }

    @Test
    void aLightGunOnMinimumChargeBouncesOffTheHull() {
        Penetration.Result r = shoot(150,
            new Penetration.Projectile(Calibre.LIGHT.shotMass(), Munition.SOLID), planks(12));
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
        assertTrue(r.broken().isEmpty());
        assertEquals(2.5, r.contactDistance(), 1e-9);
    }

    @Test
    void heatedShotPiercesLessAndSetsFireWhereItStops() {
        Penetration.Result r = shoot(250, heavy(Munition.HEATED), planks(12));
        assertEquals(5, r.broken().size());
        assertEquals(new VoxelTraversal.Voxel(5, 0, 0), r.ignited());
    }

    @Test
    void solidShotSetsNoFire() {
        assertNull(shoot(250, heavy(Munition.SOLID), planks(12)).ignited());
    }

    @Test
    void chainShotBarelyDentsAHull() {
        assertEquals(1, shoot(250, heavy(Munition.CHAIN), planks(12)).broken().size());
    }

    @Test
    void grapeNeverBreaksAHull() {
        Penetration.Result r = shoot(250, heavy(Munition.GRAPE), planks(12));
        assertTrue(r.broken().isEmpty());
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
    }

    @Test
    void chainShotCutsAMastThatStopsSolidShotOfTheSameSpeed() {
        BlockMedium mastThenPlank = (x, y, z) -> {
            if (y != 0 || z != 0) return Material.AIR;
            if (x == 0) return Material.rigging(2.0);
            if (x == 1) return OAK_PLANKS;
            return Material.AIR;
        };
        Penetration.Result chain = shoot(60, heavy(Munition.CHAIN), mastThenPlank);
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 0, 0)), chain.broken());
        Penetration.Result solid = shoot(60, heavy(Munition.SOLID), mastThenPlank);
        assertTrue(solid.broken().isEmpty(), "19,6 kJ ne suffisent pas à couper un mât au boulet plein");
    }

    @Test
    void obsidianAndBedrockStopEverything() {
        BlockMedium obsidian = (x, y, z) -> (x == 0 && y == 0 && z == 0) ? Material.solid(50) : Material.AIR;
        BlockMedium bedrock = (x, y, z) -> (x == 0 && y == 0 && z == 0) ? Material.UNBREAKABLE : Material.AIR;
        assertTrue(shoot(250, heavy(Munition.SOLID), obsidian).broken().isEmpty());
        assertEquals(Penetration.Outcome.STOPPED, shoot(250, heavy(Munition.SOLID), bedrock).outcome());
    }

    @Test
    void aGrazingHitRicochetsAndBreaksNothing() {
        BlockMedium deck = (x, y, z) -> y < 0 ? OAK_PLANKS : Material.AIR;
        double a = Math.toRadians(10);
        Vec3 d = new Vec3(Math.cos(a), -Math.sin(a), 0);
        Vec3 from = new Vec3(0.5, 1.0, 0.5);
        Penetration.Result r = Penetration.traverse(from, from.plus(d.scale(20)), d.scale(200),
            heavy(Munition.SOLID), deck, CFG);
        assertEquals(Penetration.Outcome.RICOCHET, r.outcome());
        assertTrue(r.broken().isEmpty());
        assertTrue(r.velocity().y() > 0, "il repart vers le haut");
        assertEquals(100.0, r.velocity().length(), 1e-9, "restitution 0,5");
        assertEquals(0.0, r.position().y(), 1e-9);
    }

    @Test
    void aSteepHitBitesIn() {
        BlockMedium deck = (x, y, z) -> y < 0 ? OAK_PLANKS : Material.AIR;
        double a = Math.toRadians(45);
        Vec3 d = new Vec3(Math.cos(a), -Math.sin(a), 0);
        Vec3 from = new Vec3(0.5, 1.0, 0.5);
        Penetration.Result r = Penetration.traverse(from, from.plus(d.scale(20)), d.scale(200),
            heavy(Munition.SOLID), deck, CFG);
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
        assertTrue(r.broken().size() >= 1);
    }

    @Test
    void aShotTearsTheSailItCrossesAndFliesOn() {
        BlockMedium sails = (x, y, z) -> (x == 2 && y == 0 && z >= -1 && z <= 1) ? Material.SAIL : Material.AIR;
        Penetration.Result r = shoot(250, heavy(Munition.SOLID), sails);
        assertEquals(Penetration.Outcome.FLYING, r.outcome());
        assertEquals(List.of(new Penetration.SailTear(new VoxelTraversal.Voxel(2, 0, 0), 1)), r.torn());
    }

    @Test
    void chainShotShredsTheSailsBesideItsPathToo() {
        BlockMedium sails = (x, y, z) -> (x == 2 && y == 0 && z >= -1 && z <= 1) ? Material.SAIL : Material.AIR;
        Penetration.Result r = shoot(250, heavy(Munition.CHAIN), sails);
        assertEquals(3, r.torn().size());
        assertTrue(r.torn().stream().allMatch(t -> t.notches() == 2));
    }

    @Test
    void waterSlowsAShotExponentially() {
        BlockMedium sea = (x, y, z) -> y < 0 ? Material.WATER : Material.AIR;
        Penetration.Result r = Penetration.traverse(new Vec3(0.5, 0.5, 0.5),
            new Vec3(0.5, -2.0, 0.5), new Vec3(0, -100, 0), heavy(Munition.SOLID), sea, CFG);
        assertEquals(Penetration.Outcome.FLYING, r.outcome());
        assertEquals(100 * Math.exp(-0.3 * 2.0), r.velocity().length(), 1e-9);
    }

    @Test
    void aFlatShotSkipsOffTheSea() {
        BlockMedium sea = (x, y, z) -> y < 0 ? Material.WATER : Material.AIR;
        double a = Math.toRadians(4);
        Vec3 d = new Vec3(Math.cos(a), -Math.sin(a), 0);
        Vec3 from = new Vec3(0.5, 0.5, 0.5);
        Penetration.Result r = Penetration.traverse(from, from.plus(d.scale(20)), d.scale(200),
            heavy(Munition.SOLID), sea, CFG);
        assertEquals(Penetration.Outcome.RICOCHET, r.outcome());
    }

    @Test
    void openAirIsNoContact() {
        Penetration.Result r = shoot(200, heavy(Munition.SOLID), (x, y, z) -> Material.AIR);
        assertEquals(Penetration.Outcome.FLYING, r.outcome());
        assertTrue(Double.isInfinite(r.contactDistance()));
    }

    @Test
    void aShotSpentOnASailStopsInsteadOfFlyingAtZeroSpeed() {
        // Revue de la PR #7 : 0,3 kg à 55 m/s = 454 J, moins que les 500 J d'une toile
        BlockMedium sails = (x, y, z) -> (x == 2 && y == 0 && z == 0) ? Material.SAIL : Material.AIR;
        Penetration.Result r = shoot(55, new Penetration.Projectile(0.3, Munition.GRAPE), sails);
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
        assertEquals(List.of(new Penetration.SailTear(new VoxelTraversal.Voxel(2, 0, 0), 1)), r.torn());
        assertEquals(0.0, r.velocity().length(), 1e-12);
        assertEquals(2.0, r.position().x(), 1e-9);
    }

    @Test
    void aShotThatSpendsItsLastJouleOnAPlankStopsThere() {
        // 2 kg à 200 m/s = 40 kJ tout juste : la planche cède, le boulet s'arrête
        Penetration.Result r = shoot(200, new Penetration.Projectile(2.0, Munition.SOLID), planks(3));
        assertEquals(Penetration.Outcome.STOPPED, r.outcome());
        assertEquals(List.of(new VoxelTraversal.Voxel(0, 0, 0)), r.broken());
        assertEquals(0.0, r.velocity().length(), 1e-12);
    }
}
