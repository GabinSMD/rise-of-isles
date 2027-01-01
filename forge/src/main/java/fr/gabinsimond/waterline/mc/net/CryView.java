package fr.gabinsimond.waterline.mc.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/**
 * Ce que le perroquet vient de voir.
 *
 * @param coat sa robe, pour le montrer tel qu'il est
 * @param x    où c'était à cet instant ; il ne suit pas ce qu'il a vu
 */
public record CryView(Kind kind, Component what, int coat, double x, double z) {

    /** Ce que c'est, du pire au plus lointain. */
    public enum Kind { ENEMY, STRANGER, SAIL }

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(kind).writeComponent(what).writeByte(coat).writeDouble(x).writeDouble(z);
    }

    static CryView read(FriendlyByteBuf buf) {
        return new CryView(buf.readEnum(Kind.class), buf.readComponent(), buf.readByte(), buf.readDouble(), buf.readDouble());
    }
}
