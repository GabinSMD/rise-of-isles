package fr.gabinsimond.waterline.core.conquest;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Une île disputée.
 *
 * @param attacker l'équipage qui prendra l'île
 * @param allies   ceux qui se battent avec lui, sans rien y gagner que la chute du meneur
 * @param progress secondes de blocus, ou secondes au pied du mât pendant la bataille
 * @param idle     secondes de blocus sans aucun navire assaillant
 * @param battleAt heure de la bataille, annoncée ou commencée, en millisecondes
 * @param delayed  vrai si les défenseurs ont déjà manqué un rendez-vous
 */
public record Siege(int attacker, Set<Integer> allies, Stage stage, int progress, int idle,
                    long battleAt, boolean delayed) {

    public enum Stage { BLOCKADE, ANNOUNCED, BATTLE }

    public Siege {
        allies = Set.copyOf(allies);
    }

    static Siege blockade(int attacker) {
        return new Siege(attacker, Set.of(), Stage.BLOCKADE, 0, 0, 0L, false);
    }

    public Set<Integer> side() {
        Set<Integer> side = new LinkedHashSet<>(allies);
        side.add(attacker);
        return side;
    }

    Siege with(int progress, int idle) {
        return new Siege(attacker, allies, stage, progress, idle, battleAt, delayed);
    }

    Siege announced(long at, boolean delayed) {
        return new Siege(attacker, allies, Stage.ANNOUNCED, 0, 0, at, delayed);
    }

    Siege battle(long now) {
        return new Siege(attacker, allies, Stage.BATTLE, 0, 0, now, delayed);
    }

    Siege joinedBy(int crew) {
        Set<Integer> more = new LinkedHashSet<>(allies);
        more.add(crew);
        return new Siege(attacker, more, stage, progress, idle, battleAt, delayed);
    }
}
