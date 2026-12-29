package fr.gabinsimond.waterline.core.tavern;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les avis de recherche. Chaque mise s'ajoute aux autres sur la même tête, et tout part d'un coup au vainqueur : aucun
 * doublon ne se crée, ils changent seulement de poche.
 */
public final class Bounties {

    /** @param sum tout ce qui a été misé sur cette tête */
    public record Notice(UUID target, int sum) {}

    private final Map<UUID, Integer> sums = new HashMap<>();

    /** Rend la nouvelle prime sur cette tête. */
    public int raise(UUID target, int doubloons) {
        if (doubloons <= 0) {
            throw new IllegalArgumentException("une mise se compte en doublons");
        }
        return sums.merge(target, doubloons, Math::addExact);
    }

    public int on(UUID target) {
        return sums.getOrDefault(target, 0);
    }

    /** La tête est tombée : l'avis se décroche. Rend la prime, ou zéro s'il n'y en avait pas. */
    public int claim(UUID target) {
        Integer sum = sums.remove(target);
        return sum == null ? 0 : sum;
    }

    /** Les plus recherchés d'abord. */
    public List<Notice> notices() {
        return sums.entrySet().stream().map(one -> new Notice(one.getKey(), one.getValue()))
            .sorted(Comparator.comparingInt(Notice::sum).reversed().thenComparing(Notice::target)).toList();
    }
}
