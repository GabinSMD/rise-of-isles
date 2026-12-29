package fr.gabinsimond.waterline.mc.hands;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/** Les marins engagés de chaque joueur, le navire qu'ils servent, et les blessures des navires à réparer. */
public final class HandsLedger extends SavedData {

    private static final String FILE = "waterline_marins";

    /** Au-delà, un navire n'est plus à réparer mais à reconstruire. */
    private static final int WOUNDS = 1500;

    /** Ce qu'un joueur a engagé. */
    static final class Company {
        final List<Hand> hands = new ArrayList<>();
        /** Le navire servi, ou zéro : ils attendent à terre que leur capitaine prenne une barre. */
        long ship;
        /** Temps de mer depuis la dernière solde, en ticks. */
        int sailed;
        boolean unpaid;
    }

    private final Map<UUID, Company> companies = new HashMap<>();
    private final Map<Long, Map<BlockPos, BlockState>> wounds = new HashMap<>();

    public static HandsLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(HandsLedger::load, HandsLedger::new, FILE);
    }

    /** Vide si ce joueur n'a engagé personne. */
    Optional<Company> companyOf(UUID captain) {
        return Optional.ofNullable(companies.get(captain));
    }

    public List<Hand> handsOf(UUID captain) {
        return companyOf(captain).map(one -> List.copyOf(one.hands)).orElse(List.of());
    }

    void enlist(UUID captain, Hand hand) {
        companies.computeIfAbsent(captain, any -> new Company()).hands.add(hand);
        setDirty();
    }

    Optional<Hand> discharge(UUID captain, UUID id) {
        Company company = companies.get(captain);
        Hand gone = company == null ? null
            : company.hands.stream().filter(one -> one.id.equals(id)).findFirst().orElse(null);
        if (gone != null) {
            company.hands.remove(gone);
            if (company.hands.isEmpty()) {
                companies.remove(captain);
            }
            setDirty();
        }
        return Optional.ofNullable(gone);
    }

    // ------------------------------------------------------------------ blessures

    /** Un bloc du navire vient d'être arraché. Le premier état connu compte : c'est celui du bâtisseur. */
    void wound(long ship, BlockPos pos, BlockState was) {
        Map<BlockPos, BlockState> holes = wounds.computeIfAbsent(ship, any -> new LinkedHashMap<>());
        if (holes.size() < WOUNDS) {
            holes.putIfAbsent(pos.immutable(), was);
            setDirty();
        }
    }

    Map<BlockPos, BlockState> woundsOf(long ship) {
        return wounds.getOrDefault(ship, Map.of());
    }

    void heal(long ship, BlockPos pos) {
        Map<BlockPos, BlockState> holes = wounds.get(ship);
        if (holes != null && holes.remove(pos) != null) {
            if (holes.isEmpty()) {
                wounds.remove(ship);
            }
            setDirty();
        }
    }

    /** Oublie les navires qui n'existent plus. */
    public void retainShips(Set<Long> alive) {
        if (wounds.keySet().retainAll(alive)) {
            setDirty();
        }
        companies.values().stream().filter(one -> one.ship != 0 && !alive.contains(one.ship)).forEach(one -> {
            one.ship = 0;
            setDirty();
        });
    }

    // ------------------------------------------------------------------ sauvegarde

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        companies.forEach((captain, company) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("capitaine", captain);
            one.putLong("navire", company.ship);
            one.putInt("mer", company.sailed);
            one.putBoolean("impaye", company.unpaid);
            ListTag hands = new ListTag();
            company.hands.forEach(hand -> hands.add(hand.save()));
            one.put("marins", hands);
            all.add(one);
        });
        tag.put("equipages", all);
        ListTag ships = new ListTag();
        wounds.forEach((ship, holes) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("navire", ship);
            ListTag blocks = new ListTag();
            holes.forEach((pos, state) -> {
                CompoundTag hole = new CompoundTag();
                hole.putLong("ou", pos.asLong());
                hole.put("bloc", NbtUtils.writeBlockState(state));
                blocks.add(hole);
            });
            one.put("trous", blocks);
            ships.add(one);
        });
        tag.put("blessures", ships);
        return tag;
    }

    static HandsLedger load(CompoundTag tag) {
        HandsLedger ledger = new HandsLedger();
        for (Tag raw : tag.getList("equipages", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Company company = new Company();
            company.ship = one.getLong("navire");
            company.sailed = one.getInt("mer");
            company.unpaid = one.getBoolean("impaye");
            for (Tag hand : one.getList("marins", Tag.TAG_COMPOUND)) {
                company.hands.add(Hand.load((CompoundTag) hand));
            }
            ledger.companies.put(one.getUUID("capitaine"), company);
        }
        for (Tag raw : tag.getList("blessures", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Map<BlockPos, BlockState> holes = new LinkedHashMap<>();
            for (Tag hole : one.getList("trous", Tag.TAG_COMPOUND)) {
                BlockState was = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),
                    ((CompoundTag) hole).getCompound("bloc"));
                if (!was.isAir()) {
                    holes.put(BlockPos.of(((CompoundTag) hole).getLong("ou")), was);
                }
            }
            ledger.wounds.put(one.getLong("navire"), holes);
        }
        return ledger;
    }
}
