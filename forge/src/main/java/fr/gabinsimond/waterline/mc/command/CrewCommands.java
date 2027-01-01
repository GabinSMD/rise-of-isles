package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.gabinsimond.waterline.mc.crew.Crews;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;

/** {@code /equipage}, ouverte à tous : seule, elle ouvre l'écran ; ses gestes se tapent aussi. */
public final class CrewCommands {

    private CrewCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("equipage")
            .executes(ctx -> {
                Crews.show(ctx.getSource().getPlayerOrException(), "", true);
                return 1;
            })
            .then(Commands.literal("fonder")
                .then(Commands.argument("nom", StringArgumentType.greedyString())
                    .executes(ctx -> ContractCommands.run(ctx.getSource(), player ->
                        Crews.found(player, StringArgumentType.getString(ctx, "nom"))))))
            .then(Commands.literal("inviter")
                .then(Commands.argument("joueur", EntityArgument.player())
                    .executes(ctx -> {
                        ServerPlayer guest = EntityArgument.getPlayer(ctx, "joueur");
                        return ContractCommands.run(ctx.getSource(),
                            player -> Crews.invite(player, guest.getUUID()));
                    })))
            .then(Commands.literal("rejoindre")
                .then(Commands.argument("nom", StringArgumentType.greedyString())
                    .executes(ctx -> ContractCommands.run(ctx.getSource(), player ->
                        Crews.join(player, StringArgumentType.getString(ctx, "nom"))))))
            .then(Commands.literal("quitter")
                .executes(ctx -> ContractCommands.run(ctx.getSource(), Crews::leave)))
            .then(Commands.literal("nommer")
                .then(Commands.argument("nom", StringArgumentType.word())
                    .executes(ctx -> ContractCommands.run(ctx.getSource(), player ->
                        Crews.appoint(player, StringArgumentType.getString(ctx, "nom"))))))
            .then(Commands.literal("debarquer")
                .then(Commands.argument("nom", StringArgumentType.word())
                    .executes(ctx -> ContractCommands.run(ctx.getSource(), player ->
                        Crews.expel(player, StringArgumentType.getString(ctx, "nom")))))));
    }
}
