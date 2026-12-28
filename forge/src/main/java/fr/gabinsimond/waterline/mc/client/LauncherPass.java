package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * Remet au serveur le laissez-passer que le launcher a écrit : l'adresse du serveur, puis le secret.
 *
 * <p>Il relie un compte Discord : il ne part que vers le serveur écrit à côté de lui, et une seule fois.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
final class LauncherPass {

    private LauncherPass() {}

    @SubscribeEvent
    static void onJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        Path file = FMLPaths.GAMEDIR.get().resolve("waterline-passe");
        ServerData server = Minecraft.getInstance().getCurrentServer();
        if (server == null || !Files.exists(file)) {
            return;
        }
        try {
            String secret = secretFor(server.ip, Files.readAllLines(file));
            if (secret != null) {
                Files.delete(file);
                WaterlineNetwork.present(secret);
            }
        } catch (IOException e) {
            Waterline.LOGGER.warn("laissez-passer du launcher illisible ({})", e.toString());
        }
    }

    /** Le secret, ou {@code null} s'il est destiné à un autre serveur. */
    static String secretFor(String joined, List<String> lines) {
        return lines.size() == 2 && lines.get(1).matches("[0-9a-f]{64}")
            && ServerAddress.parseString(lines.get(0)).equals(ServerAddress.parseString(joined)) ? lines.get(1) : null;
    }
}
