package fr.gabinsimond.waterline.mc.guide;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Qui a accepté quelles règles, et où en sont les nouveaux venus. Dans la sauvegarde du monde. */
final class WelcomeLedger extends SavedData {

    private static final String FILE = "waterline_accueil";

    /** Le guide, pour un joueur : jamais proposé, en route, ou terminé d'une façon ou d'une autre. */
    enum Guide { NEW, ON, OFF, DONE }

    /**
     * @param edition la dernière édition des règles acceptée, 0 pour aucune
     */
    record Entry(int edition, Guide guide, boolean talked, boolean afloat, boolean chart) {

        static final Entry BLANK = new Entry(0, Guide.NEW, false, false, false);

        Entry accepted(int now) {
            return new Entry(now, guide, talked, afloat, chart);
        }

        Entry with(Guide now) {
            return new Entry(edition, now, talked, afloat, chart);
        }

        Entry spoke() {
            return new Entry(edition, guide, true, afloat, chart);
        }

        Entry embarked() {
            return new Entry(edition, guide, talked, true, chart);
        }

        Entry read() {
            return new Entry(edition, guide, talked, afloat, true);
        }
    }

    private final Map<UUID, Entry> entries = new HashMap<>();

    static WelcomeLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(WelcomeLedger::load, WelcomeLedger::new, FILE);
    }

    Entry of(UUID player) {
        return entries.getOrDefault(player, Entry.BLANK);
    }

    void write(UUID player, Entry entry) {
        if (!entry.equals(entries.put(player, entry))) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        entries.forEach((player, entry) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("player", player);
            one.putInt("edition", entry.edition());
            one.putString("guide", entry.guide().name());
            one.putBoolean("talked", entry.talked());
            one.putBoolean("afloat", entry.afloat());
            one.putBoolean("chart", entry.chart());
            all.add(one);
        });
        tag.put("players", all);
        return tag;
    }

    static WelcomeLedger load(CompoundTag tag) {
        WelcomeLedger ledger = new WelcomeLedger();
        for (Tag raw : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Guide guide = Guide.OFF; // un état écrit par une autre version : on ne le dérange plus
            for (Guide known : Guide.values()) {
                if (known.name().equals(one.getString("guide"))) {
                    guide = known;
                }
            }
            ledger.entries.put(one.getUUID("player"), new Entry(one.getInt("edition"), guide,
                one.getBoolean("talked"), one.getBoolean("afloat"), one.getBoolean("chart")));
        }
        return ledger;
    }
}
