package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.repute.Standing;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** Ce qu'on dit d'un joueur, pour l'écrire au-dessus de sa tête. */
public record ReputeMark(UUID player, Standing standing) {

    void write(FriendlyByteBuf buf) {
        buf.writeUUID(player).writeEnum(standing);
    }

    static ReputeMark read(FriendlyByteBuf buf) {
        return new ReputeMark(buf.readUUID(), buf.readEnum(Standing.class));
    }
}
