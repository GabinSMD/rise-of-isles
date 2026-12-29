package fr.gabinsimond.waterline.mc.staff;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.SavedData;

/** Où ramener ceux qui observent, dans la sauvegarde du monde : un arrêt du serveur ne laisse personne en fantôme. */
final class WatchLedger extends SavedData {

    private static final String FILE = "waterline_observation";

    /** Sa place et son mode de jeu d'avant. */
    record Post(String dimension, double x, double y, double z, float yaw, float pitch, GameType mode) {

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("dimension", dimension);
            tag.putDouble("x", x);
            tag.putDouble("y", y);
            tag.putDouble("z", z);
            tag.putFloat("yaw", yaw);
            tag.putFloat("pitch", pitch);
            tag.putString("mode", mode.getName());
            return tag;
        }

        static Post load(CompoundTag tag) {
            return new Post(tag.getString("dimension"), tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"),
                tag.getFloat("yaw"), tag.getFloat("pitch"), GameType.byName(tag.getString("mode"), GameType.SURVIVAL));
        }
    }

    private final Map<UUID, Post> posts = new HashMap<>();

    static WatchLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WatchLedger::load, WatchLedger::new, FILE);
    }

    /** Retient le point de départ. Passer d'un joueur à l'autre ne le change pas. */
    boolean leave(UUID player, Post post) {
        setDirty();
        return posts.putIfAbsent(player, post) == null;
    }

    /** Rend sa place, et l'oublie. {@code null} s'il n'observait pas. */
    Post back(UUID player) {
        setDirty();
        return posts.remove(player);
    }

    boolean holds(UUID player) {
        return posts.containsKey(player);
    }

    Set<UUID> watchers() {
        return Set.copyOf(posts.keySet());
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        posts.forEach((player, post) -> {
            CompoundTag one = post.save();
            one.putUUID("player", player);
            all.add(one);
        });
        tag.put("posts", all);
        return tag;
    }

    static WatchLedger load(CompoundTag tag) {
        WatchLedger ledger = new WatchLedger();
        for (Tag raw : tag.getList("posts", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ledger.posts.put(one.getUUID("player"), Post.load(one));
        }
        return ledger;
    }
}
