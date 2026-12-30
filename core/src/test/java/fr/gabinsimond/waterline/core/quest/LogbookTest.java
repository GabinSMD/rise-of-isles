package fr.gabinsimond.waterline.core.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.quest.Logbook.Step;
import fr.gabinsimond.waterline.core.quest.Quest.Kind;
import fr.gabinsimond.waterline.core.quest.Quest.Stage;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LogbookTest {

    private static final Stage ASK = new Stage(Kind.PARLER, "Marin", List.of());
    private static final Quest HUNT = new Quest("chasse", "La chasse", List.of(),
        List.of(ASK, new Stage(Kind.CHASSER, "", List.of(2, 1)), ASK), false, true);
    private static final Quest NEXT = new Quest("suite", "La suite", List.of("chasse"), List.of(ASK, ASK), true, false);

    private final Logbook log = new Logbook();

    @Test
    void uneQueteVaDeSaPropositionASaFin() {
        assertFalse(log.accept(HUNT, 5));
        assertEquals("chasse", log.followed());
        assertEquals(Kind.CHASSER, log.stage(HUNT).orElseThrow().kind());
        assertFalse(log.count(HUNT, 0));
        assertFalse(log.count(HUNT, 1));
        assertFalse(log.count(HUNT, 1), "un but atteint ne compte plus");
        assertEquals(1, log.left(HUNT, 0));
        assertTrue(log.count(HUNT, 0));
        assertFalse(log.advance(HUNT, 5));
        assertTrue(log.advance(HUNT, 5));
        assertTrue(log.open().isEmpty());
        assertEquals("", log.followed());
    }

    @Test
    void onAttendDAvoirFiniCeQuiPrecede() {
        assertFalse(log.mayStart(NEXT, 5));
        assertFalse(log.accept(NEXT, 5));
        finish(5);
        assertTrue(log.mayStart(NEXT, 5));
        log.accept(NEXT, 5);
        log.advance(NEXT, 5);
        assertFalse(log.mayStart(NEXT, 900), "l'histoire ne se rejoue pas");
    }

    @Test
    void uneQueteDuJourSeRefaitLeLendemain() {
        finish(5);
        assertFalse(log.mayStart(HUNT, 5));
        assertTrue(log.mayStart(HUNT, 6));
        log.accept(HUNT, 6);
        assertTrue(log.mayStart(NEXT, 6), "la refaire ne referme pas ce qu'elle a ouvert");
    }

    @Test
    void renoncerPermetDeRecommencer() {
        log.accept(HUNT, 5);
        assertTrue(log.drop("chasse"));
        assertFalse(log.drop("chasse"));
        assertTrue(log.mayStart(HUNT, 5));
        assertFalse(log.follow("chasse"));
    }

    @Test
    void unFichierQuiChangeNeCasseRien() {
        Logbook old = Logbook.of(Map.of("chasse", new Step(9, List.of(4)), "disparue", new Step(1, List.of())),
            Map.of(), Map.of(), "chasse");
        assertEquals(ASK, old.stage(HUNT).orElseThrow());
        assertTrue(old.advance(HUNT, 1));
        assertEquals("disparue", old.followed());
        Logbook grown = Logbook.of(Map.of("chasse", new Step(1, List.of(2))), Map.of(), Map.of(), "");
        assertEquals(1, grown.left(HUNT, 1));
        assertTrue(grown.count(HUNT, 1));
    }

    @Test
    void unChoixSeRetientEtSeRemplace() {
        assertFalse(log.recalls("serment"));
        assertTrue(log.recalls("!serment=tenu"));
        assertTrue(log.mark("serment=tenu"));
        assertFalse(log.mark("serment=tenu"), "déjà su");
        assertTrue(log.recalls("serment"));
        assertTrue(log.recalls("serment=tenu"));
        assertTrue(log.mark("serment=rompu"));
        assertFalse(log.recalls("serment=tenu"));
        log.accept(HUNT, 5);
        log.drop("chasse");
        assertTrue(log.recalls("serment=rompu"), "renoncer n'efface pas ce qu'on a choisi");
        assertThrows(IllegalArgumentException.class, () -> log.mark("serment"));
    }

    @Test
    void uneQueteSOuvreParQuelquUn() {
        assertThrows(IllegalArgumentException.class, () -> new Quest("x", "X", List.of(), List.of(), false, false));
        assertThrows(IllegalArgumentException.class, () -> new Stage(Kind.CHASSER, "", List.of(0)));
    }

    private void finish(long day) {
        log.accept(HUNT, day);
        log.advance(HUNT, day);
        assertTrue(log.advance(HUNT, day));
    }
}
