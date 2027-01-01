package fr.gabinsimond.waterline.mc.crew;

import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.crew.CrewRoster;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les équipages et le maître de chaque navire, dans la sauvegarde du monde. */
public final class CrewLedger extends SavedData {

    private static final String FILE = "waterline_equipages";

    private final CrewRoster roster = new CrewRoster();
    private final Map<Long, UUID> masters = new HashMap<>();
    private final Set<Long> wrecks = new HashSet<>();

    public static CrewLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(CrewLedger::load, CrewLedger::new, FILE);
    }

    /** Qui modifie le rôle appelle ensuite {@link #setDirty()}. */
    public CrewRoster roster() {
        return roster;
    }

    // ------------------------------------------------------------------ navires

    /** Celui qui a pris la barre en dernier. Vide pour un navire lancé par la console. */
    public Optional<UUID> masterOf(long ship) {
        return Optional.ofNullable(masters.get(ship));
    }

    /** Combien de navires il mène. */
    public int shipsOf(UUID player) {
        return (int) masters.values().stream().filter(player::equals).count();
    }

    public void take(long ship, UUID master) {
        if (!master.equals(masters.put(ship, master))) {
            setDirty();
        }
    }

    /** Vrai si le navire est à ce joueur, à son équipage, ou à personne. */
    public boolean mayUse(long ship, UUID player) {
        UUID master = masters.get(ship);
        return master == null || roster.together(master, player);
    }

    /** Le navire a sombré : plus personne n'en est maître, et il ne se reprend pas. */
    public void wreck(long ship) {
        masters.remove(ship);
        wrecks.add(ship);
        setDirty();
    }

    public boolean isWreck(long ship) {
        return wrecks.contains(ship);
    }

    /** Oublie les navires qui n'existent plus. */
    public void retainShips(Set<Long> alive) {
        if (masters.keySet().retainAll(alive) | wrecks.retainAll(alive)) {
            setDirty();
        }
    }

    // ------------------------------------------------------------------ sauvegarde

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("lastId", roster.lastId());
        ListTag crews = new ListTag();
        for (Crew crew : roster.all()) {
            CompoundTag one = new CompoundTag();
            one.putInt("id", crew.id());
            one.putString("name", crew.name());
            ListTag members = new ListTag();
            crew.members().forEach(m -> members.add(NbtUtils.createUUID(m)));
            one.put("members", members);
            ListTag mates = new ListTag();
            crew.mates().forEach(m -> mates.add(NbtUtils.createUUID(m)));
            one.put("mates", mates);
            crews.add(one);
        }
        tag.put("crews", crews);
        ListTag ships = new ListTag();
        masters.forEach((ship, master) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("ship", ship);
            one.putUUID("master", master);
            ships.add(one);
        });
        tag.put("ships", ships);
        tag.putLongArray("wrecks", List.copyOf(wrecks));
        return tag;
    }

    static CrewLedger load(CompoundTag tag) {
        CrewLedger ledger = new CrewLedger();
        for (Tag raw : tag.getList("crews", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            List<UUID> members = people(one, "members");
            if (!members.isEmpty()) {
                ledger.roster.restore(new Crew(one.getInt("id"), one.getString("name"), members, people(one, "mates")));
            }
        }
        ledger.roster.restoreLastId(tag.getInt("lastId"));
        for (Tag raw : tag.getList("ships", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ledger.masters.put(one.getLong("ship"), one.getUUID("master"));
        }
        for (long ship : tag.getLongArray("wrecks")) {
            ledger.wrecks.add(ship);
        }
        return ledger;
    }

    private static List<UUID> people(CompoundTag crew, String key) {
        List<UUID> people = new ArrayList<>();
        for (Tag one : crew.getList(key, Tag.TAG_INT_ARRAY)) {
            people.add(NbtUtils.loadUUID(one));
        }
        return people;
    }
}
