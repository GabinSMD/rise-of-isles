package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import fr.gabinsimond.waterline.mc.trinket.Trinkets;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** {@code /parure}, ouverte à tous. */
public final class TrinketCommands {

    private TrinketCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("parure").executes(ctx -> {
            Trinkets.open(ctx.getSource().getPlayerOrException());
            return 1;
        }));
    }
}
