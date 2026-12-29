package fr.gabinsimond.waterline.mc.port;

import fr.gabinsimond.waterline.core.port.Contract;
import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le registre des ports : où ils sont, qui a pris quel contrat, combien chacun en a honoré.
 *
 * <p>Il voyage dans la sauvegarde du monde. Un joueur qui se déconnecte en pleine traversée
 * retrouve son contrat, et le serveur reste seul à savoir ce qui est livré.
 */
public final class PortLedger extends SavedData {

    private static final String FILE = "waterline_ports";

    /** @param wreck les caisses posées au fond pour ce contrat, vide si ce n'est pas une épave */
    record Entry(Contract contract, List<BlockPos> wreck) {}

    private final Map<Harbour, GlobalPos> ports = new EnumMap<>(Harbour.class);
    /** Ce qui a été bâti dans chaque port : personne ne le démonte. */
    private final Map<Harbour, List<BoundingBox>> works = new EnumMap<>(Harbour.class);
    /** Combien de fois un port a été démonté : ses habitants d'avant ne reviennent pas. */
    private final Map<Harbour, Integer> razings = new EnumMap<>(Harbour.class);
    private final Map<UUID, Entry> contracts = new HashMap<>();
    private final Map<UUID, Integer> honoured = new HashMap<>();
    /** Le tableau de l'île de départ, ou {@code null}. Ce n'est pas un port : voir {@link Ports.Desk}. */
    private GlobalPos relay;
    private int lastId;

