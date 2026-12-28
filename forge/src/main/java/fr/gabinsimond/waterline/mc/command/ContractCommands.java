package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.mc.port.Ports;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /contrat}, ouverte à tous les joueurs : l'écran du contrat, en pleine mer aussi. {@code cap} dit
 * la même chose en une ligne, et {@code abandonner} y renonce sans revenir au port. Accepter et livrer demandent toujours d'être au tableau.
 */
public final class ContractCommands {

    private ContractCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var accept = Commands.literal("accepter");
        for (ContractKind kind : ContractKind.values()) {
            accept.then(Commands.literal(kind.id())
                .executes(ctx -> run(ctx.getSource(), player -> Ports.accept(player, kind))));
        }
        dispatcher.register(Commands.literal("contrat")
            .executes(ctx -> {
                Ports.showContract(ctx.getSource().getPlayerOrException(), "", true);
                return 1;
            })
            .then(Commands.literal("cap")
                .executes(ctx -> run(ctx.getSource(), Ports::status)))
            .then(accept)
            .then(Commands.literal("livrer")
                .executes(ctx -> run(ctx.getSource(), Ports::deliver)))
            .then(Commands.literal("abandonner")
                .executes(ctx -> run(ctx.getSource(), Ports::abandon))));
    }

    static int run(CommandSourceStack source,
                           Function<ServerPlayer, Ports.Outcome> action)
            throws CommandSyntaxException {
        Ports.Outcome outcome = action.apply(source.getPlayerOrException());
        if (outcome.done()) {
            source.sendSuccess(() -> Component.literal(outcome.message()), false);
            return 1;
        }
        source.sendFailure(Component.literal(outcome.message()));
        return 0;
    }
}
