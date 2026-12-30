package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.sea.Lane;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Zone;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.trade.Commodity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.LongStream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

/** Un appel lancé à tous les marins du serveur, tel qu'il est sauvegardé. {@link Calls} le mène. */
final class Call {

    final SeaEvent kind;
    /** Le nom du navire perdu. */
    final String name;
    final long born;
    Spot spot;
    Zone zone;
    /** Combien de fois le cercle s'est resserré. */
    int narrowed;
    /** Vrai quand quelqu'un l'a trouvé : la carte de tous montre alors l'endroit exact. */
    boolean found;
    /** Vrai quand il existe dans le monde, et plus seulement sur la carte. */
    boolean built;
    /** Le navire à la dérive, ou −1. */
    long ship = -1;
    /** Les coffres encore fermés. Leur butin n'y est mis que quand on les ouvre. */
    final List<BlockPos> chests = new ArrayList<>();
    /** Pour une foire : le port, et ce qu'il paie si cher. */
    Harbour port;
    Commodity goods;
    /** Pour une course ou un galion : l'arrivée, sa bouée, le meilleur temps en ticks et ceux qui l'ont fait. */
    Spot goal;
    boolean goalBuilt;
    long best;
    final Map<UUID, String> racers = new LinkedHashMap<>();
    /** Pour le vaisseau fantôme : 1 quand son équipage est levé, 2 quand son capitaine l'est. */
    int wave;
    /** Le capitaine est vaincu. Vrai juste avant la fin : inutile de le sauvegarder. */
    boolean beaten;
    /** Pour le galion : sa route, où il en est, sa frégate, et ce qui reste à bord des deux. −1 : au complet. */
    Lane lane;
    double along;
    long escort = -1;
    String escortName = "";
    int hands = -1;
    int guards = -1;
    int crates = -1;
    /** Ceux qui ont touché le prix de l'arrivée, ou qui se sont battus. */
    final Set<UUID> finishers = new HashSet<>();

    Call(SeaEvent kind, String name, long born, Spot spot, Zone zone) {
        this.kind = kind;
        this.name = name;
        this.born = born;
        this.spot = spot;
        this.zone = zone;
    }

    String title() {
        return Affair.of(kind).title();
    }

    /** Les noms de ceux qui mènent la course. */
    String winners() {
        return String.join(", ", racers.values());
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", kind.id());
        tag.putString("name", name);
        tag.putLong("born", born);
        tag.putIntArray("spot", new int[] {spot.x(), spot.z()});
        tag.putIntArray("zone", new int[] {zone.x(), zone.z(), zone.radius()});
        tag.putInt("narrowed", narrowed);
        tag.putBoolean("found", found);
        tag.putBoolean("built", built);
        tag.putLong("ship", ship);
        tag.put("chests", new LongArrayTag(chests.stream().mapToLong(BlockPos::asLong).toArray()));
        if (port != null) {
            tag.putString("port", port.name());
            tag.putString("goods", goods.id());
        }
        if (goal != null) {
            tag.putIntArray("goal", new int[] {goal.x(), goal.z()});
            tag.putBoolean("goalBuilt", goalBuilt);
            tag.putLong("best", best);
            CompoundTag names = new CompoundTag();
            racers.forEach((id, name) -> names.putString(id.toString(), name));
            tag.put("racers", names);
        }
        if (lane != null) {
            tag.putLongArray("lane", lane.points().stream().flatMapToLong(at ->
                LongStream.of(Double.doubleToLongBits(at[0]), Double.doubleToLongBits(at[1]))).toArray());
            tag.putDouble("along", along);
            tag.putLong("escort", escort);
            tag.putString("escortName", escortName);
            tag.putIntArray("left", new int[] {hands, guards, crates});
        }
        ListTag done = new ListTag();
        finishers.forEach(id -> done.add(NbtUtils.createUUID(id)));
        tag.put("finishers", done);
        tag.putInt("wave", wave);
        return tag;
    }

    /** Null si une version plus récente du mod l'a écrit. */
    static Call load(CompoundTag tag) {
        int[] spot = tag.getIntArray("spot");
        int[] zone = tag.getIntArray("zone");
        for (SeaEvent kind : SeaEvent.values()) {
            if (kind.shared() && kind.id().equals(tag.getString("kind")) && spot.length == 2 && zone.length == 3) {
                Call call = new Call(kind, tag.getString("name"), tag.getLong("born"), new Spot(spot[0], spot[1]),
                    new Zone(zone[0], zone[1], zone[2]));
                call.narrowed = tag.getInt("narrowed");
                call.found = tag.getBoolean("found");
                call.built = tag.getBoolean("built");
                call.ship = tag.getLong("ship");
                for (long pos : tag.getLongArray("chests")) {
                    call.chests.add(BlockPos.of(pos));
                }
                return call.more(tag) ? call : null;
            }
        }
        return null;
    }

    /** Ce qui dépend de la sorte d'appel. Faux s'il en manque : l'appel n'aurait plus de sens. */
    private boolean more(CompoundTag tag) {
        wave = tag.getInt("wave");
        tag.getList("finishers", Tag.TAG_INT_ARRAY).forEach(id -> finishers.add(NbtUtils.loadUUID(id)));
        if (kind == SeaEvent.FOIRE) {
            port = Arrays.stream(Harbour.values()).filter(one -> one.name().equals(tag.getString("port")))
                .findFirst().orElse(null);
            goods = Arrays.stream(Commodity.values()).filter(one -> one.id().equals(tag.getString("goods")))
                .findFirst().orElse(null);
            return port != null && goods != null && goods.source() != port;
        }
        if (kind == SeaEvent.COURSE) {
            int[] at = tag.getIntArray("goal");
            if (at.length != 2) {
                return false;
            }
            goal = new Spot(at[0], at[1]);
            goalBuilt = tag.getBoolean("goalBuilt");
            CompoundTag names = tag.getCompound("racers");
            names.getAllKeys().forEach(id -> racers.put(UUID.fromString(id), names.getString(id)));
            best = racers.isEmpty() ? 0 : tag.getLong("best");
        }
        if (kind == SeaEvent.GALION) {
            long[] raw = tag.getLongArray("lane");
            int[] left = tag.getIntArray("left");
            int[] end = tag.getIntArray("goal");
            if (raw.length < 4 || left.length != 3 || end.length != 2) {
                return false;
            }
            List<double[]> points = new ArrayList<>();
            for (int i = 0; i + 1 < raw.length; i += 2) {
                points.add(new double[] {Double.longBitsToDouble(raw[i]), Double.longBitsToDouble(raw[i + 1])});
            }
            lane = new Lane(points);
            goal = new Spot(end[0], end[1]);
            goalBuilt = true;
            along = tag.getDouble("along");
            escort = tag.getLong("escort");
            escortName = tag.getString("escortName");
            hands = left[0];
            guards = left[1];
            crates = left[2];
        }
        return true;
    }
}
