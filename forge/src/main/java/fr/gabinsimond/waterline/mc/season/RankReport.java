package fr.gabinsimond.waterline.mc.season;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.core.season.Career;
import fr.gabinsimond.waterline.core.season.Career.Page;
import fr.gabinsimond.waterline.core.season.Rank;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Ce que le site et Discord savent du rang de saison. */
public final class RankReport {

    private RankReport() {}

    public static void register() {
        HarbourLink.sailors(server -> SeasonLedger.of(server).sailors());
        HarbourLink.captains(RankReport::fill);
    }

    static void legend(ServerPlayer player, int season) {
        HarbourLink.tell("legende", player.getScoreboardName() + " est une Légende de la saison " + season + ".",
            player.getUUID(), CrewReport.of(player.server, player.getUUID()));
    }

    private static void fill(MinecraftServer server, UUID player, JsonObject card) {
        int now = IsleLedger.of(server).conquest().season();
        Career career = SeasonLedger.of(server).peek(player);
        Page page = career.page(now);
        JsonObject rank = new JsonObject();
        rank.addProperty("saison", now);
        rank.addProperty("titre", page.best().title());
        rank.addProperty("experience", page.experience());
        rank.addProperty("suivant", page.best() == Rank.LEGENDE ? null : page.best().next().needs());
        JsonArray past = new JsonArray();
        career.pages().forEach((season, old) -> {
            if (season < now) {
                JsonObject one = new JsonObject();
                one.addProperty("saison", season);
                one.addProperty("titre", old.best().title());
                one.addProperty("roi", old.king());
                past.add(one);
            }
        });
        rank.add("passees", past);
        card.add("rang", rank);
    }
}
