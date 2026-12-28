package fr.gabinsimond.waterline.mc.rig;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fr.gabinsimond.waterline.core.Bow;
import fr.gabinsimond.waterline.core.Propulsion;
import fr.gabinsimond.waterline.core.Rig;
import fr.gabinsimond.waterline.core.SailingReading;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.PhysShip;
import org.valkyrienskies.core.api.ships.ShipPhysicsListener;
import org.valkyrienskies.core.api.world.PhysLevel;

/**
 * Ce qui fait avancer et tourner le navire.
 *
 * <p>Séparé de l'attachement d'avaries à dessein : gréement et voies d'eau sont deux sujets, et
 * les mêler rendrait chacun plus difficile à raisonner — sans parler du jour où l'un des deux
 * devra changer de cadence.
 *
 * <p>Seul l'angle de barre est persisté. Le gréement se relit en une fraction de seconde au
 * chargement ; le sauvegarder reviendrait à figer une voilure qui a peut-être brûlé pendant que
 * le monde était fermé.
 */
public final class RigAttachment implements ShipPhysicsListener {

    @JsonIgnore private volatile Rig rig = Rig.BARE;
    @JsonIgnore private volatile String forceTrace = "aucun tick physique";
    @JsonIgnore private volatile SailingReading sailing;

    /** Persisté : la barre reste où le timonier l'a laissée. */
    private volatile double rudderAngle;

    public void acceptRig(Rig newRig) {
        this.rig = newRig;
    }

    @JsonIgnore
    public Rig rig() {
        return rig;
    }

    public double getRudderAngle() {
        return rudderAngle;
    }

    public void setRudderAngle(double radians) {
        this.rudderAngle = Math.max(-Propulsion.MAX_RUDDER_ANGLE,
            Math.min(Propulsion.MAX_RUDDER_ANGLE, radians));
    }

    @JsonIgnore
    public String forceTrace() {
        return forceTrace;
    }

    /** Dernier relevé de marche, ou {@code null} avant le premier tick physique. */
    @JsonIgnore
    public SailingReading sailing() {
        return sailing;
    }

    @Override
    public void physTick(PhysShip physShip, PhysLevel physLevel) {
        step(physShip);
    }

    @Override
    public void physTick(PhysShip physShip, PhysLevel physLevel, double dt) {
        step(physShip);
    }

    private void step(PhysShip physShip) {
        Rig current = rig;
        double area = current.deployedArea();
        double thrust = Propulsion.thrust(area, Propulsion.DEFAULT_THRUST_PER_M2);

        Bow bow = current.bow();
        if (thrust > 0.0) {
            physShip.applyModelForce(new Vector3d(bow.x() * thrust, 0.0, bow.z() * thrust), physShip.getCenterOfMass());
        }

        Vector3d forward = worldForward(physShip, bow);
        sailing = SailingReading.of(physShip.getVelocity().x(), physShip.getVelocity().z(),
            forward.x, forward.z, physShip.getOmega().y());

        double speed = physShip.getVelocity().dot(forward);
        double torque = Propulsion.rudderTorque(
            rudderAngle, speed, Propulsion.DEFAULT_RUDDER_COEFFICIENT);
        if (torque != 0.0) {
            // Le cœur compte positif vers tribord ; autour de +y, une rotation positive porte
            // l'avant du nord vers l'ouest, donc sur bâbord. D'où le signe.
            physShip.applyModelTorque(new Vector3d(0.0, -torque, 0.0));
        }

        // La masse et l'état de sommeil disent d'un coup d'œil pourquoi un navire ne bouge
        // pas : un corps endormi ne reçoit rien, et 2 700 N sur vingt tonnes ne se voient
        // qu'au bout de plusieurs secondes. Sans ces deux nombres, « il n'avance pas » ne
        // distingue pas une panne d'une accélération lente.
        forceTrace = String.format(
            "%.1f m² déployés, poussée %.0f N sur %.0f kg (a=%.3f m/s²), erre %.2f m/s, "
                + "barre %.0f°, couple %.0f N·m%s",
            area, thrust, physShip.getMass(),
            physShip.getMass() > 0 ? thrust / physShip.getMass() : 0.0,
            speed, Math.toDegrees(rudderAngle), torque,
            physShip.isSleeping() ? " — CORPS ENDORMI" : "");
    }

    /**
     * L'avant du navire dans le monde.
     *
     * <p>L'erre est la projection de la vitesse sur cet axe : un navire qui dérive en travers n'en
     * a pas, et sa barre ne doit donc rien produire.
     */
    public static Vector3d worldForward(PhysShip physShip, Bow bow) {
        return physShip.getTransform().getShipToWorld()
            .transformDirection(new Vector3d(bow.x(), 0.0, bow.z()));
    }
}
