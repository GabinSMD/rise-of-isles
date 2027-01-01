package fr.gabinsimond.waterline.mc.net;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Où en est la serrure que ce joueur force.
 *
 * @param part  de 0 à 1, ce qui est fait
 * @param ticks ce que dure le tout : l'écran avance seul entre deux nouvelles. Une fois cédée, combien de temps le
 *              coffre reste ouvert
 */
public record LockView(Stage stage, float part, int ticks) {

    /** Il la force, elle a cédé, ou il l'a lâchée. */
    public enum Stage { FORCING, BURST, DROPPED }

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(stage).writeFloat(part);
        buf.writeVarInt(ticks);
    }

    static LockView read(FriendlyByteBuf buf) {
        return new LockView(buf.readEnum(Stage.class), buf.readFloat(), buf.readVarInt());
    }
}
