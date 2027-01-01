package fr.gabinsimond.waterline.mc.link;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import fr.gabinsimond.waterline.core.port.Contract;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.staff.Watch;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * La liaison avec la capitainerie, qui relie le jeu au site, au launcher, à Discord et au panel.
 *
 * <p>Le jeu raconte, toutes les dix secondes, et reçoit les ordres du panel en réponse. C'est
 * toujours lui qui appelle : aucun port à ouvrir. Tout se lit et s'applique sur le thread du
 * serveur, seul le réseau en sort. Une capitainerie en panne ne ralentit donc jamais le jeu.
 *
 * <p>Le contrat d'échange : {@code docs/superpowers/specs/2026-12-27-capitainerie.md}.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class HarbourLink {

    /** Complète la fiche d'un joueur : renom, équipage, rôle, pavillon. */
    @FunctionalInterface
    public interface CaptainDetails {
        void fill(MinecraftServer server, UUID player, JsonObject card);
    }

    private static final ForgeConfigSpec.ConfigValue<String> ADDRESS;
    private static final ForgeConfigSpec.ConfigValue<String> KEY;
    public static final ForgeConfigSpec CONFIG;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Le lien avec le site, le launcher, Discord et le panel. Vide : pas de lien.")
            .push("capitainerie");
        ADDRESS = builder.comment("Adresse du service, en https.").define("adresse", "");
        KEY = builder.comment("La clé CLE_JEU du service. À ne jamais partager.").define("cle", "");
        CONFIG = builder.pop().build();
    }

    private static final long PERIOD = TimeUnit.SECONDS.toNanos(10);
    private static final HttpClient HTTP =
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private static final List<CaptainDetails> DETAILS = new ArrayList<>();
    private static final Map<String, Function<MinecraftServer, JsonArray>> LISTS = new HashMap<>();

    private static final List<Function<MinecraftServer, Set<UUID>>> SAILORS = new ArrayList<>();

    private static Outbox outbox = new Outbox();
    private static final Map<UUID, Long> LAST_CODE = new HashMap<>();
    private static final Map<UUID, Long> LAST_PASS = new HashMap<>();
    private static long lastReport = System.nanoTime() - PERIOD;
    private static boolean busy;
    private static boolean silent;

    private HarbourLink() {}

    // ------------------------------------------------------------------ ce que le reste du mod appelle

    /**
     * Raconte quelque chose au site, au launcher et à Discord. À appeler sur le thread du serveur.
     *
     * @param kind   le genre, en minuscules et tirets : {@code ile-prise}
     * @param text   la phrase, affichée telle quelle partout
     * @param player le joueur concerné, ou {@code null}
     * @param crew   l'identifiant de l'équipage concerné, ou {@code null}
     */
    public static void tell(String kind, String text, UUID player, String crew) {
        tell(kind, text, player, crew, 0);
    }

    /** @param rendezvous l'heure où venir, en millisecondes, ou 0 : Discord y met « J'en suis » */
    public static void tell(String kind, String text, UUID player, String crew, long rendezvous) {
        if (address() == null) {
            return;
        }
        JsonObject event = new JsonObject();
        event.addProperty("id", UUID.randomUUID().toString());
        event.addProperty("quand", System.currentTimeMillis());
        event.addProperty("genre", kind);
        event.addProperty("texte", text);
        event.addProperty("joueur", player == null ? null : player.toString());
        event.addProperty("equipage", crew);
        if (rendezvous > 0) {
            event.addProperty("rendezvous", rendezvous);
        }
        outbox.tell(event);
    }

    /** Une ligne au dossier d'un joueur : le panel et le salon de l'équipe la lisent, personne d'autre. */
    public static void file(JsonObject entry) {
        if (address() != null) {
            outbox.file(entry);
        }
    }

    /** Une action de l'équipe en jeu, pour le registre du site. */
    public static void act(JsonObject action) {
        if (address() != null) {
            outbox.act(action);
        }
    }

    /** Déclare la liste de tous les équipages. Une fois, au chargement du mod. */
    public static void crews(Function<MinecraftServer, JsonArray> all) {
        LISTS.put("equipages", all);
    }

    /** Déclare la liste de toutes les îles. Une fois, au chargement du mod. */
    public static void isles(Function<MinecraftServer, JsonArray> all) {
        LISTS.put("iles", all);
    }

    /** Déclare des joueurs dont la fiche se tient à jour même absents. Une fois, au chargement du mod. */
    public static void sailors(Function<MinecraftServer, Set<UUID>> known) {
        SAILORS.add(known);
    }

    /** Ajoute des champs aux fiches des joueurs. Une fois, au chargement du mod. */
    public static void captains(CaptainDetails details) {
        DETAILS.add(details);
    }

    /** La part d'une fiche que seul le joueur lit, sur son compte. Le reste est public. */
    public static JsonObject secret(JsonObject card) {
        if (!card.has("prive")) {
            card.add("prive", new JsonObject());
        }
        return card.getAsJsonObject("prive");
    }

    // ------------------------------------------------------------------ le rapport

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        // L'heure réelle et non les ticks : c'est quand le serveur rame qu'il faut le dire.
        long now = System.nanoTime();
        if (event.phase != TickEvent.Phase.END || busy || now - lastReport < PERIOD) {
            return;
        }
        lastReport = now;
        String address = address();
        if (address == null) {
            return;
        }
        MinecraftServer server = event.getServer();
        Outbox.Report report;
        try {
            report = write(server);
        } catch (RuntimeException e) {
            Waterline.LOGGER.error("capitainerie : rapport impossible", e);
            return;
        }
        busy = true;
        // Le serveur peut s'arrêter et un autre monde s'ouvrir avant la réponse : elle ne vaut
        // que pour la boîte qui l'a demandée.
        Outbox asked = outbox;
        post(address, "/v1/jeu/rapport", report.body(), 8).whenComplete((answer, error) ->
            server.execute(() -> {
                if (asked != outbox) {
                    return;
                }
                busy = false;
                receive(server, report, answer, error);
            }));
    }

    private static void receive(MinecraftServer server, Outbox.Report report, JsonObject answer,
                                Throwable error) {
        if (error != null) {
            if (!silent) {
                Waterline.LOGGER.warn("capitainerie : injoignable, le jeu continue sans elle ({})",
                    cause(error));
            }
            silent = true;
            return;
        }
        if (silent) {
            Waterline.LOGGER.info("capitainerie : de nouveau joignable");
        }
        silent = false;
        TeamRights.follow(server, answer);
        try {
            for (JsonObject order : outbox.received(report, answer)) {
                PanelOrders.Result result;
                try {
                    result = PanelOrders.run(server, order);
                } catch (RuntimeException e) {
                    Waterline.LOGGER.error("ordre du panel {}", order.get("id"), e);
                    result = new PanelOrders.Result(false, "Le jeu a rencontré une erreur.");
                }
                Waterline.LOGGER.info("ordre du panel {} : {}", order, result.message());
                outbox.answer(order.get("id").getAsInt(), result.success(), result.message());
            }
        } catch (RuntimeException e) {
            Waterline.LOGGER.error("capitainerie : réponse incomprise", e);
        }
    }

    private static Outbox.Report write(MinecraftServer server) {
        JsonObject state = new JsonObject();
        state.addProperty("version", ModList.get().getModContainerById(Waterline.MOD_ID)
            .map(mod -> mod.getModInfo().getVersion().toString()).orElse("?"));
        state.addProperty("max", server.getMaxPlayers());
        float tick = server.getAverageTickTime();
        state.addProperty("tps", Math.round(Math.min(20.0, 1000.0 / Math.max(tick, 1)) * 10) / 10.0);
        int ships = 0;
        for (Object ignored : VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips()) {
            ships++;
        }
        state.addProperty("navires", ships);

        PortLedger ledger = PortLedger.of(server);
        Set<UUID> sailors = ledger.sailors();
        CrewLedger.of(server).roster().all().forEach(crew -> sailors.addAll(crew.members()));
        SAILORS.forEach(known -> sailors.addAll(known.apply(server)));
        JsonArray aboard = new JsonArray();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sailors.add(player.getUUID());
            if (Watch.hidden(player)) {
                continue; // le site montre à tous qui est en mer
            }
            JsonObject one = new JsonObject();
            one.addProperty("uuid", player.getUUID().toString());
            one.addProperty("nom", player.getGameProfile().getName());
            aboard.add(one);
        }
        state.add("joueurs", aboard);

        Map<String, JsonObject> cards = new LinkedHashMap<>();
        for (UUID sailor : sailors) {
            String name = name(server, sailor);
            if (name != null) { // oublié du cache de Minecraft : sa fiche déjà envoyée reste valable
                cards.put(sailor.toString(), card(server, ledger, sailor, name));
            }
        }
        Map<String, JsonArray> lists = new HashMap<>();
        LISTS.forEach((field, all) -> lists.put(field, all.apply(server)));
        return outbox.report(state, cards, lists);
    }

    private static JsonObject card(MinecraftServer server, PortLedger ledger, UUID sailor, String name) {
        JsonObject card = new JsonObject();
        card.addProperty("uuid", sailor.toString());
        card.addProperty("nom", name);
        card.addProperty("contratsHonores", ledger.honouredBy(sailor));
        card.add("contrat", ledger.current(sailor).map(HarbourLink::contract).orElse(null));
        DETAILS.forEach(details -> details.fill(server, sailor, card));
        return card;
    }

    private static JsonObject contract(Contract contract) {
        JsonObject one = new JsonObject();
        one.addProperty("titre", contract.title());
        one.addProperty("genre", contract.kind().id());
        one.addProperty("vers", contract.to().title());
        one.addProperty("livre", contract.delivered());
        one.addProperty("quantite", contract.quantity());
        return one;
    }

    private static String name(MinecraftServer server, UUID sailor) {
        ServerPlayer player = server.getPlayerList().getPlayer(sailor);
        if (player != null) {
            return player.getGameProfile().getName();
        }
        return server.getProfileCache() == null ? null
            : server.getProfileCache().get(sailor).map(GameProfile::getName).orElse(null);
    }

    // ------------------------------------------------------------------ relier un compte

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lier")
            .executes(ctx -> link(ctx.getSource().getPlayerOrException())));
    }

    private static int link(ServerPlayer player) {
        String address = address();
        if (address == null) {
            player.sendSystemMessage(Component.literal("Ce serveur n'est relié à aucun site."));
            return 0;
        }
        long now = System.nanoTime();
        Long last = LAST_CODE.get(player.getUUID());
        if (last != null && now - last < PERIOD) {
            player.sendSystemMessage(Component.literal("Attendez quelques secondes avant un nouveau code."));
            return 0;
        }
        LAST_CODE.put(player.getUUID(), now);
        post(address, "/v1/jeu/lien", who(player), 8).whenComplete((answer, error) -> player.server.execute(() -> {
            if (error != null || !answer.has("code")) {
                player.sendSystemMessage(Component.literal("Le code n'est pas venu. Réessayez dans un instant."));
                return;
            }
            String code = answer.get("code").getAsString();
            player.sendSystemMessage(Component.literal("Votre code : ").append(Component.literal(code)
                .withStyle(style -> style.withColor(ChatFormatting.GOLD).withBold(true).withClickEvent(
                    new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, code)))));
            player.sendSystemMessage(Component.literal(
                "Cliquez pour le copier, puis donnez-le au site ou à Discord. Il vaut 10 minutes. "
                    + "Ne le donnez à personne d'autre.").withStyle(ChatFormatting.GRAY));
        }));
        return 1;
    }

    /** Le jeu du joueur apporte le laissez-passer du launcher : son compte Discord se relie sans code. */
    public static void present(ServerPlayer player, String pass) {
        String address = address();
        long now = System.nanoTime();
        Long last = LAST_PASS.get(player.getUUID());
        if (address == null || last != null && now - last < PERIOD) {
            return;
        }
        LAST_PASS.put(player.getUUID(), now);
        JsonObject who = who(player);
        who.addProperty("passe", pass);
        post(address, "/v1/jeu/passe", who, 8).whenComplete((answer, error) -> player.server.execute(() -> {
            boolean linked = error == null && answer.has("compte");
            player.sendSystemMessage(Component.literal(linked
                ? "Votre Minecraft est relié à votre compte Discord " + answer.get("compte").getAsString() + "."
                : "Votre compte Discord n'a pas pu être relié. Relancez le jeu depuis le launcher, ou tapez /lier.")
                .withStyle(linked ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        }));
    }

    private static JsonObject who(ServerPlayer player) {
        JsonObject who = new JsonObject();
        who.addProperty("uuid", player.getUUID().toString());
        who.addProperty("nom", player.getGameProfile().getName());
        return who;
    }

    // ------------------------------------------------------------------ l'arrêt

    /** Un dernier rapport, sans s'attarder : un contrat honoré juste avant l'arrêt doit compter. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        String address = address();
        if (address == null || !outbox.waiting()) {
            return;
        }
        try {
            post(address, "/v1/jeu/rapport", write(event.getServer()).body(), 3).get(4, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            Waterline.LOGGER.warn("capitainerie : dernier rapport perdu ({})", cause(e));
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        // En solo la JVM survit au monde : rien de celui-ci ne doit passer dans le suivant.
        outbox = new Outbox();
        LAST_CODE.clear();
        LAST_PASS.clear();
        TeamRights.forget();
        busy = false;
        silent = false;
    }

    // ------------------------------------------------------------------ le réseau

    /** L'adresse du service, ou {@code null} si la liaison est éteinte. */
    private static String address() {
        String address = ADDRESS.get().strip();
        return address.isEmpty() || KEY.get().isBlank() || !safe(address) ? null
            : address.replaceAll("/+$", "");
    }

    /** La clé ne voyage jamais en clair, sauf vers la machine elle-même. */
    static boolean safe(String address) {
        return address.startsWith("https://") || address.matches("http://(localhost|127\\.0\\.0\\.1)(:\\d+)?/*");
    }

    private static CompletableFuture<JsonObject> post(String address, String path, JsonObject body,
                                                      int seconds) {
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(address + path))
                .timeout(Duration.ofSeconds(seconds))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + KEY.get().strip())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        } catch (IllegalArgumentException e) { // adresse ou clé mal écrite
            return CompletableFuture.failedFuture(e);
        }
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(response -> {
            if (response.statusCode() != 200) {
                throw new IllegalStateException("réponse " + response.statusCode());
            }
            return JsonParser.parseString(response.body()).getAsJsonObject();
        });
    }

    private static String cause(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root instanceof IOException || root.getMessage() == null ? root.toString() : root.getMessage();
    }
}
