package fr.gabinsimond.waterline.mc.shipyard;

import fr.gabinsimond.waterline.core.shipyard.Blueprint;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Qui possède quels plans, et le dernier navire que le chantier lui a construit. Voyage avec la sauvegarde du monde. */
final class ShipyardLedger extends SavedData {

    private static final String FILE = "waterline_chantier";

    private final Map<UUID, Set<Blueprint>> plans = new HashMap<>();
    private final Map<UUID, Long> latest = new HashMap<>();
    /** Livrés, et dont personne n'a encore levé l'ancre. */
    private final Set<Long> waiting = new HashSet<>();

    static ShipyardLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ShipyardLedger::load, ShipyardLedger::new, FILE);
    }

    boolean owns(UUID player, Blueprint plan) {
        return plans.getOrDefault(player, Set.of()).contains(plan);
    }

    void grant(UUID player, Blueprint plan) {
        plans.computeIfAbsent(player, one -> EnumSet.noneOf(Blueprint.class)).add(plan);
        setDirty();
    }

    OptionalLong latest(UUID player) {
        Long ship = latest.get(player);
        return ship == null ? OptionalLong.empty() : OptionalLong.of(ship);
    }

    void built(UUID player, long ship) {
        latest.put(player, ship);
        waiting.add(ship);
        setDirty();
    }

    boolean waiting(long ship) {
        return waiting.contains(ship);
    }

    void left(long ship) {
        if (waiting.remove(ship)) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag owners = new ListTag();
        plans.forEach((player, owned) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("player", player);
            ListTag ids = new ListTag();
            owned.forEach(plan -> ids.add(StringTag.valueOf(plan.id())));
            one.put("plans", ids);
            if (latest.containsKey(player)) {
                one.putLong("ship", latest.get(player));
            }
            owners.add(one);
        });
        tag.put("owners", owners);
        tag.putLongArray("waiting", List.copyOf(waiting));
        return tag;
    }

    static ShipyardLedger load(CompoundTag tag) {
        ShipyardLedger ledger = new ShipyardLedger();
        for (Tag raw : tag.getList("owners", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            UUID player = one.getUUID("player");
            for (Tag id : one.getList("plans", Tag.TAG_STRING)) {
                Blueprint.byId(id.getAsString()).ifPresent(plan -> ledger.grant(player, plan));
            }
            if (one.contains("ship")) {
                ledger.latest.put(player, one.getLong("ship"));
            }
        }
        for (long ship : tag.getLongArray("waiting")) {
            ledger.waiting.add(ship);
        }
        ledger.setDirty(false);
        return ledger;
    }
}
