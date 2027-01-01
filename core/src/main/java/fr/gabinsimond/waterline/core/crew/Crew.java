package fr.gabinsimond.waterline.core.crew;

import java.util.List;
import java.util.UUID;

/**
 * Un équipage. Le premier de la liste est le capitaine, les autres suivent par ancienneté.
 *
 * @param members jamais vide
 * @param mates   ses quartiers-maîtres, parmi les membres. Qui devient capitaine ou s'en va ne l'est plus.
 */
public record Crew(int id, String name, List<UUID> members, List<UUID> mates) {

    public Crew {
        members = List.copyOf(members);
        if (members.isEmpty()) {
            throw new IllegalArgumentException("un équipage sans personne : " + name);
        }
        List<UUID> aboard = members.subList(1, members.size());
        mates = mates.stream().distinct().filter(aboard::contains).toList();
    }

    public Crew(int id, String name, List<UUID> members) {
        this(id, name, members, List.of());
    }

    public UUID captain() {
        return members.get(0);
    }

    public Role roleOf(UUID member) {
        return captain().equals(member) ? Role.CAPITAINE
            : mates.contains(member) ? Role.QUARTIER_MAITRE : Role.MATELOT;
    }
}
