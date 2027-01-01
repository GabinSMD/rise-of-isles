package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.trinket.Trinket;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** Les accessoires qu'un joueur porte. */
public record TrinketView(UUID player, Set<Trinket> worn) {

    void write(FriendlyByteBuf buf) {
        buf.writeUUID(player);
        buf.writeCollection(worn, FriendlyByteBuf::writeEnum);
    }

    static TrinketView read(FriendlyByteBuf buf) {
        return new TrinketView(buf.readUUID(),
            buf.readCollection(size -> EnumSet.noneOf(Trinket.class), in -> in.readEnum(Trinket.class)));
    }
}
