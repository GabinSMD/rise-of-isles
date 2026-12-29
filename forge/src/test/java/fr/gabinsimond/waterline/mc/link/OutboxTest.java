package fr.gabinsimond.waterline.mc.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Une coupure ne perd rien et ne fait rien deux fois. */
class OutboxTest {

    private final Outbox outbox = new Outbox();

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private Outbox.Report report(Map<String, JsonObject> captains, Map<String, JsonArray> lists) {
        return outbox.report(new JsonObject(), captains, lists);
    }

    private Outbox.Report report() {
        return report(Map.of(), Map.of());
    }

    @Test
    void repeatsAnEventUntilTheReportArrives() {
        outbox.tell(json("{'id':'a'}"));
        Outbox.Report lost = report();
        outbox.tell(json("{'id':'b'}"));
        Outbox.Report again = report();
        assertEquals(1, lost.events().size());
        assertEquals(2, again.body().getAsJsonArray("evenements").size());

        outbox.tell(json("{'id':'c'}"));
        outbox.received(again, new JsonObject());
        assertEquals(List.of(json("{'id':'c'}")), report().events());
    }

    @Test
    void keepsAPlayersFileOutOfThePublicEvents() {
        outbox.file(json("{'id':'a'}"));
        assertTrue(outbox.waiting());
        Outbox.Report report = report();
        assertFalse(report.body().has("evenements"));
        assertEquals(1, report.body().getAsJsonArray("dossier").size());
        outbox.received(report, new JsonObject());
        assertFalse(outbox.waiting());
    }

    @Test
    void repeatsATeamActionUntilTheReportArrives() {
        outbox.act(json("{'id':'a'}"));
        assertTrue(outbox.waiting());
        report();
        Outbox.Report again = report();
        assertEquals(1, again.body().getAsJsonArray("actions").size());
        outbox.received(again, new JsonObject());
        assertFalse(report().body().has("actions"));
    }

    @Test
    void forgetsTheOldestEventsOfALongOutage() {
        for (int i = 0; i < Outbox.MAX_EVENTS + 3; i++) {
            outbox.tell(json("{'id':'" + i + "'}"));
        }
        assertEquals(Outbox.MAX_EVENTS, report().events().size());
        assertEquals("3", report().events().get(0).get("id").getAsString());
    }

    @Test
    void sendsOnlyWhatChangedAndEverythingWhenAsked() {
        Map<String, JsonObject> captains = Map.of("m", json("{'nom':'Morvan'}"));
        Map<String, JsonArray> lists = Map.of("iles", new JsonArray());
        Outbox.Report first = report(captains, lists);
        assertTrue(first.body().has("capitaines"));
        assertTrue(first.body().has("iles"), "une liste vide se dit : l'île a disparu");

        outbox.received(first, json("{'complet':true}"));
        Outbox.Report second = report(captains, lists);
        assertTrue(second.body().has("capitaines"));

        outbox.received(second, json("{'complet':false}"));
        Outbox.Report third = report(captains, lists);
        assertFalse(third.body().has("capitaines"));
        assertFalse(third.body().has("iles"));
        assertTrue(report(Map.of("m", json("{'nom':'Lia'}")), lists).body().has("capitaines"));
    }

    @Test
    void runsAnOrderOnceEvenWhenItsResultIsLost() {
        JsonObject order = json("{'ordres':[{'id':7,'genre':'annonce'}]}");
        assertEquals(1, outbox.received(report(), order).size());
        outbox.answer(7, true, "Dite.");
        Outbox.Report withResult = report();
        assertEquals(List.of(7), withResult.results());

        // Le résultat est parti, mais la capitainerie redonne l'ordre : elle ne l'a pas noté.
        assertTrue(outbox.received(withResult, order).isEmpty());
        assertEquals(List.of(7), report().results());
        outbox.received(report(), new JsonObject());
        assertFalse(outbox.waiting());
    }

    @Test
    void neverSendsTheKeyInTheClear() {
        assertTrue(HarbourLink.safe("https://capitainerie.example"));
        assertTrue(HarbourLink.safe("http://127.0.0.1:8787"));
        assertFalse(HarbourLink.safe("http://capitainerie.example"));
        assertFalse(HarbourLink.safe("http://localhost.pirate.example"));
    }
}
