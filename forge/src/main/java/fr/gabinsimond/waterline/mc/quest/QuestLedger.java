package fr.gabinsimond.waterline.mc.quest;

import fr.gabinsimond.waterline.core.quest.Logbook;
import fr.gabinsimond.waterline.core.quest.Logbook.Step;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Où en est chacun dans ses quêtes. Dans la sauvegarde du monde. */
final class QuestLedger extends SavedData {

    private static final String FILE = "waterline_quetes";

    private final Map<UUID, Logbook> logs = new HashMap<>();

    static QuestLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(QuestLedger::load, QuestLedger::new, FILE);
    }

    /** Qui le modifie appelle {@link #setDirty()}. */
    Logbook of(UUID player) {
        return logs.computeIfAbsent(player, who -> new Logbook());
    }

    void forget(UUID player) {
        logs.remove(player);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag all = new CompoundTag();
        logs.forEach((player, log) -> {
            CompoundTag open = new CompoundTag();
            log.open().forEach((quest, step) -> open.putIntArray(quest,
                IntStream.concat(IntStream.of(step.stage()), step.counts().stream().mapToInt(n -> n)).toArray()));
            CompoundTag done = new CompoundTag();
            log.done().forEach(done::putLong);
            CompoundTag one = new CompoundTag();
            one.put("en_cours", open);
            one.put("finies", done);
            CompoundTag marks = new CompoundTag();
            log.marks().forEach(marks::putString);
            one.put("souvenirs", marks);
            one.putString("suivie", log.followed());
            all.put(player.toString(), one);
        });
        tag.put("joueurs", all);
        return tag;
    }

    private static QuestLedger load(CompoundTag tag) {
        QuestLedger ledger = new QuestLedger();
        CompoundTag all = tag.getCompound("joueurs");
        for (String player : all.getAllKeys()) {
            CompoundTag one = all.getCompound(player);
            Map<String, Step> open = new LinkedHashMap<>();
            CompoundTag steps = one.getCompound("en_cours");
            for (String quest : steps.getAllKeys()) {
                int[] step = steps.getIntArray(quest);
                if (step.length > 0) {
                    List<Integer> counts = IntStream.of(step).skip(1).boxed().toList();
                    open.put(quest, new Step(step[0], counts));
                }
            }
            Map<String, Long> done = new LinkedHashMap<>();
            CompoundTag days = one.getCompound("finies");
            for (String quest : days.getAllKeys()) {
                if (days.contains(quest, Tag.TAG_LONG)) {
                    done.put(quest, days.getLong(quest));
                }
            }
            Map<String, String> marks = new LinkedHashMap<>();
            CompoundTag memories = one.getCompound("souvenirs");
            for (String mark : memories.getAllKeys()) {
                marks.put(mark, memories.getString(mark));
            }
            ledger.logs.put(UUID.fromString(player), Logbook.of(open, done, marks, one.getString("suivie")));
        }
        return ledger;
    }
}
