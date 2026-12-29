package fr.gabinsimond.waterline.mc.town;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.world.PortSite;
import fr.gabinsimond.waterline.core.world.TownPlan;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Entrer dans un port : débarquer face à lui, savoir où l'on est, et y être tranquille la nuit. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Arrival {

    /** On entre dans un port à cette distance du tableau, et on en sort un peu plus loin. */
    private static final double ENTER = 60;
    private static final double LEAVE = 90;

    /** Aucun monstre ne naît dans la ville. */
    private static final double PEACE = 80;

    private static final Map<ServerPlayer, Harbour> INSIDE = new WeakHashMap<>();

    /** Ceux qui sont sur l'île de départ, et à qui on l'a dit. */
    private static final Set<ServerPlayer> ASHORE = Collections.newSetFromMap(new WeakHashMap<>());

    private Arrival() {}

    /** Minecraft pose un nouveau venu face au sud, où que soit le port. On le tourne vers les maisons. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) == 0) {
            land(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getRespawnPosition() == null) {
            land(player);
        }
    }

    private static void land(ServerPlayer player) {
        if (StartIsle.welcome(player)) {
            return;
        }
        if (PortLedger.of(player.server).works(Harbour.BRAISE).isEmpty()) {
            return;
        }
        ArchipelWorld.of(player.server).ifPresent(world -> {
            PortSite site = world.isle(Harbour.BRAISE).port();
            TownPlan.Cell landing = TownPlan.landing(site);
            player.teleportTo(player.server.overworld(), landing.x() + 0.5, PortSite.Y,
                landing.z() + 0.5, Town.inland(site), 0);
        });
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0) {
            return;
        }
        ashore(player);
        Harbour was = INSIDE.get(player);
        if (was != null && within(player, was, LEAVE)) {
            return;
        }
        INSIDE.remove(player);
        for (Harbour harbour : Harbour.values()) {
            if (within(player, harbour, ENTER)) {
                INSIDE.put(player, harbour);
                announce(player, harbour);
                return;
            }
        }
    }

    private static boolean within(ServerPlayer player, Harbour harbour, double reach) {
        GlobalPos board = PortLedger.of(player.server).where(harbour).orElse(null);
        return board != null && board.dimension().equals(player.level().dimension())
            && board.pos().closerToCenterThan(player.position(), reach);
    }

    private static void announce(ServerPlayer player, Harbour harbour) {
        announce(player, harbour.title(), "Port neutre : on n'y tire pas");
    }

    private static void ashore(ServerPlayer player) {
        boolean there = StartIsle.holds(player.serverLevel(), player.blockPosition());
        if (there && ASHORE.add(player)) {
            announce(player, Ports.RELAY, "Terre neutre : elle ne se prend pas");
        } else if (!there) {
            ASHORE.remove(player);
        }
    }

    private static void announce(ServerPlayer player, String title, String subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(15, 50, 25));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
            Component.literal(subtitle).withStyle(ChatFormatting.GRAY)));
        player.connection.send(new ClientboundSetTitleTextPacket(
            Component.literal(title).withStyle(ChatFormatting.GOLD)));
    }

    /** Terre neutre : on y croise celui qu'on chasse, et on attend qu'il reprenne la mer. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() instanceof ServerPlayer other
                && other != player && StartIsle.holds(player.serverLevel(), player.blockPosition())) {
            other.displayClientMessage(Component.literal("Terre neutre : pas de sang ici."), true);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSpawn(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL || !(event.getEntity() instanceof Enemy)) {
            return;
        }
        if (StartIsle.holds(event.getLevel().getLevel(), event.getEntity().blockPosition())) {
            event.setResult(Event.Result.DENY);
            return;
        }
        PortLedger ledger = PortLedger.of(event.getLevel().getLevel().getServer());
        for (Harbour harbour : Harbour.values()) {
            GlobalPos board = ledger.where(harbour).orElse(null);
            if (board != null && board.dimension().equals(event.getLevel().getLevel().dimension())
                    && board.pos().closerToCenterThan(event.getEntity().position(), PEACE)) {
                event.setResult(Event.Result.DENY);
                return;
            }
        }
    }
}
