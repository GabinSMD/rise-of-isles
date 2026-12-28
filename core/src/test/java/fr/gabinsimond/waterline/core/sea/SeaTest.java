package fr.gabinsimond.waterline.core.sea;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.gunnery.Ballistics;
import fr.gabinsimond.waterline.core.gunnery.Vec3;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SeaTest {

    private static final Vec3 EAST = new Vec3(1, 0, 0);

    /** Le même vol que le boulet du jeu : où passe-t-il à la distance de la cible ? */
    private static Vec3 flight(Vec3 muzzle, Vec3 shot, double speed, double far) {
        Ballistics.State ball = new Ballistics.State(muzzle, shot.scale(speed));
        while (ball.position().x() < far) {
            ball = Ballistics.step(ball, 0.005, Ballistics.AIR_DRAG);
        }
        return ball.position();
    }

    @Test
    void leCanonnierToucheUneCibleImmobile() {
        for (double far : new double[] {25, 50, 80}) {
            Vec3 target = new Vec3(far, 65, 4);
            Vec3 shot = Gunlayer.lay(new Vec3(0, 67, 0), EAST, Vec3.UP, 175, target, Vec3.ZERO).orElseThrow();
            Vec3 there = flight(new Vec3(0, 67, 0), shot, 175, far);
            assertEquals(0, there.minus(target).length(), 1.2, "à " + far + " blocs");
        }
    }

    @Test
    void ilTireDevantUneCibleQuiFile() {
        Vec3 shot = Gunlayer.lay(Vec3.ZERO, EAST, Vec3.UP, 175, new Vec3(60, 0, 0), new Vec3(0, 0, 5)).orElseThrow();
        assertTrue(shot.z() > 0.02, "devant, pas derrière");
    }

    @Test
    void horsDeLArcIlSeTait() {
        assertEquals(Optional.empty(),
            Gunlayer.lay(Vec3.ZERO, EAST, Vec3.UP, 175, new Vec3(30, 0, 30), Vec3.ZERO));
        assertEquals(Optional.empty(),
            Gunlayer.lay(Vec3.ZERO, EAST, Vec3.UP, 175, new Vec3(-30, 0, 0), Vec3.ZERO));
    }

    @Test
    void laQuilleRameneALaVerticale() {
        // Penché vers l'est : pour revenir, tourner autour du sud dans le sens qui ramène le mât à l'ouest.
        double[] torque = Keel.righting(1000, 0.3, 0, 0, 0);
        assertEquals(0, torque[0], 1e-9);
        assertTrue(torque[1] > 0);
        assertTrue(Keel.righting(1000, 0, 0, 0, 0.2)[1] < 0, "elle freine");
        assertTrue(Keel.righting(1000, 0, 0.3, 0, 0)[0] < 0);
    }

    @Test
    void leSortSuitLesChances() {
        Map<SeaEvent, Integer> odds = new EnumMap<>(SeaEvent.class);
        assertEquals(Optional.empty(), SeaEvent.draw(odds, new Random(1)));
        odds.put(SeaEvent.PIRATE, 3);
        odds.put(SeaEvent.TRESOR, 1);
        Random dice = new Random(1);
        int pirates = 0;
        for (int i = 0; i < 4000; i++) {
            SeaEvent drawn = SeaEvent.draw(odds, dice).orElseThrow();
            assertTrue(drawn == SeaEvent.PIRATE || drawn == SeaEvent.TRESOR);
            pirates += drawn == SeaEvent.PIRATE ? 1 : 0;
        }
        assertEquals(3000, pirates, 150);
    }

    @Test
    void presqueToutesLesIlesOntOuEnterrerUnCoffre() {
        Archipelago world = new Archipelago(2017);
        int found = 0;
        for (Isle isle : world.isles()) {
            Optional<BurialSite.Spot> spot = BurialSite.on(world, isle, new Random(isle.salt()));
            spot.ifPresent(at -> assertTrue(at.y() >= Archipelago.SEA_LEVEL && world.at(at.x(), at.z()).shore() > 0));
            found += spot.isPresent() ? 1 : 0;
        }
        assertTrue(found >= 0.8 * world.isles().size(), found + " sur " + world.isles().size());
    }
}
