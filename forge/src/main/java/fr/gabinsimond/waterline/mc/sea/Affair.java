package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.net.ChartView;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.server.level.ServerLevel;

/** Une sorte d'appel : où il se tient, ce qui y attend et quand il est fini. {@link Calls} fait le reste. */
interface Affair {

    static Affair of(SeaEvent kind) {
        return switch (kind) {
            case EPAVE -> SunkenWreck.CALL;
            case CARGAISON -> Derelict.CALL;
            case RESCAPE -> Castaway.CALL;
            case FOIRE -> GreatFair.CALL;
            case COURSE -> Regatta.CALL;
            case FANTOME -> GhostShip.CALL;
            case GALION -> Galleon.CALL;
            default -> throw new IllegalArgumentException("pas un appel : " + kind);
        };
    }

    String title();

    /** La phrase qui l'annonce. */
    String told(Call call);

    /** Ce que la carte en dit au passage de la souris. */
    String clue(Call call);

    /** Choisit où et quoi, ou rien si aucun endroit ne convient. */
    Optional<Call> plan(ServerLevel level, Archipelago world, Random dice);

    /** Le fait exister, quand quelqu'un approche. Faux s'il faut réessayer : la mer n'est pas encore chargée. */
    boolean build(ServerLevel level, SeaLedger ledger, Call call);

    /** Une fois par seconde, même quand il n'existe que sur la carte. */
    default void advance(ServerLevel level, SeaLedger ledger, Call call) {}

    /** Une fois par seconde. Vrai quand il n'y a plus rien à y faire. */
    boolean over(ServerLevel level, SeaLedger ledger, Call call);

    /** Le temps est passé. @return ce qu'on en dit à tous */
    String settle(ServerLevel level, SeaLedger ledger, Call call);

    /** Retire ce qui ne s'efface pas tout seul, quelle que soit la fin. */
    default void tidy(ServerLevel level, Call call) {}

    /** Faux si ce n'est pas l'heure : on en tire alors un autre. */
    default boolean ready(ServerLevel level) {
        return true;
    }

    /** Tours de jeu avant la fin. Zéro ou moins : c'est fini, sauf s'il y a encore quelqu'un. */
    default long left(ServerLevel level, Call call) {
        return call.born + minutes() * 1200L - level.getGameTime();
    }

    default int minutes() {
        return SeaSettings.CALL_MINUTES.get();
    }

    /** Tant que quelqu'un s'en occupe, on ne le lui retire pas. */
    default boolean busy(ServerLevel level, Call call) {
        return Calls.anyone(level, call.spot.x(), call.spot.z(), Calls.BUSY);
    }

    /** Ce que la carte montre : un cercle à fouiller, ou l'endroit exact une fois trouvé. */
    default List<ChartView.Zone> zones(Call call, int minutes) {
        return List.of(call.found
            ? new ChartView.Zone(title(), clue(call), call.spot.x(), call.spot.z(), 0, minutes)
            : new ChartView.Zone(title(), clue(call), call.zone.x(), call.zone.z(), call.zone.radius(), minutes));
    }
}
