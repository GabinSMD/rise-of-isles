package fr.gabinsimond.waterline.mc.link;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.mc.Waterline;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

/**
 * Les droits de l'équipe en jeu suivent ses rôles sur Discord, que la capitainerie redit à chaque rapport.
 *
 * <p>LuckPerms les applique. Sans lui, rien ne change. Une capitainerie muette ou débranchée de Discord
 * ne retire de droits à personne.
 */
public final class TeamRights {

    /** Les rangs connus, et les noms de leurs groupes LuckPerms. Tout autre rang est ignoré. */
    static final Set<String> RANKS = Set.of("admin", "moderateur");
    private static final Pattern ID = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");

    /** L'équipe se revoit même sans changement : un droit donné à la main ne reste pas. */
    private static final long REVIEW = TimeUnit.MINUTES.toNanos(1);

    /** La dernière équipe appliquée, ou {@code null} s'il faut tout revoir. */
    private static Map<UUID, String> applied;
    private static long appliedAt;
    private static boolean busy;

    private TeamRights() {}

    /** À appeler sur le thread du serveur, avec la réponse au rapport. */
    static void follow(MinecraftServer server, JsonObject answer) {
        if (busy || !ModList.get().isLoaded("luckperms")) {
            return;
        }
        Map<UUID, String> team = read(answer);
        if (team == null || team.equals(applied) && System.nanoTime() - appliedAt < REVIEW) {
            return;
        }
        busy = true;
        // Une étape avant : LuckPerms installé mais en panne lève aussitôt, et rien ne doit rester occupé.
        CompletableFuture.completedFuture(team).thenCompose(LuckPermsTeam::apply).whenComplete((changed, error) -> server.execute(() -> {
            busy = false;
            if (error != null) {
                Waterline.LOGGER.error("droits de l'équipe : LuckPerms a refusé, nouvel essai au prochain rapport", error);
                return;
            }
            applied = team;
            appliedAt = System.nanoTime();
            for (UUID one : changed) {
                Waterline.LOGGER.info("droits de l'équipe : {} est maintenant {}", one, team.getOrDefault(one, "simple joueur"));
                ServerPlayer player = server.getPlayerList().getPlayer(one);
                if (player != null) { // sinon ses nouvelles commandes ne se proposent qu'à la reconnexion
                    server.getCommands().sendCommands(player);
                }
            }
        }));
    }

    /** Vrai si Discord le dit de l'équipe, même absent du jeu. */
    public static boolean listed(UUID player) {
        return applied != null && applied.containsKey(player);
    }

    /** Un autre monde va s'ouvrir dans la même JVM : ses droits sont à revoir. */
    static void forget() {
        applied = null;
        busy = false;
    }

    /** L'équipe annoncée, ou {@code null} si la réponse n'en parle pas. */
    static Map<UUID, String> read(JsonObject answer) {
        if (!answer.has("equipe") || !answer.get("equipe").isJsonArray()) {
            return null;
        }
        Map<UUID, String> team = new HashMap<>();
        for (JsonElement raw : answer.getAsJsonArray("equipe")) {
            if (raw.isJsonObject()) {
                String id = text(raw.getAsJsonObject(), "uuid");
                String rank = text(raw.getAsJsonObject(), "rang");
                if (ID.matcher(id).matches() && RANKS.contains(rank)) {
                    team.put(UUID.fromString(id), rank);
                }
            }
        }
        return team;
    }

    private static String text(JsonObject from, String field) {
        return from.has(field) && from.get(field).isJsonPrimitive() ? from.get(field).getAsString() : "";
    }
}
