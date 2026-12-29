package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.mc.staff.Staff;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Un bouton du panel de l'équipe. Le serveur revoit le droit à chaque fois : ce message ne prouve rien.
 *
 * @param tab    l'onglet affiché, à rendre à jour
 * @param target le joueur dont la fiche est ouverte, ou vide
 * @param extra  une durée, un signalement, un événement, un réglage ; selon le bouton
 * @param text   une raison ou une annonce
 */
public record StaffAction(Verb verb, StaffView.Tab tab, String target, String extra, String text, int value) {

    public enum Verb {
        LOOK, GO, BRING, WATCH, RETURN, WARN, MUTE, UNMUTE, KICK, BAN, PARDON, VISIT, SETTLE,
        ANNOUNCE, EVENT, CALM, WEATHER, TIME, SAVE, SET
    }

    public static final int NAME = 16;
    public static final int TEXT = 200;
    private static final int EXTRA = 64;

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(verb);
        buf.writeEnum(tab);
        buf.writeUtf(target, NAME);
        buf.writeUtf(extra, EXTRA);
        buf.writeUtf(text, TEXT);
        buf.writeVarInt(value);
    }

    static StaffAction read(FriendlyByteBuf buf) {
        return new StaffAction(buf.readEnum(Verb.class), buf.readEnum(StaffView.Tab.class), buf.readUtf(NAME),
            buf.readUtf(EXTRA), buf.readUtf(TEXT), buf.readVarInt());
    }

    void run(ServerPlayer player) {
        Staff.run(player, this);
    }
}
