package fr.gabinsimond.waterline.mc.moderation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les joueurs muets et leur dossier, dans la sauvegarde du monde : ils valent sans la capitainerie. */
final class ModerationLedger extends SavedData {

    private static final String FILE = "waterline_moderation";
    /** Au-delà, les plus vieilles lignes se perdent ici. La capitainerie, elle, les garde. */
    static final int MAX_ENTRIES = 2000;

    private final Deque<Entry> entries = new ArrayDeque<>();
    /** La ligne qui rend chacun muet. Lue aussi hors du thread du serveur, là où Minecraft reçoit le chat. */
    private final Map<UUID, Entry> muted = new ConcurrentHashMap<>();
    /** Les avertissements qu'un absent n'a pas encore lus. */
    private final List<Entry> unread = new ArrayList<>();
    /** Les signalements réglés, par leur identifiant. */
    private final Set<String> settled = new HashSet<>();

    static ModerationLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(ModerationLedger::load, ModerationLedger::new, FILE);
    }

    void write(Entry entry) {
        if (entries.size() == MAX_ENTRIES) {
            settled.remove(entries.removeFirst().id());
        }
        entries.addLast(entry);
        setDirty();
    }

    void mute(Entry entry) {
        muted.put(entry.player(), entry);
        write(entry);
    }

    boolean unmute(UUID player) {
        setDirty();
        return muted.remove(player) != null;
    }

    /** Ce qui rend ce joueur muet à cette heure, ou {@code null}. */
    Entry silence(UUID player, long now) {
        Entry entry = muted.get(player);
        return entry == null || entry.until() > 0 && entry.until() <= now ? null : entry;
    }

    void leave(Entry warning) {
        unread.add(warning);
        setDirty();
    }

    /** Les avertissements reçus en son absence. Rendus une seule fois. */
    List<Entry> collect(UUID player) {
        List<Entry> his = unread.stream().filter(e -> e.player().equals(player)).toList();
        if (unread.removeAll(his)) {
            setDirty();
        }
        return his;
    }

    /** Les dernières lignes sur ce joueur, la plus récente d'abord. */
    List<Entry> about(UUID player, int max) {
        List<Entry> found = new ArrayList<>();
        for (var all = entries.descendingIterator(); all.hasNext() && found.size() < max; ) {
            Entry entry = all.next();
            if (entry.player().equals(player)) {
                found.add(entry);
            }
        }
        return found;
    }

    /** Les signalements que personne n'a réglés, le plus récent d'abord. */
    List<Entry> reports() {
        List<Entry> open = new ArrayList<>();
        for (var all = entries.descendingIterator(); all.hasNext(); ) {
            Entry entry = all.next();
            if (entry.kind().equals("signaler") && !settled.contains(entry.id())) {
                open.add(entry);
            }
        }
        return open;
    }

    /** Règle un signalement et le rend, ou {@code null} s'il est inconnu ou déjà réglé. */
    Entry settle(String id) {
        for (Entry entry : entries) {
            if (entry.id().equals(id) && entry.kind().equals("signaler") && settled.add(id)) {
                setDirty();
                return entry;
            }
        }
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        long now = System.currentTimeMillis();
        muted.keySet().removeIf(player -> silence(player, now) == null);
        tag.put("entries", list(entries));
        tag.put("muted", list(muted.values()));
        tag.put("unread", list(unread));
        ListTag closed = new ListTag();
        settled.forEach(id -> closed.add(StringTag.valueOf(id)));
        tag.put("settled", closed);
        return tag;
    }

    private static ListTag list(Iterable<Entry> all) {
        ListTag list = new ListTag();
        all.forEach(entry -> list.add(entry.save()));
        return list;
    }

    static ModerationLedger load(CompoundTag tag) {
        ModerationLedger ledger = new ModerationLedger();
        read(tag, "entries").forEach(ledger.entries::addLast);
        read(tag, "muted").forEach(entry -> ledger.muted.put(entry.player(), entry));
        ledger.unread.addAll(read(tag, "unread"));
        tag.getList("settled", Tag.TAG_STRING).forEach(id -> ledger.settled.add(id.getAsString()));
        return ledger;
    }

    private static List<Entry> read(CompoundTag tag, String field) {
        return tag.getList(field, Tag.TAG_COMPOUND).stream().map(one -> Entry.load((CompoundTag) one)).toList();
    }
}
