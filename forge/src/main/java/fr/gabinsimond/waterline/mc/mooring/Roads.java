package fr.gabinsimond.waterline.mc.mooring;

import fr.gabinsimond.waterline.core.port.Roadstead;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.sea.SeaLedger;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import java.util.BitSet;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * La rade de l'île de départ : des eaux neutres où les navires restent à l'ancre. On gagne la terre en barque.
 *
 * <p>Sans île de départ dans le monde, il n'y a pas de rade.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Roads {

    private static final int WATCH = 10;

    private static final Set<ServerPlayer> INSIDE = Collections.newSetFromMap(new WeakHashMap<>());

    /** La dernière rade calculée, et de quoi elle l'a été. */
    private record Drawn(BitSet shore, int shoal, int width, Roadstead road) {}

    private static volatile Drawn drawn;

    private Roads() {}

    /** La rade de ce monde, s'il en a une. */
    static Optional<Roadstead> of(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) {
            return Optional.empty();
        }
        int shoal = MooringSettings.SHOAL.get();
        int width = MooringSettings.WIDTH.get();
        Shore shore = Shore.of(level.getServer());
        if (shore.land.isEmpty()) {
            return Optional.empty();
        }
        Drawn known = drawn;
        if (known == null || known.shore != shore.land || known.shoal != shoal || known.width != width) {
            known = new Drawn(shore.land, shoal, width,
                new Roadstead(shore.x, shore.z, shore.wide, shore.deep, shore.land, shoal, width));
            drawn = known;
        }
        return Optional.of(known.road);
    }

    /** À la fin de la construction de l'île, quand tous ses blocs sont en mémoire : relève son rivage. */
    public static void survey(ServerLevel level, BoundingBox box) {
        Shore.of(level.getServer()).draw(level, box);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        drawn = null; // en solo la JVM survit au monde
    }

    /** Vrai sur l'île de départ et dans sa rade : ni combat naval, ni pirate. */
    public static boolean neutral(ServerLevel level, double x, double z) {
        return of(level).filter(road -> road.holds(x, z)).isPresent();
    }

    /** Vrai là où la rade retient les navires : il n'y a pas assez de fond. */
    public static boolean shallow(ServerLevel level, double x, double z) {
        return of(level).filter(road -> road.shallow(x, z)).isPresent();
    }

    /** Vrai pour un navire dans la rade, à l'ancre ou non. */
    public static boolean within(ServerLevel level, LoadedServerShip ship) {
        var at = ship.getTransform().getPositionInWorld();
        return neutral(level, at.x(), at.z());
    }

    /** Vrai pour un navire à l'ancre dans la rade : il est à l'abri comme à quai. */
    public static boolean moored(ServerLevel level, LoadedServerShip ship) {
        return ship.isStatic() && within(level, ship);
    }

    /** Vrai si une coque posée là tient tout entière dans la rade, au-delà des hauts-fonds. */
    public static boolean berth(ServerLevel level, double minX, double minZ, double maxX, double maxZ) {
        Roadstead road = of(level).orElse(null);
        if (road == null) {
            return false;
        }
        for (int i = 0; i <= 2; i++) {
            for (int k = 0; k <= 2; k++) {
                double x = minX + (maxX - minX) * i / 2;
                double z = minZ + (maxZ - minZ) * k / 2;
                if (road.shallow(x, z) || !road.holds(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ les hauts-fonds

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.getGameTime() % WATCH != 0) {
            return;
        }
        Roadstead road = of(level).orElse(null);
        if (road == null) {
            return;
        }
        String here = VSGameUtilsKt.getDimensionId(level);
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (!here.equals(ship.getChunkClaimDimension())) {
                continue;
            }
            EbbAttachment ebb = ship.getAttachment(EbbAttachment.class);
            boolean shallow = !ship.isStatic() && touches(road, ship);
            if (ebb == null && !shallow) {
                continue;
            }
            if (ebb == null) {
                ebb = ship.getOrPutAttachment(EbbAttachment.class, EbbAttachment::new);
            }
            if (shallow && !ebb.running()) {
                warn(level, ship);
            }
            ebb.run(shallow ? road : null,
                ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new).rig().bow());
        }
    }

    /** Vrai si un bout de la coque est sur les hauts-fonds. */
    private static boolean touches(Roadstead road, LoadedServerShip ship) {
        AABBdc box = ship.getWorldAABB();
        for (int i = 0; i <= 2; i++) {
            for (int k = 0; k <= 2; k++) {
                if (road.shallow(box.minX() + (box.maxX() - box.minX()) * i / 2,
                        box.minZ() + (box.maxZ() - box.minZ()) * k / 2)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void warn(ServerLevel level, LoadedServerShip ship) {
        for (ServerPlayer player : level.players()) {
            if (Voyages.under(player).filter(under -> under.getId() == ship.getId()).isPresent()) {
                player.displayClientMessage(Component.literal(
                    "Trop peu d'eau : le courant vous ramène au large. Jetez l'ancre et finissez en barque."), true);
            }
        }
    }

    // ------------------------------------------------------------------ entrer dans la rade

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0) {
            return;
        }
        if (!neutral(player.serverLevel(), player.getX(), player.getZ())) {
            INSIDE.remove(player);
        } else if (INSIDE.add(player) && Voyages.under(player).filter(ship ->
                SeaLedger.of(player.server).voyager(ship.getId()).isEmpty()).isPresent()) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(15, 70, 25));
            player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.literal("Eaux neutres : jetez l'ancre ici")
                    .withStyle(ChatFormatting.GRAY)));
            player.connection.send(new ClientboundSetTitleTextPacket(
                Component.literal("La rade").withStyle(ChatFormatting.GOLD)));
        }
    }

    // ------------------------------------------------------------------ le rivage

    /** Le relevé de l'île, gardé avec la sauvegarde : ses morceaux de monde ne sont pas toujours en mémoire. */
    private static final class Shore extends SavedData {

        private static final String FILE = "waterline_rivage";

        /** De la quille d'un navire à portée de barque : ce qui affleure compte comme la terre. */
        private static final int LOWEST = 58;
        private static final int HIGHEST = 66;

        private int x;
        private int z;
        private int wide;
        private int deep;
        private BitSet land = new BitSet();

        static Shore of(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(Shore::load, Shore::new, FILE);
        }

        void draw(ServerLevel level, BoundingBox box) {
            x = box.minX();
            z = box.minZ();
            wide = (box.getXSpan() + Roadstead.CELL - 1) / Roadstead.CELL;
            deep = (box.getZSpan() + Roadstead.CELL - 1) / Roadstead.CELL;
            BitSet found = new BitSet(wide * deep);
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), LOWEST, box.minZ(), box.maxX(), HIGHEST, box.maxZ())) {
                if (level.getBlockState(pos).blocksMotion()) {
                    found.set((pos.getZ() - z) / Roadstead.CELL * wide + (pos.getX() - x) / Roadstead.CELL);
                }
            }
            land = found;
            setDirty();
        }

        static Shore load(CompoundTag tag) {
            Shore shore = new Shore();
            shore.x = tag.getInt("x");
            shore.z = tag.getInt("z");
            shore.wide = tag.getInt("largeur");
            shore.deep = tag.getInt("profondeur");
            shore.land = BitSet.valueOf(tag.getLongArray("terre"));
            return shore;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putInt("x", x);
            tag.putInt("z", z);
            tag.putInt("largeur", wide);
            tag.putInt("profondeur", deep);
            tag.putLongArray("terre", land.toLongArray());
            return tag;
        }
    }
}
