package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.season.Career.Page;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Rank;
import fr.gabinsimond.waterline.core.season.Reward;
import java.util.HashSet;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Le rang d'un joueur, cette saison et les précédentes.
 *
 * @param season la saison en cours
 * @param leaves une page par saison jouée, dans l'ordre ; celle en cours y est toujours
 * @param open   vrai pour ouvrir l'écran, faux pour ne mettre à jour que s'il est déjà ouvert
 */
public record RankView(int season, List<Leaf> leaves, List<Worn> worn, String footer, boolean open) {

    public record Leaf(int season, Page page) {

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(season).writeVarInt(page.experience());
            buf.writeEnum(page.best()).writeBoolean(page.king());
            buf.writeCollection(page.taken(), FriendlyByteBuf::writeEnum);
        }

        static Leaf read(FriendlyByteBuf buf) {
            return new Leaf(buf.readVarInt(),
                new Page(buf.readVarInt(), buf.readEnum(Rank.class), buf.readBoolean(),
                    buf.readCollection(HashSet::new, in -> in.readEnum(Reward.class))));
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(season);
        buf.writeCollection(leaves, (out, leaf) -> leaf.write(out));
        FineryView.write(buf, worn);
        buf.writeUtf(footer).writeBoolean(open);
    }

    static RankView read(FriendlyByteBuf buf) {
        return new RankView(buf.readVarInt(), buf.readList(Leaf::read), FineryView.readWorn(buf), buf.readUtf(),
            buf.readBoolean());
    }
}
