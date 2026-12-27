package fr.gabinsimond.waterline.mc.crew;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Ce que le site, le launcher et Discord savent des équipages. */
public final class CrewReport {

    private CrewReport() {}

    public static void register() {
        HarbourLink.crews(CrewReport::all);
        HarbourLink.captains(CrewReport::fill);
    }

    public static void founded(ServerPlayer captain) {
        CrewLedger.of(captain.server).roster().of(captain.getUUID()).ifPresent(crew ->
            HarbourLink.tell("equipage-fonde", captain.getScoreboardName() + " a fondé l'équipage « "
                + crew.name() + " ».", captain.getUUID(), id(crew)));
    }

    private static JsonArray all(MinecraftServer server) {
        JsonArray crews = new JsonArray();
        for (Crew crew : CrewLedger.of(server).roster().all()) {
            JsonObject one = new JsonObject();
            one.addProperty("id", id(crew));
            one.addProperty("nom", crew.name());
            one.addProperty("chef", crew.captain().toString());
            one.addProperty("membres", crew.members().size());
            crews.add(one);
        }
        return crews;
    }

    private static void fill(MinecraftServer server, UUID player, JsonObject card) {
        CrewLedger.of(server).roster().of(player).ifPresent(crew -> {
            card.addProperty("equipage", id(crew));
            card.addProperty("role", crew.captain().equals(player) ? "capitaine" : "marin");
        });
    }

    /** L'équipage d'un joueur tel que les autres outils le désignent, ou {@code null}. */
    public static String of(MinecraftServer server, UUID player) {
        return CrewLedger.of(server).roster().of(player).map(CrewReport::id).orElse(null);
    }

    private static String id(Crew crew) {
        return String.valueOf(crew.id());
    }
}
