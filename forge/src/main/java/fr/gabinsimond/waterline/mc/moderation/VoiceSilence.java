package fr.gabinsimond.waterline.mc.moderation;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;

/**
 * Le silence vaut aussi au vocal, si Plasmo Voice est là : ses propres commandes suffisent. Elles ne
 * connaissent que les présents, donc on recommence à chaque arrivée d'un joueur muet.
 */
final class VoiceSilence {

    private VoiceSilence() {}

    static void apply(MinecraftServer server, Entry entry) {
        long seconds = Math.max(1, (entry.until() - System.currentTimeMillis()) / 1000);
        // Déjà muet, Plasmo Voice garderait l'ancienne durée.
        run(server, "vunmute", entry.name());
        run(server, "vmute", entry.name() + (entry.until() == 0 ? "" : " " + seconds + "s"));
    }

    static void lift(MinecraftServer server, String name) {
        run(server, "vunmute", name);
    }

    private static void run(MinecraftServer server, String command, String rest) {
        if (server.getCommands().getDispatcher().getRoot().getChild(command) != null) {
            CommandSourceStack console = server.createCommandSourceStack().withSuppressedOutput();
            server.getCommands().performPrefixedCommand(console, command + " " + rest);
        }
    }
}
