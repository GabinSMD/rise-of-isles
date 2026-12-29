package fr.gabinsimond.waterline.mc.isle;

import com.mojang.authlib.GameProfile;
import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.conquest.Conquest.Assault;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** Les îles et la saison en cours, dans la sauvegarde du monde. */
public final class IsleLedger extends SavedData {

    private static final String FILE = "waterline_iles";

    private final Conquest conquest;
    private final Map<String, GlobalPos> masts = new HashMap<>();
    private final Map<String, IsleJournal.Window> restored = new HashMap<>();

    private IsleLedger(MinecraftServer server) {
        conquest = new Conquest(id -> CrewLedger.of(server).roster().byId(id).map(Crew::name)
            .orElse("un équipage dissous"),
            id -> CrewLedger.of(server).roster().byId(id).map(crew -> sailors(server, crew))
                .orElse(List.of()));
    }

    /** Les noms connus d'un équipage, le capitaine d'abord. */
    private static List<String> sailors(MinecraftServer server, Crew crew) {
        return crew.members().stream().map(member -> {
            ServerPlayer player = server.getPlayerList().getPlayer(member);
            return player != null ? player.getGameProfile().getName()
                : server.getProfileCache() == null ? null
                : server.getProfileCache().get(member).map(GameProfile::getName).orElse(null);
        }).filter(Objects::nonNull).toList();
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

    /** L'île qui couvre ce bloc, au bloc près, ou {@code null}. */
    Isle isleAt(Level level, BlockPos pos) {
        Isle isle = conquest.covering(pos.getX(), pos.getZ());
        return isle != null && masts.get(isle.id()).dimension() == level.dimension() ? isle : null;
    }

    /** La dernière remise en état d'une île, pour pouvoir la défaire. */
    Optional<IsleJournal.Window> lastRestored(String isle) {
        return Optional.ofNullable(restored.get(isle));
    }

    void restored(String isle, IsleJournal.Window window) {
        restored.put(isle, window);
        setDirty();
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
        ListTag undo = new ListTag();
        restored.forEach((isle, window) -> {
            CompoundTag one = new CompoundTag();
            one.putString("isle", isle);
            one.putLong("start", window.start());
            one.putLong("end", window.end());
            undo.add(one);
        });
        tag.put("restored", undo);
        write(tag, conquest.remember());
        if (conquest.closed() != null) {
            CompoundTag closed = new CompoundTag();
            write(closed, conquest.closed());
            tag.put("closed", closed);
        }
        return tag;
    }

    private static void write(CompoundTag tag, Conquest.Memory memory) {
        ListTag holds = new ListTag();
        memory.holds().forEach((isle, hold) -> {
            CompoundTag one = new CompoundTag();
            one.putString("isle", isle);
            write(one, hold);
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
        ListTag assaults = new ListTag();
        for (Assault assault : memory.assaults()) {
            CompoundTag one = new CompoundTag();
            one.putString("isle", assault.isle());
            one.putInt("attacker", assault.attacker());
            one.putLong("start", assault.start());
            one.putLong("end", assault.end());
            one.putBoolean("won", assault.won());
            write(one, assault.before());
            assaults.add(one);
        }
        tag.put("assaults", assaults);
        ListTag crews = new ListTag();
        memory.bountyPaid().forEach((crew, paid) -> {
            CompoundTag one = new CompoundTag();
            one.putInt("crew", crew);
            one.putLong("bountyPaid", paid);
            crews.add(one);
        });
        tag.put("crews", crews);
        ListTag crowns = new ListTag();
        for (Crown crown : memory.crowns()) {
            CompoundTag one = new CompoundTag();
            one.putInt("season", crown.season());
            one.putString("crew", crown.crew());
            one.putInt("isles", crown.isles());
            one.putInt("id", crown.id());
            one.putLong("at", crown.at());
            ListTag sailors = new ListTag();
            crown.sailors().forEach(name -> sailors.add(StringTag.valueOf(name)));
            one.put("sailors", sailors);
            crowns.add(one);
        }
        tag.put("crowns", crowns);
        tag.putInt("season", memory.season());
        tag.putLong("seasonStart", memory.seasonStart());
        tag.putInt("week", memory.week());
        tag.putString("law", memory.law());
        tag.putInt("lawWeek", memory.lawWeek());
        tag.putInt("warned", memory.warned());
        tag.putLong("opening", memory.opening());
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
        for (CompoundTag one : list(tag, "restored")) {
            ledger.restored.put(one.getString("isle"),
                new IsleJournal.Window(one.getLong("start"), one.getLong("end")));
        }
        ledger.conquest.restore(memory(tag),
            tag.contains("closed") ? memory(tag.getCompound("closed")) : null);
        return ledger;
    }

    private static Conquest.Memory memory(CompoundTag tag) {
        Map<String, Hold> holds = new HashMap<>();
        for (CompoundTag one : list(tag, "holds")) {
            holds.put(one.getString("isle"), hold(one));
        }
        Map<String, Siege> sieges = new HashMap<>();
        for (CompoundTag one : list(tag, "sieges")) {
            sieges.put(one.getString("isle"), new Siege(one.getInt("attacker"),
                Arrays.stream(one.getIntArray("allies")).boxed().collect(Collectors.toSet()),
                Siege.Stage.valueOf(one.getString("stage")), one.getInt("progress"),
                one.getInt("idle"), one.getLong("battleAt"), one.getBoolean("delayed")));
        }
        List<Assault> assaults = new ArrayList<>();
        for (CompoundTag one : list(tag, "assaults")) {
            assaults.add(new Assault(one.getString("isle"), one.getInt("attacker"), hold(one),
                one.getLong("start"), one.getLong("end"), one.getBoolean("won")));
        }
        Map<Integer, Long> bountyPaid = new HashMap<>();
        for (CompoundTag one : list(tag, "crews")) {
            if (one.contains("bountyPaid")) {
                bountyPaid.put(one.getInt("crew"), one.getLong("bountyPaid"));
            }
        }
        List<Crown> crowns = new ArrayList<>();
        for (CompoundTag one : list(tag, "crowns")) {
            crowns.add(new Crown(one.getInt("season"), one.getString("crew"), one.getInt("isles"),
                one.getInt("id"), one.getLong("at"), one.getList("sailors", Tag.TAG_STRING).stream()
                    .map(Tag::getAsString).toList()));
        }
        return new Conquest.Memory(holds, sieges, assaults, bountyPaid, crowns,
            tag.getInt("season"), tag.getLong("seasonStart"), tag.getInt("week"),
            tag.getString("law"), tag.getInt("lawWeek"), tag.getInt("warned"),
            tag.getLong("opening"));
    }

    private static void write(CompoundTag tag, Hold hold) {
        tag.putInt("crew", hold.crew());
        tag.putLong("since", hold.since());
        tag.putLong("collected", hold.collected());
        tag.putLong("truce", hold.truce());
        tag.putInt("delivered", hold.delivered());
    }

    private static Hold hold(CompoundTag tag) {
        return new Hold(tag.getInt("crew"), tag.getLong("since"), tag.getLong("collected"),
            tag.getLong("truce"), tag.getInt("delivered"));
    }

    private static List<CompoundTag> list(CompoundTag tag, String name) {
        return tag.getList(name, Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).toList();
    }
}
