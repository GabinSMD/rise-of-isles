package fr.gabinsimond.waterline.core.repute;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Qui a frappé le premier. Se défendre n'est pas un crime. */
public final class Quarrels {

    /** Sans un coup pendant ce temps, la querelle est close. En ticks. */
    static final long OVER = 10 * 60 * 20;

    private record Pair(UUID low, UUID high) {

        static Pair of(UUID one, UUID other) {
            return one.compareTo(other) < 0 ? new Pair(one, other) : new Pair(other, one);
        }
    }

    private record Quarrel(UUID opener, long last) {}

    private final Map<Pair, Quarrel> quarrels = new HashMap<>();

    /** Un coup vient de porter. */
    public void blow(UUID from, UUID to, long now) {
        if (from.equals(to)) {
            return;
        }
        quarrels.values().removeIf(one -> now - one.last() >= OVER);
        quarrels.merge(Pair.of(from, to), new Quarrel(from, now), (old, fresh) -> new Quarrel(old.opener(), now));
    }

    /** Vrai si, entre ces deux-là, c'est lui qui a commencé. */
    public boolean started(UUID suspect, UUID other, long now) {
        Quarrel one = quarrels.get(Pair.of(suspect, other));
        return one != null && now - one.last() < OVER && one.opener().equals(suspect);
    }

    public void clear() {
        quarrels.clear();
    }
}
