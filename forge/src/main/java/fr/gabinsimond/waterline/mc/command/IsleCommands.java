package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.gabinsimond.waterline.mc.isle.Isles;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** {@code /couronne} et {@code /ile}, ouvertes à tous. */
public final class IsleCommands {

    private IsleCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("couronne")
            .executes(ctx -> {
                Isles.show(ctx.getSource().getPlayerOrException(), "", true);
                return 1;
            })
            .then(Commands.literal("loi")
                .then(Commands.argument("texte", StringArgumentType.greedyString())
                    .executes(ctx -> ContractCommands.run(ctx.getSource(),
                        player -> Isles.proclaim(player,
                            StringArgumentType.getString(ctx, "texte")))))));
        dispatcher.register(Commands.literal("ile")
            .then(Commands.literal("hisser")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Isles::hoist)))
            .then(Commands.literal("toucher")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Isles::collect)))
            .then(Commands.literal("ravitailler")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Isles::supply))));
    }
}
