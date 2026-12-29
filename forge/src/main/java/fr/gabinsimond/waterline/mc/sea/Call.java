package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Zone;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;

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

    Call(SeaEvent kind, String name, long born, Spot spot, Zone zone) {
        this.kind = kind;
        this.name = name;
        this.born = born;
        this.spot = spot;
        this.zone = zone;
    }

    String title() {
        return switch (kind) {
            case EPAVE -> "Épave au trésor";
            case CARGAISON -> "Cargaison abandonnée";
            default -> throw new IllegalStateException("pas un appel : " + kind);
        };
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
                return call;
            }
        }
        return null;
    }
}
