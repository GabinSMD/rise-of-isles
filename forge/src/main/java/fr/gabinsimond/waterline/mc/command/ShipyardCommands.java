package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import fr.gabinsimond.waterline.core.shipyard.Blueprint;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.shipyard.Shipyard;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** {@code /chantier}, ouverte à tous : l'écran des plans de navires, partout dans un port. */
public final class ShipyardCommands {

    private ShipyardCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var buy = Commands.literal("acheter");
        var build = Commands.literal("construire");
        for (Blueprint plan : Blueprint.values()) {
            buy.then(Commands.literal(plan.id())
                .executes(ctx -> ContractCommands.run(ctx.getSource(), player -> Shipyard.buy(player, plan))));
            build.then(Commands.literal(plan.id())
                .executes(ctx -> ContractCommands.run(ctx.getSource(), player -> Shipyard.build(player, plan))));
        }
        dispatcher.register(Commands.literal("chantier").executes(ctx -> {
            Ports.Outcome opened = Shipyard.open(ctx.getSource().getPlayerOrException());
            return opened.done() ? 1 : ContractCommands.run(ctx.getSource(), player -> opened);
        }).then(buy).then(build));
    }
}
