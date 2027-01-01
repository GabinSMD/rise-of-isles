package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import fr.gabinsimond.waterline.mc.chart.Charts;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.lookout.Lighthouses;
import fr.gabinsimond.waterline.mc.lookout.Lookouts;
import fr.gabinsimond.waterline.mc.market.Markets;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/** {@code /couronne}, {@code /carte} et {@code /ile}, ouvertes à tous, et {@code /naval restaurer} pour les opérateurs. */
public final class IsleCommands {

    private IsleCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("couronne")
            .executes(ctx -> {
                Isles.show(ctx.getSource().getPlayerOrException(), "", true);
                return 1;
            })
            .then(Commands.literal("palmares")
                .executes(ctx -> {
                    Isles.show(ctx.getSource().getPlayerOrException(), "", true, true);
                    return 1;
                }))
            .then(Commands.literal("loi")
                .then(Commands.argument("texte", StringArgumentType.greedyString())
                    .executes(ctx -> ContractCommands.run(ctx.getSource(),
                        player -> Isles.proclaim(player,
                            StringArgumentType.getString(ctx, "texte")))))));
        dispatcher.register(Commands.literal("carte")
            .executes(ctx -> {
                Charts.show(ctx.getSource().getPlayerOrException(), true);
                return 1;
            }));
        dispatcher.register(Commands.literal("ile")
            .then(Commands.literal("hisser")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Isles::hoist)))
            .then(Commands.literal("toucher")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Isles::collect)))
            .then(Commands.literal("ravitailler")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Isles::supply)))
            .then(Commands.literal("marche")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Markets::order))
                .then(Commands.literal("demonter")
                    .executes(ctx -> ContractCommands.run(ctx.getSource(), Markets::strike))))
            .then(Commands.literal("phare")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Lighthouses::order))
                .then(Commands.literal("demonter")
                    .executes(ctx -> ContractCommands.run(ctx.getSource(), Lighthouses::strike))))
            .then(Commands.literal("phares")
                .executes(ctx -> {
                    Lookouts.bulletin(ctx.getSource().getPlayerOrException())
                        .forEach(line -> ctx.getSource().sendSuccess(() -> line, false));
                    return 1;
                }))
            .then(Commands.literal("marches")
                .executes(ctx -> {
                    Markets.bulletin(ctx.getSource().getPlayerOrException())
                        .forEach(line -> ctx.getSource().sendSuccess(() -> line, false));
                    return 1;
                })));
        dispatcher.register(Commands.literal("naval")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("restaurer")
                .executes(ctx -> onIsle(ctx, Isles::history))
                .then(Commands.literal("assaut")
                    .executes(ctx -> onIsle(ctx, Isles::annul))
                    .then(isle(Isles::annul)))
                .then(Commands.literal("minutes")
                    .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 90 * 24 * 60))
                        .executes(ctx -> onIsle(ctx, (server, id) -> Isles.rewind(server, id,
                            IntegerArgumentType.getInteger(ctx, "minutes"))))
                        .then(Commands.argument("ile", StringArgumentType.word())
                            .suggests(IsleCommands::isles)
                            .executes(ctx -> report(ctx.getSource(), Isles.rewind(
                                ctx.getSource().getServer(), StringArgumentType.getString(ctx, "ile"),
                                IntegerArgumentType.getInteger(ctx, "minutes")))))))
                .then(Commands.literal("defaire")
                    .executes(ctx -> onIsle(ctx, Isles::undo))
                    .then(isle(Isles::undo)))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> isle(
            BiFunction<MinecraftServer, String, Outcome> act) {
        return Commands.argument("ile", StringArgumentType.word()).suggests(IsleCommands::isles)
            .executes(ctx -> report(ctx.getSource(), act.apply(ctx.getSource().getServer(),
                StringArgumentType.getString(ctx, "ile"))));
    }

    private static CompletableFuture<Suggestions> isles(CommandContext<CommandSourceStack> ctx,
                                                        SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(Isles.ids(ctx.getSource().getServer()), builder);
    }

    /** Sans nom d'île, celle où se trouve l'opérateur. */
    private static int onIsle(CommandContext<CommandSourceStack> ctx,
                              BiFunction<MinecraftServer, String, Outcome> act) {
        CommandSourceStack source = ctx.getSource();
        return report(source, Isles.at(source.getLevel(), BlockPos.containing(source.getPosition()))
            .map(id -> act.apply(source.getServer(), id))
            .orElseGet(() -> Ports.no("Aucune île ici : allez-y, ou donnez son identifiant.")));
    }

    static int report(CommandSourceStack source, Outcome outcome) {
        if (!outcome.done()) {
            source.sendFailure(Component.literal(outcome.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(outcome.message()), true);
        return 1;
    }
}
