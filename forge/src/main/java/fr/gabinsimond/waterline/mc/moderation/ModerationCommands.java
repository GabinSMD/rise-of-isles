package fr.gabinsimond.waterline.mc.moderation;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.staff.StaffLog;
import fr.gabinsimond.waterline.mc.staff.Watch;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** {@code /signaler} pour tous ; {@code /muet}, {@code /parole}, {@code /avertir} et {@code /dossier} pour l'équipe. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class ModerationCommands {

    private static final long BETWEEN_REPORTS = TimeUnit.SECONDS.toNanos(30);
    private static final Map<UUID, Long> LAST_REPORT = new HashMap<>();
    private static final DateTimeFormatter DAY =
        DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.of("Europe/Paris"));

    private ModerationCommands() {}

    static void forget() {
        LAST_REPORT.clear();
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("signaler")
            .then(player().then(reason().executes(ModerationCommands::report))));
        // LuckPerms remplace cette condition par le droit command.muet, command.parole…
        dispatcher.register(Commands.literal("muet").requires(source -> source.hasPermission(3))
            .then(player().then(Commands.argument("duree", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                    List.of("10m", "1h", "1j", "7j", "toujours"), builder))
                .executes(ctx -> mute(ctx, ""))
                .then(reason().executes(ctx -> mute(ctx, text(ctx, "raison")))))));
        dispatcher.register(Commands.literal("parole").requires(source -> source.hasPermission(3))
            .then(player().executes(ctx -> noted(ctx, "parole", "", "",
                Moderation.unmute(ctx.getSource().getServer(), text(ctx, "joueur"), by(ctx))))));
        dispatcher.register(Commands.literal("avertir").requires(source -> source.hasPermission(3))
            .then(player().then(reason().executes(ctx -> noted(ctx, "avertir", "", text(ctx, "raison"),
                Moderation.warn(ctx.getSource().getServer(), text(ctx, "joueur"), text(ctx, "raison"), by(ctx)))))));
        dispatcher.register(Commands.literal("dossier").requires(source -> source.hasPermission(3))
            .then(player().executes(ModerationCommands::file)));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> player() {
        return Commands.argument("joueur", StringArgumentType.word()).suggests((ctx, builder) ->
            SharedSuggestionProvider.suggest(ctx.getSource().getServer().getPlayerList().getPlayers().stream()
                .filter(one -> !Watch.hidden(one)).map(one -> one.getGameProfile().getName()), builder));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> reason() {
        return Commands.argument("raison", StringArgumentType.greedyString());
    }

    private static String text(CommandContext<CommandSourceStack> ctx, String argument) {
        return StringArgumentType.getString(ctx, argument);
    }

    private static String by(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getTextName();
    }

    private static int answer(CommandContext<CommandSourceStack> ctx, Moderation.Outcome outcome) {
        if (!outcome.success()) {
            ctx.getSource().sendFailure(Component.literal(outcome.message()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(outcome.message()), false);
        return 1;
    }

    /** Une commande tapée laisse au registre la même ligne qu'un bouton. */
    private static int noted(CommandContext<CommandSourceStack> ctx, String kind, String extra, String reason,
                             Moderation.Outcome outcome) {
        if (outcome.success()) {
            StaffLog.note(ctx.getSource().getServer(), kind, by(ctx), text(ctx, "joueur"), extra,
                Moderation.clean(reason));
        }
        return answer(ctx, outcome);
    }

    private static int mute(CommandContext<CommandSourceStack> ctx, String reason) {
        return noted(ctx, "muet", text(ctx, "duree"), reason, Moderation.mute(ctx.getSource().getServer(),
            text(ctx, "joueur"), text(ctx, "duree"), reason, by(ctx)));
    }

    private static int report(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer from = ctx.getSource().getPlayerOrException();
        long now = System.nanoTime();
        Long last = LAST_REPORT.get(from.getUUID());
        if (last != null && now - last < BETWEEN_REPORTS) {
            return answer(ctx, new Moderation.Outcome(false, "Attendez un peu avant un autre signalement."));
        }
        Moderation.Outcome outcome = Moderation.report(from, text(ctx, "joueur"), text(ctx, "raison"));
        if (outcome.success()) {
            LAST_REPORT.put(from.getUUID(), now);
        }
        return answer(ctx, outcome);
    }

    private static int file(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        GameProfile target = Moderation.find(source.getServer(), text(ctx, "joueur"));
        List<Entry> found = target == null ? List.of() : Moderation.file(source.getServer(), target.getId());
        if (found.isEmpty()) {
            return answer(ctx, new Moderation.Outcome(false, "Rien au dossier de " + text(ctx, "joueur") + "."));
        }
        for (Entry entry : found) {
            source.sendSuccess(() -> Component.literal(
                DAY.format(Instant.ofEpochMilli(entry.when())) + "  " + Moderation.say(entry)), false);
        }
        return found.size();
    }
}
