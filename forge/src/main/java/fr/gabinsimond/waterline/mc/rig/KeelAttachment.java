package fr.gabinsimond.waterline.mc.rig;

import fr.gabinsimond.waterline.core.sea.Keel;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.PhysShip;
import org.valkyrienskies.core.api.ships.ShipPhysicsListener;
import org.valkyrienskies.core.api.world.PhysLevel;

/** La {@link Keel quille lestée} d'un navire autonome. Elle le suit quand un joueur le prend, sinon la prise chavirerait. */
public final class KeelAttachment implements ShipPhysicsListener {

    @Override
    public void physTick(PhysShip ship, PhysLevel level) {
        step(ship);
    }

    @Override
    public void physTick(PhysShip ship, PhysLevel level, double dt) {
        step(ship);
    }

    private static void step(PhysShip ship) {
        Vector3d up = ship.getTransform().getShipToWorld().transformDirection(new Vector3d(0, 1, 0));
        double[] torque = Keel.righting(ship.getMass(), up.x, up.z, ship.getOmega().x(), ship.getOmega().z());
        ship.applyInvariantTorque(new Vector3d(torque[0], 0, torque[1]));
    }
}
