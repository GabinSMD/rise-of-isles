package fr.gabinsimond.waterline.mc.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.exceptions.AuthenticationException;
import fr.gabinsimond.waterline.mc.Waterline;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * Prouve une fois à la capitainerie que ce Minecraft a été acheté, pour qu'elle ouvre un compte maison.
 *
 * <p>Le jeu s'annonce à Mojang comme s'il entrait sur un serveur, et la capitainerie demande à Mojang qui s'est
 * annoncé. Le jeton Minecraft ne part que chez Mojang.
 *
 * <p><strong>Le secret ne vient que du fichier écrit par le launcher.</strong> S'il pouvait venir d'un serveur, un
 * tricheur ferait annoncer le sien par le jeu d'un autre, et jouerait ensuite avec son compte.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
final class PurchaseProof {

    private PurchaseProof() {}

    /** Où prouver, et avec quoi. */
    record Request(URI address, String secret) {}

    @SubscribeEvent
    static void onSetup(FMLClientSetupEvent event) {
        Path file = FMLPaths.GAMEDIR.get().resolve("waterline-preuve");
        if (!Files.exists(file)) {
            return;
        }
        Request request;
        try {
            request = read(Files.readAllLines(file));
            // Le launcher en écrit une neuve à chaque lancement, tant qu'il en faut une.
            Files.delete(file);
        } catch (IOException e) {
            Waterline.LOGGER.warn("preuve d'achat illisible ({})", e.toString());
            return;
        }
        if (request != null) {
            event.enqueueWork(() -> {
                Minecraft game = Minecraft.getInstance();
                Util.ioPool().execute(() -> {
                    String[] words = prove(game, request);
                    try {
                        // Pendant le chargement, le message passerait sans être vu.
                        while (game.getOverlay() != null) {
                            Thread.sleep(250);
                        }
                    } catch (InterruptedException e) {
                        return; // le jeu se ferme
                    }
                    game.execute(() -> show(game, Component.literal(words[0]), Component.literal(words[1])));
                });
            });
        }
    }

    /** Un message à fermer, sauf déjà en route vers le serveur : alors une bulle, qui ne coupe rien. */
    private static void show(Minecraft game, Component title, Component words) {
        Screen before = game.screen;
        if (game.level == null && !(before instanceof ConnectScreen)) {
            game.setScreen(new AlertScreen(() -> game.setScreen(before), title, words));
        } else {
            game.getToasts().addToast(SystemToast.multiline(
                game, SystemToast.SystemToastIds.PERIODIC_NOTIFICATION, title, words));
        }
    }

    /** Rend le titre et la phrase à montrer. */
    private static String[] prove(Minecraft game, Request request) {
        User user = game.getUser();
        try {
            game.getMinecraftSessionService().joinServer(
                user.getGameProfile(), user.getAccessToken(), announced(request.secret()));
            JsonObject body = new JsonObject();
            body.addProperty("preuve", request.secret());
            body.addProperty("nom", user.getName());
            HttpResponse<String> answer = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(
                HttpRequest.newBuilder(request.address()).timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),
                HttpResponse.BodyHandlers.ofString());
            JsonObject said = JsonParser.parseString(answer.body()).getAsJsonObject();
            if (answer.statusCode() == 200) {
                Waterline.LOGGER.info("compte Minecraft vérifié par la capitainerie");
                return new String[] {"Compte vérifié", "Bienvenue à bord, " + said.get("nom").getAsString()
                    + ". Si le serveur vous refuse, fermez le jeu et relancez-le depuis le launcher."};
            }
            Waterline.LOGGER.warn("preuve d'achat refusée ({})", answer.statusCode());
            return new String[] {"Compte non vérifié", said.get("erreur").getAsString()};
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (AuthenticationException | IOException | RuntimeException e) {
            Waterline.LOGGER.warn("preuve d'achat non envoyée ({})", e.toString());
        }
        return new String[] {"Compte non vérifié", "Relancez le jeu depuis le launcher."};
    }

    /** La demande écrite par le launcher, ou {@code null} si le fichier est abîmé. */
    static Request read(List<String> lines) {
        if (lines.size() != 2 || !lines.get(0).matches("(https://|http://127\\.0\\.0\\.1:)[^\\s?#@]+") || !lines.get(1).matches("[0-9a-f]{64}")) {
            return null;
        }
        try {
            return new Request(URI.create(lines.get(0).replaceAll("/+$", "") + "/v1/preuve"), lines.get(1));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Ce que Mojang voit : une empreinte, pour que le secret lui-même ne parte pas chez eux. */
    static String announced(String secret) {
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8))).substring(0, 40);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
