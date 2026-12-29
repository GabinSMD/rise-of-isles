package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import java.util.List;
import java.util.Locale;
import net.minecraft.server.level.ServerPlayer;

/** Les ordres qui se tapent : {@code /ordres cap braise}, {@code /ordres voiles aucune}. */
public enum HandsOrders {
    CAP(Duty.TIMONIER, "braise", "galet", "depart", "contrat"),
    DROIT(Duty.TIMONIER),
    PANNE(Duty.TIMONIER),
    MOUILLAGE(Duty.TIMONIER),
    ROUTE(Duty.TIMONIER),
    BARRE(Duty.TIMONIER),
    VOILES(Duty.GABIER, "toutes", "demi", "aucune"),
    FEU(Duty.CANONNIER, "defense", "volonte", "cessez");

    private final Duty duty;
    private final List<String> choices;

    HandsOrders(Duty duty, String... choices) {
        this.duty = duty;
        this.choices = List.of(choices);
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    public List<String> choices() {
        return choices;
    }

    public Outcome give(ServerPlayer player, String what) {
        ShipHands crew = Hands.serving(player).orElse(null);
        if (crew == null || crew.of(duty).isEmpty()) {
            return Ports.no("Il vous faut un " + duty.title(false) + " à bord. On en engage à la taverne.");
        }
        if (this != CAP && !choices.isEmpty() && !choices.contains(what)) {
            return Ports.no("Dites : " + String.join(", ", choices) + ".");
        }
        return switch (this) {
            case CAP -> HandsTalk.goal(player, crew, what).map(goal -> Ports.yes(crew.helm.sail(goal)))
                .orElseGet(() -> Ports.no("Je ne connais pas cet endroit. Dites : " + String.join(", ", choices) + "."));
            case DROIT -> Ports.yes(crew.helm.straight());
            case PANNE -> Ports.yes(crew.helm.heaveTo());
            case MOUILLAGE -> Ports.yes(crew.helm.anchor());
            case ROUTE -> Ports.yes(crew.helm.resume());
            case BARRE -> Ports.yes(crew.helm.handOver());
            case VOILES -> Ports.yes(HandsTalk.trim(crew, DeckWork.Sails.valueOf(what.toUpperCase(Locale.ROOT))));
            case FEU -> Ports.yes(HandsTalk.fire(crew, ShipHands.Fire.valueOf(what.toUpperCase(Locale.ROOT))));
        };
    }
}
