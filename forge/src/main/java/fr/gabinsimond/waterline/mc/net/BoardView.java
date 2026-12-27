package fr.gabinsimond.waterline.mc.net;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Tout ce que l'écran du tableau affiche, déjà rédigé par le serveur.
 *
 * @param footer  la ligne du bas : réponse à la dernière action, ou cap à suivre
 * @param engaged vrai si le joueur a un contrat en cours, donc peut y renoncer
 * @param open    vrai pour ouvrir l'écran, faux pour ne mettre à jour que s'il est déjà ouvert
 */
public record BoardView(BlockPos board, String port, int players, List<Sheet> sheets,
                        String footer, boolean engaged, boolean open) {

    /** Une feuille clouée au tableau, dans l'ordre de {@code ContractKind}. */
    public record Sheet(String title, String text, String time, int reward, String crew,
                        String button, boolean enabled) {

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(title).writeUtf(text).writeUtf(time);
            buf.writeVarInt(reward);
            buf.writeUtf(crew).writeUtf(button);
            buf.writeBoolean(enabled);
        }

        static Sheet read(FriendlyByteBuf buf) {
            return new Sheet(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt(),
                buf.readUtf(), buf.readUtf(), buf.readBoolean());
        }
    }

    void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(board);
        buf.writeUtf(port);
        buf.writeVarInt(players);
        buf.writeCollection(sheets, (out, sheet) -> sheet.write(out));
        buf.writeUtf(footer);
        buf.writeBoolean(engaged);
        buf.writeBoolean(open);
    }

    static BoardView read(FriendlyByteBuf buf) {
        return new BoardView(buf.readBlockPos(), buf.readUtf(), buf.readVarInt(),
            buf.readList(Sheet::read), buf.readUtf(), buf.readBoolean(), buf.readBoolean());
    }
}
