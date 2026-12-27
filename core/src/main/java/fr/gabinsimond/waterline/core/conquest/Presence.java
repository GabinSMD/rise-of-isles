package fr.gabinsimond.waterline.core.conquest;

import java.util.Map;
import java.util.Set;

/**
 * Qui est là, maintenant, autour d'une île. Toutes les clés sont des numéros d'équipage.
 *
 * @param online équipages dont un membre au moins est connecté, où qu'il soit
 * @param ships  navires de chaque équipage dans les eaux de l'île
 * @param mast   membres de chaque équipage au pied du mât
 */
public record Presence(Set<Integer> online, Map<Integer, Integer> ships,
                       Map<Integer, Integer> mast) {

    int ships(Set<Integer> side) {
        return sum(ships, side);
    }

    int mast(Set<Integer> side) {
        return sum(mast, side);
    }

    boolean online(Set<Integer> side) {
        return side.stream().anyMatch(online::contains);
    }

    private static int sum(Map<Integer, Integer> counts, Set<Integer> side) {
        return side.stream().mapToInt(crew -> counts.getOrDefault(crew, 0)).sum();
    }
}
