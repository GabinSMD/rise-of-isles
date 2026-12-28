package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.world.ChartTile;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Un carreau de la carte, dessiné par le serveur.
 *
 * @param pixels    à ouvrir par {@link ChartTile#open} ; vide si le lieu est hors des cartes
 * @param strangers les îles sans nom qui touchent ce carreau
 */
public record ChartSheet(int column, int row, byte[] pixels, List<Stranger> strangers) {

    /** Une terre que personne n'a découverte. On voit sa côte, rien de plus. */
    public record Stranger(int x, int z, int radius) {

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(x).writeVarInt(z).writeVarInt(radius);
        }

        static Stranger read(FriendlyByteBuf buf) {
            return new Stranger(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(column).writeVarInt(row).writeByteArray(pixels);
        buf.writeCollection(strangers, (out, isle) -> isle.write(out));
    }

    static ChartSheet read(FriendlyByteBuf buf) {
        return new ChartSheet(buf.readVarInt(), buf.readVarInt(), buf.readByteArray(),
            buf.readList(Stranger::read));
    }
}
