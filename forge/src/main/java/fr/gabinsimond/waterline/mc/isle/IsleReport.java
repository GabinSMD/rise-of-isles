package fr.gabinsimond.waterline.mc.isle;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.conquest.News;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import java.util.Comparator;
import net.minecraft.server.MinecraftServer;

/** Ce que le site, le launcher et Discord savent des îles. */
public final class IsleReport {

    private static final int MOST = 500;

    private IsleReport() {}

    public static void register() {
        HarbourLink.isles(IsleReport::all);
    }

    static void tell(News news) {
        HarbourLink.tell(news.kind().id(), news.text(), null, id(news.crew()),
            news.rendezvous());
    }

    private static JsonArray all(MinecraftServer server) {
        Conquest conquest = IsleLedger.of(server).conquest();
        JsonArray isles = new JsonArray();
        // La capitainerie refuse une liste de plus de mille îles : celles qu'on tient passent d'abord.
        for (Isle isle : conquest.isles().stream().sorted(Comparator.comparing(
                (Isle one) -> conquest.holdOf(one.id()).isEmpty())).limit(MOST).toList()) {
            JsonObject one = new JsonObject();
            one.addProperty("id", isle.id());
            one.addProperty("nom", isle.name());
            one.addProperty("equipage",
                id(conquest.holdOf(isle.id()).map(Conquest.Hold::crew).orElse(0)));
            one.addProperty("x", isle.x());
            one.addProperty("z", isle.z());
            one.addProperty("conteste", conquest.siegeOf(isle.id()).isPresent());
            isles.add(one);
        }
        return isles;
    }

    /** Le même identifiant que dans {@code CrewReport}, ou {@code null}. */
    private static String id(int crew) {
        return crew == 0 ? null : String.valueOf(crew);
    }
}
