package fr.gabinsimond.waterline.mc.link;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.data.NodeMap;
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
        "moderateur", List.of("kick", "ban", "pardon", "banlist", "whitelist", "list", "teleport", "tp"),
        "admin", List.of("kick", "ban", "pardon", "banlist", "whitelist", "list", "teleport", "tp",
            "naval", "gamemode", "give", "clear", "effect", "time", "weather", "save-all"));

    private LuckPermsTeam() {}

    /**
     * Les deux groupes contiennent l'équipe, et personne d'autre.
     *
     * @return les joueurs dont le rang a changé
     */
    static CompletableFuture<Set<UUID>> apply(Map<UUID, String> team) {
        LuckPerms luckPerms = LuckPermsProvider.get();
        List<CompletableFuture<Set<UUID>>> ranks = new ArrayList<>();
        for (String rank : TeamRights.RANKS) {
            ranks.add(group(luckPerms, rank).thenCompose(ready -> follow(luckPerms, rank, team)));
        }
        return ranks.get(0).thenCombine(ranks.get(1), (one, other) -> {
            Set<UUID> all = new HashSet<>(one);
            all.addAll(other);
            return all;
        });
    }

    private static CompletableFuture<Void> group(LuckPerms luckPerms, String rank) {
        return luckPerms.getGroupManager().loadGroup(rank).thenCompose(known -> known.isPresent()
            ? CompletableFuture.completedFuture(null)
            : luckPerms.getGroupManager().modifyGroup(rank, group -> {
                for (String command : COMMANDS.get(rank)) {
                    group.data().add(PermissionNode.builder("command." + command).build());
                    group.data().add(PermissionNode.builder("command." + command + ".*").build());
                }
            }));
    }

    private static CompletableFuture<Set<UUID>> follow(LuckPerms luckPerms, String rank, Map<UUID, String> team) {
        InheritanceNode member = InheritanceNode.builder(rank).build();
        return luckPerms.getUserManager().searchAll(NodeMatcher.key(member)).thenCompose(holders -> {
            Set<UUID> changed = new HashSet<>(holders.keySet());
            changed.removeIf(one -> rank.equals(team.get(one)));
            team.forEach((one, its) -> {
                if (its.equals(rank) && !holders.containsKey(one)) {
                    changed.add(one);
                }
            });
            return CompletableFuture.allOf(changed.stream().map(one ->
                luckPerms.getUserManager().modifyUser(one, user -> {
                    NodeMap data = user.data();
                    // Par la clé : une appartenance temporaire ou limitée à un monde part aussi.
                    data.clear(node -> node.getKey().equals(member.getKey()));
                    if (rank.equals(team.get(one))) {
                        data.add(member);
                    }
                })).toArray(CompletableFuture[]::new)).thenApply(done -> changed);
        });
    }
}
