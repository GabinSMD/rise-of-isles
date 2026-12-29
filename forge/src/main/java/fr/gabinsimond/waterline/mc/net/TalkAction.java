package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.mc.folk.Talk;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/** La réponse choisie sur une page de conversation, ou {@link Talk#LEAVE}. */
public record TalkAction(int turn, int choice) {

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(turn).writeByte(choice);
    }

    static TalkAction read(FriendlyByteBuf buf) {
        return new TalkAction(buf.readVarInt(), buf.readByte());
    }

    void run(ServerPlayer player) {
        Talk.answer(player, turn, choice);
    }
}
