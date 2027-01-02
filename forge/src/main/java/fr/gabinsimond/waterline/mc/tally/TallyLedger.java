package fr.gabinsimond.waterline.mc.tally;

import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.tally.Tally;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les comptes de chaque joueur, dans la sauvegarde du monde. */
final class TallyLedger extends SavedData {

    private static final String FILE = "waterline_statistiques";

    private final Map<UUID, Tally> tallies = new HashMap<>();
    private final Map<UUID, String> skins = new HashMap<>();

    static TallyLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TallyLedger::load, TallyLedger::new, FILE);
    }

    /** Pour changer ses comptes : ils seront sauvés. */
    Tally open(UUID player) {
        setDirty();
        return tallies.computeIfAbsent(player, id -> new Tally());
    }

    /** Vide pour qui n'est pas venu depuis que l'on compte. */
    Optional<Tally> peek(UUID player) {
        return Optional.ofNullable(tallies.get(player));
    }

    /** L'empreinte de son skin, telle qu'à sa dernière venue. */
    Optional<String> skin(UUID player) {
        return Optional.ofNullable(skins.get(player));
    }

    void wear(UUID player, Optional<String> skin) {
        skin.ifPresentOrElse(print -> skins.put(player, print), () -> skins.remove(player));
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        tallies.forEach((player, tally) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("player", player);
            one.putLong("seconds", tally.seconds());
            one.putDouble("sailed", tally.sailed());
            one.putInt("lost", tally.lost());
            CompoundTag deeds = new CompoundTag();
            tally.deeds().forEach((deed, count) -> deeds.putInt(deed.name(), count));
            one.put("deeds", deeds);
            all.add(one);
        });
        tag.put("players", all);
        CompoundTag worn = new CompoundTag();
        skins.forEach((player, skin) -> worn.putString(player.toString(), skin));
        tag.put("skins", worn);
        return tag;
    }

    static TallyLedger load(CompoundTag tag) {
        TallyLedger ledger = new TallyLedger();
        for (Tag raw : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            CompoundTag counts = one.getCompound("deeds");
            Map<Deed, Integer> deeds = new EnumMap<>(Deed.class);
            Arrays.stream(Deed.values()).filter(deed -> counts.contains(deed.name()))
                .forEach(deed -> deeds.put(deed, counts.getInt(deed.name())));
            ledger.tallies.put(one.getUUID("player"),
                Tally.of(deeds, one.getLong("seconds"), one.getDouble("sailed"), one.getInt("lost")));
        }
        CompoundTag worn = tag.getCompound("skins");
        worn.getAllKeys().forEach(player -> ledger.skins.put(UUID.fromString(player), worn.getString(player)));
        return ledger;
    }
}
