package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.mc.trade.Counter;
import fr.gabinsimond.waterline.mc.trade.Exchange;
import fr.gabinsimond.waterline.mc.trade.Supply;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** {@code /comptoir} : les gestes du comptoir, pour qui préfère taper. Il faut être au tableau, sauf pour les cours. */
public final class CounterCommands {

    private CounterCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var buy = Commands.literal("acheter");
        var sell = Commands.literal("vendre");
        for (Commodity commodity : Commodity.values()) {
            buy.then(Commands.literal(commodity.id())
                .executes(ctx -> ContractCommands.run(ctx.getSource(),
                    player -> Counter.buy(player, commodity, 1)))
                .then(Commands.argument("caisses", IntegerArgumentType.integer(1, Counter.BULK))
                    .executes(ctx -> ContractCommands.run(ctx.getSource(), player -> Counter.buy(
                        player, commodity, IntegerArgumentType.getInteger(ctx, "caisses"))))));
            sell.then(Commands.literal(commodity.id())
                .executes(ctx -> ContractCommands.run(ctx.getSource(),
                    player -> Counter.sell(player, commodity))));
        }
        var supply = Commands.literal("prendre");
        for (Supply one : Supply.values()) {
            supply.then(Commands.literal(one.id())
                .executes(ctx -> ContractCommands.run(ctx.getSource(),
                    player -> Counter.supply(player, one))));
        }
        dispatcher.register(Commands.literal("comptoir").then(buy).then(sell).then(supply)
            .then(Commands.literal("cours").executes(ctx -> {
                Exchange.of(ctx.getSource().getServer()).bulletin()
                    .forEach(line -> ctx.getSource().sendSuccess(() -> line, false));
                return 1;
            })));
    }
}
