package fr.gabinsimond.waterline.mc.staff;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.mixin.AccessChunkMap;
import fr.gabinsimond.waterline.mc.mixin.AccessTrackedEntity;
import fr.gabinsimond.waterline.mc.moderation.Moderation;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * L'observation discrète. Un spectateur de Minecraft ne se voit déjà pas ; il disparaît en plus de la liste des
 * joueurs, de {@code /list} et du site. À la fin, il retrouve sa place et son mode de jeu.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Watch {

    private Watch() {}

    /** Vrai s'il observe : personne hors de l'équipe ne doit apprendre qu'il est là. */
    public static boolean hidden(ServerPlayer player) {
        return WatchLedger.of(player.server).holds(player.getUUID());
    }

    static void start(ServerPlayer watcher, ServerPlayer target) {
        boolean leaving = WatchLedger.of(watcher.server).leave(watcher.getUUID(), new WatchLedger.Post(
            watcher.level().dimension().location().toString(), watcher.getX(), watcher.getY(), watcher.getZ(),
            watcher.getYRot(), watcher.getXRot(), watcher.gameMode.getGameModeForPlayer()));
        watcher.stopRiding();
        if (leaving) {
            watcher.setGameMode(GameType.SPECTATOR);
            // D'abord le corps, puis le nom : sans son nom, un client ne saurait plus qu'il est spectateur.
            review(watcher);
            tellOthers(watcher, new ClientboundPlayerInfoRemovePacket(List.of(watcher.getUUID())));
        }
        watcher.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(), target.getYRot(),
            target.getXRot());
    }

    /** @return faux s'il n'observait pas */
    static boolean stop(ServerPlayer watcher) {
        WatchLedger.Post post = WatchLedger.of(watcher.server).back(watcher.getUUID());
        if (post == null) {
            return false;
        }
        tellOthers(watcher, ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(watcher)));
        watcher.setCamera(watcher);
        ServerLevel level = level(watcher.server, post.dimension());
        if (level == null) {
            var spawn = watcher.server.overworld().getSharedSpawnPos();
            watcher.teleportTo(watcher.server.overworld(), spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 0, 0);
        } else {
            watcher.teleportTo(level, post.x(), post.y(), post.z(), post.yaw(), post.pitch());
        }
        watcher.setGameMode(post.mode());
        review(watcher);
        return true;
    }

    static ServerLevel level(MinecraftServer server, String dimension) {
        for (ServerLevel level : server.getAllLevels()) {
            ResourceLocation id = level.dimension().location();
            // Un signalement n'en garde que le nom court.
            if (id.toString().equals(dimension) || id.getPath().equals(dimension)) {
                return level;
            }
        }
        return null;
    }

    /** Minecraft ne revoit qui voit un joueur que s'il change de tronçon. */
    private static void review(ServerPlayer player) {
        Object tracked = ((AccessChunkMap) player.serverLevel().getChunkSource().chunkMap).waterline$tracked()
            .get(player.getId());
        if (tracked instanceof AccessTrackedEntity entity) {
            entity.waterline$review(player.serverLevel().players());
        }
    }

    private static void tellOthers(ServerPlayer watcher, Packet<?> packet) {
        for (ServerPlayer other : watcher.server.getPlayerList().getPlayers()) {
            if (other != watcher && !Moderation.inTeam(other)) {
                other.connection.send(packet);
            }
        }
    }

    // ------------------------------------------------------------------ ne pas le trahir

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || stop(player) || Moderation.inTeam(player)) {
            return;
        }
        Set<UUID> hidden = WatchLedger.of(player.server).watchers();
        if (!hidden.isEmpty()) {
            player.connection.send(new ClientboundPlayerInfoRemovePacket(List.copyOf(hidden)));
        }
    }

    /** Qui perd son rang ne garde pas l'œil : son rôle peut être retiré sur Discord pendant qu'il observe. */
    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.tickCount % 20 == 0 && hidden(player) && !Moderation.inTeam(player)) {
            stop(player);
        }
    }

    /** {@code /list}, ouverte à tous, le nommerait. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onList(CommandEvent event) {
        var context = event.getParseResults().getContext();
        if (event.isCanceled() || context.getNodes().isEmpty()
                || !context.getNodes().get(0).getNode().getName().equals("list")
                || !(context.getSource().getEntity() instanceof ServerPlayer player) || Moderation.inTeam(player)) {
            return;
        }
        List<ServerPlayer> all = player.server.getPlayerList().getPlayers();
        List<ServerPlayer> seen = all.stream().filter(one -> !hidden(one)).toList();
        if (seen.size() < all.size()) {
            event.setCanceled(true);
            player.sendSystemMessage(Component.translatable("commands.list.players", seen.size(),
                player.server.getMaxPlayers(), ComponentUtils.formatList(seen, ServerPlayer::getDisplayName)));
        }
    }
}
