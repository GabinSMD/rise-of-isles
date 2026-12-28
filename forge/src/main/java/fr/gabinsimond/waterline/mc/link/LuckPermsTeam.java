package fr.gabinsimond.waterline.mc.link;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.node.matcher.NodeMatcher;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.node.types.PermissionNode;

/** La seule classe qui parle à LuckPerms. À ne charger que s'il est là. */
final class LuckPermsTeam {

    /**
     * Ce que chaque rang peut taper, le jour où son groupe est créé. Ensuite, le groupe se règle dans
     * LuckPerms. Ni {@code op}, ni {@code stop}, ni {@code execute} : un compte Discord volé ne doit pas
     * donner le serveur.
     */
    private static final Map<String, List<String>> COMMANDS = Map.of(
        "moderateur", List.of("kick", "ban", "pardon", "banlist", "whitelist", "list", "teleport", "tp",
            "muet", "parole", "avertir", "dossier"),
        "admin", List.of("kick", "ban", "pardon", "banlist", "whitelist", "list", "teleport", "tp",
            "muet", "parole", "avertir", "dossier",
            "naval", "gamemode", "give", "clear", "effect", "time", "weather", "save-all"));

    /** GriefLogger, s'il est installé : qui a cassé ou pris quoi. Il ne fait que montrer. */
    private static final List<String> INQUIRY = List.of("grieflogger.command", "grieflogger.command.inspect",
        "grieflogger.command.lookup", "grieflogger.command.page");

    private LuckPermsTeam() {}

    /**
     * Les deux groupes contiennent l'équipe, et personne d'autre.
     *
     * <p>Chaque joueur est écrit une seule fois : deux écritures à la fois, une par groupe, et la seconde
     * effacerait la première.
     *
     * @return les joueurs dont le rang a changé
     */
    static CompletableFuture<Set<UUID>> apply(Map<UUID, String> team) {
        LuckPerms luckPerms = LuckPermsProvider.get();
        Map<UUID, Set<String>> held = new ConcurrentHashMap<>();
        return all(TeamRights.RANKS.stream().map(rank -> group(luckPerms, rank)
            .thenCompose(ready -> luckPerms.getUserManager().searchAll(NodeMatcher.key(member(rank))))
            .thenAccept(holders -> holders.keySet().forEach(one ->
                held.computeIfAbsent(one, any -> ConcurrentHashMap.newKeySet()).add(rank)))))
            .thenCompose(read -> {
                Set<UUID> changed = new HashSet<>(held.keySet());
                changed.addAll(team.keySet());
                changed.removeIf(one -> held.getOrDefault(one, Set.of()).equals(wanted(team, one)));
                return all(changed.stream().map(one -> luckPerms.getUserManager().modifyUser(one, user -> {
                    // Par la clé : une appartenance temporaire ou limitée à un monde part aussi.
                    TeamRights.RANKS.forEach(rank ->
                        user.data().clear(node -> node.getKey().equals(member(rank).getKey())));
                    wanted(team, one).forEach(rank -> user.data().add(member(rank)));
                }))).thenApply(written -> changed);
            });
    }

    private static Set<String> wanted(Map<UUID, String> team, UUID one) {
        return team.containsKey(one) ? Set.of(team.get(one)) : Set.of();
    }

    private static InheritanceNode member(String rank) {
        return InheritanceNode.builder(rank).build();
    }

    private static CompletableFuture<Void> all(Stream<CompletableFuture<Void>> each) {
        return CompletableFuture.allOf(each.toArray(CompletableFuture[]::new));
    }

    private static CompletableFuture<Void> group(LuckPerms luckPerms, String rank) {
        return luckPerms.getGroupManager().loadGroup(rank).thenCompose(known -> known.isPresent()
            ? CompletableFuture.completedFuture(null)
            : luckPerms.getGroupManager().modifyGroup(rank, group -> {
                for (String command : COMMANDS.get(rank)) {
                    group.data().add(PermissionNode.builder("command." + command).build());
                    group.data().add(PermissionNode.builder("command." + command + ".*").build());
                }
                INQUIRY.forEach(right -> group.data().add(PermissionNode.builder(right).build()));
            }));
    }
}
