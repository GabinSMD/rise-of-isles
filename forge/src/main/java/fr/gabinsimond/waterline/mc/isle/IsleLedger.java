package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.conquest.Conquest.Crown;
import fr.gabinsimond.waterline.core.conquest.Conquest.Hold;
import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.conquest.Siege;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les îles et la saison en cours, dans la sauvegarde du monde. */
public final class IsleLedger extends SavedData {

    private static final String FILE = "waterline_iles";

    private final Conquest conquest;
    private final Map<String, GlobalPos> masts = new HashMap<>();

    private IsleLedger(MinecraftServer server) {
        conquest = new Conquest(id -> CrewLedger.of(server).roster().byId(id).map(Crew::name)
            .orElse("un équipage dissous"));
    }

    public static IsleLedger of(MinecraftServer server) {
        IsleLedger ledger = server.overworld().getDataStorage()
            .computeIfAbsent(tag -> load(server, tag), () -> new IsleLedger(server), FILE);
        ledger.conquest.rules(ConquestSettings.rules());
        return ledger;
    }

    /** Qui le modifie appelle ensuite {@link #setDirty()}. */
    public Conquest conquest() {
        return conquest;
    }

    public Optional<GlobalPos> mastOf(String isle) {
        return Optional.ofNullable(masts.get(isle));
    }

    Collection<GlobalPos> masts() {
        return masts.values();
    }

    void found(Isle isle, GlobalPos mast) {
        conquest.declare(isle);
        masts.put(isle.id(), mast);
        setDirty();
    }

    // ------------------------------------------------------------------ sauvegarde

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag isles = new ListTag();
        for (Isle isle : conquest.isles()) {
            CompoundTag one = new CompoundTag();
            GlobalPos mast = masts.get(isle.id());
            one.putString("id", isle.id());
            one.putString("name", isle.name());
            one.putInt("x", isle.x());
            one.putInt("z", isle.z());
            one.putInt("waters", isle.waters());
            one.putString("dimension", mast.dimension().location().toString());
            one.putLong("mast", mast.pos().asLong());
            isles.add(one);
        }
        tag.put("isles", isles);

        Conquest.Memory memory = conquest.remember();
        ListTag holds = new ListTag();
        memory.holds().forEach((isle, hold) -> {
            CompoundTag one = new CompoundTag();
            one.putString("isle", isle);
            one.putInt("crew", hold.crew());
            one.putLong("since", hold.since());
            one.putLong("collected", hold.collected());
            one.putLong("truce", hold.truce());
            holds.add(one);
        });
        tag.put("holds", holds);
        ListTag sieges = new ListTag();
        memory.sieges().forEach((isle, siege) -> {
            CompoundTag one = new CompoundTag();
            one.putString("isle", isle);
            one.putInt("attacker", siege.attacker());
            one.putIntArray("allies", siege.allies().stream().mapToInt(i -> i).toArray());
            one.putString("stage", siege.stage().name());
            one.putInt("progress", siege.progress());
            one.putInt("idle", siege.idle());
            one.putLong("battleAt", siege.battleAt());
            one.putBoolean("delayed", siege.delayed());
            sieges.add(one);
        });
        tag.put("sieges", sieges);
        ListTag crews = new ListTag();
        Set<Integer> known = new HashSet<>(memory.delivered().keySet());
        known.addAll(memory.bountyPaid().keySet());
        for (int crew : known) {
            CompoundTag one = new CompoundTag();
            one.putInt("crew", crew);
            one.putInt("delivered", memory.delivered().getOrDefault(crew, 0));
            if (memory.bountyPaid().containsKey(crew)) {
                one.putLong("bountyPaid", memory.bountyPaid().get(crew));
            }
            crews.add(one);
        }
        tag.put("crews", crews);
        ListTag crowns = new ListTag();
        for (Crown crown : memory.crowns()) {
            CompoundTag one = new CompoundTag();
            one.putInt("season", crown.season());
            one.putString("crew", crown.crew());
            one.putInt("isles", crown.isles());
            crowns.add(one);
        }
        tag.put("crowns", crowns);
        tag.putInt("season", memory.season());
        tag.putLong("seasonStart", memory.seasonStart());
        tag.putInt("week", memory.week());
        tag.putString("law", memory.law());
        tag.putInt("lawWeek", memory.lawWeek());
        return tag;
    }

    private static IsleLedger load(MinecraftServer server, CompoundTag tag) {
        IsleLedger ledger = new IsleLedger(server);
        for (CompoundTag one : list(tag, "isles")) {
            BlockPos mast = BlockPos.of(one.getLong("mast"));
            ledger.conquest.declare(new Isle(one.getString("id"), one.getString("name"),
                one.getInt("x"), one.getInt("z"), one.getInt("waters")));
            ledger.masts.put(one.getString("id"), GlobalPos.of(ResourceKey.create(
                Registries.DIMENSION, new ResourceLocation(one.getString("dimension"))), mast));
        }
        Map<String, Hold> holds = new HashMap<>();
        for (CompoundTag one : list(tag, "holds")) {
            holds.put(one.getString("isle"), new Hold(one.getInt("crew"), one.getLong("since"),
                one.getLong("collected"), one.getLong("truce")));
        }
        Map<String, Siege> sieges = new HashMap<>();
        for (CompoundTag one : list(tag, "sieges")) {
            sieges.put(one.getString("isle"), new Siege(one.getInt("attacker"),
                Arrays.stream(one.getIntArray("allies")).boxed().collect(Collectors.toSet()),
                Siege.Stage.valueOf(one.getString("stage")), one.getInt("progress"),
                one.getInt("idle"), one.getLong("battleAt"), one.getBoolean("delayed")));
        }
        Map<Integer, Integer> delivered = new HashMap<>();
        Map<Integer, Long> bountyPaid = new HashMap<>();
        for (CompoundTag one : list(tag, "crews")) {
            delivered.put(one.getInt("crew"), one.getInt("delivered"));
            if (one.contains("bountyPaid")) {
                bountyPaid.put(one.getInt("crew"), one.getLong("bountyPaid"));
            }
        }
        List<Crown> crowns = new ArrayList<>();
        for (CompoundTag one : list(tag, "crowns")) {
            crowns.add(new Crown(one.getInt("season"), one.getString("crew"), one.getInt("isles")));
        }
        ledger.conquest.restore(new Conquest.Memory(holds, sieges, delivered, bountyPaid, crowns,
            tag.getInt("season"), tag.getLong("seasonStart"), tag.getInt("week"),
            tag.getString("law"), tag.getInt("lawWeek")));
        return ledger;
    }

    private static List<CompoundTag> list(CompoundTag tag, String name) {
        return tag.getList(name, Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).toList();
    }
}
