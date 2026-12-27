package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.trade.Counter;
import fr.gabinsimond.waterline.mc.trade.Supply;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/** Un bouton du comptoir. {@code index} désigne la marchandise ou la fourniture. */
public record CounterAction(BlockPos board, Verb verb, int index) {

    public enum Verb { OPEN, BUY_ONE, BUY_BULK, SELL, SUPPLY }

    void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(board);
        buf.writeEnum(verb);
        buf.writeVarInt(index);
    }

    static CounterAction read(FriendlyByteBuf buf) {
        return new CounterAction(buf.readBlockPos(), buf.readEnum(Verb.class), buf.readVarInt());
    }

    void run(ServerPlayer player) {
        if (!Ports.withinReach(player, board)) {
            return; // l'écran est resté ouvert alors que le joueur s'éloignait
        }
        if (verb == Verb.OPEN) {
            Counter.show(player, board, "", true);
            return;
        }
        Commodity[] goods = Commodity.values();
        Ports.Outcome outcome;
        if (verb == Verb.SUPPLY) {
            outcome = Supply.byIndex(index).map(s -> Counter.supply(player, s)).orElse(null);
        } else if (index < 0 || index >= goods.length) {
            outcome = null;
        } else {
            outcome = switch (verb) {
                case BUY_ONE -> Counter.buy(player, goods[index], 1);
                case BUY_BULK -> Counter.buy(player, goods[index], Counter.BULK);
                default -> Counter.sell(player, goods[index]);
            };
        }
        if (outcome != null) {
            Counter.show(player, board, outcome.message(), false);
        }
    }
}
