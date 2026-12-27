package fr.gabinsimond.waterline.core.gunnery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class Vec3Test {

    @Test
    void arithmeticIsComponentWise() {
        Vec3 a = new Vec3(1, 2, 3);
        Vec3 b = new Vec3(4, 5, 6);
        assertEquals(new Vec3(5, 7, 9), a.plus(b));
        assertEquals(new Vec3(-3, -3, -3), a.minus(b));
        assertEquals(new Vec3(2, 4, 6), a.scale(2));
        assertEquals(32.0, a.dot(b), 1e-12);
    }

    @Test
    void crossFollowsTheRightHandRule() {
        // Nord (−z) × haut (+y) = est (+x) : la droite du canonnier qui regarde au nord.
        // Comparé par distance et non par equals : le produit donne −0.0 en y, et l'égalité
        // d'un record compare les double avec Double.compare, pour qui −0.0 ≠ 0.0.
        Vec3 right = new Vec3(0, 0, -1).cross(Vec3.UP);
        assertEquals(0.0, right.minus(new Vec3(1, 0, 0)).length(), 1e-12);
    }

    @Test
    void normalizedHasUnitLength() {
        assertEquals(1.0, new Vec3(3, 4, 12).normalized().length(), 1e-12);
    }

    @Test
    void theZeroVectorHasNoDirection() {
        assertThrows(IllegalStateException.class, Vec3.ZERO::normalized);
    }
}
