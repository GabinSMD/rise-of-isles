package fr.gabinsimond.waterline.mc.client.dress;

import net.minecraft.client.Minecraft;

/** Les commandes que nos boutons donnent à la place du joueur. */
public final class Orders {

    private Orders() {}

    /** Un serveur sans ces commandes les laisse grisées plutôt que de répondre par une erreur. */
    public static boolean known(String command) {
        var player = Minecraft.getInstance().player;
        return player != null && player.connection.getCommands().getRoot().getChild(command) != null;
    }

    /** Garde l'écran affiché jusqu'à ce que celui du serveur le remplace : la souris ne saute pas. */
    public static void ask(String command) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.connection.sendUnsignedCommand(command);
        }
    }

    /** Referme l'écran d'abord : une pause ou un inventaire ouvert retiendrait la réponse. */
    public static void give(String command) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.closeContainer();
            minecraft.setScreen(null);
            ask(command);
        }
    }
}
