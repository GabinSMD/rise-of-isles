package fr.gabinsimond.waterline.mc.client.dress;

import net.minecraft.client.Minecraft;

/** Les commandes que nos boutons donnent à la place du joueur. */
final class Orders {

    private Orders() {}

    /** Un serveur sans ces commandes les laisse grisées plutôt que de répondre par une erreur. */
    static boolean known(String command) {
        var player = Minecraft.getInstance().player;
        return player != null && player.connection.getCommands().getRoot().getChild(command) != null;
    }

    /** Referme l'écran : la réponse arrive dans la discussion, ou ouvre le sien. */
    static void give(String command) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.closeContainer();
            minecraft.setScreen(null);
            minecraft.player.connection.sendUnsignedCommand(command);
        }
    }
}
