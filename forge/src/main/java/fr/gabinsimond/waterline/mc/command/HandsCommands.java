package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.mc.hands.Hands;
import fr.gabinsimond.waterline.mc.hands.HandsOrders;
import fr.gabinsimond.waterline.mc.hands.HandsTalk;
import fr.gabinsimond.waterline.mc.port.Ports;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/** {@code /ordres}, ouverte à tous : seule, elle ouvre la fenêtre des ordres ; ils se tapent aussi. */
public final class HandsCommands {

    private HandsCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> orders = Commands.literal("ordres").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            HandsTalk.open(player).ifPresent(why -> player.displayClientMessage(Component.literal(why), true));
            return 1;
        });
        for (HandsOrders order : HandsOrders.values()) {
            orders.then(Commands.literal(order.word())
                .executes(ctx -> ContractCommands.run(ctx.getSource(), player -> order.give(player, "")))
                .then(Commands.argument("quoi", StringArgumentType.word())
                    .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(order.choices(), builder))
                    .executes(ctx -> ContractCommands.run(ctx.getSource(),
                        player -> order.give(player, StringArgumentType.getString(ctx, "quoi"))))));
        }
        dispatcher.register(orders);
    }

    /** {@code /naval marin <métier>} : un marin sans payer, pour un essai. */
    static LiteralArgumentBuilder<CommandSourceStack> trial() {
        LiteralArgumentBuilder<CommandSourceStack> hire = Commands.literal("marin");
        for (Duty duty : Duty.values()) {
            hire.then(Commands.literal(duty.id()).executes(ctx -> ContractCommands.run(ctx.getSource(),
                player -> Hands.enlist(player, Hands.candidate(player, duty), true))));
        }
        return hire;
    }

    /** {@code /naval marins} : ce que fait chacun. */
    static LiteralArgumentBuilder<CommandSourceStack> roll() {
        return Commands.literal("marins").executes(ctx -> ContractCommands.run(ctx.getSource(), player -> {
            StringBuilder text = new StringBuilder();
            Hands.roll(player).forEach(one -> text.append(one.name()).append(", ").append(one.trade()).append(" : ")
                .append(one.doing()).append('\n'));
            return text.isEmpty() ? Ports.no("Aucun marin.") : Ports.yes(text.toString().strip());
        }));
    }
}
