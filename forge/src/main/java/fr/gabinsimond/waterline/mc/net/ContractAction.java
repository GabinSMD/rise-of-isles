package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.mc.port.Ports;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/** Un bouton de l'écran du contrat. Le port à portée et le contrat, le serveur les connaît. */
public record ContractAction(Verb verb) {

    public enum Verb { DELIVER, ABANDON }

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(verb);
    }

    static ContractAction read(FriendlyByteBuf buf) {
        return new ContractAction(buf.readEnum(Verb.class));
    }

    void run(ServerPlayer player) {
        Ports.showContract(player, (switch (verb) {
            case DELIVER -> Ports.deliver(player);
            case ABANDON -> Ports.abandon(player);
        }).message(), false);
    }
}
