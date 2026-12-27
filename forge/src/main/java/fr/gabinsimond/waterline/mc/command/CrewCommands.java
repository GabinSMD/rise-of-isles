package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.crew.CrewRoster;
import fr.gabinsimond.waterline.mc.crew.CrewBanner;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.crew.Names;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** {@code /equipage}, ouverte à tous : fonder, inviter, rejoindre, quitter. */
public final class CrewCommands {

    private CrewCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("equipage")
            .executes(CrewCommands::show)
            .then(Commands.literal("fonder")
                .then(Commands.argument("nom", StringArgumentType.greedyString())
                    .executes(ctx -> {
                        String name = StringArgumentType.getString(ctx, "nom").strip();
                        int done = change(ctx, (roster, me) -> roster.create(me, name),
                            "Équipage fondé : " + name + ". Invitez avec /equipage inviter.");
                        if (done > 0) {
                            CrewReport.founded(ctx.getSource().getPlayerOrException());
                        }
                        return done;
                    })))
            .then(Commands.literal("inviter")
                .then(Commands.argument("joueur", EntityArgument.player())
                    .executes(CrewCommands::invite)))
            .then(Commands.literal("rejoindre")
                .then(Commands.argument("nom", StringArgumentType.greedyString())
                    .executes(ctx -> {
                        String name = StringArgumentType.getString(ctx, "nom");
                        int done = change(ctx, (roster, me) -> roster.join(me, name),
                            "Bienvenue à bord.");
                        if (done > 0) {
                            tellCrew(ctx.getSource().getPlayerOrException(), " monte à bord.");
                        }
                        return done;
                    })))
            .then(Commands.literal("quitter")
                .executes(ctx -> change(ctx, CrewRoster::leave, "Vous avez quitté l'équipage.")))
            .then(Commands.literal("debarquer")
                .then(Commands.argument("nom", StringArgumentType.word())
                    .executes(CrewCommands::expel))));
    }

    @FunctionalInterface
    private interface Gesture {
        Optional<String> make(CrewRoster roster, UUID me);
    }

    private static int change(CommandContext<CommandSourceStack> ctx, Gesture gesture, String done)
            throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        CrewLedger ledger = CrewLedger.of(player.server);
        Optional<String> refusal = gesture.make(ledger.roster(), player.getUUID());
        if (refusal.isPresent()) {
            ctx.getSource().sendFailure(Component.literal(refusal.get()));
            return 0;
        }
        ledger.setDirty();
        CrewBanner.refresh(player.server);
        ctx.getSource().sendSuccess(() -> Component.literal(done), false);
        return 1;
    }

    private static int invite(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer guest = EntityArgument.getPlayer(ctx, "joueur");
        int done = change(ctx, (roster, me) -> roster.invite(me, guest.getUUID()),
            "Invitation envoyée à " + guest.getScoreboardName() + ".");
        if (done > 0) {
            ServerPlayer captain = ctx.getSource().getPlayerOrException();
            String name = crewOf(captain).map(Crew::name).orElse("");
            guest.sendSystemMessage(Component.literal(captain.getScoreboardName()
                + " vous invite dans l'équipage « " + name + " ». ")
                .append(Component.literal("[Rejoindre]").withStyle(style -> style
                    .withColor(0xF2C876).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/equipage rejoindre " + name)))));
        }
        return done;
    }

    private static int expel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer captain = ctx.getSource().getPlayerOrException();
        String wanted = StringArgumentType.getString(ctx, "nom");
        // Par pseudo et non par joueur connecté : un absent doit pouvoir être débarqué.
        UUID member = crewOf(captain).stream().flatMap(c -> c.members().stream())
            .filter(m -> Names.of(captain.server, m).equalsIgnoreCase(wanted))
            .findFirst().orElse(new UUID(0, 0));
        int done = change(ctx, (roster, me) -> roster.expel(me, member), wanted + " est débarqué.");
        ServerPlayer gone = done > 0 ? captain.server.getPlayerList().getPlayer(member) : null;
        if (gone != null) {
            gone.sendSystemMessage(Component.literal("Votre capitaine vous a débarqué."));
        }
        return done;
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Crew crew = crewOf(player).orElse(null);
        if (crew == null) {
            ctx.getSource().sendFailure(Component.literal(
                "Aucun équipage. Fondez le vôtre : /equipage fonder <nom>"));
            return 0;
        }
        String others = crew.members().stream().skip(1)
            .map(m -> Names.of(player.server, m)).collect(Collectors.joining(", "));
        ctx.getSource().sendSuccess(() -> Component.literal("« " + crew.name() + " », capitaine "
            + Names.of(player.server, crew.captain())
            + (others.isEmpty() ? ", seul à bord." : ". À bord : " + others + ".")), false);
        return crew.members().size();
    }

    private static Optional<Crew> crewOf(ServerPlayer player) {
        return CrewLedger.of(player.server).roster().of(player.getUUID());
    }

    private static void tellCrew(ServerPlayer about, String news) {
        crewOf(about).ifPresent(crew -> crew.members().stream()
            .filter(m -> !m.equals(about.getUUID()))
            .map(about.server.getPlayerList()::getPlayer)
            .filter(java.util.Objects::nonNull)
            .forEach(p -> p.sendSystemMessage(
                Component.literal(about.getScoreboardName() + news))));
    }
}
