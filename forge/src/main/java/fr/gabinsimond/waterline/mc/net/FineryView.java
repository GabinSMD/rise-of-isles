package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Reward;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** Les pièces de rang qu'un joueur porte : familier, tenue, manteau. */
public record FineryView(UUID player, List<Worn> worn) {

    void write(FriendlyByteBuf buf) {
        buf.writeUUID(player);
        write(buf, worn);
    }

    static FineryView read(FriendlyByteBuf buf) {
        return new FineryView(buf.readUUID(), readWorn(buf));
    }

    static void write(FriendlyByteBuf buf, List<Worn> worn) {
        buf.writeCollection(worn, (out, one) -> out.writeVarInt(one.season()).writeEnum(one.reward()));
    }

    static List<Worn> readWorn(FriendlyByteBuf buf) {
        return buf.readList(in -> new Worn(in.readVarInt(), in.readEnum(Reward.class)));
    }
}
