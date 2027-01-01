package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.mc.port.Goods;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les navires sans joueur et les coffres enterrés, dans la sauvegarde du monde. */
public final class SeaLedger extends SavedData {

    private static final String FILE = "waterline_mer";

    /** Une carte perdue ne doit pas laisser un coffre à surveiller pour toujours. */
    private static final int TREASURES = 200;

    /** Un coffre promis par une carte. Il n'est mis en terre que quand quelqu'un approche. */
    static final class Hoard {
        final BlockPos pos;
        final String isle;
        /** Celui dont l'histoire passe par ce coffre, ou {@code null} : le coffre l'attend, même déjà vidé. */
        final UUID seeker;
        boolean buried;
        boolean opened;

        Hoard(BlockPos pos, String isle, UUID seeker, boolean buried, boolean opened) {
            this.pos = pos;
            this.isle = isle;
            this.seeker = seeker;
            this.buried = buried;
            this.opened = opened;
        }
    }

    private final Map<Long, Voyager> voyagers = new LinkedHashMap<>();
    private final List<Hoard> hoards = new ArrayList<>();
    private final List<Ruin> ruins = new ArrayList<>();
    /** Des doublons gagnés par quelqu'un qui n'était plus là pour les recevoir. */
    private final Map<UUID, Integer> dues = new LinkedHashMap<>();
    private Call call;
    /** Où dort l'épave de l'histoire, ou {@code null} tant que personne ne l'a cherchée. */
    private BlockPos wreck;
    private boolean sunk;

    public static SeaLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(SeaLedger::load, SeaLedger::new, FILE);
    }

    public Optional<Voyager> voyager(long ship) {
        return Optional.ofNullable(voyagers.get(ship));
    }

    List<Voyager> voyagers() {
        return List.copyOf(voyagers.values());
    }

    void launch(Voyager one) {
        voyagers.put(one.ship, one);
        setDirty();
    }

    void forget(long ship) {
        voyagers.remove(ship);
        setDirty();
    }

    List<Hoard> hoards() {
        return List.copyOf(hoards);
    }

    /** @param seeker celui dont l'histoire passe par là, ou {@code null} pour un trésor ordinaire */
    void promise(BlockPos pos, String isle, UUID seeker) {
        hoards.add(new Hoard(pos, isle, seeker, false, false));
        if (hoards.stream().filter(one -> one.seeker == null).count() > TREASURES) {
            hoards.remove(hoards.stream().filter(one -> one.seeker == null).findFirst().orElseThrow());
        }
        setDirty();
    }

    Optional<Hoard> soughtBy(UUID player) {
        return hoards.stream().filter(one -> player.equals(one.seeker)).findFirst();
    }

    Optional<BlockPos> wreck() {
        return Optional.ofNullable(wreck);
    }

    boolean sunk() {
        return sunk;
    }

    /** @param built vrai une fois l'épave posée au fond */
    void wreck(BlockPos where, boolean built) {
        wreck = where;
        sunk = built;
        setDirty();
    }

    void found(Hoard hoard) {
        hoards.remove(hoard);
        setDirty();
    }

    /** L'appel en cours, ou null. */
    Call call() {
        return call;
    }

    void call(Call next) {
        call = next;
        setDirty();
    }

    List<Ruin> ruins() {
        return ruins.isEmpty() ? List.of() : List.copyOf(ruins);
    }

    void ruin(Ruin ruin) {
        ruins.add(ruin);
        setDirty();
    }

    void cleared(Ruin ruin) {
        ruins.remove(ruin);
        setDirty();
    }

    /** Paie ce joueur, tout de suite s'il est là, à son retour sinon. */
    void owe(ServerLevel level, UUID who, int doubloons, String why) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(who);
        if (player == null) {
            dues.merge(who, doubloons, Integer::sum);
            setDirty();
        } else {
            pay(player, doubloons, why);
        }
    }

    void settle(ServerPlayer player) {
        Integer doubloons = dues.remove(player.getUUID());
        if (doubloons != null) {
            setDirty();
            pay(player, doubloons, "Gagné en mer, en votre absence");
        }
    }

    private static void pay(ServerPlayer player, int doubloons, String why) {
        Goods.pay(player, doubloons);
        player.sendSystemMessage(Component.literal(why + " : " + doubloons + " doublons.").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag ships = new ListTag();
        voyagers.values().forEach(one -> ships.add(one.save()));
        tag.put("ships", ships);
        ListTag chests = new ListTag();
        for (Hoard hoard : hoards) {
            CompoundTag one = new CompoundTag();
            one.putLong("pos", hoard.pos.asLong());
            one.putString("isle", hoard.isle);
            one.putBoolean("buried", hoard.buried);
            if (hoard.seeker != null) {
                one.putUUID("seeker", hoard.seeker);
                one.putBoolean("opened", hoard.opened);
            }
            chests.add(one);
        }
        tag.put("hoards", chests);
        ListTag wrecks = new ListTag();
        ruins.forEach(ruin -> wrecks.add(ruin.save()));
        tag.put("ruins", wrecks);
        CompoundTag owed = new CompoundTag();
        dues.forEach((who, doubloons) -> owed.putInt(who.toString(), doubloons));
        tag.put("dues", owed);
        if (call != null) {
            tag.put("call", call.save());
        }
        if (wreck != null) {
            tag.putLong("wreck", wreck.asLong());
            tag.putBoolean("sunk", sunk);
        }
        return tag;
    }

    private static SeaLedger load(CompoundTag tag) {
        SeaLedger ledger = new SeaLedger();
        for (Tag raw : tag.getList("ships", Tag.TAG_COMPOUND)) {
            Voyager one = Voyager.load((CompoundTag) raw);
            ledger.voyagers.put(one.ship, one);
        }
        for (Tag raw : tag.getList("hoards", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ledger.hoards.add(new Hoard(BlockPos.of(one.getLong("pos")), one.getString("isle"),
                one.hasUUID("seeker") ? one.getUUID("seeker") : null, one.getBoolean("buried"), one.getBoolean("opened")));
        }
        if (tag.contains("wreck")) {
            ledger.wreck = BlockPos.of(tag.getLong("wreck"));
            ledger.sunk = tag.getBoolean("sunk");
        }
        for (Tag raw : tag.getList("ruins", Tag.TAG_COMPOUND)) {
            ledger.ruins.add(Ruin.load((CompoundTag) raw));
        }
        CompoundTag owed = tag.getCompound("dues");
        owed.getAllKeys().forEach(who -> ledger.dues.put(UUID.fromString(who), owed.getInt(who)));
        if (tag.contains("call")) {
            ledger.call = Call.load(tag.getCompound("call"));
        }
        return ledger;
    }
}
