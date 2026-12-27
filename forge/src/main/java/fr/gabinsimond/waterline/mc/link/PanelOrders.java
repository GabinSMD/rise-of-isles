package fr.gabinsimond.waterline.mc.link;

import com.google.gson.JsonObject;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Les ordres venus du panel. La liste est fermée ici aussi : même une capitainerie piratée ne peut
 * pas faire exécuter une commande de son choix.
 */
final class PanelOrders {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    record Result(boolean success, String message) {}

    private PanelOrders() {}

    static Result run(MinecraftServer server, JsonObject order) {
        String kind = text(order, "genre");
        if (kind.equals("annonce")) {
            server.getPlayerList().broadcastSystemMessage(Component.literal("⚑ " + text(order, "texte"))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
            return new Result(true, "Dite à " + server.getPlayerCount() + " joueur(s).");
        }
        if (kind.equals("sauvegarder")) {
            boolean saved = server.saveEverything(true, false, true);
            return new Result(saved, saved ? "Monde sauvegardé." : "La sauvegarde a échoué.");
        }

        String name = text(order, "joueur");
        if (!NAME.matcher(name).matches()) {
            return new Result(false, "Pseudo refusé.");
        }
        // Un @ dans la raison serait lu comme un sélecteur par la commande.
        String reason = text(order, "raison").replace("@", "").strip();
        return switch (kind) {
            case "expulser" -> kick(server, name, reason);
            case "bannir" -> command(server, "ban " + name + (reason.isEmpty() ? "" : " " + reason), name + " est banni.");
            case "gracier" -> command(server, "pardon " + name, name + " peut revenir.");
            case "inviter" -> command(server, "whitelist add " + name, name + " est invité.");
            case "retirer" -> command(server, "whitelist remove " + name, name + " n'est plus invité.");
            default -> new Result(false, "Ordre inconnu de cette version du mod.");
        };
    }

    private static Result kick(MinecraftServer server, String name, String reason) {
        ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        if (player == null) {
            return new Result(false, name + " n'est plus connecté.");
        }
        player.connection.disconnect(Component.literal(
            reason.isEmpty() ? "Tu as été débarqué." : "Tu as été débarqué : " + reason));
        return new Result(true, name + " est débarqué.");
    }

    /** Passe par la commande de Minecraft, et rend sa réponse quand elle refuse. */
    private static Result command(MinecraftServer server, String command, String success) {
        StringBuilder said = new StringBuilder();
        CommandSource ear = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                said.append(said.isEmpty() ? "" : " ").append(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        int done = server.getCommands().performPrefixedCommand(new CommandSourceStack(ear, Vec3.ZERO,
            Vec2.ZERO, server.overworld(), 4, "Panel", Component.literal("Panel"), server, null), command);
        return new Result(done > 0, done > 0 ? success : said.toString());
    }

    private static String text(JsonObject order, String field) {
        return order.has(field) && order.get(field).isJsonPrimitive() ? order.get(field).getAsString() : "";
    }
}
