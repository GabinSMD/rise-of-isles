package fr.gabinsimond.waterline.core.conquest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.conquest.Conquest.Rank;
import fr.gabinsimond.waterline.core.conquest.Siege.Stage;
import fr.gabinsimond.waterline.core.season.Deed;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConquestTest {

    private static final int REDS = 1;
    private static final int BLUES = 2;
    private static final int GREENS = 3;
    private static final long HOUR = 3_600_000L;
    private static final long WEEK = 7 * 24 * HOUR;

    /** Un samedi à 18 h, heure de Paris : trois heures avant la bataille du soir. */
    private static final long START =
        ZonedDateTime.parse("2027-01-09T18:00:00+01:00[Europe/Paris]").toInstant().toEpochMilli();

    private final Conquest conquest =
        new Conquest(id -> Map.of(1, "Les Rouges", 2, "Les Bleus", 3, "Les Verts").get(id),
            id -> List.of("Capitaine " + id, "Marin"));
    private final List<News> news = new ArrayList<>();
    private long now = START;

    @BeforeEach
    void isles() {
        for (int i = 1; i <= 7; i++) {
            conquest.declare(new Isle("ile-" + i, "Île " + i, i * 1000, 0, 100));
        }
    }

    private static Presence there(Set<Integer> online, Map<Integer, Integer> ships,
                                  Map<Integer, Integer> mast) {
        return new Presence(online, ships, mast);
    }

    private static final Presence NOBODY = there(Set.of(), Map.of(), Map.of());

    private Optional<String> hoist(int crew, int isle, Presence here) {
        return conquest.hoist(crew, "ile-" + isle, here, now, news);
    }

    private void run(int seconds, Presence here) {
        for (int i = 0; i < seconds; i++) {
            now += 1000;
            news.addAll(conquest.tick(now, isle -> here));
        }
    }

    private void redsHold(int count) {
        for (int i = 1; i <= count; i++) {
            assertEquals(Optional.empty(), hoist(REDS, i, NOBODY));
            now += 1000;
        }
    }

    private Siege siege() {
        return conquest.siegeOf("ile-1").orElseThrow();
    }

    /** Les Bleus bloquent l'île 1 jusqu'à l'annonce de la bataille. */
    private void announced() {
        redsHold(1);
        Presence blockade = there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of(BLUES, 1));
        assertEquals(Optional.empty(), hoist(BLUES, 1, blockade));
        run(10 * 60, blockade);
        assertEquals(Stage.ANNOUNCED, siege().stage());
    }

    private void battle() {
        announced();
        now = siege().battleAt();
        run(1, there(Set.of(REDS, BLUES), Map.of(), Map.of()));
        assertEquals(Stage.BATTLE, siege().stage());
    }

    @Test
    void onlyTheTwoSidesOfASiegeAreAtWar() {
        assertFalse(conquest.atWar(REDS, BLUES));
        announced();
        assertTrue(conquest.atWar(REDS, BLUES));
        assertTrue(conquest.atWar(BLUES, REDS));
        assertFalse(conquest.atWar(REDS, GREENS));
    }

    @Test
    void uneIleLibreSePrendEnHissantSonPavillon() {
        redsHold(1);
        assertEquals(REDS, conquest.holdOf("ile-1").orElseThrow().crew());
        assertEquals("Île 1 prise par Les Rouges.", news.get(0).text());
        assertEquals("ile-prise", news.get(0).kind().id());
    }

    @Test
    void onNePrendPasUneIleLibreSousLeNezDUnAutre() {
        assertTrue(hoist(REDS, 1, there(Set.of(REDS, BLUES), Map.of(),
            Map.of(REDS, 1, BLUES, 1))).isPresent());
    }

    @Test
    void onNAttaquePasDesAbsents() {
        redsHold(1);
        assertTrue(hoist(BLUES, 1, there(Set.of(BLUES), Map.of(BLUES, 2), Map.of()))
            .orElseThrow().contains("absents"));
    }

    @Test
    void unBlocusDemandeUnNavire() {
        redsHold(1);
        assertTrue(hoist(BLUES, 1, there(Set.of(REDS, BLUES), Map.of(), Map.of())).isPresent());
    }

    @Test
    void leBlocusAnnonceLaBatailleDuSoir() {
        announced();
        assertEquals(ZonedDateTime.parse("2027-01-09T21:00:00+01:00[Europe/Paris]").toInstant()
            .toEpochMilli(), siege().battleAt());
        assertTrue(news.get(news.size() - 1).text().contains("aujourd'hui à 21 h 00"));
        assertEquals(siege().battleAt(), news.get(news.size() - 1).rendezvous());
    }

    @Test
    void unBlocusTropTardifVautPourLeLendemain() {
        now = START + 2 * HOUR; // 20 h : moins de deux heures de préavis
        announced();
        assertEquals(ZonedDateTime.parse("2027-01-10T21:00:00+01:00[Europe/Paris]").toInstant()
            .toEpochMilli(), siege().battleAt());
    }

    @Test
    void unDefenseurQuiSortSuspendLeBlocusSansLAnnuler() {
        redsHold(1);
        Presence alone = there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of());
        hoist(BLUES, 1, alone);
        run(60, alone);
        run(60, there(Set.of(REDS, BLUES), Map.of(REDS, 1, BLUES, 1), Map.of()));
        assertEquals(60, siege().progress());
    }

    @Test
    void leBlocusEstLeveQuandLesNaviresPartent() {
        redsHold(1);
        hoist(BLUES, 1, there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of()));
        run(Conquest.BLOCKADE_PATIENCE, there(Set.of(REDS, BLUES), Map.of(), Map.of()));
        assertTrue(conquest.siegeOf("ile-1").isEmpty());
    }

    @Test
    void tenirLePiedDuMatDonneLIle() {
        battle();
        run(119, there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of(BLUES, 2)));
        assertEquals(REDS, conquest.holdOf("ile-1").orElseThrow().crew());
        run(1, there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of(BLUES, 2)));
        assertEquals(BLUES, conquest.holdOf("ile-1").orElseThrow().crew());
        assertEquals("Île 1 prise par Les Bleus, perdue par Les Rouges.", news.get(news.size() - 1).text());
    }

    @Test
    void unSeulDefenseurAuMatBloqueLaPrise() {
        battle();
        run(300, there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of(BLUES, 4, REDS, 1)));
        assertEquals(0, siege().progress());
    }

    @Test
    void amenerPlusDeNaviresNeSertARien() {
        battle();
        run(300, there(Set.of(REDS, BLUES), Map.of(BLUES, 3, REDS, 2), Map.of(BLUES, 2)));
        assertEquals(0, siege().progress());
        run(120, there(Set.of(REDS, BLUES), Map.of(BLUES, 2, REDS, 2), Map.of(BLUES, 2)));
        assertEquals(BLUES, conquest.holdOf("ile-1").orElseThrow().crew());
    }

    @Test
    void vingtMinutesSuffisentAuxDefenseursEtOuvrentUneTreve() {
        battle();
        run(20 * 60, there(Set.of(REDS, BLUES), Map.of(), Map.of()));
        assertTrue(conquest.siegeOf("ile-1").isEmpty());
        assertTrue(hoist(BLUES, 1, there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of()))
            .orElseThrow().contains("Trêve"));
    }

    @Test
    void uneBatailleSansDefenseursEstRemiseUneSeuleFois() {
        announced();
        long first = siege().battleAt();
        now = first;
        Presence attackersOnly = there(Set.of(BLUES), Map.of(BLUES, 1), Map.of(BLUES, 1));
        run(1, attackersOnly);
        assertEquals(first + 24 * HOUR, siege().battleAt());
        assertEquals(siege().battleAt(), news.get(news.size() - 1).rendezvous());
        now = siege().battleAt();
        run(1, attackersOnly);
        assertEquals(BLUES, conquest.holdOf("ile-1").orElseThrow().crew());
    }

    @Test
    void sansAssaillantsLIleResteAQuiLaTient() {
        announced();
        now = siege().battleAt();
        run(1, there(Set.of(REDS), Map.of(), Map.of()));
        assertTrue(conquest.siegeOf("ile-1").isEmpty());
        assertEquals(REDS, conquest.holdOf("ile-1").orElseThrow().crew());
    }

    @Test
    void onNeSAllieQueContreLeMeneur() {
        redsHold(4);
        Presence blues = there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of());
        Presence greens = there(Set.of(REDS, GREENS), Map.of(GREENS, 1), Map.of());
        hoist(BLUES, 1, blues);
        assertTrue(hoist(GREENS, 1, greens).isPresent());
        hoist(REDS, 5, NOBODY);
        assertEquals(Optional.empty(), hoist(GREENS, 1, greens));
        assertEquals(Set.of(BLUES, GREENS), siege().side());
    }

    @Test
    void auDelaDeQuatreIlesIlFautRavitailler() {
        redsHold(6);
        assertEquals(0, conquest.owed("ile-4"));
        assertEquals(4, conquest.owed("ile-5"));
        assertEquals(5, conquest.owed("ile-6"));
        assertEquals(9, conquest.owed(REDS));
        conquest.deliver("ile-5", 4);
        conquest.deliver("ile-6", 5);
        assertEquals(0, conquest.owed(REDS));
        now = START + WEEK + 2000;
        run(1, NOBODY);
        assertEquals(6, conquest.held(REDS));
        assertEquals(9, conquest.owed(REDS));
    }

    @Test
    void chaqueIleEnPlusSeRavitailleSurPlace() {
        redsHold(6);
        conquest.deliver("ile-6", 30);
        now = START + WEEK + 2000;
        run(1, NOBODY);
        assertTrue(conquest.holdOf("ile-5").isEmpty());
        assertEquals(REDS, conquest.holdOf("ile-6").orElseThrow().crew());
        assertEquals("Île 5, mal ravitaillée, perdue par Les Rouges.", news.get(news.size() - 1).text());
    }

    /** La mer est sans fin : ramasser cent îles vides ne donne pas la couronne. */
    @Test
    void uneRafleDeDerniereHeureNeCouronnePersonne() {
        for (int i = 1; i <= 6; i++) {
            hoist(BLUES, i, NOBODY);
            now += 1000;
        }
        now = conquest.seasonEnd() - HOUR;
        conquest.deliver("ile-5", 4);
        conquest.deliver("ile-6", 5);
        // La semaine passe avant : les Bleus doivent livrer pour garder leurs six îles.
        for (int i = 100; i < 200; i++) {
            conquest.declare(new Isle("ile-" + i, "Île " + i, i * 1000, 0, 100));
            hoist(REDS, i, NOBODY);
        }
        assertEquals(REDS, conquest.ranking().get(0).crew());
        now += HOUR;
        run(1, NOBODY);
        assertEquals(List.of(new Conquest.Crown(1, "Les Bleus", 6, BLUES, now, List.of("Capitaine 2", "Marin"))), conquest.crowns());
        assertTrue(news.stream().anyMatch(n -> n.text()
            .equals("96 îles mal ravitaillées, perdues par Les Rouges.")));
    }

    @Test
    void uneIleProduitUnPeuEtPlafonne() {
        redsHold(1);
        long taken = conquest.holdOf("ile-1").orElseThrow().since();
        assertEquals(10, conquest.yieldOf("ile-1", taken + 24 * HOUR));
        assertEquals(30, conquest.yieldOf("ile-1", taken + 30 * 24 * HOUR));
        assertEquals(30, conquest.collect("ile-1", taken + 30 * 24 * HOUR));
        assertEquals(0, conquest.yieldOf("ile-1", taken + 30 * 24 * HOUR));
    }

    @Test
    void laPrimeNePorteQueSurLeMeneurEtUneFoisParJour() {
        redsHold(4);
        assertEquals(0, conquest.bounty(REDS, now));
        hoist(REDS, 5, NOBODY);
        hoist(REDS, 6, NOBODY);
        assertEquals(0, conquest.bounty(BLUES, now));
        assertEquals(100, conquest.bounty(REDS, now));
        assertEquals(0, conquest.bounty(REDS, now + HOUR));
        assertEquals(100, conquest.bounty(REDS, now + 24 * HOUR));
    }

    @Test
    void aHuitSemainesLePremierEstCouronneEtToutSeLibere() {
        redsHold(2);
        hoist(BLUES, 3, NOBODY);
        assertEquals(List.of(new Rank(REDS, 2), new Rank(BLUES, 1)), conquest.ranking());
        now = conquest.seasonEnd();
        run(1, NOBODY);
        assertEquals(List.of(new Conquest.Crown(1, "Les Rouges", 2, REDS, now, List.of("Capitaine 1", "Marin"))), conquest.crowns());
        assertEquals(2, conquest.season());
        assertTrue(conquest.ranking().isEmpty());
        assertEquals(News.Kind.COURONNE, news.get(news.size() - 1).kind());
    }

    @Test
    void aEgaliteLePremierArrivePasseDevant() {
        hoist(BLUES, 1, NOBODY);
        now += 1000;
        hoist(REDS, 2, NOBODY);
        assertEquals(BLUES, conquest.ranking().get(0).crew());
    }

    @Test
    void uneLoiParSemaineEtParLeMeneur() {
        redsHold(1);
        assertTrue(conquest.proclaim(BLUES, "Pas de voiles noires", now, news).isPresent());
        assertEquals(Optional.empty(), conquest.proclaim(REDS, "Pas de voiles noires", now, news));
        assertTrue(conquest.proclaim(REDS, "Autre chose", now, news).isPresent());
        assertEquals(Optional.empty(), conquest.proclaim(REDS, "Autre chose", now + WEEK, news));
    }

    @Test
    void lEtatSeRelitTelQuel() {
        announced();
        conquest.deliver("ile-1", 3);
        Conquest again = new Conquest(id -> "x", id -> List.of());
        again.restore(conquest.remember());
        assertEquals(conquest.remember(), again.remember());
        assertFalse(again.remember().sieges().isEmpty());
    }

    @Test
    void unEquipageDissousRendSesIles() {
        redsHold(2);
        assertTrue(conquest.retainCrews(Set.of(BLUES)));
        assertTrue(conquest.ranking().isEmpty());
        assertFalse(conquest.retainCrews(Set.of(BLUES)));
    }

    // ------------------------------------------------------------------ la fin d'une saison

    private List<String> told(News.Kind kind) {
        return news.stream().filter(n -> n.kind() == kind).map(News::text).toList();
    }

    @Test
    void aSeasonEndsOnABattleEvening() {
        hoist(REDS, 1, NOBODY); // un samedi à 18 h
        assertEquals(ZonedDateTime.parse("2027-03-06T21:00:00+01:00[Europe/Paris]").toInstant()
            .toEpochMilli(), conquest.seasonEnd());
        assertEquals("le 6 mars à 21 h 00", conquest.when(conquest.seasonEnd(), now));
    }

    @Test
    void theEndIsAnnouncedThreeTimes() {
        redsHold(2);
        long end = conquest.seasonEnd();
        for (long left : new long[] {8 * 24, 7 * 24, 6 * 24, 24, 20, 1}) {
            now = end - left * HOUR;
            run(1, NOBODY);
        }
        List<String> told = told(News.Kind.SAISON);
        assertEquals(3, told.size(), told::toString);
        assertEquals("La saison 1 finit le 6 mars à 21 h 00.", told.get(0));
        assertTrue(told.get(1).contains("demain à 21 h 00. Ensuite les îles se libèrent"), told.get(1));
        assertTrue(told.get(2).endsWith("En tête : Les Rouges, 2 îles."), told.get(2));
    }

    @Test
    void islesRestBetweenTwoSeasons() {
        redsHold(1);
        now = conquest.seasonEnd();
        run(1, NOBODY);
        assertTrue(hoist(BLUES, 1, NOBODY).orElseThrow().contains("La saison 2 s'ouvre demain à 21 h 00"));
        now += 24 * HOUR;
        run(1, NOBODY);
        assertEquals("La saison 2 est ouverte : toutes les îles sont à prendre.",
            news.get(news.size() - 1).text());
        assertEquals(Optional.empty(), hoist(BLUES, 1, NOBODY));
    }

    @Test
    void theCrownWaitsForTheLastBattle() {
        redsHold(1);
        now = conquest.seasonEnd() - 24 * HOUR;
        Presence blockade = there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of(BLUES, 1));
        assertEquals(Optional.empty(), hoist(BLUES, 1, blockade));
        run(10 * 60, blockade);
        assertEquals(conquest.seasonEnd(), siege().battleAt());
        now = conquest.seasonEnd() - 1000;
        // Les Rouges se cachent : le dernier soir, cela ne remet rien au lendemain.
        Presence hiding = there(Set.of(BLUES), Map.of(BLUES, 1), Map.of(BLUES, 1));
        run(1, hiding);
        assertEquals(Stage.BATTLE, siege().stage());
        assertTrue(conquest.crowns().isEmpty());
        assertTrue(hoist(GREENS, 2, NOBODY).isPresent(), "aucune île libre à rafler pendant ce temps");
        run(Rules.defaults().holdSeconds(), hiding);
        assertEquals("Les Bleus", conquest.crowns().get(0).crew());
    }

    @Test
    void noBlockadeOnceItsBattleWouldComeTooLate() {
        redsHold(1);
        now = conquest.seasonEnd() - HOUR;
        assertTrue(hoist(BLUES, 1, there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of()))
            .orElseThrow().contains("Trop tard"));
    }

    @Test
    void aBlockadeTheEndCatchesUpWithIsLifted() {
        redsHold(1);
        now = conquest.seasonEnd() - 2 * HOUR - 10 * 60_000;
        Presence both = there(Set.of(REDS, BLUES), Map.of(BLUES, 1, REDS, 1), Map.of());
        assertEquals(Optional.empty(), hoist(BLUES, 1, both));
        run(60, both); // un défenseur le suspend une minute : c'est une de trop
        run(10 * 60, there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of()));
        assertTrue(conquest.siegeOf("ile-1").isEmpty());
        assertTrue(news.get(news.size() - 1).text().contains("la saison finit avant la bataille"));
    }

    @Test
    void aCrowningCanBeUndoneUntilTheNextSeasonStarts() {
        redsHold(3);
        conquest.deliver("ile-1", 2);
        Conquest.Memory before = conquest.remember();
        conquest.crown(now, news);
        Conquest again = new Conquest(id -> "x", id -> List.of());
        again.restore(conquest.remember(), conquest.closed());
        assertEquals(Optional.empty(), again.uncrown(now + HOUR, news));
        assertEquals(before, again.remember());
        assertTrue(again.uncrown(now + HOUR, news).isPresent());

        now += 24 * HOUR;
        assertEquals(Optional.empty(), hoist(BLUES, 1, NOBODY));
        assertTrue(conquest.uncrown(now, news).isPresent());
    }

    @Test
    void aSeasonThatRanItsCourseIsNotResumed() {
        redsHold(1);
        now = conquest.seasonEnd();
        run(1, NOBODY);
        assertTrue(conquest.uncrown(now, news).orElseThrow().contains("semainesParSaison"));
        assertEquals(1, conquest.crowns().size());
    }

    // ------------------------------------------------------------------ protéger et revenir en arrière

    private static final Presence BOTH_AT_SEA =
        there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of(BLUES, 1));

    /** Les Rouges tiennent l'île 1, les Bleus l'attaquent et la bataille commence. */
    private void redsUnderAttack() {
        hoist(REDS, 1, NOBODY);
        now += HOUR;
        assertEquals(Optional.empty(), hoist(BLUES, 1, BOTH_AT_SEA));
        conquest.hasten("ile-1", now);
        run(1, BOTH_AT_SEA);
        assertEquals(Stage.BATTLE, conquest.siegeOf("ile-1").orElseThrow().stage());
    }

    @Test
    void onlyABattleOpensAnIsleToItsAttackers() {
        assertTrue(conquest.atHome("ile-1", 0), "une île libre est à tout le monde");
        hoist(REDS, 1, NOBODY);
        assertTrue(conquest.atHome("ile-1", REDS));
        assertFalse(conquest.atHome("ile-1", BLUES));
        now += HOUR;
        hoist(BLUES, 1, BOTH_AT_SEA);
        assertFalse(conquest.fights("ile-1", BLUES), "un blocus n'ouvre rien");
        conquest.hasten("ile-1", now);
        assertFalse(conquest.fights("ile-1", BLUES), "un rendez-vous non plus");
        run(1, BOTH_AT_SEA);
        assertTrue(conquest.fights("ile-1", BLUES));
        assertTrue(conquest.fights("ile-1", REDS));
        assertFalse(conquest.fights("ile-1", GREENS));
        assertFalse(conquest.fights("ile-1", 0));
    }

    @Test
    void watersStopAtTheBlock() {
        assertEquals("ile-1", conquest.covering(1099, 0).id());
        assertEquals(null, conquest.covering(1100, 0));
    }

    @Test
    void annullingAnAssaultGivesTheIsleBack() {
        redsUnderAttack();
        long began = now;
        Conquest.Hold before = conquest.holdOf("ile-1").orElseThrow();
        run(Rules.defaults().holdSeconds(), BOTH_AT_SEA);
        assertEquals(BLUES, conquest.holdOf("ile-1").orElseThrow().crew());
        Conquest.Assault assault = conquest.lastAssault("ile-1").orElseThrow();
        assertTrue(assault.won());
        assertEquals(began, assault.start());
        assertEquals(now, assault.end());

        now += HOUR;
        assertEquals(Optional.empty(), conquest.annul("ile-1", now, news));
        Conquest.Hold after = conquest.holdOf("ile-1").orElseThrow();
        assertEquals(REDS, after.crew());
        assertEquals(before.since(), after.since(), "son ancienneté compte pour le ravitaillement");
        assertTrue(after.truce() > now);
        assertTrue(news.get(news.size() - 1).text().contains("revient à Les Rouges"));
    }

    @Test
    void annullingARunningBattleStopsIt() {
        redsUnderAttack();
        assertEquals(Optional.empty(), conquest.annul("ile-1", now, news));
        assertTrue(conquest.siegeOf("ile-1").isEmpty());
        assertTrue(conquest.lastAssault("ile-1").orElseThrow().over());
        assertEquals(REDS, conquest.holdOf("ile-1").orElseThrow().crew());
    }

    @Test
    void annullingLeavesAlonePeopleWhoCameAfter() {
        redsUnderAttack();
        run(Rules.defaults().holdSeconds(), BOTH_AT_SEA);
        conquest.crown(now, news);
        now += 24 * HOUR;
        hoist(GREENS, 1, NOBODY);
        assertEquals(Optional.empty(), conquest.annul("ile-1", now, news));
        assertEquals(GREENS, conquest.holdOf("ile-1").orElseThrow().crew());
        assertTrue(conquest.annul("ile-2", now, news).isPresent(), "rien à annuler là-bas");
    }

    @Test
    void anAssaultSurvivesARestart() {
        redsUnderAttack();
        Conquest again = new Conquest(id -> "", id -> List.of());
        again.restore(conquest.remember());
        assertEquals(conquest.lastAssault("ile-1"), again.lastAssault("ile-1"));
    }

    @Test
    void aBattleCutShortStillEnds() {
        redsUnderAttack();
        conquest.retainCrews(Set.of(REDS));
        run(1, NOBODY);
        assertTrue(conquest.lastAssault("ile-1").orElseThrow().over());
    }

    @Test
    void featsOfArmsAreCreditedOnce() {
        battle();
        assertEquals(List.of(new Conquest.Feat(REDS, "ile-1", Deed.ILE, 1)), conquest.feats());
        assertEquals(List.of(), conquest.feats());
        run(120, there(Set.of(REDS, BLUES), Map.of(BLUES, 1), Map.of(BLUES, 1)));
        assertEquals(List.of(new Conquest.Feat(BLUES, "ile-1", Deed.BATAILLE, 1)), conquest.feats());
    }

    @Test
    void holdingOutIsAFeatToo() {
        battle();
        conquest.feats();
        run(20 * 60 + 1, there(Set.of(REDS, BLUES), Map.of(), Map.of(REDS, 1)));
        assertEquals(List.of(new Conquest.Feat(REDS, "ile-1", Deed.DEFENSE, 1)), conquest.feats());
    }
}