    public static PortLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(PortLedger::load, PortLedger::new, FILE);
    }

    // ------------------------------------------------------------------ ports

    public Optional<GlobalPos> where(Harbour harbour) {
        return Optional.ofNullable(ports.get(harbour));
    }


    public Optional<GlobalPos> relay() {
        return Optional.ofNullable(relay);
    }

    /** Tous les tableaux du monde : ceux des ports, et celui de l'île de départ. */
    public List<GlobalPos> boards() {
        List<GlobalPos> all = new ArrayList<>(ports.values());
        relay().ifPresent(all::add);
        return all;
    }

    void relay(GlobalPos pos) {
        relay = pos;
        setDirty();
    }

    void found(Harbour harbour, GlobalPos pos) {
        ports.put(harbour, pos);
        setDirty();
    }

    void close(GlobalPos pos) {
        if (pos.equals(relay)) {
            relay(null);
        }
        if (ports.values().removeIf(pos::equals)) {
            setDirty();
        }
    }

    /** Les ouvrages d'un port, ou vide s'il n'est pas bâti. */
    public List<BoundingBox> works(Harbour harbour) {
        return works.getOrDefault(harbour, List.of());
    }

    public void built(Harbour harbour, List<BoundingBox> boxes) {
        works.put(harbour, List.copyOf(boxes));
        setDirty();
    }

    /** Le port vient d'être démonté : il n'a plus d'ouvrages, et ses anciens habitants s'en vont. */
    public void razed(Harbour harbour) {
        works.remove(harbour);
        razings.merge(harbour, 1, Integer::sum);
        setDirty();
    }

    public int razings(Harbour harbour) {
        return razings.getOrDefault(harbour, 0);
    }

    // ------------------------------------------------------------------ contrats

    Optional<Entry> contractOf(UUID player) {
        return Optional.ofNullable(contracts.get(player));
    }

    /** Tous ceux qui ont pris ou honoré un contrat, connectés ou non. */
    public Set<UUID> sailors() {
        Set<UUID> all = new HashSet<>(honoured.keySet());
        all.addAll(contracts.keySet());
        return all;
    }

    /** Le contrat en cours d'un joueur, pour qui n'a pas à connaître l'épave. */
    public Optional<Contract> current(UUID player) {
        return contractOf(player).map(Entry::contract);
    }

    public int honouredBy(UUID player) {
        return honoured.getOrDefault(player, 0);
    }

    int nextId() {
        lastId++;
        setDirty();
        return lastId;
    }

    void write(UUID player, Contract contract, List<BlockPos> wreck) {
        contracts.put(player, new Entry(contract, List.copyOf(wreck)));
        setDirty();
    }

    void drop(UUID player) {
        contracts.remove(player);
        setDirty();
    }

    void honour(UUID player) {
        honoured.merge(player, 1, Integer::sum);
        drop(player);
    }

    // ------------------------------------------------------------------ sauvegarde

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("lastId", lastId);
        ListTag portTags = new ListTag();
        ports.forEach((harbour, pos) -> {
            CompoundTag one = new CompoundTag();
            one.putString("id", harbour.id());
            one.putString("dimension", pos.dimension().location().toString());
            one.putLong("pos", pos.pos().asLong());
            portTags.add(one);
        });
        tag.put("ports", portTags);
        if (relay != null) {
            CompoundTag one = new CompoundTag();
            one.putString("dimension", relay.dimension().location().toString());
            one.putLong("pos", relay.pos().asLong());
            tag.put("relay", one);
        }

        ListTag workTags = new ListTag();
        works.forEach((harbour, boxes) -> {
            for (BoundingBox box : boxes) {
                CompoundTag one = new CompoundTag();
                one.putString("port", harbour.id());
                one.putIntArray("box", new int[] {box.minX(), box.minY(), box.minZ(),
                    box.maxX(), box.maxY(), box.maxZ()});
                workTags.add(one);
            }
        });
        tag.put("works", workTags);
        CompoundTag razingTags = new CompoundTag();
        razings.forEach((harbour, times) -> razingTags.putInt(harbour.id(), times));
        tag.put("razings", razingTags);

        ListTag contractTags = new ListTag();
        contracts.forEach((player, entry) -> {
            Contract c = entry.contract();
            CompoundTag one = new CompoundTag();
            one.putUUID("player", player);
            one.putInt("id", c.id());
            one.putString("kind", c.kind().id());
            one.putString("title", c.title());
            one.putString("from", c.from().id());
            one.putString("to", c.to().id());
            one.putInt("quantity", c.quantity());
            one.putInt("delivered", c.delivered());
            one.putInt("reward", c.reward());
            one.putLongArray("wreck",
                entry.wreck().stream().mapToLong(BlockPos::asLong).toArray());
            contractTags.add(one);
        });
        tag.put("contracts", contractTags);

        ListTag honouredTags = new ListTag();
        honoured.forEach((player, count) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("player", player);
            one.putInt("count", count);
            honouredTags.add(one);
        });
        tag.put("honoured", honouredTags);
        return tag;
    }

    static PortLedger load(CompoundTag tag) {
        PortLedger ledger = new PortLedger();
        ledger.lastId = tag.getInt("lastId");
        for (Tag raw : tag.getList("ports", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Harbour.byId(one.getString("id")).ifPresent(harbour -> ledger.ports.put(harbour,
                GlobalPos.of(ResourceKey.create(Registries.DIMENSION,
                    new ResourceLocation(one.getString("dimension"))),
                    BlockPos.of(one.getLong("pos")))));
        }
        if (tag.contains("relay")) {
            CompoundTag one = tag.getCompound("relay");
            ledger.relay = GlobalPos.of(ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(one.getString("dimension"))), BlockPos.of(one.getLong("pos")));
        }
        for (Tag raw : tag.getList("works", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            int[] b = one.getIntArray("box");
            if (b.length == 6) {
                Harbour.byId(one.getString("port")).ifPresent(harbour -> ledger.works
                    .computeIfAbsent(harbour, any -> new ArrayList<>())
                    .add(new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5])));
            }
        }
        CompoundTag razingTags = tag.getCompound("razings");
        for (Harbour harbour : Harbour.values()) {
            if (razingTags.contains(harbour.id())) {
                ledger.razings.put(harbour, razingTags.getInt(harbour.id()));
            }
        }
        for (Tag raw : tag.getList("contracts", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Optional<ContractKind> kind = ContractKind.byId(one.getString("kind"));
            Optional<Harbour> from = Harbour.byId(one.getString("from"));
            Optional<Harbour> to = Harbour.byId(one.getString("to"));
            if (kind.isEmpty() || from.isEmpty() || to.isEmpty()) {
                continue; // écrit par une autre version : ce contrat seul est perdu
            }
            List<BlockPos> wreck = new ArrayList<>();
            for (long pos : one.getLongArray("wreck")) {
                wreck.add(BlockPos.of(pos));
            }
            ledger.contracts.put(one.getUUID("player"), new Entry(new Contract(
                one.getInt("id"), kind.get(), one.getString("title"), from.get(), to.get(),
                one.getInt("quantity"), one.getInt("delivered"), one.getInt("reward")), wreck));
        }
        for (Tag raw : tag.getList("honoured", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ledger.honoured.put(one.getUUID("player"), one.getInt("count"));
        }
        return ledger;
    }
}
