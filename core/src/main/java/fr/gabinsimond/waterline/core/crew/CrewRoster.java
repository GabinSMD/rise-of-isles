package fr.gabinsimond.waterline.core.crew;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Le rôle des équipages : qui navigue avec qui.
 *
 * <p>Chaque geste rend vide s'il est fait, ou la raison du refus, à montrer telle quelle. Un joueur
 * n'a qu'un équipage, et peut toujours le quitter : rejoindre n'est jamais un piège.
 */
public final class CrewRoster {

    /** Au-delà, un seul équipage réunirait la moitié d'un serveur de vingt joueurs. */
    public static final int MAX_MEMBERS = 8;

    /** Au-delà, tout le monde commanderait. */
    public static final int MAX_MATES = 2;

    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} '’-]{1,22}[\\p{L}\\p{N}]");

    private final Map<Integer, Crew> crews = new TreeMap<>();
    private final Map<UUID, Integer> membership = new HashMap<>();

    /** Non sauvegardées : une invitation vaut jusqu'au redémarrage du serveur. */
    private final Map<UUID, Set<Integer>> invitations = new HashMap<>();
    private int lastId;

    public Collection<Crew> all() {
        return List.copyOf(crews.values());
    }

    public Optional<Crew> of(UUID player) {
        return Optional.ofNullable(membership.get(player)).map(crews::get);
    }

    public Optional<Crew> byId(int id) {
        return Optional.ofNullable(crews.get(id));
    }

    public Optional<Crew> byName(String name) {
        return crews.values().stream().filter(c -> c.name().equalsIgnoreCase(name.strip())).findFirst();
    }

    /** Vrai pour un joueur et lui-même, même sans équipage. */
    public boolean together(UUID a, UUID b) {
        return a.equals(b) || membership.containsKey(a) && membership.get(a).equals(membership.get(b));
    }

    /** Le rôle de ce joueur. Sans équipage, il est son propre capitaine. */
    public Role roleOf(UUID player) {
        return of(player).map(crew -> crew.roleOf(player)).orElse(Role.CAPITAINE);
    }

    /** Le plus grand numéro jamais donné : un équipage dissous ne rend pas le sien. */
    public int lastId() {
        return lastId;
    }

    /** Remet un équipage lu dans la sauvegarde. */
    public void restore(Crew crew) {
        put(crew);
        lastId = Math.max(lastId, crew.id());
    }

    public void restoreLastId(int id) {
        lastId = Math.max(lastId, id);
    }

    /** Les équipages qui attendent ce joueur, du plus ancien au plus récent. */
    public List<Crew> invitationsOf(UUID guest) {
        return invitations.getOrDefault(guest, Set.of()).stream().sorted().map(crews::get)
            .filter(Objects::nonNull).toList();
    }

    // ------------------------------------------------------------------ gestes

    public Optional<String> create(UUID captain, String rawName) {
        String name = rawName.strip();
        if (membership.containsKey(captain)) {
            return Optional.of("Vous avez déjà un équipage : quittez-le d'abord.");
        }
        if (!NAME.matcher(name).matches()) {
            return Optional.of("Un nom d'équipage fait 3 à 24 lettres ou chiffres.");
        }
        if (byName(name).isPresent()) {
            return Optional.of("Ce nom est déjà pris.");
        }
        put(new Crew(++lastId, name, List.of(captain)));
        invitations.remove(captain);
        return Optional.empty();
    }

    public Optional<String> invite(UUID captain, UUID guest) {
        Crew crew = commandedBy(captain);
        if (crew == null) {
            return Optional.of("Seul un capitaine peut inviter.");
        }
        if (crew.members().contains(guest)) {
            return Optional.of("Ce joueur est déjà à bord.");
        }
        if (crew.members().size() >= MAX_MEMBERS) {
            return Optional.of("L'équipage est au complet : " + MAX_MEMBERS + " au plus.");
        }
        invitations.computeIfAbsent(guest, g -> new HashSet<>()).add(crew.id());
        return Optional.empty();
    }

    public Optional<String> join(UUID guest, String name) {
        Crew crew = byName(name).orElse(null);
        if (crew == null || !invitations.getOrDefault(guest, Set.of()).contains(crew.id())) {
            return Optional.of("Aucune invitation de cet équipage.");
        }
        if (membership.containsKey(guest)) {
            return Optional.of("Vous avez déjà un équipage : quittez-le d'abord.");
        }
        if (crew.members().size() >= MAX_MEMBERS) {
            return Optional.of("L'équipage est au complet : " + MAX_MEMBERS + " au plus.");
        }
        List<UUID> members = new ArrayList<>(crew.members());
        members.add(guest);
        put(new Crew(crew.id(), crew.name(), members, crew.mates()));
        invitations.remove(guest);
        return Optional.empty();
    }

    /** Le plus ancien devient capitaine ; le dernier parti dissout l'équipage. */
    public Optional<String> leave(UUID player) {
        Crew crew = of(player).orElse(null);
        if (crew == null) {
            return Optional.of("Vous n'avez pas d'équipage.");
        }
        remove(crew, player);
        return Optional.empty();
    }

    public Optional<String> expel(UUID captain, UUID member) {
        Crew crew = commandedBy(captain);
        if (crew == null) {
            return Optional.of("Seul un capitaine peut débarquer quelqu'un.");
        }
        if (captain.equals(member)) {
            return Optional.of("Pour partir vous-même : /equipage quitter.");
        }
        if (!crew.members().contains(member)) {
            return Optional.of("Ce joueur n'est pas de votre équipage.");
        }
        remove(crew, member);
        return Optional.empty();
    }

    /** Nomme ce matelot quartier-maître, ou le remet matelot s'il l'est déjà. */
    public Optional<String> appoint(UUID captain, UUID member) {
        Crew crew = commandedBy(captain);
        if (crew == null) {
            return Optional.of("Seul un capitaine nomme un quartier-maître.");
        }
        if (captain.equals(member)) {
            return Optional.of("Vous êtes déjà le capitaine.");
        }
        if (!crew.members().contains(member)) {
            return Optional.of("Ce joueur n'est pas de votre équipage.");
        }
        List<UUID> mates = new ArrayList<>(crew.mates());
        if (!mates.remove(member)) {
            if (mates.size() >= MAX_MATES) {
                return Optional.of("Pas plus de " + MAX_MATES + " quartiers-maîtres.");
            }
            mates.add(member);
        }
        put(new Crew(crew.id(), crew.name(), crew.members(), mates));
        return Optional.empty();
    }

    private Crew commandedBy(UUID player) {
        return of(player).filter(c -> c.captain().equals(player)).orElse(null);
    }

    private void put(Crew crew) {
        crews.put(crew.id(), crew);
        crew.members().forEach(m -> membership.put(m, crew.id()));
    }

    private void remove(Crew crew, UUID player) {
        List<UUID> members = new ArrayList<>(crew.members());
        members.remove(player);
        membership.remove(player);
        if (members.isEmpty()) {
            crews.remove(crew.id());
            invitations.values().forEach(ids -> ids.remove(crew.id()));
        } else {
            put(new Crew(crew.id(), crew.name(), members, crew.mates()));
        }
    }
}
