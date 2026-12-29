package fr.gabinsimond.waterline.mc.quest;

import com.mojang.brigadier.arguments.StringArgumentType;
import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** {@code /quetes} : le carnet du joueur. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class QuestCommands {

    private QuestCommands() {}

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("quetes")
            .executes(ctx -> Quests.read(ctx.getSource().getPlayerOrException()))
            .then(Commands.literal("ranger").executes(ctx -> Quests.follow(ctx.getSource().getPlayerOrException(), "")))
            .then(Commands.literal("suivre").then(Commands.argument("quete", StringArgumentType.word())
                .suggests((ctx, all) -> SharedSuggestionProvider.suggest(
                    Quests.log(ctx.getSource().getPlayerOrException()).open().keySet(), all))
                .executes(ctx -> Quests.follow(ctx.getSource().getPlayerOrException(),
                    StringArgumentType.getString(ctx, "quete")))))
            .then(Commands.literal("laisser").then(Commands.argument("quete", StringArgumentType.word())
                .suggests((ctx, all) -> SharedSuggestionProvider.suggest(
                    Quests.log(ctx.getSource().getPlayerOrException()).open().keySet(), all))
                .executes(ctx -> Quests.drop(ctx.getSource().getPlayerOrException(),
                    StringArgumentType.getString(ctx, "quete")))))
            .then(Commands.literal("voir").requires(source -> source.hasPermission(2))
                .then(Commands.argument("joueur", EntityArgument.player()).executes(ctx -> {
                    String state = Quests.summary(EntityArgument.getPlayer(ctx, "joueur"));
                    ctx.getSource().sendSuccess(() -> Component.literal(state), false);
                    return 1;
                })))
            .then(Commands.literal("oublier").requires(source -> source.hasPermission(2))
                .then(Commands.argument("joueur", EntityArgument.player()).executes(ctx -> {
                    var player = EntityArgument.getPlayer(ctx, "joueur");
                    Quests.forget(player);
                    ctx.getSource().sendSuccess(() -> Component.literal(player.getScoreboardName()
                        + " reprend toutes les quêtes du début."), true);
                    return 1;
                }))));
    }
}
