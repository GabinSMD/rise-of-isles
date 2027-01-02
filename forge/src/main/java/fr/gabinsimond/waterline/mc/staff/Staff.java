package fr.gabinsimond.waterline.mc.staff;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.tree.CommandNode;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.link.TeamRights;
import fr.gabinsimond.waterline.mc.moderation.Entry;
import fr.gabinsimond.waterline.mc.moderation.Moderation;
import fr.gabinsimond.waterline.mc.moderation.Moderation.Outcome;
import fr.gabinsimond.waterline.mc.net.StaffAction;
import fr.gabinsimond.waterline.mc.net.StaffView;
import fr.gabinsimond.waterline.mc.net.StaffView.Tab;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.sea.SeaEvents;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le panel de l'équipe, en jeu. L'écran ne fait que demander : ici se décide qui a le droit de quoi, à chaque
 * action, d'après les droits LuckPerms des commandes équivalentes. Un modérateur s'occupe des joueurs, un admin
 * aussi du serveur.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Staff {

    private static final int REPORTS = 50;
    private static final int LINES = 100;
    private static final int DAY = 24_000;

    private Staff() {}

    // ------------------------------------------------------------------ les droits

    /** Vrai si ce joueur peut taper cette commande : LuckPerms y répond, ou son niveau d'opérateur. */
    private static boolean may(ServerPlayer player, String... command) {
        CommandSourceStack source = player.createCommandSourceStack();
        CommandNode<CommandSourceStack> node = player.server.getCommands().getDispatcher().getRoot();
        for (String word : command) {
            node = node.getChild(word);
            if (node == null || !node.canUse(source)) {
                return false;
            }
        }
        return true;
    }

    /** Tous les ordres de mer sont aux admins : un modérateur n'y a pas droit. */
    private static boolean admin(ServerPlayer player) {
        return Moderation.inTeam(player) && may(player, "naval", "evenement");
    }

    private static boolean allowed(ServerPlayer player, StaffAction.Verb verb) {
        return Moderation.inTeam(player) && switch (verb) {
            case LOOK, RETURN, MUTE -> true;
            case GO, BRING, WATCH, VISIT -> may(player, "teleport");
            case WARN -> may(player, "avertir");
            case UNMUTE -> may(player, "parole");
            case KICK -> may(player, "kick");
            case BAN -> may(player, "ban");
            case PARDON -> may(player, "pardon");
            case SETTLE -> may(player, "dossier");
            case WEATHER -> admin(player) && may(player, "weather");
            case TIME -> admin(player) && may(player, "time");
            case SAVE -> admin(player) && may(player, "save-all");
            case ANNOUNCE, EVENT, CALM, SET -> admin(player);
        };
    }

    // ------------------------------------------------------------------ agir

    public static void run(ServerPlayer player, StaffAction action) {
        if (!allowed(player, action.verb())) {
            Waterline.LOGGER.warn("panel : {} refusé à {}", action.verb(), player.getGameProfile().getName());
            if (Moderation.inTeam(player)) {
                show(player, action, new Outcome(false, "Votre rang ne le permet pas."), false);
            }
            return;
        }
        show(player, action, act(player, action), false);
    }

    private static Outcome act(ServerPlayer player, StaffAction action) {
        MinecraftServer server = player.server;
        String name = action.target();
        String by = player.getGameProfile().getName();
        String reason = Moderation.clean(action.text());
        return switch (action.verb()) {
            case LOOK -> new Outcome(true, "");
            case WARN -> sanction(player, name, "avertir", "", reason, () -> Moderation.warn(server, name, reason, by));
            case MUTE -> sanction(player, name, "muet", action.extra(), reason,
                () -> Moderation.mute(server, name, action.extra(), reason, by));
            case KICK -> sanction(player, name, "expulser", "", reason, () -> Moderation.kick(server, name, reason, by));
            case BAN -> sanction(player, name, "bannir", "", reason, () -> Moderation.ban(server, name, reason, by));
            case UNMUTE -> sanction(player, name, "parole", "", "", () -> Moderation.unmute(server, name, by));
            case PARDON -> sanction(player, name, "gracier", "", "", () -> Moderation.pardon(server, name, by));
            case GO, BRING, WATCH -> move(player, action);
            case RETURN -> Watch.stop(player) ? new Outcome(true, "Vous revoilà à votre place.")
                : new Outcome(false, "Vous n'observez personne.");
            case VISIT -> visit(player, action.extra());
            case SETTLE -> settle(player, action.extra());
            case ANNOUNCE -> reason.isEmpty() ? new Outcome(false, "L'annonce est vide.")
                : noted(player, "annonce", "", reason, announce(server, reason));
            case EVENT -> event(player, name, action.extra());
            case CALM -> {
                SeaEvents.calm(server);
                yield noted(player, "evenement", "", "le retour au calme", "La mer est calme.");
            }
            case WEATHER -> weather(player, action.value());
            case TIME -> time(player, action.value());
            case SAVE -> server.saveEverything(true, false, true)
                ? noted(player, "sauvegarder", "", "", "Monde sauvegardé.")
                : new Outcome(false, "La sauvegarde a échoué.");
            case SET -> set(player, action.extra(), action.value());
        };
    }

    private static Outcome noted(ServerPlayer by, String kind, String target, String extra, String message) {
        StaffLog.note(by.server, kind, by.getGameProfile().getName(), target, extra, "");
        return new Outcome(true, message);
    }

    private interface Sentence {
        Outcome run();
    }

    private static Outcome sanction(ServerPlayer by, String name, String kind, String extra, String reason,
                                    Sentence sentence) {
        GameProfile target = Moderation.find(by.server, name);
        if (target != null && guarded(by, target.getId())) {
            return new Outcome(false, target.getId().equals(by.getUUID()) ? "Pas sur vous-même."
                : "Il est de l'équipe : seul un admin le peut.");
        }
        Outcome outcome = sentence.run();
        if (outcome.success()) {
            StaffLog.note(by.server, kind, by.getGameProfile().getName(), target == null ? name : target.getName(), extra,
                reason);
        }
        return outcome;
    }

    /** Personne ne se sanctionne soi-même, et un modérateur ne touche pas à l'équipe. */
    private static boolean guarded(ServerPlayer by, UUID target) {
        if (target.equals(by.getUUID())) {
            return true;
        }
        ServerPlayer online = by.server.getPlayerList().getPlayer(target);
        return !admin(by) && (TeamRights.listed(target) || online != null && Moderation.inTeam(online));
    }

    private static Outcome move(ServerPlayer player, StaffAction action) {
        ServerPlayer target = player.server.getPlayerList().getPlayerByName(action.target());
        if (target == null) {
            return new Outcome(false, action.target() + " n'est plus connecté.");
        }
        if (target == player) {
            return new Outcome(false, "C'est vous.");
        }
        String name = target.getGameProfile().getName();
        switch (action.verb()) {
            case WATCH -> {
                Watch.start(player, target);
                player.sendSystemMessage(Component.literal("Vous observez " + name
                    + ". Rouvrez le panel (K), puis « Revenir », pour retrouver votre place.").withStyle(ChatFormatting.GRAY));
                return noted(player, "observer", name, "", "Vous observez " + name + ". Personne ne vous voit.");
            }
            case GO -> {
                player.stopRiding();
                player.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(), target.getYRot(),
                    target.getXRot());
                return noted(player, "aller", name, "", "Vous voilà près de " + name + ".");
            }
            default -> {
                if (Watch.hidden(player)) {
                    return new Outcome(false, "Vous observez : revenez d'abord à votre place.");
                }
                target.stopRiding();
                target.teleportTo(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player.getYRot(),
                    player.getXRot());
                target.sendSystemMessage(Component.literal("L'équipe vous a amené ici.").withStyle(ChatFormatting.GOLD));
                return noted(player, "amener", name, "", name + " est près de vous.");
            }
        }
    }

    /** Les signalements qu'il peut traiter. Pas ceux qui le visent : il n'apprend pas par qui. */
    private static List<Entry> reports(ServerPlayer player) {
        return Moderation.reports(player.server).stream()
            .filter(report -> !report.player().equals(player.getUUID())).toList();
    }

    private static Outcome visit(ServerPlayer player, String id) {
        Entry report = reports(player).stream().filter(one -> one.id().equals(id)).findFirst().orElse(null);
        // « overworld 120 64 -340 », écrit par Moderation.report.
        String[] place = report == null ? new String[0] : report.place().split(" ");
        ServerLevel level = place.length == 4 ? Watch.level(player.server, place[0]) : null;
        if (level == null) {
            return new Outcome(false, "Ce lieu n'existe plus.");
        }
        player.stopRiding();
        player.teleportTo(level, Integer.parseInt(place[1]) + .5, Integer.parseInt(place[2]),
            Integer.parseInt(place[3]) + .5, player.getYRot(), player.getXRot());
        return noted(player, "aller", "", "le lieu d'un signalement", "Vous voilà où c'est arrivé.");
    }

    private static Outcome settle(ServerPlayer player, String id) {
        boolean his = reports(player).stream().anyMatch(one -> one.id().equals(id));
        Entry report = his ? Moderation.settle(player.server, id) : null;
        if (report == null) {
            return new Outcome(false, "Ce signalement est déjà réglé.");
        }
        StaffLog.settled(player.server, player.getGameProfile().getName(), report.name(), id);
        return new Outcome(true, "Signalement réglé.");
    }

    /** Aussi pour les annonces venues du site. */
    public static String announce(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal("⚑ " + text)
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        return "Dite à " + server.getPlayerCount() + (server.getPlayerCount() > 1 ? " joueurs." : " joueur.");
    }

    private static Outcome event(ServerPlayer player, String near, String id) {
        SeaEvent event = Arrays.stream(SeaEvent.values()).filter(one -> one.id().equals(id)).findFirst().orElse(null);
        ServerPlayer target = near.isEmpty() ? player : player.server.getPlayerList().getPlayerByName(near);
        if (event == null || target == null) {
            return new Outcome(false, "Ce joueur n'est plus connecté.");
        }
        if (!SeaEvents.launch(event, target)) {
            return new Outcome(false, event.shared() ? "Un appel est déjà en cours, ou la mer n'a pas d'endroit pour lui."
                : "Pas là : il faut être au large, avec de l'eau tout autour.");
        }
        return noted(player, "evenement", target.getGameProfile().getName(), "« " + id + " »", "C'est lancé.");
    }

    private static Outcome weather(ServerPlayer player, int asked) {
        ServerLevel level = player.server.overworld();
        int length = 12_000;
        switch (asked) {
            case 0 -> level.setWeatherParameters(length, 0, false, false);
            case 1 -> level.setWeatherParameters(0, length, true, false);
            default -> level.setWeatherParameters(0, length, true, true);
        }
        String sky = asked == 0 ? "beau temps" : asked == 1 ? "pluie" : "orage";
        return noted(player, "meteo", "", "le ciel : " + sky, "Le ciel : " + sky + ".");
    }

    /** Avance jusqu'à cette heure, sans jamais reculer d'un jour. */
    private static Outcome time(ServerPlayer player, int asked) {
        int hour = Math.floorMod(asked, DAY);
        for (ServerLevel level : player.server.getAllLevels()) {
            level.setDayTime(level.getDayTime() + Math.floorMod(hour - level.getDayTime(), (long) DAY));
        }
        String said = hour < 12_000 ? "jour" : "nuit";
        return noted(player, "heure", "", "l'heure : " + said, "Il fait " + said + ".");
    }

    private static Outcome set(ServerPlayer player, String id, int asked) {
        Dial dial = Arrays.stream(Dial.values()).filter(one -> one.name().equals(id)).findFirst().orElse(null);
        if (dial == null) {
            return new Outcome(false, "Réglage inconnu.");
        }
        int before = dial.now(player.server);
        int after = dial.set(player.server, asked);
        String said = dial.label + " : " + dial.say(after);
        return before == after ? new Outcome(true, said + ".") : noted(player, "reglage", "", said, said + ".");
    }

    // ------------------------------------------------------------------ montrer

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        // Le droit d'ouvrir est celui de rendre muet : les groupes LuckPerms déjà créés n'ont pas à changer.
        event.getDispatcher().register(Commands.literal("panel")
            .requires(source -> source.getEntity() instanceof ServerPlayer player && Moderation.inTeam(player))
            .executes(ctx -> {
                show(ctx.getSource().getPlayerOrException(), new StaffAction(StaffAction.Verb.LOOK, Tab.PLAYERS, "", "",
                    "", 0), new Outcome(true, ""), true);
                return 1;
            }));
    }

    private static void show(ServerPlayer player, StaffAction action, Outcome outcome, boolean open) {
        MinecraftServer server = player.server;
        boolean admin = admin(player);
        Tab tab = !admin && (action.tab() == Tab.SERVER || action.tab() == Tab.DIALS) ? Tab.PLAYERS : action.tab();
        List<Entry> reports = reports(player);
        // Le nom d'un joueur sert aussi à viser un événement.
        boolean names = tab == Tab.PLAYERS || tab == Tab.SERVER;
        WaterlineNetwork.show(player, new StaffView(tab, admin, Watch.hidden(player), open, outcome.success(),
            outcome.message(), reports.size(),
            names ? sailors(server, reports) : List.of(),
            tab == Tab.PLAYERS && !action.target().isEmpty() ? card(player, action.target()) : Optional.empty(),
            tab == Tab.REPORTS ? reports.stream().limit(REPORTS).map(one -> new StaffView.Report(one.id(), one.when(),
                one.name(), one.by(), one.reason(), one.place())).toList() : List.of(),
            tab == Tab.SERVER ? Optional.of(machine(server)) : Optional.empty(),
            tab == Tab.DIALS ? Arrays.stream(Dial.values()).map(dial -> dial.now(server)).toList() : List.of(),
            tab == Tab.LOG ? StaffLog.latest(server, LINES).stream()
                .map(line -> new StaffView.Line(line.when(), line.by() + " " + line.say())).toList() : List.of()));
    }

    private static List<StaffView.Sailor> sailors(MinecraftServer server, List<Entry> reports) {
        Set<UUID> reported = reports.stream().map(Entry::player).collect(Collectors.toSet());
        return server.getPlayerList().getPlayers().stream()
            .map(one -> new StaffView.Sailor(one.getUUID(), one.getGameProfile().getName(),
                Moderation.silence(server, one.getUUID()) != null, reported.contains(one.getUUID())))
            .sorted(Comparator.comparing(StaffView.Sailor::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static Optional<StaffView.Card> card(ServerPlayer viewer, String name) {
        MinecraftServer server = viewer.server;
        GameProfile who = Moderation.find(server, name);
        if (who == null) {
            return Optional.empty();
        }
        ServerPlayer player = server.getPlayerList().getPlayer(who.getId());
        List<String> facts = new ArrayList<>();
        String crew = CrewLedger.of(server).roster().of(who.getId()).map(one -> one.name()
            + (one.captain().equals(who.getId()) ? ", capitaine" : "")).orElse("Sans équipage");
        int honoured = PortLedger.of(server).honouredBy(who.getId());
        facts.add(crew + " · " + honoured + (honoured > 1 ? " contrats honorés" : " contrat honoré"));
        if (player != null) {
            long hours = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / 72_000;
            facts.add(player.level().dimension().location().getPath() + " " + player.getBlockX() + " "
                + player.getBlockY() + " " + player.getBlockZ());
            facts.add(mode(player) + " · " + Math.round(player.getHealth() / 2) + " cœurs · " + player.latency + " ms · "
                + (hours > 0 ? hours + " h de jeu" : "nouveau"));
        }
        Entry silence = Moderation.silence(server, who.getId());
        boolean banned = server.getPlayerList().getBans().isBanned(who);
        String trouble = banned ? "Banni" : silence != null ? "Muet " + Moderation.left(silence) : "";
        boolean himself = who.getId().equals(viewer.getUUID());
        List<StaffView.Line> past = Moderation.file(server, who.getId()).stream()
            // Un modérateur signalé n'apprend pas ici par qui.
            .filter(entry -> !himself || !entry.kind().equals("signaler"))
            .map(entry -> new StaffView.Line(entry.when(), Moderation.brief(entry))).toList();
        return Optional.of(new StaffView.Card(who.getId(), who.getName(), player != null, silence != null, banned,
            guarded(viewer, who.getId()), facts, trouble, past));
    }

    private static String mode(ServerPlayer player) {
        return switch (player.gameMode.getGameModeForPlayer()) {
            case SURVIVAL -> "Survie";
            case CREATIVE -> "Créatif";
            case ADVENTURE -> "Aventure";
            case SPECTATOR -> "Spectateur";
        };
    }

    private static StaffView.Machine machine(MinecraftServer server) {
        float load = server.getAverageTickTime();
        int creatures = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (var ignored : level.getAllEntities()) {
                creatures++;
            }
        }
        int ships = 0;
        for (Object ignored : VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips()) {
            ships++;
        }
        Runtime java = Runtime.getRuntime();
        return new StaffView.Machine(Math.min(20, 1000 / Math.max(load, 1)), load, server.getPlayerCount(),
            server.getMaxPlayers(), ships, creatures, (int) ((java.totalMemory() - java.freeMemory()) >> 20),
            (int) (java.maxMemory() >> 20), ManagementFactory.getRuntimeMXBean().getUptime() / 60_000);
    }
}
