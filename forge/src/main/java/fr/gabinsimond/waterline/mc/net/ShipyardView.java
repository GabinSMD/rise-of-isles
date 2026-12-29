package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.shipyard.Blueprint;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/** Tout ce que l'écran du chantier affiche, prix compris. Les navires eux-mêmes sont déjà chez le joueur, dans le mod. */
public record ShipyardView(String port, int purse, List<Row> rows, String footer, boolean open) {

    /**
     * Un plan à vendre.
     *
     * @param price  ce que coûte le plan
     * @param labour ce que coûte chaque construction
     * @param owned  le joueur a déjà ce plan
     */
    public record Row(Blueprint plan, int price, int labour, boolean owned) {

        void write(FriendlyByteBuf buf) {
            buf.writeEnum(plan);
            buf.writeVarInt(price).writeVarInt(labour);
            buf.writeBoolean(owned);
        }

        static Row read(FriendlyByteBuf buf) {
            return new Row(buf.readEnum(Blueprint.class), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeUtf(port);
        buf.writeVarInt(purse);
        buf.writeCollection(rows, (out, row) -> row.write(out));
        buf.writeUtf(footer);
        buf.writeBoolean(open);
    }

    static ShipyardView read(FriendlyByteBuf buf) {
        return new ShipyardView(buf.readUtf(), buf.readVarInt(), buf.readList(Row::read), buf.readUtf(), buf.readBoolean());
    }
}
