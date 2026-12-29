package fr.gabinsimond.waterline.mc.client.season;

import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.Ship;

/** La brise qui fait flotter pavillons et voiles. Pour les yeux seulement : elle ne pousse aucun navire. */
public final class Breeze {

    /** En blocs par seconde : un navire lancé l'emporte. */
    private static final double FORCE = 2.5;

    private Breeze() {}

    /** Où elle porte un pavillon, vu du navire où il est, ou du sol. */
    static Vector3d apparent(Ship ship, float time) {
        double angle = 0.7 + 0.5 * Math.sin(time * Math.PI / 3600) + 0.06 * Math.sin(time * 0.021);
        Vector3d way = new Vector3d(Math.cos(angle), 0, Math.sin(angle)).mul(FORCE);
        if (ship != null) {
            way.sub(ship.getVelocity());
            ship.getTransform().getShipToWorldRotation().transformInverse(way);
        }
        return way;
    }

    /** Où elle gonfle une voile : vers l'avant d'un navire qui marche, puisque c'est elle qui le pousse. */
    public static Vector3d felt(Ship ship, float time) {
        if (ship == null || ship.getVelocity().length() < 0.4) {
            return apparent(ship, time);
        }
        Vector3d way = new Vector3d(ship.getVelocity());
        return ship.getTransform().getShipToWorldRotation().transformInverse(way);
    }
}
