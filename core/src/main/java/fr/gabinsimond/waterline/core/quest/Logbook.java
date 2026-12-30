package fr.gabinsimond.waterline.core.quest;

import fr.gabinsimond.waterline.core.quest.Quest.Stage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/** Où en est un joueur dans ses quêtes. Le contenu des quêtes peut changer d'un démarrage à l'autre : rien ne s'y casse. */
public final class Logbook {

    /** @param counts ce qui est déjà fait, but par but */
    public record Step(int stage, List<Integer> counts) {

        public Step {
            counts = List.copyOf(counts);
        }

        /** Les buts ont pu changer de nombre depuis. */
        public int count(int goal) {
            return goal < counts.size() ? counts.get(goal) : 0;
        }
    }

    private final Map<String, Step> open = new LinkedHashMap<>();
    private final Map<String, Long> done = new LinkedHashMap<>();
    /** Ce qu'il a choisi ou réussi, et dont on se souvient quelle que soit la quête : « serment » vaut « tenu ». */
    private final Map<String, String> marks = new LinkedHashMap<>();
    private String followed = "";

    // ------------------------------------------------------------------ lire

    public Map<String, Step> open() {
        return Collections.unmodifiableMap(open);
    }

    /** Les quêtes finies, et quel jour. */
    public Map<String, Long> done() {
        return Collections.unmodifiableMap(done);
    }

    public Map<String, String> marks() {
        return Collections.unmodifiableMap(marks);
    }

    /** « serment=tenu » : vrai s'il l'a choisi. « serment » seul : vrai quel que soit son choix. « ! » dit le contraire. */
    public boolean recalls(String mark) {
        if (mark.startsWith("!")) {
            return !recalls(mark.substring(1));
        }
        int at = mark.indexOf('=');
        return at < 0 ? marks.containsKey(mark) : mark.substring(at + 1).equals(marks.get(mark.substring(0, at)));
    }

    public String followed() {
        return followed;
    }

    /** L'étape en cours, ou vide si la quête n'est pas en route. */
    public Optional<Stage> stage(Quest quest) {
        Step step = open.get(quest.id());
        return step == null ? Optional.empty()
            : Optional.of(quest.stages().get(Math.min(step.stage(), quest.stages().size() - 1)));
    }

    public int number(Quest quest) {
        return Math.min(open.get(quest.id()).stage(), quest.stages().size() - 1);
    }

    /** Vrai si on peut la lui proposer. */
    public boolean mayStart(Quest quest, long today) {
        Long day = done.get(quest.id());
        return !open.containsKey(quest.id()) && done.keySet().containsAll(quest.after())
            && (day == null || quest.daily() && today > day);
    }

    /** Ce qui reste d'un but de l'étape en cours. */
    public int left(Quest quest, int goal) {
        return stage(quest).map(now -> goal < now.goals().size()
            ? Math.max(0, now.goals().get(goal) - open.get(quest.id()).count(goal)) : 0).orElse(0);
    }

    // ------------------------------------------------------------------ avancer

    /** La conversation d'ouverture est finie. @return vrai si la quête s'arrêtait là */
    public boolean accept(Quest quest, long today) {
        if (!mayStart(quest, today)) {
            return false;
        }
        open.put(quest.id(), new Step(0, List.of()));
        followed = quest.id();
        return advance(quest, today);
    }

    /** L'étape en cours est faite. @return vrai si c'était la dernière */
    public boolean advance(Quest quest, long today) {
        if (!open.containsKey(quest.id())) {
            return false;
        }
        int next = number(quest) + 1;
        if (next < quest.stages().size()) {
            open.put(quest.id(), new Step(next, List.of()));
            followed = quest.id();
            return false;
        }
        open.remove(quest.id());
        done.put(quest.id(), today);
        if (followed.equals(quest.id())) {
            followed = open.isEmpty() ? "" : open.keySet().iterator().next();
        }
        return true;
    }

    /** Un de plus. @return vrai si tous les buts de l'étape sont atteints */
    public boolean count(Quest quest, int goal) {
        if (left(quest, goal) == 0) {
            return false;
        }
        List<Integer> goals = stage(quest).orElseThrow().goals();
        Step step = open.get(quest.id());
        List<Integer> counts = new ArrayList<>();
        for (int i = 0; i < goals.size(); i++) {
            counts.add(step.count(i) + (i == goal ? 1 : 0));
        }
        open.put(quest.id(), new Step(number(quest), counts));
        return IntStream.range(0, goals.size()).allMatch(i -> left(quest, i) == 0);
    }

    /** Retient « serment=tenu ». Un nouveau choix remplace l'ancien. @return faux s'il le savait déjà */
    public boolean mark(String mark) {
        int at = mark.indexOf('=');
        if (at < 1) {
            throw new IllegalArgumentException("« " + mark + " » devrait s'écrire « nom=valeur »");
        }
        String value = mark.substring(at + 1);
        return !value.equals(marks.put(mark.substring(0, at), value));
    }

    /** @return faux si la quête n'est pas en route */
    public boolean follow(String quest) {
        if (!quest.isEmpty() && !open.containsKey(quest)) {
            return false;
        }
        followed = quest;
        return true;
    }

    /** Y renonce : on pourra la reprendre du début. */
    public boolean drop(String quest) {
        if (open.remove(quest) == null) {
            return false;
        }
        if (followed.equals(quest)) {
            followed = "";
        }
        return true;
    }

    // ------------------------------------------------------------------ relire la sauvegarde

    public static Logbook of(Map<String, Step> open, Map<String, Long> done, Map<String, String> marks,
                             String followed) {
        Logbook log = new Logbook();
        log.open.putAll(open);
        log.done.putAll(done);
        log.marks.putAll(marks);
        log.follow(followed);
        return log;
    }
}
