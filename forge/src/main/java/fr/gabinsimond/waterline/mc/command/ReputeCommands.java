package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import fr.gabinsimond.waterline.core.repute.Repute;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;

/** {@code /reputation}, ouverte à tous, et {@code /naval reputation} pour les opérateurs. */
public final class ReputeCommands {

    private ReputeCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("reputation")
            .executes(ctx -> {
                Reputation.show(ctx.getSource().getPlayerOrException(), "", true);
                return 1;
            })
            .then(Commands.literal("grace").executes(ctx -> ContractCommands.run(ctx.getSource(), player -> {
                Outcome outcome = Reputation.pardon(player);
                Reputation.show(player, outcome.message(), false);
                return outcome;
            }))));
        dispatcher.register(Commands.literal("naval").requires(source -> source.hasPermission(2))
            .then(Commands.literal("reputation")
                .then(Commands.argument("joueur", EntityArgument.player())
                    .then(Commands.argument("points", IntegerArgumentType.integer(-Repute.MOST, Repute.MOST))
                        .executes(ctx -> IsleCommands.report(ctx.getSource(), Reputation.set(
                            EntityArgument.getPlayer(ctx, "joueur"),
                            IntegerArgumentType.getInteger(ctx, "points"))))))));
    }
}
