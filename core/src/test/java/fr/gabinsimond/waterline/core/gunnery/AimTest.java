package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AimTest {

    private static final Vec3 NORTH = new Vec3(0, 0, -1);

    @Test
    void aimIsClampedToTheSpecArc() {
        // Site −20° à +20° pour atteindre la flottaison de près, azimut ±15° (spec §6.2)
        Aim a = Aim.clamped(Math.toRadians(45), Math.toRadians(-40));
        assertEquals(Math.toRadians(20), a.elevation(), 1e-12);
        assertEquals(Math.toRadians(-15), a.azimuth(), 1e-12);
        assertEquals(Math.toRadians(-20), Aim.clamped(Math.toRadians(-30), 0).elevation(), 1e-12);
    }

    @Test
    void levelAimPointsAlongThePiece() {
        Vec3 d = Aim.LEVEL.direction(NORTH, Vec3.UP);
        assertEquals(0.0, d.minus(NORTH).length(), 1e-12);
    }

    @Test
    void elevationLiftsTheLineOfFire() {
        Vec3 d = Aim.clamped(Math.toRadians(20), 0).direction(NORTH, Vec3.UP);
        assertEquals(Math.sin(Math.toRadians(20)), d.y(), 1e-12);
        assertEquals(1.0, d.length(), 1e-12);
    }

    @Test
    void positiveAzimuthTrainsToTheGunnersRight() {
        Vec3 d = Aim.clamped(0, Math.toRadians(15)).direction(NORTH, Vec3.UP);
        assertTrue(d.x() > 0, "face au nord, la droite est l'est");
    }

    @Test
    void theLineOfFireRollsWithTheShip() {
        // Navire gîté de 10° : le « haut » du navire penche, la visée suit.
        double roll = Math.toRadians(10);
        Vec3 tiltedUp = new Vec3(Math.sin(roll), Math.cos(roll), 0);
        Vec3 starboardGun = new Vec3(Math.cos(roll), -Math.sin(roll), 0);
        Vec3 d = Aim.LEVEL.direction(starboardGun, tiltedUp);
        assertTrue(d.y() < 0, "pièce de tribord, navire gîté sur tribord : le coup plonge");
    }
}
