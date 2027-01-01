package fr.gabinsimond.waterline.mc.pet;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/** Les familiers d'un joueur, pour son compte. Lui seul les lit : qui les convoite n'a pas à en avoir la liste. */
public final class PetReport {

    private PetReport() {}

    public static void register() {
        HarbourLink.captains(PetReport::fill);
    }

    private static void fill(MinecraftServer server, UUID player, JsonObject card) {
        JsonArray all = new JsonArray();
        PetLedger.of(server).peek(player).pets.forEach((species, kept) -> {
            JsonObject one = new JsonObject();
            one.addProperty("nom", kept.name);
            one.addProperty("espece", species.title());
            all.add(one);
        });
        HarbourLink.secret(card).add("familiers", all);
    }
}
