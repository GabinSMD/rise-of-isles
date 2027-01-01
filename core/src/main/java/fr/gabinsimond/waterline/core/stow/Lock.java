package fr.gabinsimond.waterline.core.stow;

import java.util.UUID;

/**
 * La serrure d'un coffre d'équipage, quand un étranger s'y attaque. Il la force en restant devant, puis le coffre bâille
 * un moment pour tout le monde. Le temps se compte en ticks du monde.
 */
public final class Lock {

    private UUID thief;
    private long since;
    private long gapingUntil;

    /** Vrai tant que la serrure forcée n'a pas été remise. */
    public boolean gaping(long now) {
        return now < gapingUntil;
    }

    /** Vrai si l'attaque commence. Faux si ce voleur y est déjà, ou si un autre le devance. */
    public boolean attack(UUID by, long now) {
        if (thief != null || gaping(now)) {
            return false;
        }
        thief = by;
        since = now;
        return true;
    }

    /** Qui la force en ce moment, ou {@code null}. */
    public UUID thief() {
        return thief;
    }

    public void release() {
        thief = null;
    }

    /** De 0 à 1, où en est le voleur. */
    public double progress(long now, int needed) {
        return thief == null ? 0 : needed <= 0 ? 1 : Math.min(1, (now - since) / (double) needed);
    }

    /** La serrure a cédé. */
    public void burst(long now, int gaping) {
        thief = null;
        gapingUntil = now + gaping;
    }
}
