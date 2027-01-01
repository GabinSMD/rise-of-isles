package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Lane;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les navires de passage, vus ou non, dans la sauvegarde du monde. */
final class TrafficLedger extends SavedData {

    private static final String FILE = "waterline_trafic";

    /** Un marchand ou une patrouille. Loin des joueurs, il n'est que ces quelques nombres. */
    static final class Passage {
        final int id;
        final Voyager.Kind kind;
        String name;
        /** L'escale d'où il vient ou attend, et celle où il va. */
        String from = "";
        String to = "";
        Lane lane;
        double along;
        /** Au mouillage, ou perdu et pas encore remplacé, jusqu'à cet instant. */
        long until;
        /** Coulé ou pris : un autre prendra sa place. */
        boolean lost;
        /** Le vrai navire, ou zéro s'il n'est qu'un point sur la carte. */
        long ship;
        /** Ce qui lui reste, pour ne pas le retrouver tout neuf en revenant. −1 : au complet. */
        int hands = -1;
        int crates = -1;
        /** Quand on a essayé pour la dernière fois de le montrer. Pas sauvegardé. */
        long tried;

        Passage(int id, Voyager.Kind kind, String name) {
            this.id = id;
            this.kind = kind;
            this.name = name;
        }

        /** Où il est quand personne ne le voit. Chacun tient sa droite, plus ou moins au large. */
        Lane.Mark mark() {
            return lane.at(along, 24 + id % 3 * 7);
        }

        boolean waiting(long now) {
            return until > now;
        }
    }

    private final List<Passage> passages = new ArrayList<>();
    private int last;

    static TrafficLedger of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TrafficLedger::load, TrafficLedger::new, FILE);
    }

    List<Passage> passages() {
        return passages;
    }

    Optional<Passage> passage(int id) {
        return passages.stream().filter(one -> one.id == id).findFirst();
    }

    Passage add(Voyager.Kind kind, String name) {
        Passage one = new Passage(++last, kind, name);
        passages.add(one);
        setDirty();
        return one;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        for (Passage one : passages) {
            CompoundTag raw = new CompoundTag();
            raw.putInt("id", one.id);
            raw.putString("kind", one.kind.file);
            raw.putString("name", one.name);
            raw.putString("from", one.from);
            raw.putString("to", one.to);
            raw.putDouble("along", one.along);
            raw.putLong("until", one.until);
            raw.putBoolean("lost", one.lost);
            raw.putLong("ship", one.ship);
            raw.putInt("hands", one.hands);
            raw.putInt("crates", one.crates);
            if (one.lane != null) {
                raw.putLongArray("lane", one.lane.points().stream()
                    .flatMap(at -> java.util.stream.Stream.of(at[0], at[1]))
                    .mapToLong(Double::doubleToLongBits).toArray());
            }
            all.add(raw);
        }
        tag.put("passages", all);
        tag.putInt("last", last);
        return tag;
    }

    private static TrafficLedger load(CompoundTag tag) {
        TrafficLedger ledger = new TrafficLedger();
        ledger.last = tag.getInt("last");
        for (Tag any : tag.getList("passages", Tag.TAG_COMPOUND)) {
            CompoundTag raw = (CompoundTag) any;
            Passage one = new Passage(raw.getInt("id"), Voyager.Kind.of(raw.getString("kind")), raw.getString("name"));
            one.from = raw.getString("from");
            one.to = raw.getString("to");
            one.along = raw.getDouble("along");
            one.until = raw.getLong("until");
            one.lost = raw.getBoolean("lost");
            one.ship = raw.getLong("ship");
            one.hands = raw.getInt("hands");
            one.crates = raw.getInt("crates");
            long[] lane = raw.getLongArray("lane");
            if (lane.length >= 2) {
                List<double[]> points = new ArrayList<>();
                for (int i = 0; i + 1 < lane.length; i += 2) {
                    points.add(new double[] {Double.longBitsToDouble(lane[i]), Double.longBitsToDouble(lane[i + 1])});
                }
                one.lane = new Lane(points);
            }
            ledger.passages.add(one);
        }
        return ledger;
    }
}
