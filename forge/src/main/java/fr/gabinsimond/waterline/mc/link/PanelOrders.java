package fr.gabinsimond.waterline.mc.link;

import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.mc.moderation.Moderation;
import fr.gabinsimond.waterline.mc.staff.Staff;
import fr.gabinsimond.waterline.mc.staff.StaffLog;
import java.util.regex.Pattern;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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
        Result result = obey(server, order);
        if (result.success()) {
            String extra = text(order, text(order, "genre").equals("muet") ? "duree" : "texte");
            StaffLog.received(server, text(order, "genre"), by(order), text(order, "joueur"), extra,
                Moderation.clean(text(order, "raison")));
        }
        return result;
    }

    private static Result obey(MinecraftServer server, JsonObject order) {
        String kind = text(order, "genre");
        if (kind.equals("annonce")) {
            return new Result(true, Staff.announce(server, text(order, "texte")));
        }
        if (kind.equals("regler")) {
            // Déjà réglé en jeu entre-temps : le site et le jeu sont d'accord, c'est tout ce qui compte.
            Moderation.settle(server, text(order, "signalement"));
            return new Result(true, "Réglé en jeu aussi.");
        }
        if (kind.equals("sauvegarder")) {
            boolean saved = server.saveEverything(true, false, true);
            return new Result(saved, saved ? "Monde sauvegardé." : "La sauvegarde a échoué.");
        }

        String name = text(order, "joueur");
        if (!NAME.matcher(name).matches()) {
            return new Result(false, "Pseudo refusé.");
        }
        String reason = text(order, "raison");
        String by = by(order);
        return switch (kind) {
            case "muet" -> result(Moderation.mute(server, name, text(order, "duree"), reason, by));
            case "parole" -> result(Moderation.unmute(server, name, by));
            case "avertir" -> result(Moderation.warn(server, name, reason, by));
            case "expulser" -> result(Moderation.kick(server, name, reason, by));
            case "bannir" -> result(Moderation.ban(server, name, reason, by));
            case "gracier" -> result(Moderation.pardon(server, name, by));
            case "inviter" -> command(server, "whitelist add " + name, name + " est invité.");
            case "retirer" -> command(server, "whitelist remove " + name, name + " n'est plus invité.");
            default -> new Result(false, "Ordre inconnu de cette version du mod.");
        };
    }

    private static String by(JsonObject order) {
        return text(order, "par").isEmpty() ? "Panel" : text(order, "par");
    }

    private static Result result(Moderation.Outcome outcome) {
        return new Result(outcome.success(), outcome.message());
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
