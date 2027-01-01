package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.tavern.Tavern;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Qui la Marine royale recherche. Tout passe par {@link #wanted} : c'est là que se branche une autre raison. */
public final class Watchlist extends SavedData {

    private static final String FILE = "waterline_recherches";

    /** Jusqu'à quand, en ticks de jeu, on en veut à qui a attaqué un marchand ou la Marine. */
    private final Map<UUID, Long> grudges = new HashMap<>();

    private static Watchlist of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Watchlist::load, Watchlist::new, FILE);
    }

    /** Vrai si la Marine en veut à quelqu'un à bord de ce navire : cacher un fuyard se paie. */
    public static boolean wanted(ServerLevel level, long ship) {
        return level.players().stream().anyMatch(player -> wanted(player)
            && Voyages.under(player).filter(deck -> deck.getId() == ship).isPresent());
    }

    public static boolean wanted(ServerPlayer player) {
        int price = TrafficSettings.BOUNTY.get();
        return of(player.server).grudges.getOrDefault(player.getUUID(), 0L) > player.serverLevel().getGameTime()
            || price > 0 && Tavern.bounty(player) >= price || Reputation.of(player).wanted();
    }

    /** Il vient de s'en prendre à un marchand ou à la Marine. Rend vrai s'il n'était pas encore recherché pour ça. */
    static boolean offend(ServerPlayer player) {
        Watchlist list = of(player.server);
        long now = player.serverLevel().getGameTime();
        long minutes = TrafficSettings.GRUDGE.get();
        if (minutes == 0) {
            return false;
        }
        boolean fresh = list.grudges.getOrDefault(player.getUUID(), 0L) <= now;
        list.grudges.values().removeIf(until -> until <= now);
        list.grudges.put(player.getUUID(), now + minutes * 1200);
        list.setDirty();
        if (fresh) {
            player.sendSystemMessage(Component.literal("La Marine royale vous recherche. Évitez ses frégates pendant "
                + minutes + " minutes.").withStyle(ChatFormatting.RED));
            Waterline.LOGGER.info("marine : {} est recherché", player.getScoreboardName());
        }
        return fresh;
    }

    /** La Marine a envoyé son navire par le fond : l'affaire est close. */
    static void settle(ServerPlayer player) {
        Watchlist list = of(player.server);
        if (list.grudges.remove(player.getUUID()) != null) {
            list.setDirty();
            player.sendSystemMessage(Component.literal(wanted(player)
                ? "Votre attaque est payée, mais votre nom vous fait encore rechercher."
                : "Justice est faite : la Marine royale ne vous recherche plus.")
                .withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        grudges.forEach((player, until) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("player", player);
            one.putLong("until", until);
            all.add(one);
        });
        tag.put("grudges", all);
        return tag;
    }

    private static Watchlist load(CompoundTag tag) {
        Watchlist list = new Watchlist();
        for (Tag raw : tag.getList("grudges", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            list.grudges.put(one.getUUID("player"), one.getLong("until"));
        }
        return list;
    }
}
