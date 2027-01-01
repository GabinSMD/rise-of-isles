package fr.gabinsimond.waterline.mc.season;

import fr.gabinsimond.waterline.core.season.Career;
import fr.gabinsimond.waterline.core.season.Career.Memory;
import fr.gabinsimond.waterline.core.season.Career.Page;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.season.Rank;
import fr.gabinsimond.waterline.core.season.Reward;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Le parcours de chaque joueur, saison par saison, dans la sauvegarde du monde. */
final class SeasonLedger extends SavedData {

    private static final String FILE = "waterline_rangs";

    private final Map<UUID, Career> careers = new HashMap<>();

    static SeasonLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(SeasonLedger::load, SeasonLedger::new, FILE);
    }

    /** Qui le modifie appelle ensuite {@link #setDirty()}. */
    Career of(UUID player) {
        return careers.computeIfAbsent(player, id -> new Career());
    }

    /** Pour lire seulement : ne crée rien pour qui n'a jamais rien gagné. */
    Career peek(UUID player) {
        return careers.getOrDefault(player, new Career());
    }

    Set<UUID> sailors() {
        return Set.copyOf(careers.keySet());
    }

    Collection<Career> all() {
        return careers.values();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        careers.forEach((player, career) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("player", player);
            ListTag pages = new ListTag();
            career.pages().forEach((season, page) -> {
                CompoundTag leaf = new CompoundTag();
                leaf.putInt("season", season);
                leaf.putInt("experience", page.experience());
                leaf.putString("rank", page.best().name());
                leaf.putBoolean("king", page.king());
                ListTag taken = new ListTag();
                page.taken().forEach(reward -> taken.add(StringTag.valueOf(reward.id())));
                leaf.put("taken", taken);
                pages.add(leaf);
            });
            one.put("pages", pages);
            ListTag recent = new ListTag();
            career.recent().forEach(memory -> {
                CompoundTag leaf = new CompoundTag();
                leaf.putString("deed", memory.deed().name());
                leaf.putLong("at", memory.at());
                recent.add(leaf);
            });
            one.put("recent", recent);
            one.putLong("lastDaily", career.lastDaily());
            ListTag finery = new ListTag();
            career.worn().forEach(worn -> {
                CompoundTag leaf = new CompoundTag();
                leaf.putInt("season", worn.season());
                leaf.putString("piece", worn.reward().id());
                finery.add(leaf);
            });
            one.put("finery", finery);
            all.add(one);
        });
        tag.put("players", all);
        return tag;
    }

    static SeasonLedger load(CompoundTag tag) {
        SeasonLedger ledger = new SeasonLedger();
        for (Tag raw : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Career career = ledger.of(one.getUUID("player"));
            for (Tag leaf : one.getList("pages", Tag.TAG_COMPOUND)) {
                CompoundTag page = (CompoundTag) leaf;
                // Un rang écrit par une autre version : celui de l'expérience suffit.
                Rank rank = Arrays.stream(Rank.values()).filter(r -> r.name().equals(page.getString("rank")))
                    .findFirst().orElse(Rank.of(page.getInt("experience")));
                career.restore(page.getInt("season"), new Page(page.getInt("experience"), rank, page.getBoolean("king"),
                    page.getList("taken", Tag.TAG_STRING).stream().flatMap(id -> Reward.byId(id.getAsString()).stream())
                        .collect(Collectors.toSet())));
            }
            List<Memory> recent = new ArrayList<>();
            for (Tag leaf : one.getList("recent", Tag.TAG_COMPOUND)) {
                CompoundTag memory = (CompoundTag) leaf;
                Arrays.stream(Deed.values()).filter(d -> d.name().equals(memory.getString("deed")))
                    .findFirst().ifPresent(deed -> recent.add(new Memory(deed, memory.getLong("at"))));
            }
            career.restore(recent, one.getLong("lastDaily"));
            for (Tag leaf : one.getList("finery", Tag.TAG_COMPOUND)) {
                CompoundTag worn = (CompoundTag) leaf;
                Reward.byId(worn.getString("piece")).ifPresent(piece -> career.wear(worn.getInt("season"), piece));
            }
        }
        return ledger;
    }
}
