package fr.gabinsimond.waterline.mc.season;

import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.net.LiveryView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * La livrée de chaque navire, dans la sauvegarde du monde.
 *
 * <p>Un navire garde la sienne quand il change de main : une prise se voit. Ses blocs, eux, ne changent jamais, et
 * chaque client la peint pour lui.
 */
public final class Liveries extends SavedData {

    private static final String FILE = "waterline_livrees";

    /** Autour de la coque, on est encore à bord : un beaupré, une échelle. */
    private static final double MARGIN = 3;

    /** @param berth l'emplacement du navire dans le chantier : un client peint avant même de connaître le navire */
    private record Dressed(long berth, Worn livery) {}

    private final Map<Long, Dressed> ships = new HashMap<>();

    public static Liveries of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Liveries::load, Liveries::new, FILE);
    }

    static Outcome dress(ServerPlayer player, Worn livery) {
        Ship ship = under(player).orElse(null);
        if (ship == null) {
            return Ports.no("Montez d'abord à bord de votre navire.");
        }
        if (!mine(player, ship)) {
            return Ports.no("Ce navire n'est pas à vous.");
        }
        Liveries all = of(player.server);
        Dressed dressed = new Dressed(berth(ship), livery);
        all.ships.put(ship.getId(), dressed);
        all.setDirty();
        WaterlineNetwork.showAll(new LiveryView(Map.of(dressed.berth, livery.reward()), false));
        return Ports.yes("Votre navire change d'allure.");
    }

    static Outcome undress(ServerPlayer player) {
        Ship ship = under(player).orElse(null);
        if (ship == null) {
            return Ports.no("Montez d'abord à bord de votre navire.");
        }
        if (!mine(player, ship)) {
            return Ports.no("Ce navire n'est pas à vous.");
        }
        Liveries all = of(player.server);
        Dressed old = all.ships.remove(ship.getId());
        if (old != null) {
            all.setDirty();
            WaterlineNetwork.showAll(LiveryView.bare(old.berth));
        }
        return Ports.yes("Votre navire retrouve son bois.");
    }

    /** Celle du navire où se tient ce joueur. */
    static Optional<Worn> aboard(ServerPlayer player) {
        return under(player).flatMap(ship -> of(player.server).worn(ship.getId()));
    }

    public Optional<Worn> worn(long ship) {
        return Optional.ofNullable(ships.get(ship)).map(Dressed::livery);
    }

    /** Un arrivant apprend d'un coup toutes les livrées. */
    static void greet(ServerPlayer player) {
        Map<Long, Reward> all = new HashMap<>();
        of(player.server).ships.values().forEach(one -> all.put(one.berth, one.livery.reward()));
        WaterlineNetwork.show(player, new LiveryView(all, true));
    }

    /** Oublie les navires qui n'existent plus. */
    public void retainShips(Set<Long> alive) {
        if (ships.keySet().retainAll(alive)) {
            setDirty();
        }
    }

    private static boolean mine(ServerPlayer player, Ship ship) {
        CrewLedger crews = CrewLedger.of(player.server);
        return crews.masterOf(ship.getId()).filter(master -> crews.roster().together(master, player.getUUID())).isPresent();
    }

    /** Le navire où se tient ce joueur ; bord à bord, plutôt le sien, puis le plus proche. */
    private static Optional<Ship> under(ServerPlayer player) {
        return VSGameUtilsKt.getShipObjectWorld(player.serverLevel()).getLoadedShips().stream()
            .map(ship -> (Ship) ship)
            .filter(ship -> VSGameUtilsKt.getDimensionId(player.level()).equals(ship.getChunkClaimDimension()))
            .filter(ship -> {
                AABBdc hull = ship.getWorldAABB();
                return player.getX() > hull.minX() - MARGIN && player.getX() < hull.maxX() + MARGIN
                    && player.getZ() > hull.minZ() - MARGIN && player.getZ() < hull.maxZ() + MARGIN
                    && player.getY() > hull.minY() - MARGIN && player.getY() < hull.maxY() + MARGIN;
            })
            .min(Comparator.comparing((Ship ship) -> !mine(player, ship)).thenComparingDouble(ship -> {
                AABBdc hull = ship.getWorldAABB();
                return Math.hypot((hull.minX() + hull.maxX()) / 2 - player.getX(),
                    (hull.minZ() + hull.maxZ()) / 2 - player.getZ());
            }));
    }

    private static long berth(Ship ship) {
        return LiveryView.berth(ship.getChunkClaim().getXMiddle(), ship.getChunkClaim().getZMiddle());
    }

    // ------------------------------------------------------------------ sauvegarde

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        ships.forEach((ship, dressed) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("ship", ship);
            one.putLong("berth", dressed.berth);
            one.putInt("season", dressed.livery.season());
            one.putString("piece", dressed.livery.reward().id());
            all.add(one);
        });
        tag.put("ships", all);
        return tag;
    }

    static Liveries load(CompoundTag tag) {
        Liveries liveries = new Liveries();
        for (Tag raw : tag.getList("ships", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            Reward.byId(one.getString("piece")).filter(piece -> piece.kind() == Reward.Kind.LIVERY)
                .ifPresent(piece -> liveries.ships.put(one.getLong("ship"),
                    new Dressed(one.getLong("berth"), new Worn(one.getInt("season"), piece))));
        }
        return liveries;
    }
}
