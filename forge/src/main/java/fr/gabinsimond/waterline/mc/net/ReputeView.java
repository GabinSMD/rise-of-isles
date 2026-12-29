package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * La réputation d'un joueur et ce qui l'a faite.
 *
 * @param lines  ses derniers actes, le plus récent d'abord
 * @param favour ce qu'accorde un port ami par cran, en pour cent
 * @param price  le prix de la grâce, ou zéro s'il n'y a rien à gracier
 * @param ready  vrai s'il est à Fort-Galet avec de quoi payer
 * @param open   vrai pour ouvrir l'écran, faux pour ne mettre à jour que s'il est déjà ouvert
 */
public record ReputeView(int score, List<Line> lines, int favour, int price, boolean ready, String footer, boolean open) {

    /** @param minutes depuis quand */
    public record Line(String title, int change, int minutes) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(title).writeVarInt(change).writeVarInt(minutes);
        }

        static Line read(FriendlyByteBuf buf) {
            return new Line(buf.readUtf(), buf.readVarInt(), buf.readVarInt());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(score);
        buf.writeCollection(lines, (out, line) -> line.write(out));
        buf.writeVarInt(favour).writeVarInt(price).writeBoolean(ready);
        buf.writeUtf(footer).writeBoolean(open);
    }

    static ReputeView read(FriendlyByteBuf buf) {
        return new ReputeView(buf.readVarInt(), buf.readList(Line::read), buf.readVarInt(), buf.readVarInt(),
            buf.readBoolean(), buf.readUtf(), buf.readBoolean());
    }
}
