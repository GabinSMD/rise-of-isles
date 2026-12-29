package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Reward;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** Le familier qu'un joueur a sur l'épaule, ou rien. */
public record FamiliarView(UUID player, Optional<Worn> worn) {

    void write(FriendlyByteBuf buf) {
        buf.writeUUID(player);
        write(buf, worn);
    }

    static FamiliarView read(FriendlyByteBuf buf) {
        return new FamiliarView(buf.readUUID(), readWorn(buf));
    }

    static void write(FriendlyByteBuf buf, Optional<Worn> worn) {
        buf.writeOptional(worn, (out, one) -> out.writeVarInt(one.season()).writeEnum(one.reward()));
    }

    static Optional<Worn> readWorn(FriendlyByteBuf buf) {
        return buf.readOptional(in -> new Worn(in.readVarInt(), in.readEnum(Reward.class)));
    }
}
