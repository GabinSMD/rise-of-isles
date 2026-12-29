package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.shipyard.Blueprint;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.shipyard.Shipyard;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/** Le bouton du chantier : acheter un plan, ou faire construire un navire qu'on a déjà en plan. */
public record ShipyardAction(Verb verb, Blueprint plan) {

    public enum Verb { BUY, BUILD }

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(verb);
        buf.writeEnum(plan);
    }

    static ShipyardAction read(FriendlyByteBuf buf) {
        return new ShipyardAction(buf.readEnum(Verb.class), buf.readEnum(Blueprint.class));
    }

    void run(ServerPlayer player) {
        Ports.Outcome done = verb == Verb.BUY ? Shipyard.buy(player, plan) : Shipyard.build(player, plan);
        Shipyard.show(player, done.message(), false);
    }
}
