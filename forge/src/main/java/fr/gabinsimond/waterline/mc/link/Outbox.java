package fr.gabinsimond.waterline.mc.link;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ce qui reste à dire à la capitainerie : les événements en attente, ce qui a changé depuis le
 * dernier rapport reçu, et le résultat des ordres.
 *
 * <p>Rien n'est tenu pour dit avant sa réponse. Un rapport perdu est donc simplement refait. Sans
 * Minecraft ici, et sur un seul thread, celui du serveur.
 */
final class Outbox {

    /** Au-delà, les plus vieux événements se perdent : une longue panne ne doit pas remplir la mémoire. */
    static final int MAX_EVENTS = 500;
    /** Fiches par rapport ; la capitainerie n'en accepte pas plus. Les autres partent au suivant. */
    static final int MAX_CAPTAINS = 500;
    /** Un rapport ne peut rendre plus de résultats que la capitainerie n'en lit. */
    private static final int MAX_RESULTS = 50;
    private static final int REMEMBERED = 1000;

    private final Deque<JsonObject> events = new ArrayDeque<>();
    /** Les lignes de dossier, à part : les événements sont publics, elles non. */
    private final Deque<JsonObject> files = new ArrayDeque<>();
    /** Ce que l'équipe a fait en jeu, pour le registre. */
    private final Deque<JsonObject> actions = new ArrayDeque<>();
    private final Map<String, JsonObject> knownCaptains = new HashMap<>();
    private final Map<String, JsonArray> knownLists = new HashMap<>();
    /** Résultats que la capitainerie n'a pas encore reçus. */
    private final Map<Integer, JsonObject> results = new LinkedHashMap<>();
    /** Résultats de tous les ordres récents : un ordre redonné n'est jamais exécuté deux fois. */
    private final Map<Integer, JsonObject> done = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, JsonObject> eldest) {
            return size() > REMEMBERED;
        }
    };

    /** Un rapport prêt à partir, avec de quoi le rayer de la liste une fois reçu. */
    record Report(JsonObject body, List<JsonObject> events, List<JsonObject> files, List<JsonObject> actions,
                  Map<String, JsonObject> captains, Map<String, JsonArray> lists, List<Integer> results) {}

    void tell(JsonObject event) {
        push(events, event);
    }

    /** Une ligne au dossier d'un joueur, pour l'équipe seulement. */
    void file(JsonObject entry) {
        push(files, entry);
    }

    /** Une action de l'équipe, pour le registre. */
    void act(JsonObject action) {
        push(actions, action);
    }

    private static void push(Deque<JsonObject> queue, JsonObject one) {
        if (queue.size() == MAX_EVENTS) {
            queue.removeFirst();
        }
        queue.addLast(one);
    }

    /**
     * @param captains fiche de chaque joueur, par UUID
     * @param lists    listes entières, par nom de champ ; une liste absente n'est pas envoyée
     */
    Report report(JsonObject server, Map<String, JsonObject> captains, Map<String, JsonArray> lists) {
        JsonObject body = new JsonObject();
        body.add("serveur", server);

        Map<String, JsonObject> changed = new LinkedHashMap<>();
        for (Map.Entry<String, JsonObject> one : captains.entrySet()) {
            if (changed.size() < MAX_CAPTAINS
                    && !one.getValue().equals(knownCaptains.get(one.getKey()))) {
                changed.put(one.getKey(), one.getValue());
            }
        }
        put(body, "capitaines", changed.values());

        Map<String, JsonArray> newLists = new HashMap<>(lists);
        newLists.entrySet().removeIf(e -> e.getValue().equals(knownLists.get(e.getKey())));
        newLists.forEach(body::add);

        List<JsonObject> told = List.copyOf(events);
        put(body, "evenements", told);
        List<JsonObject> filed = List.copyOf(files);
        put(body, "dossier", filed);
        List<JsonObject> acted = List.copyOf(actions);
        put(body, "actions", acted);
        List<Integer> answered = results.keySet().stream().limit(MAX_RESULTS).toList();
        put(body, "resultats", answered.stream().map(results::get).toList());
        return new Report(body, told, filed, acted, changed, newLists, answered);
    }

    private static void put(JsonObject body, String name, Iterable<JsonObject> all) {
        JsonArray array = new JsonArray();
        all.forEach(array::add);
        if (!array.isEmpty()) {
            body.add(name, array);
        }
    }

    /** Le rapport est arrivé. Rend les ordres à exécuter, sans ceux qui l'ont déjà été. */
    List<JsonObject> received(Report report, JsonObject answer) {
        report.events().forEach(events::remove);
        report.files().forEach(files::remove);
        report.actions().forEach(actions::remove);
        knownCaptains.putAll(report.captains());
        knownLists.putAll(report.lists());
        report.results().forEach(results::remove);
        if (answer.has("complet") && answer.get("complet").getAsBoolean()) {
            knownCaptains.clear();
            knownLists.clear();
        }

        List<JsonObject> orders = new ArrayList<>();
        if (answer.has("ordres")) {
            for (JsonElement raw : answer.getAsJsonArray("ordres")) {
                JsonObject order = raw.getAsJsonObject();
                int id = order.get("id").getAsInt();
                if (done.containsKey(id)) {
                    results.put(id, done.get(id));
                } else {
                    orders.add(order);
                }
            }
        }
        return orders;
    }

    void answer(int order, boolean success, String message) {
        JsonObject result = new JsonObject();
        result.addProperty("ordre", order);
        result.addProperty("reussi", success);
        result.addProperty("message", message);
        done.put(order, result);
        results.put(order, result);
    }

    boolean waiting() {
        return !events.isEmpty() || !files.isEmpty() || !actions.isEmpty() || !results.isEmpty();
    }
}
