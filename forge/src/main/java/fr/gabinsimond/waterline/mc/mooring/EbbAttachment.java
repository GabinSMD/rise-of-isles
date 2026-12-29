package fr.gabinsimond.waterline.mc.mooring;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fr.gabinsimond.waterline.core.Bow;
import fr.gabinsimond.waterline.core.port.Roadstead;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.PhysShip;
import org.valkyrienskies.core.api.ships.ShipPhysicsListener;
import org.valkyrienskies.core.api.world.PhysLevel;

/**
 * Le courant des hauts-fonds : il écarte un navire de la côte et lui tourne l'étrave vers le large.
 *
 * <p>Un navire n'a pas de marche arrière. Arrêté net devant le rivage, il y resterait.
 *
 * <p>Rien n'est sauvegardé : {@link Roads} relance le courant dès que le navire est chargé.
 */
public final class EbbAttachment implements ShipPhysicsListener {

    @JsonIgnore private volatile Roadstead road;
    @JsonIgnore private volatile Bow bow = Bow.NORTH;

    /** Depuis le fil du serveur. {@code null} arrête le courant. */
    void run(Roadstead over, Bow ahead) {
        bow = ahead;
        road = over;
    }

    boolean running() {
        return road != null;
    }

    @Override
    public void physTick(PhysShip ship, PhysLevel level) {
        step(ship);
    }

    @Override
    public void physTick(PhysShip ship, PhysLevel level, double dt) {
        step(ship);
    }

    private void step(PhysShip ship) {
        Roadstead current = road;
        if (current == null) {
            return;
        }
        var at = ship.getTransform().getPositionInWorld();
        double[] sea = current.seaward(at.x(), at.z());
        double push = ship.getMass() * Roadstead.ebb(ship.getVelocity().x() * sea[0] + ship.getVelocity().z() * sea[1]);
        ship.applyInvariantForce(new Vector3d(sea[0] * push, 0, sea[1] * push));
        Vector3d ahead = RigAttachment.worldForward(ship, bow);
        ship.applyInvariantTorque(new Vector3d(0, ship.getMomentOfInertia().m11()
            * Roadstead.swing(ahead.x, ahead.z, sea[0], sea[1], ship.getOmega().y()), 0));
    }
}
