package fr.gabinsimond.waterline.core.lookout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Ce que les phares ont vu. Rien n'en sort avant un délai : on apprend où un navire était, jamais où il est.
 * Les instants sont en millisecondes.
 */
public final class SightingLog {

    /** Un navire que le phare n'a plus vu depuis ce temps fait un nouveau passage quand il revient. */
    static final long GAP = 180_000;

    /** D'une note à la suivante, pour un même navire et un même phare. */
    static final long PACE = 20_000;

    /**
     * @param post    le phare
     * @param what    « Grand navire », « Pirate »…
     * @param flag    le nom de son équipage, ou vide si le phare ne l'a pas reconnu
     * @param crew    son numéro, ou zéro
     * @param heading son cap, 0 au nord et 90 à l'est, ou −1 si on ne sait pas
     */
    public record Sighting(String post, long ship, long at, int x, int z, int heading, String what, String flag, int crew) {}

    private record Passage(String post, long ship) {}

    private static final class Trail {
        /** La première note de ce passage. */
        long began;
        long last;
        long noted;
        boolean told;
        final List<Sighting> notes = new ArrayList<>();
    }

    private final Map<Passage, Trail> trails = new HashMap<>();

    /** @return vrai si ce navire commence un passage devant ce phare */
    public boolean see(Sighting seen) {
        Trail trail = trails.computeIfAbsent(new Passage(seen.post, seen.ship), key -> new Trail());
        boolean fresh = trail.notes.isEmpty() || seen.at - trail.last > GAP;
        if (fresh) {
            trail.told = false;
            trail.began = seen.at;
        }
        trail.last = seen.at;
        if (fresh || seen.at - trail.noted >= PACE) {
            trail.noted = seen.at;
            trail.notes.add(seen);
        }
        return fresh;
    }

    /** Les passages dont la première note vient d'arriver à terre, une fois chacun : leur note la plus récente. */
    public List<Sighting> arrived(long now, long delay) {
        List<Sighting> news = new ArrayList<>();
        for (Trail trail : trails.values()) {
            if (!trail.told) {
                latest(trail, now - delay).filter(one -> one.at >= trail.began).ifPresent(one -> {
                    trail.told = true;
                    news.add(one);
                });
            }
        }
        return news;
    }

    private static Optional<Sighting> latest(Trail trail, long until) {
        Sighting found = null;
        for (Sighting one : trail.notes) {
            if (one.at <= until) {
                found = one;
            }
        }
        return Optional.ofNullable(found);
    }

    /** La dernière note arrivée à terre de chaque navire, parmi les phares que l'on consulte. */
    public List<Sighting> shown(long now, long delay, Predicate<String> posts) {
        Map<Long, Sighting> last = new HashMap<>();
        trails.forEach((key, trail) -> {
            if (posts.test(key.post)) {
                latest(trail, now - delay).ifPresent(one ->
                    last.merge(key.ship, one, (a, b) -> a.at >= b.at ? a : b));
            }
        });
        return last.values().stream().sorted((a, b) -> Long.compare(b.at, a.at)).toList();
    }

    /** Efface ce qui est plus vieux que {@code age}. */
    public void forget(long now, long age) {
        for (Iterator<Trail> all = trails.values().iterator(); all.hasNext();) {
            Trail trail = all.next();
            trail.notes.removeIf(one -> now - one.at > age);
            if (trail.notes.isEmpty()) {
                all.remove();
            }
        }
    }

    public void clear() {
        trails.clear();
    }
}
