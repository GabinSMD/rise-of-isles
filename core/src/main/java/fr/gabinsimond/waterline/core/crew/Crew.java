package fr.gabinsimond.waterline.core.crew;

import java.util.List;
import java.util.UUID;

/**
 * Un équipage. Le premier de la liste est le capitaine, les autres suivent par ancienneté.
 *
 * @param members jamais vide
 */
public record Crew(int id, String name, List<UUID> members) {

    public Crew {
        members = List.copyOf(members);
        if (members.isEmpty()) {
            throw new IllegalArgumentException("un équipage sans personne : " + name);
        }
    }

    public UUID captain() {
        return members.get(0);
    }
}
