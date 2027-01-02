package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.lookout.Lighthouses;
import fr.gabinsimond.waterline.mc.market.Markets;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/** Un bouton de la couronne des mers. L'île est celle du mât à portée : le serveur la connaît. */
public record IsleAction(Verb verb) {

    public enum Verb { HOIST, COLLECT, SUPPLY, MARKET, LIGHT }

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(verb);
    }

    static IsleAction read(FriendlyByteBuf buf) {
        return new IsleAction(buf.readEnum(Verb.class));
    }

    void run(ServerPlayer player) {
        Isles.show(player, (switch (verb) {
            case HOIST -> Isles.hoist(player);
            case COLLECT -> Isles.collect(player);
            case SUPPLY -> Isles.supply(player);
            case MARKET -> Markets.order(player);
            case LIGHT -> Lighthouses.order(player);
        }).message(), false);
    }
}
