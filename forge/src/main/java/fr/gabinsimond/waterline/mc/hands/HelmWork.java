package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.Propulsion;
import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.sea.Route;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.block.YardBlock;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.entity.ShipMountingEntity;

/** Le travail du timonier : tracer la route, tenir la barre, mouiller à l'arrivée. */
final class HelmWork {

    /** Où aller. */
    record Goal(String title, double x, double z) {}

    private enum Mode { LIBRE, ROUTE, TOUT_DROIT, EN_PANNE, MOUILLE }

    private static final int WATCH = 10;
    /** Un point de route est passé quand on en est à cette distance. */
    private static final double PASSED = 45;
    /** À cette distance du but, on y est. */
    private static final double THERE = 14;
    /** De là, on réduit l'allure. */
    private static final double SLOW = 130;
    /** Sans erre et trop loin du cap, on évite au cabestan, à cette vitesse de rotation. */
    private static final double WARP = 0.14;
    private static final double STEERAGE = 1.2;

    private final ShipHands crew;
    private Mode mode = Mode.LIBRE;
    private Goal goal;
    private List<double[]> route = List.of();
    private double heading;
    private double nearest;
    /** Depuis quand le navire n'avance plus. Zéro : il avance. */
    private long stuck;
    private boolean steering;

    HelmWork(ShipHands crew) {
        this.crew = crew;
    }

    // ------------------------------------------------------------------ ordres

    /** Rend ce que répond le timonier. */
    String sail(Goal to) {
        if (!deep()) {
            return "Ici, je ne connais pas les fonds. Je peux seulement tenir un cap.";
        }
        if (crew.deck.helm == null) {
            return "Ce navire n'a pas de barre.";
        }
        Vector3dc at = at();
        route = new ArrayList<>(Route.plot(this::sounding, draught(), at.x(), at.z(), to.x, to.z));
        if (route.isEmpty()) {
            return "Il n'y a pas assez d'eau pour sortir d'ici. Dégagez le navire d'abord.";
        }
        goal = to;
        nearest = Double.MAX_VALUE;
        start(Mode.ROUTE);
        return "Cap sur " + to.title + ", capitaine. " + leagues(left(at)) + sailsNeeded();
    }

    String straight() {
        heading = Voyages.heading(crew.ship);
        start(Mode.TOUT_DROIT);
        return "Tout droit, capitaine. Je m'écarte seulement des côtes." + sailsNeeded();
    }

    String heaveTo() {
        mode = Mode.EN_PANNE;
        return "En panne. Dites-moi quand repartir.";
    }

    String anchor() {
        if (crew.deck.anchor == null) {
            return "Il n'y a pas d'ancre à bord. Je peux seulement mettre en panne.";
        }
        if (Roads.within(crew.level, crew.ship) && crew.underFire()) {
            return "On nous tire dessus : pas de refuge dans la rade.";
        }
        mode = Mode.MOUILLE;
        return "On mouille, dès que le navire perd son erre.";
    }

    /** Reprend la route interrompue, ou file droit. */
    String resume() {
        return goal != null ? sail(goal) : straight();
    }

    String handOver() {
        release();
        mode = Mode.LIBRE;
        goal = null;
        return "La barre est à vous, capitaine.";
    }

    boolean underway() {
        return mode == Mode.ROUTE || mode == Mode.TOUT_DROIT;
    }

    boolean hasGoal() {
        return goal != null;
    }

    private void start(Mode next) {
        mode = next;
        stuck = 0;
        crew.ship.setStatic(false);
        if (crew.of(Duty.GABIER).isPresent()) {
            crew.chores.trim(DeckWork.Sails.TOUTES);
        }
    }

    private String sailsNeeded() {
        boolean bare = crew.deck.yards.stream().noneMatch(yard -> YardBlock.hoisted(crew.level, yard));
        return bare && crew.of(Duty.GABIER).isEmpty() ? " Mais il me faut de la toile : hissez les voiles." : "";
    }

    private static String leagues(double blocks) {
        return "C'est à " + Math.max(1, Math.round(blocks / 100)) * 100 + " blocs.";
    }

    // ------------------------------------------------------------------ à la barre

    /** Où il se tient : là où s'assoirait un joueur. */
    private BlockPos post() {
        return crew.deck.helm.relative(crew.deck.ahead.getOpposite());
    }

    private boolean taken() {
        BlockPos post = post();
        return crew.level.players().stream().anyMatch(player ->
            player.getVehicle() instanceof ShipMountingEntity seat && seat.blockPosition().equals(post));
    }

    void work(Shipmate one) {
        if (crew.deck.helm == null) {
            crew.idle(one, crew.deck.middle(), "cherche la barre");
            return;
        }
        boolean yielded = taken();
        if (yielded && mode != Mode.LIBRE) {
            crew.say(one, handOver());
        }
        if (yielded || mode == Mode.LIBRE) {
            steering = false;
            crew.idle(one, post().relative(crew.deck.ahead.getClockWise(), 2), yielded ? "vous laisse la barre" : "attend un cap");
            return;
        }
        one.task = null;
        one.doing = switch (mode) {
            case ROUTE -> "cap sur " + goal.title;
            case TOUT_DROIT -> "tient le cap";
            case MOUILLE -> crew.ship.isStatic() ? "au mouillage" : "va mouiller";
            default -> "en panne";
        };
        steering = one.near(crew.deck, ShipDeck.cell(post()), 1.5);
        if (steering && !one.attentive()) {
            one.face(crew.deck.ahead);
        }
    }

