package fr.gabinsimond.waterline.mc.mooring;

import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.ship.ShipBlocks;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.primitives.AABBd;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Mettre une barque à l'eau, et la reprendre. Un navire à l'ancre en a une, et une seule : en demander une autre rappelle
 * la première, où qu'elle soit restée.
 */
public final class Barques extends SavedData {

    private static final String FILE = "waterline_barques";

    /** De la barque à la coque : au-delà, elle n'est pas « le long du bord ». */
    private static final double ALONGSIDE = 5;

    /** Demi-longueur et demi-largeur d'eau libre qu'il lui faut, en blocs. */
    private static final double HALF_LENGTH = 2.4;
    private static final double HALF_WIDTH = 1.1;

    /** Du pied du navire à l'eau libre, au plus. */
    private static final double REACH = 28;

    private final Map<Long, UUID> latest = new HashMap<>();

    static Barques of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Barques::load, Barques::new, FILE);
    }

    // ------------------------------------------------------------------ depuis le navire

    /** Depuis l'ancre : la barque du navire est mise à l'eau, ou l'on rejoint celle qui attend le long du bord. */
    public static void board(ServerPlayer player, LoadedServerShip ship) {
        ServerLevel level = player.serverLevel();
        if (!ship.isStatic()) {
            say(player, "Jetez l'ancre d'abord : on ne met pas de barque à l'eau en route.");
            return;
        }
        if (!CrewLedger.of(level.getServer()).mayUse(ship.getId(), player.getUUID())) {
            say(player, "Cette barque est celle d'un autre équipage.");
            return;
        }
        Barques ledger = of(level.getServer());
        UUID known = ledger.latest.get(ship.getId());
        if (known != null && level.getEntity(known) instanceof Barque out && !out.isRemoved()) {
            if (alongside(out, ship) && out.roomy()) {
                embark(player, out);
                return;
            }
            if (out.getPassengers().stream().anyMatch(one -> welcome(out, one))) {
                say(player, "Votre barque est en mer, avec quelqu'un à bord. Attendez son retour.");
                return;
            }
        }
        Barque barque = beside(level, player, ship).orElse(null);
        if (barque == null) {
            say(player, "Pas assez d'eau libre le long du bord pour la barque.");
            return;
        }
        barque.belongTo(ship.getId());
        ledger.latest.put(ship.getId(), barque.getUUID());
        ledger.setDirty();
        launch(level, barque);
        embark(player, barque);
    }

    /** De l'eau libre au plus près du joueur, d'un bord ou de l'autre, la barque dans l'axe du navire. */
    private static Optional<Barque> beside(ServerLevel level, ServerPlayer player, LoadedServerShip ship) {
        var turned = ship.getTransform().getShipToWorld();
        var box = ship.getShipAABB();
        if (box == null) {
            return Optional.empty();
        }
        boolean northward = box.maxZ() - box.minZ() >= box.maxX() - box.minX();
        Vector3d along = turned.transformDirection(northward ? new Vector3d(0, 0, 1) : new Vector3d(1, 0, 0));
        double long_ = Math.hypot(along.x, along.z);
        along.div(long_);
        for (double far = 1; far <= REACH; far += 0.5) {
            for (int side : new int[] {1, -1}) {
                double x = player.getX() - along.z * far * side;
                double z = player.getZ() + along.x * far * side;
                if (free(level, x, z, along.x, along.z)) {
                    return Optional.of(afloat(level, x, z, along.x, along.z));
                }
            }
        }
        return Optional.empty();
    }

    /** Une barque prêtée, sur l'eau la plus proche de ce point. */
    static Optional<Barque> lend(ServerLevel level, BlockPos from) {
        for (double far = 1.5; far <= 14; far += 0.5) {
            for (int way = 0; way < 16; way++) {
                double toX = Math.cos(way * Math.PI / 8);
                double toZ = Math.sin(way * Math.PI / 8);
                double x = from.getX() + 0.5 + toX * far;
                double z = from.getZ() + 0.5 + toZ * far;
                if (free(level, x, z, toX, toZ)) {
                    Barque barque = afloat(level, x, z, toX, toZ);
                    launch(level, barque);
                    return Optional.of(barque);
                }
            }
        }
        return Optional.empty();
    }

    /** Vrai s'il y a la place d'une barque dans cet axe : de l'eau dessous, rien dessus, ni quai, ni navire, ni barque. */
    private static boolean free(ServerLevel level, double x, double z, double alongX, double alongZ) {
        AABBd room = new AABBd(x - 3, Archipelago.SEA_LEVEL - 1, z - 3, x + 3, Archipelago.SEA_LEVEL + 2, z + 3);
        var ships = VSGameUtilsKt.getShipsIntersecting(level, room);
        for (double u = -HALF_LENGTH; u <= HALF_LENGTH; u += 0.6) {
            for (double v = -HALF_WIDTH; v <= HALF_WIDTH; v += 0.55) {
                double px = x + alongX * u - alongZ * v;
                double pz = z + alongZ * u + alongX * v;
                BlockPos water = BlockPos.containing(px, Archipelago.WATER_TOP, pz);
                if (!level.isLoaded(water) || !level.getFluidState(water).is(FluidTags.WATER)
                        || !level.getBlockState(water).getCollisionShape(level, water).isEmpty()
                        || !level.getBlockState(water.above()).isAir() || !level.getBlockState(water.above(2)).isAir()) {
                    return false;
                }
                for (Ship near : ships) {
                    for (double y = Archipelago.WATER_TOP; y < Archipelago.WATER_TOP + 3; y += 0.8) {
                        Vector3d in = near.getTransform().getWorldToShip().transformPosition(new Vector3d(px, y, pz));
                        if (!ShipBlocks.at(level, BlockPos.containing(in.x, in.y, in.z)).isAir()) {
                            return false;
                        }
                    }
                }
            }
        }
        return level.getEntitiesOfClass(Barque.class, new AABB(room.minX, room.minY, room.minZ,
            room.maxX, room.maxY, room.maxZ)).isEmpty();
    }

    private static Barque afloat(ServerLevel level, double x, double z, double toX, double toZ) {
        Barque barque = new Barque(MooringRegistry.BARQUE.get(), level);
        float yaw = (float) Mth.atan2(-toX, toZ) * Mth.RAD_TO_DEG;
        barque.moveTo(x, Archipelago.WATER_TOP + 0.45, z, yaw, 0);
        return barque;
    }

    private static void launch(ServerLevel level, Barque barque) {
        level.addFreshEntity(barque);
        level.playSound(null, barque.blockPosition(), SoundEvents.BOAT_PADDLE_WATER, SoundSource.NEUTRAL, 1, 0.8f);
    }

    static void embark(ServerPlayer player, Barque barque) {
        player.stopRiding();
        player.setYRot(barque.getYRot());
        barque.seat(player);
    }

    // ------------------------------------------------------------------ à la barque

    /** Vrai pour l'équipage de son navire, et pour qui monte avec lui. */
    static boolean welcome(Barque barque, Entity one) {
        MinecraftServer server = barque.getServer();
        CrewLedger crews = server == null ? null : CrewLedger.of(server);
        return crews == null || barque.ship() == 0 || crews.mayUse(barque.ship(), one.getUUID())
            || barque.getPassengers().stream().anyMatch(rower -> crews.mayUse(barque.ship(), rower.getUUID()));
    }

    /** Vrai quand la barque a fini de servir : hissée à bord, rendue au passeur, ou remplacée par une autre. */
    static boolean done(ServerLevel level, Barque barque, int emptyFor) {
        if (barque.isVehicle() || barque.waiting()) {
            return false;
        }
        if (barque.ship() == 0) {
            return emptyFor >= MooringSettings.LOAN.get() * 20;
        }
        UUID latest = of(level.getServer()).latest.get(barque.ship());
        if (latest != null && !latest.equals(barque.getUUID())) {
            return true;
        }
        if (!barque.hoistable(emptyFor)) {
            return false;
        }
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (ship.getId() == barque.ship() && alongside(barque, ship)) {
                level.playSound(null, barque.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.NEUTRAL, 1, 0.7f);
                return true;
            }
        }
        return false;
    }

    private static boolean alongside(Barque barque, LoadedServerShip ship) {
        AABB near = barque.getBoundingBox().inflate(ALONGSIDE);
        for (Ship one : VSGameUtilsKt.getShipsIntersecting(barque.level(), near)) {
            if (one.getId() == ship.getId()) {
                return true;
            }
        }
        return false;
    }

    static void say(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }

    // ------------------------------------------------------------------ garder

    private static Barques load(CompoundTag tag) {
        Barques ledger = new Barques();
        for (Tag raw : tag.getList("barques", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ledger.latest.put(one.getLong("navire"), one.getUUID("barque"));
        }
        return ledger;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        latest.forEach((ship, barque) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("navire", ship);
            one.putUUID("barque", barque);
            all.add(one);
        });
        tag.put("barques", all);
        return tag;
    }
}
