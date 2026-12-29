package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Une page de conversation.
 *
 * @param turn le numéro de la page, à renvoyer avec le choix
 * @param who  l'habitant qui parle
 * @param name son nom et son métier : « Maëlle, à la taverne »
 */
public record TalkView(int turn, int who, String name, String text, List<Choice> choices) {

    /** @param main la réponse pour laquelle on est venu */
    public record Choice(String words, boolean main) {}

    /** Il n'y a plus rien à dire : l'écran se ferme. */
    public static final TalkView OVER = new TalkView(0, 0, "", "", List.of());

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(turn).writeVarInt(who).writeUtf(name).writeUtf(text);
        buf.writeCollection(choices, (out, choice) -> out.writeUtf(choice.words()).writeBoolean(choice.main()));
    }

    static TalkView read(FriendlyByteBuf buf) {
        return new TalkView(buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readUtf(),
            buf.readList(in -> new Choice(in.readUtf(), in.readBoolean())));
    }
}