    /** Personne ne tient plus la barre : le navire s'arrête plutôt que de courir seul. */
    void letGo() {
        if (crew.ship != null && mode != Mode.LIBRE && !crew.ship.isStatic()) {
            RigAttachment rigging = rigging();
            rigging.setRudderAngle(0);
            rigging.warp(0);
            rigging.limitSpeed(0); // jusqu'à ce qu'un joueur en prenne la barre, voir Hands.follow
        }
        steering = false;
    }

    /** Rend au navire toute son allure. */
    private void release() {
        RigAttachment rigging = rigging();
        rigging.warp(0);
        rigging.limitSpeed(Double.POSITIVE_INFINITY);
    }

    void tick() {
        if (crew.now() % WATCH != 0 || mode == Mode.LIBRE || crew.deck.helm == null) {
            return;
        }
        if (crew.of(Duty.TIMONIER).isEmpty()) {
            handOver();
            return;
        }
        if (!steering || crew.ship.isStatic()) {
            return;
        }
        switch (mode) {
            case ROUTE -> follow();
            case TOUT_DROIT -> steer(heading, Pilot.LOOKOUT, Double.POSITIVE_INFINITY);
            case EN_PANNE -> stop();
            case MOUILLE -> {
                stop();
                if (speed() < 0.8) {
                    crew.ship.setStatic(true);
                    crew.of(Duty.TIMONIER).ifPresent(one -> crew.say(one, "Ancre mouillée."));
                }
            }
            default -> { }
        }
    }

    private void follow() {
        Vector3dc at = at();
        while (route.size() > 1 && away(at, route.get(0)) < PASSED) {
            route.remove(0);
        }
        double left = left(at);
        boolean last = route.size() == 1;
        if (last && (left < THERE || left < 3 * THERE && left > nearest + 3)) {
            arrive();
            return;
        }
        nearest = last ? Math.min(nearest, left) : Double.MAX_VALUE;
        double[] next = route.get(0);
        steer(Pilot.bearing(next[0] - at.x(), next[1] - at.z()), last ? (int) Math.max(30, Math.min(Pilot.LOOKOUT, left)) : Pilot.LOOKOUT,
            left < SLOW ? Math.max(1.5, left / 16) : Double.POSITIVE_INFINITY);
        if (speed() > 0.4) {
            stuck = 0;
        } else if (stuck == 0) {
            stuck = crew.now();
        } else if (crew.now() - stuck > 600) {
            stuck = crew.now();
            route = new ArrayList<>(Route.plot(this::sounding, draught(), at.x(), at.z(), goal.x, goal.z));
            nearest = Double.MAX_VALUE;
            crew.of(Duty.TIMONIER).ifPresent(one -> crew.lack(one, crew.deck.yards.stream()
                .noneMatch(yard -> YardBlock.hoisted(crew.level, yard)) ? "On n'avance pas : il faut hisser les voiles."
                : "On est coincés, capitaine. J'essaie de dégager."));
            if (route.isEmpty()) {
                mode = Mode.EN_PANNE;
            }
        }
    }

    private void arrive() {
        String there = goal.title;
        goal = null;
        if (crew.of(Duty.GABIER).isPresent()) {
            crew.chores.trim(DeckWork.Sails.AUCUNE);
        }
        mode = crew.deck.anchor == null ? Mode.EN_PANNE : Mode.MOUILLE;
        crew.of(Duty.TIMONIER).ifPresent(one -> crew.say(one, "On arrive, capitaine : " + there + "."));
    }

    private void steer(double wanted, int reach, double limit) {
        RigAttachment rigging = rigging();
        Vector3dc at = at();
        double now = Voyages.heading(crew.ship);
        double course = deep() ? Pilot.course(this::sounding, draught(), reach, at.x(), at.z(), wanted, now) : wanted;
        double off = Pilot.wrap(course - now);
        // Sans erre, le gouvernail ne tourne rien : on se hale, puis on laisse porter.
        boolean hauling = speed() < STEERAGE && Math.abs(off) > Math.toRadians(20);
        rigging.warp(hauling ? Math.signum(off) * WARP : 0);
        rigging.limitSpeed(hauling && Math.abs(off) > Math.toRadians(50) ? 0 : limit);
        rigging.setRudderAngle(Propulsion.MAX_RUDDER_ANGLE * Pilot.rudder(now, course, -crew.ship.getAngularVelocity().y()));
    }

    private void stop() {
        RigAttachment rigging = rigging();
        rigging.warp(0);
        rigging.limitSpeed(0);
        rigging.setRudderAngle(0);
    }

    // ------------------------------------------------------------------ savoir

    private RigAttachment rigging() {
        return crew.ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new);
    }

    private Vector3dc at() {
        return crew.ship.getTransform().getPositionInWorld();
    }

    private double speed() {
        Vector3dc way = crew.ship.getVelocity();
        return Math.hypot(way.x(), way.z());
    }

    private static double away(Vector3dc at, double[] point) {
        return Math.hypot(point[0] - at.x(), point[1] - at.z());
    }

    private double left(Vector3dc at) {
        double left = away(at, route.get(0));
        for (int i = 1; i < route.size(); i++) {
            left += Math.hypot(route.get(i)[0] - route.get(i - 1)[0], route.get(i)[1] - route.get(i - 1)[1]);
        }
        return left;
    }

    /** Ce que cale le navire, et un peu d'eau sous la quille. */
    private int draught() {
        return (int) Math.ceil(Math.max(2, crew.level.getSeaLevel() - crew.ship.getWorldAABB().minY())) + 1;
    }

    private boolean deep() {
        return ArchipelWorld.of(crew.level.getServer()).isPresent();
    }

    private int sounding(int x, int z) {
        Archipelago world = ArchipelWorld.of(crew.level.getServer()).orElseThrow();
        return Roads.shallow(crew.level, x, z) ? 0 : world.sounding(x, z);
    }
}
