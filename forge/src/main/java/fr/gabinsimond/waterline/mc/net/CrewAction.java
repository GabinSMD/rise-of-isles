package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.mc.crew.Crews;
import fr.gabinsimond.waterline.mc.hands.Hands;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Un bouton de l'écran de l'équipage. Le serveur revérifie qui commande et qui est invité.
 *
 * @param sailor le joueur à inviter, à nommer ou à débarquer, ou le marin engagé à renvoyer
 * @param name   l'équipage à fonder ou à rejoindre
 */
public record CrewAction(Verb verb, UUID sailor, String name) {

    public enum Verb { FOUND, JOIN, INVITE, EXPEL, LEAVE, DISCHARGE, APPOINT }

    /** Le plus long nom d'équipage. */
    public static final int LONGEST = 24;

    private static final UUID NOBODY = new UUID(0, 0);

    public static CrewAction leave() {
        return new CrewAction(Verb.LEAVE, NOBODY, "");
    }

    public static CrewAction about(Verb verb, UUID sailor) {
        return new CrewAction(verb, sailor, "");
    }

    public static CrewAction named(Verb verb, String name) {
        return new CrewAction(verb, NOBODY, name);
    }

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(verb);
        buf.writeUUID(sailor);
        buf.writeUtf(name, LONGEST);
    }

    static CrewAction read(FriendlyByteBuf buf) {
        return new CrewAction(buf.readEnum(Verb.class), buf.readUUID(), buf.readUtf(LONGEST));
    }

    void run(ServerPlayer player) {
        // Une commande tapée trop vite expulse son auteur ; un bouton, lui, attend seulement.
        Crews.show(player, !Crews.unhurried(player) ? "Une manœuvre à la fois." : (switch (verb) {
            case FOUND -> Crews.found(player, name);
            case JOIN -> Crews.join(player, name);
            case INVITE -> Crews.invite(player, sailor);
            case EXPEL -> Crews.expel(player, sailor);
            case LEAVE -> Crews.leave(player);
            case APPOINT -> Crews.appoint(player, sailor);
            case DISCHARGE -> Hands.discharge(player, sailor);
        }).message(), false);
    }
}
