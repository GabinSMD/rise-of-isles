package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * La couronne des mers, telle qu'elle s'affiche.
 *
 * @param ending quand la saison finit, ou quand la suivante s'ouvre
 * @param reigns les rois des saisons passées, le dernier d'abord
 * @param hall   vrai pour ouvrir l'écran sur eux
 * @param panel le titre du panneau : l'île où l'on est, ou le poids de la couronne
 * @param atMast vrai si le joueur est au pied d'un mât, donc s'il a des gestes à faire
 * @param held   vrai si cette île est à son équipage
 * @param yield  doublons à y toucher
 * @param owed   caisses qu'elle attend encore cette semaine
 */
public record CrownView(String season, String ending, List<Dot> isles, List<Rank> ranks,
                        List<Reign> reigns, boolean hall, String panel, List<Line> lines,
                        String footer, boolean atMast, boolean held, int yield, int owed,
                        boolean open) {

    /** Une île sur la carte, en coordonnées du monde. */
    public record Dot(String name, int x, int z, int colour, boolean contested, boolean here) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(name).writeVarInt(x).writeVarInt(z).writeInt(colour);
            buf.writeBoolean(contested);
            buf.writeBoolean(here);
        }

        static Dot read(FriendlyByteBuf buf) {
            return new Dot(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readInt(),
                buf.readBoolean(), buf.readBoolean());
        }
    }

    public record Rank(String crew, int colour, int isles) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(crew).writeVarInt(isles).writeInt(colour);
        }

        static Rank read(FriendlyByteBuf buf) {
            String crew = buf.readUtf();
            int isles = buf.readVarInt();
            return new Rank(crew, buf.readInt(), isles);
        }
    }

    /** @param sailors leurs noms, séparés par des virgules, le capitaine d'abord */
    public record Reign(int season, String crew, int colour, int isles, String day, String sailors) {

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(season).writeUtf(crew).writeInt(colour);
            buf.writeVarInt(isles).writeUtf(day).writeUtf(sailors);
        }

        static Reign read(FriendlyByteBuf buf) {
            return new Reign(buf.readVarInt(), buf.readUtf(), buf.readInt(), buf.readVarInt(),
                buf.readUtf(), buf.readUtf());
        }
    }

    /** @param tone positif : bonne nouvelle ; négatif : mauvaise ; nul : ni l'une ni l'autre */
    public record Line(String label, String value, int tone) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(label).writeUtf(value).writeByte(tone);
        }

        static Line read(FriendlyByteBuf buf) {
            return new Line(buf.readUtf(), buf.readUtf(), buf.readByte());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeUtf(season).writeUtf(ending);
        buf.writeCollection(isles, (out, dot) -> dot.write(out));
        buf.writeCollection(ranks, (out, rank) -> rank.write(out));
        buf.writeCollection(reigns, (out, reign) -> reign.write(out));
        buf.writeBoolean(hall);
        buf.writeUtf(panel);
        buf.writeCollection(lines, (out, line) -> line.write(out));
        buf.writeUtf(footer);
        buf.writeBoolean(atMast);
        buf.writeBoolean(held);
        buf.writeVarInt(yield).writeVarInt(owed);
        buf.writeBoolean(open);
    }

    static CrownView read(FriendlyByteBuf buf) {
        return new CrownView(buf.readUtf(), buf.readUtf(), buf.readList(Dot::read),
            buf.readList(Rank::read), buf.readList(Reign::read), buf.readBoolean(), buf.readUtf(), buf.readList(Line::read), buf.readUtf(), buf.readBoolean(),
            buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
    }
}
