package fr.gabinsimond.waterline.mc.tally;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.tally.Tally;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/** Les statistiques d'un joueur : on compte ici, et son compte les montre sur le site et dans le launcher. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Tallies {

    private static final int SECOND = 20;

    /** Moins, c'est la houle qui berce un navire au mouillage. Plus, c'est une téléportation. En blocs par seconde. */
    private static final double DRIFT = 0.5;
    private static final double LEAP = 60;

    /** Où était, à la seconde d'avant, le navire qui porte ce joueur. */
    private record Mark(long ship, double x, double z) {}

    private static final Map<UUID, Mark> MARKS = new HashMap<>();

    private Tallies() {}

    public static void register() {
        HarbourLink.captains(Tallies::fill);
    }

    // ------------------------------------------------------------------ compter

    public static void did(ServerPlayer player, Deed deed) {
        TallyLedger.of(player.server).open(player.getUUID()).did(deed);
    }

    /** Un navire de ce joueur a sombré, qu'il soit là ou non. */
    public static void lost(MinecraftServer server, UUID owner) {
        TallyLedger.of(server).open(owner).lose();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.tickCount % SECOND == 0) {
            TallyLedger.of(player.server).open(player.getUUID()).pass(1, way(player));
        }
    }

    /** Ce que le navire sous ses pieds a parcouru depuis une seconde. Faire les cent pas sur le pont ne compte pas. */
    private static double way(ServerPlayer player) {
        LoadedServerShip ship = player.isSpectator() ? null : Voyages.under(player).orElse(null);
        if (ship == null) {
            MARKS.remove(player.getUUID());
            return 0;
        }
        Vector3dc at = ship.getTransform().getPositionInWorld();
        Mark last = MARKS.put(player.getUUID(), new Mark(ship.getId(), at.x(), at.z()));
        double way = last == null || last.ship() != ship.getId() ? 0
            : Math.hypot(at.x() - last.x(), at.z() - last.z());
        return way < DRIFT || way > LEAP ? 0 : way;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TallyLedger.of(player.server).wear(player.getUUID(), SkinPrint.of(player.getGameProfile()));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        MARKS.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player) {
            TallyLedger.of(player.server).open(player.getUUID()).settle();
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        MARKS.clear();
    }

    // ------------------------------------------------------------------ raconter

    private static void fill(MinecraftServer server, UUID player, JsonObject card) {
        JsonObject secret = HarbourLink.secret(card);
        secret.addProperty("navires", CrewLedger.of(server).shipsOf(player));
        TallyLedger.of(server).skin(player).ifPresent(skin -> card.addProperty("skin", skin));
        TallyLedger.of(server).peek(player).ifPresent(tally -> {
            card.add("exploits", deeds(tally));
            secret.addProperty("minutes", tally.toldMinutes());
            secret.addProperty("route", tally.toldWay());
            secret.addProperty("perdus", tally.lost());
        });
    }

    private static JsonArray deeds(Tally tally) {
        JsonArray all = new JsonArray();
        tally.deeds().forEach((deed, count) -> {
            JsonObject one = new JsonObject();
            one.addProperty("id", deed.name().toLowerCase(Locale.ROOT));
            one.addProperty("titre", deed.title(count));
            one.addProperty("nombre", count);
            all.add(one);
        });
        return all;
    }
}
