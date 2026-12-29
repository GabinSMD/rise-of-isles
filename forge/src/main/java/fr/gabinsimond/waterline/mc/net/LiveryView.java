package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.season.Reward;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.ChunkPos;

/**
 * La livrée des navires, rangée par emplacement dans le chantier. Sans pièce : ce navire n'en a plus.
 *
 * @param all vrai si tout y est : ce qui manque n'a pas de livrée
 */
public record LiveryView(Map<Long, Reward> ships, boolean all) {

    /** Chaque navire occupe dans le chantier un carré de 256 tronçons de côté. */
    private static final int WIDE = 8;

    /** L'emplacement qui contient ce tronçon. */
    public static long berth(int chunkX, int chunkZ) {
        return ChunkPos.asLong(chunkX >> WIDE, chunkZ >> WIDE);
    }

    public static LiveryView bare(long berth) {
        Map<Long, Reward> one = new HashMap<>();
        one.put(berth, null);
        return new LiveryView(one, false);
    }

    void write(FriendlyByteBuf buf) {
        buf.writeBoolean(all);
        buf.writeMap(ships, FriendlyByteBuf::writeLong, (out, piece) -> out.writeNullable(piece, FriendlyByteBuf::writeEnum));
    }

    static LiveryView read(FriendlyByteBuf buf) {
        boolean all = buf.readBoolean();
        return new LiveryView(buf.readMap(FriendlyByteBuf::readLong, in -> in.readNullable(one -> one.readEnum(Reward.class))), all);
    }
}
