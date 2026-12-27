package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/** Tout ce que l'écran du comptoir affiche, prix compris : le client ne calcule rien. */
public record CounterView(BlockPos board, String port, int purse, List<Row> rows,
                          List<Item> items, String footer, boolean open) {

    /**
     * Une marchandise, dans l'ordre de {@code Commodity}.
     *
     * @param price  la prochaine caisse
     * @param total  une cale entière à l'achat, tout ce qui est à bord à la vente
     * @param sold   vrai si le port en vend, faux s'il en achète
     * @param aboard caisses à vendre, posées sur les navires du joueur
     * @param one    le premier bouton est actif
     * @param bulk   le second aussi
     */
    public record Row(String title, String mood, int price, int total, boolean sold, int aboard,
                      boolean one, boolean bulk) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(title).writeUtf(mood);
            buf.writeVarInt(price).writeVarInt(total);
            buf.writeBoolean(sold);
            buf.writeVarInt(aboard);
            buf.writeBoolean(one);
            buf.writeBoolean(bulk);
        }

        static Row read(FriendlyByteBuf buf) {
            return new Row(buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
                buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
        }
    }

    /** Une fourniture, dans l'ordre de {@code Supply}. */
    public record Item(ItemStack stack, int price, boolean affordable) {

        void write(FriendlyByteBuf buf) {
            buf.writeItem(stack);
            buf.writeVarInt(price);
            buf.writeBoolean(affordable);
        }

        static Item read(FriendlyByteBuf buf) {
            return new Item(buf.readItem(), buf.readVarInt(), buf.readBoolean());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(board);
        buf.writeUtf(port);
        buf.writeVarInt(purse);
        buf.writeCollection(rows, (out, row) -> row.write(out));
        buf.writeCollection(items, (out, item) -> item.write(out));
        buf.writeUtf(footer);
        buf.writeBoolean(open);
    }

    static CounterView read(FriendlyByteBuf buf) {
        return new CounterView(buf.readBlockPos(), buf.readUtf(), buf.readVarInt(),
            buf.readList(Row::read), buf.readList(Item::read), buf.readUtf(), buf.readBoolean());
    }
}
