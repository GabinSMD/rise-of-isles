package fr.gabinsimond.waterline.mc.repute;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.core.repute.Repute;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/** Le nom d'un marin est public, comme en jeu. Ses points et ses actes ne regardent que lui. */
public final class ReputeReport {

    private ReputeReport() {}

    public static void register() {
        HarbourLink.captains(ReputeReport::fill);
    }

    private static void fill(MinecraftServer server, UUID player, JsonObject card) {
        if (!ReputeSettings.ACTIVE.get()) {
            return;
        }
        Repute repute = ReputeLedger.of(server).peek(player);
        card.addProperty("renommee", repute.standing().title());
        JsonArray acts = new JsonArray();
        repute.lines().forEach(line -> {
            JsonObject one = new JsonObject();
            one.addProperty("titre", line.act().title());
            one.addProperty("points", line.change());
            one.addProperty("quand", line.at());
            acts.add(one);
        });
        JsonObject detail = new JsonObject();
        detail.addProperty("points", repute.score());
        detail.add("actes", acts);
        HarbourLink.secret(card).add("reputation", detail);
    }
}
