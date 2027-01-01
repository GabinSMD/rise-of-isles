package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;

/** {@code /rang}, ouverte à tous, et {@code /naval experience} pour les opérateurs. */
public final class RankCommands {

    private RankCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rang")
            .executes(ctx -> {
                Seasons.show(ctx.getSource().getPlayerOrException(), "", true);
                return 1;
            })
            .then(piece("prendre", kind -> kind == Reward.Kind.FLAG || kind == Reward.Kind.ITEM, Seasons::take))
            .then(piece("porter", kind -> kind.worn() || kind == Reward.Kind.LIVERY, Seasons::wear))
            .then(piece("ranger", kind -> kind.worn() || kind == Reward.Kind.LIVERY,
                (player, season, reward) -> Seasons.stow(player, reward.kind()))));
        dispatcher.register(Commands.literal("naval").requires(source -> source.hasPermission(2))
            .then(Commands.literal("experience")
                .then(Commands.argument("joueur", EntityArgument.player())
                    .then(Commands.argument("points", IntegerArgumentType.integer(1, 10_000))
                        .executes(ctx -> IsleCommands.report(ctx.getSource(), Seasons.grant(
                            EntityArgument.getPlayer(ctx, "joueur"),
                            IntegerArgumentType.getInteger(ctx, "points"))))))));
    }

    @FunctionalInterface
    private interface Gesture {
        Outcome make(ServerPlayer player, int season, Reward reward);
    }

    /** Sans numéro, la pièce de la dernière saison où on l'a gagnée. */
    private static LiteralArgumentBuilder<CommandSourceStack> piece(String verb, Predicate<Reward.Kind> kind, Gesture gesture) {
        return Commands.literal(verb).then(Commands.argument("piece", StringArgumentType.word())
            .suggests((ctx, builder) -> {
                ServerPlayer player = ctx.getSource().getPlayer();
                return SharedSuggestionProvider.suggest(player == null ? List.of() : Seasons.owned(player, kind),
                    builder);
            })
            .executes(ctx -> run(ctx, gesture, 0))
            .then(Commands.argument("saison", IntegerArgumentType.integer(1))
                .executes(ctx -> run(ctx, gesture, IntegerArgumentType.getInteger(ctx, "saison")))));
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Gesture gesture, int season)
            throws CommandSyntaxException {
        return ContractCommands.run(ctx.getSource(), player ->
            Reward.byId(StringArgumentType.getString(ctx, "piece"))
                .map(reward -> gesture.make(player, season > 0 ? season : Seasons.latest(player, reward), reward))
                .orElseGet(() -> Ports.no("Aucune pièce de ce nom.")));
    }
}
