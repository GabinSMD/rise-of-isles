package fr.gabinsimond.waterline.mc.tavern;

import fr.gabinsimond.waterline.core.tavern.Bounties;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les primes en cours, et ce qui s'est échangé cette nuit au marché noir. Voyage avec la sauvegarde du monde. */
final class TavernLedger extends SavedData {

    private static final String FILE = "waterline_taverne";

    private final Bounties bounties = new Bounties();
    private long night = -1;
    /** Vendu cette nuit, par rareté. */
    private final Map<String, Integer> sold = new HashMap<>();
    /** Caisses recelées cette nuit, par joueur. */
    private final Map<UUID, Integer> fenced = new HashMap<>();

    static TavernLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TavernLedger::load, TavernLedger::new, FILE);
    }

    Bounties bounties() {
        return bounties;
    }

    private void turn(long tonight) {
        if (tonight != night) {
            night = tonight;
            sold.clear();
            fenced.clear();
            setDirty();
        }
    }

    int sold(long tonight, String rarity) {
        turn(tonight);
        return sold.getOrDefault(rarity, 0);
    }

    void sell(long tonight, String rarity) {
        turn(tonight);
        sold.merge(rarity, 1, Integer::sum);
        setDirty();
    }

    int fenced(long tonight, UUID player) {
        turn(tonight);
        return fenced.getOrDefault(player, 0);
    }

    void fence(long tonight, UUID player, int crates) {
        turn(tonight);
        fenced.merge(player, crates, Integer::sum);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag notices = new ListTag();
        bounties.notices().forEach(notice -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("tete", notice.target());
            one.putInt("prime", notice.sum());
            notices.add(one);
        });
        tag.put("primes", notices);
        tag.putLong("nuit", night);
        CompoundTag goods = new CompoundTag();
        sold.forEach(goods::putInt);
        tag.put("vendu", goods);
        CompoundTag crates = new CompoundTag();
        fenced.forEach((player, count) -> crates.putInt(player.toString(), count));
        tag.put("recele", crates);
        return tag;
    }

    private static TavernLedger load(CompoundTag tag) {
        TavernLedger ledger = new TavernLedger();
        for (Tag raw : tag.getList("primes", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ledger.bounties.raise(one.getUUID("tete"), one.getInt("prime"));
        }
        ledger.night = tag.getLong("nuit");
        CompoundTag goods = tag.getCompound("vendu");
        goods.getAllKeys().forEach(key -> ledger.sold.put(key, goods.getInt(key)));
        CompoundTag crates = tag.getCompound("recele");
        crates.getAllKeys().forEach(key -> ledger.fenced.put(UUID.fromString(key), crates.getInt(key)));
        return ledger;
    }
}
