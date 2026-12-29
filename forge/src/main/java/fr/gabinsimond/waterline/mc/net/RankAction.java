package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.crew.Crews;
import fr.gabinsimond.waterline.mc.season.Seasons;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/** Un bouton de l'écran du rang. Le serveur revérifie que la pièce est gagnée. */
public record RankAction(Verb verb, int season, Reward reward) {

    public enum Verb { TAKE, WEAR, STOW }

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(verb).writeVarInt(season).writeEnum(reward);
    }

    static RankAction read(FriendlyByteBuf buf) {
        return new RankAction(buf.readEnum(Verb.class), buf.readVarInt(), buf.readEnum(Reward.class));
    }

    void run(ServerPlayer player) {
        Seasons.show(player, !Crews.unhurried(player) ? "Une manœuvre à la fois." : (switch (verb) {
            case TAKE -> Seasons.take(player, season, reward);
            case WEAR -> Seasons.wear(player, season, reward);
            case STOW -> Seasons.stow(player, reward.kind());
        }).message(), false);
    }
}
