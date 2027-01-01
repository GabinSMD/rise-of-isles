package fr.gabinsimond.waterline.mc.pet;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.core.pet.Species;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.pet.PetLedger.Kept;
import java.util.Arrays;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** {@code /familier}, pour qui a perdu son sifflet, et {@code /naval familier} pour l'équipe. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class PetCommands {

    private PetCommands() {}

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("familier")
            .executes(ctx -> {
                Pets.whistle(ctx.getSource().getPlayerOrException());
                return 1;
            })
            .then(Commands.literal("renvoyer").executes(ctx -> {
                Pets.send(ctx.getSource().getPlayerOrException(), null);
                return 1;
            }))
            .then(Commands.literal("nommer").then(Commands.argument("nom", StringArgumentType.greedyString())
                .executes(ctx -> name(ctx, ctx.getSource().getPlayerOrException())))));
        event.getDispatcher().register(Commands.literal("naval").then(Commands.literal("familier")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("donner").then(Commands.argument("joueur", EntityArgument.player())
                .then(Commands.argument("espece", StringArgumentType.word())
                    .suggests((ctx, all) -> SharedSuggestionProvider.suggest(
                        Arrays.stream(Species.values()).map(Species::id), all))
                    .executes(PetCommands::give))))));
    }

    private static int name(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        Pet pet = Pets.out(player);
        String name = StringArgumentType.getString(ctx, "nom").strip();
        if (pet == null || name.isEmpty() || name.length() > 16 || name.contains(",") || name.contains("§")) {
            ctx.getSource().sendFailure(Component.literal(pet == null ? "Aucun familier dehors."
                : "Un nom a de 1 à 16 lettres, sans virgule."));
            return 0;
        }
        PetLedger ledger = PetLedger.of(player.server);
        ledger.keeper(player.getUUID()).pets.get(pet.species()).name = name;
        ledger.setDirty();
        pet.rename(name);
        ctx.getSource().sendSuccess(() -> Component.literal("Il répond désormais au nom de " + name + "."), false);
        return 1;
    }

    private static int give(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "joueur");
        Species species = Species.byId(StringArgumentType.getString(ctx, "espece")).orElse(null);
        if (species == null || !Pets.adopt(player, species, new Kept(species.name(player.getRandom().nextInt(100)),
                player.getRandom().nextInt(Species.COATS)))) {
            ctx.getSource().sendFailure(Component.literal("familier refusé : espèce inconnue, ou il en a déjà un"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("familier donné : " + species.title()), true);
        return 1;
    }
}
