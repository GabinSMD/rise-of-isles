package fr.gabinsimond.waterline.mc.trade;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trade.Market;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** L'encombrement de chaque étal, avec l'heure du dernier échange. */
public final class MarketLedger extends SavedData {

    private static final String FILE = "waterline_marche";

    private record Stall(double glut, long tick) {}

    private final Map<String, Stall> stalls = new HashMap<>();

    static MarketLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(MarketLedger::load, MarketLedger::new, FILE);
    }

    private static String key(Harbour port, Commodity commodity) {
        return port.id() + "." + commodity.id();
    }

    double glut(Harbour port, Commodity commodity, Market market, long now) {
        Stall stall = stalls.get(key(port, commodity));
        return stall == null ? 0.0 : market.settle(stall.glut(), now - stall.tick());
    }

    void trade(Harbour port, Commodity commodity, int count, Market market, long now) {
        stalls.put(key(port, commodity), new Stall(
            Market.after(port, commodity, glut(port, commodity, market, now), count), now));
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        stalls.forEach((key, stall) -> {
            CompoundTag one = new CompoundTag();
            one.putDouble("glut", stall.glut());
            one.putLong("tick", stall.tick());
            tag.put(key, one);
        });
        return tag;
    }

    static MarketLedger load(CompoundTag tag) {
        MarketLedger ledger = new MarketLedger();
        for (String key : tag.getAllKeys()) {
            CompoundTag one = tag.getCompound(key);
            ledger.stalls.put(key, new Stall(one.getDouble("glut"), one.getLong("tick")));
        }
        return ledger;
    }
}
