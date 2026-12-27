package fr.gabinsimond.waterline.mc.crew;

import com.mojang.authlib.GameProfile;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Comment on appelle un joueur, présent ou non. */
public final class Names {

    private Names() {}

    public static String of(MinecraftServer server, UUID player) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            return online.getScoreboardName();
        }
        return Optional.ofNullable(server.getProfileCache()).flatMap(cache -> cache.get(player))
            .map(GameProfile::getName).orElse("un absent");
    }

    /** « Morvan, des Embruns » : le nom et l'équipage, pour une annonce à tous. */
    public static String sailor(MinecraftServer server, UUID player) {
        return of(server, player) + CrewLedger.of(server).roster().of(player)
            .map(crew -> " (" + crew.name() + ")").orElse("");
    }
}
