package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Le navire au bout de la longue-vue. Le serveur n'envoie que ce que la distance laisse voir : ce qui manque ici, le
 * client ne le sait pas.
 *
 * @param title    son pavillon ou son nom, vide quand on ne vise plus rien
 * @param kind     ce qu'il est, ou qui le mène
 * @param mood     1 pour un des siens, -1 pour un ennemi de tous, 0 sinon
 * @param distance en blocs : le client tait un navire plus loin que ce qu'il dessine
 * @param flooded  l'eau dans ses cales, en pour cent, ou -1 si on est trop loin pour le dire
 * @param hint     ce qu'on verrait de plus près, ou vide
 */
public record SightView(String title, String kind, int mood, int distance, List<Line> lines, int flooded, String hint) {

    public static final SightView NOTHING = new SightView("", "", 0, 0, List.of(), -1, "");

    /** @param mood 1 s'il faut s'en réjouir, -1 si cela va mal pour lui, 0 sinon */
    public record Line(String label, String value, int mood) {}

    void write(FriendlyByteBuf buf) {
        buf.writeUtf(title).writeUtf(kind).writeVarInt(distance).writeByte(mood);
        buf.writeCollection(lines, (out, line) ->
            out.writeUtf(line.label).writeUtf(line.value).writeByte(line.mood));
        buf.writeByte(flooded);
        buf.writeUtf(hint);
    }

    static SightView read(FriendlyByteBuf buf) {
        String title = buf.readUtf();
        String kind = buf.readUtf();
        int distance = buf.readVarInt();
        return new SightView(title, kind, buf.readByte(), distance,
            buf.readList(in -> new Line(in.readUtf(), in.readUtf(), in.readByte())), buf.readByte(), buf.readUtf());
    }
}
