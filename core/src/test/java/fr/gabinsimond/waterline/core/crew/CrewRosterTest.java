package fr.gabinsimond.waterline.core.crew;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CrewRosterTest {

    private static final UUID ANNE = new UUID(0, 1);
    private static final UUID JACK = new UUID(0, 2);
    private static final UUID MARY = new UUID(0, 3);

    private final CrewRoster roster = new CrewRoster();

    @Test
    void joining_needs_an_invitation() {
        assertTrue(roster.create(ANNE, "Les Embruns").isEmpty());
        assertTrue(roster.join(JACK, "Les Embruns").isPresent());
        assertTrue(roster.invite(ANNE, JACK).isEmpty());
        assertTrue(roster.join(JACK, "les embruns").isEmpty());
        assertTrue(roster.together(ANNE, JACK));
        assertFalse(roster.together(ANNE, MARY));
        assertTrue(roster.together(MARY, MARY));
    }

    @Test
    void an_invitation_is_listed_until_it_is_used_or_the_crew_dissolves() {
        assertTrue(roster.invitationsOf(JACK).isEmpty());
        roster.create(ANNE, "Les Embruns");
        roster.create(MARY, "Les Cendreux");
        roster.invite(MARY, JACK);
        roster.invite(ANNE, JACK);
        assertEquals(List.of("Les Embruns", "Les Cendreux"),
            roster.invitationsOf(JACK).stream().map(Crew::name).toList());
        roster.leave(MARY);
        assertEquals(List.of("Les Embruns"),
            roster.invitationsOf(JACK).stream().map(Crew::name).toList());
        roster.join(JACK, "Les Embruns");
        assertTrue(roster.invitationsOf(JACK).isEmpty());
    }

    @Test
    void only_the_captain_commands() {
        crewOfTwo();
        assertTrue(roster.invite(JACK, MARY).isPresent());
        assertTrue(roster.expel(JACK, ANNE).isPresent());
        assertTrue(roster.expel(ANNE, ANNE).isPresent());
        assertTrue(roster.expel(ANNE, JACK).isEmpty());
        assertTrue(roster.of(JACK).isEmpty());
    }

    @Test
    void the_captain_names_a_mate_and_takes_it_back() {
        crewOfTwo();
        assertEquals(Role.CAPITAINE, roster.roleOf(ANNE));
        assertEquals(Role.MATELOT, roster.roleOf(JACK));
        assertEquals(Role.CAPITAINE, roster.roleOf(MARY), "seul, on est son propre capitaine");
        assertTrue(roster.appoint(JACK, JACK).isPresent());
        assertTrue(roster.appoint(ANNE, ANNE).isPresent());
        assertTrue(roster.appoint(ANNE, MARY).isPresent());
        assertTrue(roster.appoint(ANNE, JACK).isEmpty());
        assertEquals(Role.QUARTIER_MAITRE, roster.roleOf(JACK));
        roster.invite(ANNE, MARY);
        roster.join(MARY, "Les Embruns");
        assertEquals(Role.QUARTIER_MAITRE, roster.roleOf(JACK), "une arrivée ne change pas les rôles");
        assertTrue(roster.appoint(ANNE, JACK).isEmpty());
        assertEquals(Role.MATELOT, roster.roleOf(JACK));
    }

    @Test
    void mates_are_few_and_lose_the_title_when_they_take_over() {
        crewOfTwo();
        UUID[] more = {MARY, new UUID(0, 4)};
        for (UUID one : more) {
            roster.invite(ANNE, one);
            roster.join(one, "Les Embruns");
        }
        assertTrue(roster.appoint(ANNE, JACK).isEmpty());
        assertTrue(roster.appoint(ANNE, MARY).isEmpty());
        assertTrue(roster.appoint(ANNE, more[1]).isPresent());
        roster.leave(ANNE);
        assertEquals(Role.CAPITAINE, roster.roleOf(JACK));
        assertEquals(List.of(MARY), roster.of(JACK).orElseThrow().mates());
    }

    @Test
    void the_eldest_takes_over_and_the_last_one_dissolves() {
        crewOfTwo();
        roster.leave(ANNE);
        assertEquals(JACK, roster.of(JACK).orElseThrow().captain());
        roster.leave(JACK);
        assertTrue(roster.all().isEmpty());
        assertTrue(roster.leave(JACK).isPresent());
        roster.create(MARY, "Les Embruns");
        assertEquals(2, roster.of(MARY).orElseThrow().id(), "un numéro ne resservira jamais");
    }

    @Test
    void names_are_unique_and_readable() {
        roster.create(ANNE, "Les Embruns");
        assertTrue(roster.create(JACK, "LES EMBRUNS").isPresent());
        assertTrue(roster.create(JACK, "ab").isPresent());
        assertTrue(roster.create(JACK, "§cRouge").isPresent());
        assertTrue(roster.create(JACK, "L'Œil-de-Bœuf").isEmpty());
        assertTrue(roster.create(JACK, "Un autre").isPresent());
    }

    @Test
    void a_crew_has_a_limit() {
        roster.create(ANNE, "Les Embruns");
        for (int i = 1; i < CrewRoster.MAX_MEMBERS; i++) {
            UUID sailor = new UUID(1, i);
            roster.invite(ANNE, sailor);
            assertTrue(roster.join(sailor, "Les Embruns").isEmpty());
        }
        assertTrue(roster.invite(ANNE, MARY).isPresent());
    }

    @Test
    void a_saved_crew_comes_back() {
        crewOfTwo();
        CrewRoster read = new CrewRoster();
        roster.all().forEach(read::restore);
        read.restoreLastId(roster.lastId());
        assertEquals(roster.all(), read.all());
        assertTrue(read.together(ANNE, JACK));
    }

    private void crewOfTwo() {
        roster.create(ANNE, "Les Embruns");
        roster.invite(ANNE, JACK);
        roster.join(JACK, "Les Embruns");
    }
}
