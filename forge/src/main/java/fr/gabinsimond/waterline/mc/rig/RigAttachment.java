package fr.gabinsimond.waterline.mc.rig;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import fr.gabinsimond.waterline.core.Bow;
import fr.gabinsimond.waterline.core.HullSpeed;
import fr.gabinsimond.waterline.core.Propulsion;
import fr.gabinsimond.waterline.core.Rig;
import fr.gabinsimond.waterline.core.SailingReading;
import fr.gabinsimond.waterline.core.sea.Wind;
import fr.gabinsimond.waterline.mc.ship.ShipSettings;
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
@JsonIgnoreProperties("rudderSize") // des mondes d'avant la 0.51 l'ont écrit
public final class RigAttachment implements ShipPhysicsListener {

    private static final double GRAVITY = 9.81;

    @JsonIgnore private volatile Rig rig = Rig.BARE;
    @JsonIgnore private volatile String forceTrace = "aucun tick physique";
    @JsonIgnore private volatile SailingReading sailing;

    /** Au-delà de cette erre, en m/s, la toile ne pousse plus : le capitaine d'un navire autonome la règle. */
    @JsonIgnore private volatile double speedLimit = Double.POSITIVE_INFINITY;

    /** Le navire se hale sur ses amarres pour éviter, en rad/s vers tribord : sans erre, la barre ne peut rien. */
    @JsonIgnore private volatile double warp;

    /** Tout d'un bloc : le thread physique le lit pendant qu'on le change. */
    private record Weather(Wind wind, double bonus, double storm) {}

    private static volatile Weather weather = new Weather(Wind.STEADY, 0, 1);

    /** Le bras de la houle, en mètres. */
    private static volatile double swell;

    /** Ce qui tire le navire vers l'eau d'un côté : le bras de levier, en mètres, vers l'est et vers le sud du monde. */
    @JsonIgnore private volatile double dragEast;
    @JsonIgnore private volatile double dragSouth;

    /** Persisté : la barre reste où le timonier l'a laissée. */
    private volatile double rudderAngle;

    /** L'eau embarquée, en kg : elle pèse, mais elle n'est pas le navire. */
    @JsonIgnore private volatile double bilge;

    public void acceptBilge(double kilograms) {
        this.bilge = kilograms;
    }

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

    public void limitSpeed(double metresPerSecond) {
        speedLimit = metresPerSecond;
    }

    public void warp(double radiansPerSecond) {
        warp = radiansPerSecond;
    }

    /** Un monstre pèse sur ce bord. Zéro et zéro quand il lâche. */
    public void drag(double east, double south) {
        dragEast = east;
        dragSouth = south;
    }

    /**
     * @param bonus voir {@link Wind#drive}
     * @param storm ce que la tempête fait à toutes les voiles, d'où qu'il vente : 1 par beau temps
     */
    public static void wind(Wind wind, double bonus, double storm) {
        weather = new Weather(wind, bonus, storm);
    }

    public static void swell(double lever) {
        swell = lever;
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
        Bow bow = current.bow();
        Vector3d forward = worldForward(physShip, bow);
        double speed = physShip.getVelocity().dot(forward);
        Weather sky = weather;
        double heading = Math.atan2(forward.x, -forward.z);
        double drive = sky.storm * sky.wind.drive(heading, sky.bonus);
        double dry = physShip.getMass() - current.cargo() - bilge;
        ShipSettings.Tuning tuning = ShipSettings.tuning();
        // L'allure de la coque, chargée et noyée comme elle est, par ce vent et sous cette toile.
        double top = HullSpeed.top(dry) * tuning.speed() * drive * current.spread()
            * HullSpeed.laden(dry, current.cargo(), bilge, tuning.laden());
        double trim = Math.min(HullSpeed.throttle(speed, top), Math.max(0.0, Math.min(1.0, speedLimit - speed)));
        double thrust = Propulsion.thrust(area, Propulsion.DEFAULT_THRUST_PER_M2) * drive * trim;

        if (thrust > 0.0) {
            physShip.applyModelForce(new Vector3d(bow.x() * thrust, 0.0, bow.z() * thrust), physShip.getCenterOfMass());
        }

        sailing = SailingReading.of(physShip.getVelocity().x(), physShip.getVelocity().z(),
            forward.x, forward.z, physShip.getOmega().y());

        // Le cœur compte positif vers tribord ; autour de +y, une rotation positive porte
        // l'avant du nord vers l'ouest, donc sur bâbord. D'où les signes.
        double torque = Propulsion.rudderTorque(rudderAngle, speed, HullSpeed.turn(dry) * tuning.turn(),
            HullSpeed.bite(speed, HullSpeed.top(dry) * tuning.speed()), -physShip.getOmega().y(),
            physShip.getMomentOfInertia().m11());
        if (torque != 0.0) {
            physShip.applyInvariantTorque(new Vector3d(0.0, -torque, 0.0));
        }

        double haul = warp;
        if (haul != 0.0) {
            double spin = -haul - physShip.getOmega().y();
            physShip.applyInvariantTorque(new Vector3d(0.0, spin * physShip.getMomentOfInertia().m11(), 0.0));
        }

        rock(physShip);
        double weight = physShip.getMass() * GRAVITY;
        if (dragEast != 0.0 || dragSouth != 0.0) {
            physShip.applyInvariantTorque(new Vector3d(dragSouth * weight, 0.0, -dragEast * weight));
        }

        // La masse et l'état de sommeil disent d'un coup d'œil pourquoi un navire ne bouge
        // pas : un corps endormi ne reçoit rien, et 2 700 N sur vingt tonnes ne se voient
        // qu'au bout de plusieurs secondes. Sans ces deux nombres, « il n'avance pas » ne
        // distingue pas une panne d'une accélération lente.
        forceTrace = String.format(
            "%.1f m² déployés, poussée %.0f N sur %.0f kg (a=%.3f m/s²), erre %.2f m/s, "
                + "barre %.0f°, couple %.0f N·m, %s, toile à %.0f %%%s",
            area, thrust, physShip.getMass(),
            physShip.getMass() > 0 ? thrust / physShip.getMass() : 0.0,
            speed, Math.toDegrees(rudderAngle), torque,
            sky.wind.side(heading).toLowerCase(), 100 * drive,
            physShip.isSleeping() ? " — CORPS ENDORMI" : "");
    }

    /** La houle : un balancement lent, qui ne tombe pas au même moment pour tous les navires. */
    private static void rock(PhysShip ship) {
        if (swell > 0.0) {
            double lever = swell * ship.getMass() * GRAVITY;
            double time = System.nanoTime() * 1e-9 + ship.getId();
            ship.applyInvariantTorque(new Vector3d(lever * Math.sin(time * 0.9), 0.0, lever * Math.sin(time * 0.7)));
        }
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
