package fr.gabinsimond.waterline.mc.crew;

import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.crew.CrewRoster;
import fr.gabinsimond.waterline.core.crew.Role;
import fr.gabinsimond.waterline.mc.hands.Hands;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.net.CrewView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Ce qu'un joueur peut faire de son équipage. L'écran et la commande {@code /equipage} passent tous
 * deux par ici, et {@link CrewRoster} décide.
 */
public final class Crews {

    /** Entre deux gestes d'un même écran, en ticks. */
    private static final int PAUSE = 20;

    /** Joueurs proposés à l'invitation : ce que l'écran montre. Au-delà, la commande. */
    private static final int GUESTS = 8;

    private static final Map<ServerPlayer, Integer> LAST = new WeakHashMap<>();

    private Crews() {}

    /** Faux si ce joueur vient déjà de faire un geste. */
    public static boolean unhurried(ServerPlayer player) {
        int now = player.server.getTickCount();
        Integer last = LAST.get(player);
        if (last != null && now - last < PAUSE) {
            return false;
        }
        LAST.put(player, now);
        return true;
    }

    // ------------------------------------------------------------------ gestes

    public static Outcome found(ServerPlayer player, String rawName) {
        String name = rawName.strip();
        Outcome outcome = change(player.server, roster -> roster.create(player.getUUID(), name),
            "Équipage fondé : " + name + ".");
        if (outcome.done()) {
            CrewReport.founded(player);
        }
        return outcome;
    }

    public static Outcome join(ServerPlayer player, String name) {
        Outcome outcome = change(player.server, roster -> roster.join(player.getUUID(), name),
            "Bienvenue à bord.");
        if (outcome.done()) {
            of(player).ifPresent(crew -> online(player.server, crew).stream()
                .filter(mate -> mate != player)
                .forEach(mate -> mate.sendSystemMessage(
                    Component.literal(player.getScoreboardName() + " monte à bord."))));
        }
        return outcome;
    }

    public static Outcome invite(ServerPlayer captain, UUID sailor) {
        ServerPlayer guest = captain.server.getPlayerList().getPlayer(sailor);
        if (guest == null) {
            return Ports.no("Ce joueur n'est plus en mer.");
        }
        Outcome outcome = change(captain.server, roster -> roster.invite(captain.getUUID(), sailor),
            "Invitation envoyée à " + guest.getScoreboardName() + ".");
        if (outcome.done()) {
            String name = of(captain).map(Crew::name).orElse("");
            guest.sendSystemMessage(Component.literal(captain.getScoreboardName()
                + " vous invite dans l'équipage « " + name + " ». ")
                .append(Component.literal("[Rejoindre]").withStyle(style -> style
                    .withColor(ChatFormatting.GOLD).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/equipage rejoindre " + name)))));
        }
        return outcome;
    }

    public static Outcome expel(ServerPlayer captain, UUID member) {
        Outcome outcome = change(captain.server, roster -> roster.expel(captain.getUUID(), member),
            Names.of(captain.server, member) + " est débarqué.");
        ServerPlayer gone = captain.server.getPlayerList().getPlayer(member);
        if (outcome.done() && gone != null) {
            gone.sendSystemMessage(Component.literal("Votre capitaine vous a débarqué."));
        }
        return outcome;
    }

    /** Par pseudo et non par joueur connecté : un absent doit pouvoir être débarqué. */
    public static Outcome expel(ServerPlayer captain, String name) {
        return expel(captain, member(captain, name));
    }

    private static UUID member(ServerPlayer captain, String name) {
        return of(captain).stream().flatMap(crew -> crew.members().stream())
            .filter(m -> Names.of(captain.server, m).equalsIgnoreCase(name))
            .findFirst().orElse(new UUID(0, 0));
    }

    /** Nomme un quartier-maître, ou le remet matelot. */
    public static Outcome appoint(ServerPlayer captain, UUID member) {
        MinecraftServer server = captain.server;
        Outcome outcome = change(server, roster -> roster.appoint(captain.getUUID(), member), "");
        if (!outcome.done()) {
            return outcome;
        }
        boolean raised = CrewLedger.of(server).roster().roleOf(member) == Role.QUARTIER_MAITRE;
        ServerPlayer told = server.getPlayerList().getPlayer(member);
        if (told != null) {
            told.sendSystemMessage(Component.literal(raised
                ? "Votre capitaine vous nomme quartier-maître : vous posez les coffres d'équipage."
                : "Votre capitaine vous remet matelot."));
        }
        return Ports.yes(Names.of(server, member) + (raised ? " est quartier-maître." : " redevient matelot."));
    }

    public static Outcome appoint(ServerPlayer captain, String name) {
        return appoint(captain, member(captain, name));
    }

    public static Outcome leave(ServerPlayer player) {
        return change(player.server, roster -> roster.leave(player.getUUID()),
            "Vous avez quitté l'équipage.");
    }

    private static Outcome change(MinecraftServer server,
                                  Function<CrewRoster, Optional<String>> gesture, String done) {
        CrewLedger ledger = CrewLedger.of(server);
        Optional<String> refusal = gesture.apply(ledger.roster());
        if (refusal.isPresent()) {
            return Ports.no(refusal.get());
        }
        ledger.setDirty();
        CrewBanner.refresh(server);
        // Un écran d'équipage déjà ouvert suit ce que font les autres.
        server.getPlayerList().getPlayers().forEach(player -> show(player, "", false));
        return Ports.yes(done);
    }

    private static Optional<Crew> of(ServerPlayer player) {
        return CrewLedger.of(player.server).roster().of(player.getUUID());
    }

    private static List<ServerPlayer> online(MinecraftServer server, Crew crew) {
        return crew.members().stream().map(server.getPlayerList()::getPlayer)
            .filter(Objects::nonNull).toList();
    }

    // ------------------------------------------------------------------ montrer

    public static void show(ServerPlayer player, String message, boolean open) {
        MinecraftServer server = player.server;
        CrewRoster roster = CrewLedger.of(server).roster();
        Crew crew = of(player).orElse(null);
        int purse = Goods.purse(player);
        if (crew == null) {
            WaterlineNetwork.show(player, new CrewView("", Isles.colour(0), false, List.of(),
                CrewRoster.MAX_MEMBERS, List.of(), List.of(),
                roster.invitationsOf(player.getUUID()).stream().map(Crew::name).toList(), Hands.roll(player), purse,
                message, open));
            return;
        }
        boolean captain = crew.captain().equals(player.getUUID());
        List<CrewView.Sailor> sailors = crew.members().stream()
            .map(m -> new CrewView.Sailor(m, Names.of(server, m),
                server.getPlayerList().getPlayer(m) != null, crew.roleOf(m))).toList();
        List<CrewView.Guest> guests = !captain ? List.of()
            : server.getPlayerList().getPlayers().stream()
                .filter(p -> roster.of(p.getUUID()).isEmpty()).limit(GUESTS)
                .map(p -> new CrewView.Guest(p.getUUID(), p.getScoreboardName(),
                    roster.invitationsOf(p.getUUID()).contains(crew))).toList();
        WaterlineNetwork.show(player, new CrewView(crew.name(), Isles.colour(crew.id()), captain,
            sailors, CrewRoster.MAX_MEMBERS, Isles.holdings(server, crew.id()), guests, List.of(),
            Hands.roll(player), purse, message, open));
    }
}
