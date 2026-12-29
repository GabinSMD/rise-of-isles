package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.mc.chart.Charts;
import fr.gabinsimond.waterline.mc.guide.Welcome;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

/**
 * L'écran de la carte demande ce qui lui manque.
 *
 * @param news  vrai pour les îles, les ports et les navires, qui changent
 * @param tiles les carreaux à dessiner, un {@link ChunkPos} replié par carreau
 */
public record ChartAsk(boolean news, List<Long> tiles) {

    /** De quoi remplir un écran en deux ou trois demandes. */
    public static final int MOST = 24;

    void write(FriendlyByteBuf buf) {
        buf.writeBoolean(news);
        buf.writeCollection(tiles, FriendlyByteBuf::writeLong);
    }

    static ChartAsk read(FriendlyByteBuf buf) {
        boolean news = buf.readBoolean();
        int count = buf.readVarInt();
        if (count < 0 || count > MOST) {
            throw new IllegalArgumentException("trop de carreaux demandés : " + count);
        }
        Long[] tiles = new Long[count];
        for (int i = 0; i < count; i++) {
            tiles[i] = buf.readLong();
        }
        return new ChartAsk(news, List.of(tiles));
    }

    void run(ServerPlayer player) {
        if (news) {
            Charts.refresh(player);
            Welcome.read(player);
        }
        for (long tile : tiles) {
            Charts.draw(player, ChunkPos.getX(tile), ChunkPos.getZ(tile));
        }
    }
}
