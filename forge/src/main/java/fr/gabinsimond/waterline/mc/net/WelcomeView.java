package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Les règles du serveur.
 *
 * @param edition ce que le joueur accepte ; elle revient avec sa réponse
 * @param notice  ce que le serveur garde en mémoire, vide s'il ne garde rien
 * @param due     vrai tant qu'il ne les a pas acceptées : l'écran ne se ferme pas autrement
 * @param guide   ce qu'on peut lui proposer
 */
public record WelcomeView(int edition, List<String> rules, String notice, boolean due, Offer guide) {

    /** Rien, être guidé, ou cesser de l'être. */
    public enum Offer { NONE, START, STOP }

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(edition);
        buf.writeCollection(rules, FriendlyByteBuf::writeUtf);
        buf.writeUtf(notice).writeBoolean(due);
        buf.writeEnum(guide);
    }

    static WelcomeView read(FriendlyByteBuf buf) {
        return new WelcomeView(buf.readVarInt(), buf.readList(FriendlyByteBuf::readUtf), buf.readUtf(),
            buf.readBoolean(), buf.readEnum(Offer.class));
    }
}
