package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.mc.guide.Welcome;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * La réponse à l'écran des règles.
 *
 * @param edition les règles que le joueur avait sous les yeux
 * @param guided  vrai pour être guidé
 */
public record WelcomeAction(int edition, boolean guided) {

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(edition).writeBoolean(guided);
    }

    static WelcomeAction read(FriendlyByteBuf buf) {
        return new WelcomeAction(buf.readVarInt(), buf.readBoolean());
    }

    void run(ServerPlayer player) {
        Welcome.answer(player, edition, guided);
    }
}
