package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/** Tout ce que l'écran du comptoir affiche, prix compris : le client ne calcule rien. */
public record CounterView(BlockPos board, String port, String across, int purse,
                          List<Row> rows, List<Item> items, String news, String footer, boolean open) {

    /**
     * Une marchandise.
     *
     * @param goods     sa place dans {@code Commodity}, à renvoyer avec le bouton
     * @param mood      l'état de l'étal, vide s'il n'y a rien à en dire
     * @param price     la prochaine caisse
     * @param total     une cale entière à l'achat, tout ce qui est à bord à la vente
     * @param elsewhere la même caisse à l'autre port, en ce moment
     * @param trend     1 si le prix monte, -1 s'il baisse
     * @param news      la nouvelle du moment porte sur elle, ici ou en face
     * @param sold      vrai si le port en vend, faux s'il en achète
     * @param aboard    caisses à vendre, posées sur les navires du joueur
     * @param one       le premier bouton est actif
     * @param bulk      le second aussi
     */
    public record Row(int goods, String title, String mood, int price, int total, int elsewhere,
                      int trend, boolean news, boolean sold, int aboard, boolean one, boolean bulk) {

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(goods);
            buf.writeUtf(title).writeUtf(mood);
            buf.writeVarInt(price).writeVarInt(total).writeVarInt(elsewhere);
            buf.writeByte(trend);
            buf.writeBoolean(news);
            buf.writeBoolean(sold);
            buf.writeVarInt(aboard);
            buf.writeBoolean(one);
            buf.writeBoolean(bulk);
        }

        static Row read(FriendlyByteBuf buf) {
            return new Row(buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readByte(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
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
        buf.writeUtf(port).writeUtf(across);
        buf.writeVarInt(purse);
        buf.writeCollection(rows, (out, row) -> row.write(out));
        buf.writeCollection(items, (out, item) -> item.write(out));
        buf.writeUtf(news).writeUtf(footer);
        buf.writeBoolean(open);
    }

    static CounterView read(FriendlyByteBuf buf) {
        return new CounterView(buf.readBlockPos(), buf.readUtf(), buf.readUtf(), buf.readVarInt(),
            buf.readList(Row::read), buf.readList(Item::read), buf.readUtf(), buf.readUtf(), buf.readBoolean());
    }
}
