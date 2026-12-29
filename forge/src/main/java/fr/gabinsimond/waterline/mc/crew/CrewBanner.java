package fr.gabinsimond.waterline.mc.crew;

import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.Isles;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le nom de l'équipage devant celui du joueur, au-dessus de sa tête, dans la liste et dans le chat.
 *
 * <p>Ce sont les équipes de Minecraft : le client les affiche sans rien de plus, et deux membres
 * d'un même bord ne peuvent pas se blesser au sabre.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class CrewBanner {

    private static final String PREFIX = "waterline_";

    private CrewBanner() {}

    /** Remet les équipes d'accord avec le registre, qui seul fait foi. */
    public static void refresh(MinecraftServer server) {
        Scoreboard board = server.getScoreboard();
        CrewLedger ledger = CrewLedger.of(server);
        int king = Isles.reigning(server);
        Set<String> wanted = new HashSet<>();
        for (Crew crew : ledger.roster().all()) {
            String id = PREFIX + crew.id();
            wanted.add(id);
            PlayerTeam team = board.getPlayerTeam(id);
            if (team == null) {
                team = board.addPlayerTeam(id);
                team.setDisplayName(Component.literal(crew.name()));
                team.setAllowFriendlyFire(false);
            }
            Component prefix = Component.literal((crew.id() == king ? "♛ " : "") + crew.name() + " · ")
                .withStyle(ChatFormatting.GOLD);
            if (!prefix.equals(team.getPlayerPrefix())) { // chaque changement part chez tous les joueurs
                team.setPlayerPrefix(prefix);
            }
        }
        for (PlayerTeam team : List.copyOf(board.getPlayerTeams())) {
            if (team.getName().startsWith(PREFIX) && !wanted.contains(team.getName())) {
                board.removePlayerTeam(team);
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String name = player.getScoreboardName();
            PlayerTeam now = board.getPlayersTeam(name);
            PlayerTeam due = ledger.roster().of(player.getUUID())
                .map(crew -> board.getPlayerTeam(PREFIX + crew.id())).orElse(null);
            if (due != null && due != now) {
                board.addPlayerToTeam(name, due);
            } else if (due == null && now != null && now.getName().startsWith(PREFIX)) {
                board.removePlayerFromTeam(name, now);
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refresh(player.server);
        }
    }
}
