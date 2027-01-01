package fr.gabinsimond.waterline.mc.repute;

import fr.gabinsimond.waterline.core.repute.Act;
import fr.gabinsimond.waterline.core.repute.Repute;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** La réputation de chaque joueur, dans la sauvegarde du monde. */
final class ReputeLedger extends SavedData {

    private static final String FILE = "waterline_reputation";

    private final Map<UUID, Repute> reputes = new HashMap<>();

    static ReputeLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ReputeLedger::load, ReputeLedger::new, FILE);
    }

    /** Qui le modifie appelle ensuite {@link #setDirty()}. */
    Repute of(UUID player) {
        return reputes.computeIfAbsent(player, id -> new Repute());
    }

    /** Pour lire seulement : ne crée rien pour qui n'a pas d'histoire. */
    Repute peek(UUID player) {
        return reputes.getOrDefault(player, new Repute());
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        reputes.forEach((player, repute) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("player", player);
            one.putInt("score", repute.score());
            ListTag lines = new ListTag();
            repute.lines().forEach(line -> {
                CompoundTag leaf = new CompoundTag();
                leaf.putString("act", line.act().name());
                leaf.putInt("change", line.change());
                leaf.putLong("at", line.at());
                lines.add(leaf);
            });
            one.put("lines", lines);
            CompoundTag last = new CompoundTag();
            repute.last().forEach((act, at) -> last.putLong(act.name(), at));
            one.put("last", last);
            ListTag victims = new ListTag();
            repute.victims().forEach((victim, at) -> {
                CompoundTag leaf = new CompoundTag();
                leaf.putUUID("player", victim);
                leaf.putLong("at", at);
                victims.add(leaf);
            });
            one.put("victims", victims);
            all.add(one);
        });
        tag.put("players", all);
        return tag;
    }

    static ReputeLedger load(CompoundTag tag) {
        ReputeLedger ledger = new ReputeLedger();
        for (Tag raw : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            List<Repute.Line> lines = new ArrayList<>();
            for (Tag leaf : one.getList("lines", Tag.TAG_COMPOUND)) {
                CompoundTag line = (CompoundTag) leaf;
                act(line.getString("act")).ifPresent(act ->
                    lines.add(new Repute.Line(act, line.getInt("change"), line.getLong("at"))));
            }
            Map<Act, Long> last = new EnumMap<>(Act.class);
            CompoundTag pauses = one.getCompound("last");
            pauses.getAllKeys().forEach(key -> act(key).ifPresent(act -> last.put(act, pauses.getLong(key))));
            Map<UUID, Long> victims = new HashMap<>();
            for (Tag leaf : one.getList("victims", Tag.TAG_COMPOUND)) {
                victims.put(((CompoundTag) leaf).getUUID("player"), ((CompoundTag) leaf).getLong("at"));
            }
            ledger.of(one.getUUID("player")).restore(one.getInt("score"), lines, last, victims);
        }
        return ledger;
    }

    /** Vide pour un acte d'une autre version. */
    private static Optional<Act> act(String name) {
        return Arrays.stream(Act.values()).filter(act -> act.name().equals(name)).findFirst();
    }
}
