package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.Bow;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Le vent qu'il fait, et le navire que ce joueur a sous les pieds.
 *
 * @param toward où il va, en radians, voir {@code core.sea.Wind}
 * @param storm  de 0, beau temps, à 1
 * @param helps  vrai s'il fait aller plus vite quand il est dans le dos, réglage du serveur
 * @param ship   son navire, ou {@link #ASHORE}
 */
public record WindView(float toward, float force, float storm, boolean helps, long ship, Bow bow) {

    /** Les navires n'ont jamais de numéro négatif. */
    public static final long ASHORE = -1;

    void write(FriendlyByteBuf buf) {
        buf.writeFloat(toward).writeFloat(force).writeFloat(storm).writeBoolean(helps);
        buf.writeLong(ship).writeByte(bow.x()).writeByte(bow.z());
    }

    static WindView read(FriendlyByteBuf buf) {
        return new WindView(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean(),
            buf.readLong(), new Bow(buf.readByte(), buf.readByte()));
    }
}
