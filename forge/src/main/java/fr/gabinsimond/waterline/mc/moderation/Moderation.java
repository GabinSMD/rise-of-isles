package fr.gabinsimond.waterline.mc.moderation;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.tree.CommandNode;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.SignBlock;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Rendre muet, avertir, signaler, et le dossier de chacun. Les commandes en jeu et les ordres du panel
 * passent tous par ici : ils laissent la même trace.
 *
 * <p>Un muet perd le chat, les messages privés, les panneaux et le vocal. Il garde {@code /signaler}.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Moderation {

    /** Les commandes de Minecraft qui parlent à quelqu'un. */
    private static final Set<String> SPEECH = Set.of("msg", "tell", "w", "me", "say", "teammsg", "tm");
    private static final int MAX_REASON = 200;

    /** Le résultat d'une action, avec la phrase à rendre à son auteur. */
    public record Outcome(boolean success, String message) {}

    /** Lisible hors du thread du serveur, où Minecraft fait passer le chat. */
    private static volatile ModerationLedger ledger;
    /** Ceux vus depuis le démarrage : on doit pouvoir signaler celui qui vient de partir. */
    private static final Map<String, GameProfile> SEEN = new ConcurrentHashMap<>();

    private Moderation() {}

    // ------------------------------------------------------------------ agir

    /** @param duration comme {@code 30m}, {@code 2h}, {@code 7j} ou {@code toujours} */
    public static Outcome mute(MinecraftServer server, String name, String duration, String reason, String by) {
        long length = Duration.parse(duration);
        if (length == Duration.INVALID) {
            return new Outcome(false, "Durée illisible. Écris 30m, 2h, 7j ou toujours.");
        }
        GameProfile target = find(server, name);
        if (target == null) {
            return unknown(name);
        }
        long until = length == Duration.FOREVER ? 0 : System.currentTimeMillis() + length;
        Entry entry = Entry.of("muet", target.getId(), target.getName(), by, clean(reason), until, "");
        ModerationLedger.of(server).mute(entry);
        ServerPlayer player = server.getPlayerList().getPlayer(target.getId());
        if (player != null) {
            player.sendSystemMessage(silenced(entry));
            VoiceSilence.apply(server, entry);
        }
        return done(server, entry, target.getName() + " est muet"
            + (until == 0 ? "." : " pour " + Duration.say(length) + "."));
    }

    public static Outcome unmute(MinecraftServer server, String name, String by) {
        GameProfile target = find(server, name);
        if (target == null) {
            return unknown(name);
        }
        ModerationLedger book = ModerationLedger.of(server);
        boolean silent = book.silence(target.getId(), System.currentTimeMillis()) != null;
        book.unmute(target.getId());
        VoiceSilence.lift(server, target.getName());
        if (!silent) {
            return new Outcome(false, target.getName() + " n'est pas muet.");
        }
        Entry entry = Entry.of("parole", target.getId(), target.getName(), by, "", 0, "");
        book.write(entry);
        tell(server, target.getId(), Component.literal("Tu peux de nouveau parler.").withStyle(ChatFormatting.GREEN));
        return done(server, entry, target.getName() + " peut de nouveau parler.");
    }

    public static Outcome warn(MinecraftServer server, String name, String reason, String by) {
        GameProfile target = find(server, name);
        if (target == null) {
            return unknown(name);
        }
        String said = clean(reason);
        if (said.isEmpty()) {
            return new Outcome(false, "Il faut une raison : c'est ce que le joueur lira.");
        }
        Entry entry = Entry.of("avertir", target.getId(), target.getName(), by, said, 0, "");
        ModerationLedger book = ModerationLedger.of(server);
        book.write(entry);
        ServerPlayer player = server.getPlayerList().getPlayer(target.getId());
        if (player == null) {
            book.leave(entry);
            return done(server, entry, target.getName() + " lira l'avertissement à son retour.");
        }
        show(player, entry);
        return done(server, entry, target.getName() + " est averti.");
    }

    static Outcome report(ServerPlayer from, String name, String reason) {
        GameProfile target = SEEN.get(name.toLowerCase());
        if (target == null) {
            return new Outcome(false, "Personne de ce nom n'est passé récemment. Vérifie le pseudo.");
        }
        if (target.getId().equals(from.getUUID())) {
            return new Outcome(false, "Tu ne peux pas te signaler toi-même.");
        }
        ServerPlayer player = from.server.getPlayerList().getPlayer(target.getId());
        // La place du signalé s'il est là, sinon celle du témoin : c'est là qu'il faut aller voir.
        ServerPlayer seen = player == null ? from : player;
        String place = seen.level().dimension().location().getPath() + " "
            + seen.blockPosition().getX() + " " + seen.blockPosition().getY() + " " + seen.blockPosition().getZ();
        Entry entry = Entry.of("signaler", target.getId(), target.getName(),
            from.getGameProfile().getName(), clean(reason), 0, place);
        ModerationLedger.of(from.server).write(entry);
        return done(from.server, entry, "C'est signalé à l'équipe. Merci.");
    }

    /** Note au dossier ce que le panel a fait par une commande de Minecraft. */
    public static void note(MinecraftServer server, String kind, String name, String reason, String by) {
        GameProfile target = find(server, name);
        if (target != null) {
            Entry entry = Entry.of(kind, target.getId(), target.getName(), by, clean(reason), 0, "");
            ModerationLedger.of(server).write(entry);
            done(server, entry, "");
        }
    }

    static List<Entry> file(MinecraftServer server, UUID player) {
        return ModerationLedger.of(server).about(player, 10);
    }

    /** Un joueur présent ou déjà connu. Pour l'équipe seulement : un inconnu se demande à Mojang. */
    static GameProfile find(MinecraftServer server, String name) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        return online != null ? online.getGameProfile()
            : Optional.ofNullable(server.getProfileCache()).flatMap(cache -> cache.get(name)).orElse(null);
    }

    // ------------------------------------------------------------------ dire

    private static Outcome unknown(String name) {
        return new Outcome(false, "Aucun joueur ne s'appelle " + name + ".");
    }

    private static Outcome done(MinecraftServer server, Entry entry, String message) {
        String line = say(entry);
        Waterline.LOGGER.info("modération : {}", line);
        HarbourLink.file(entry.json());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            // Un modérateur signalé n'apprend pas ici par qui.
            boolean accused = entry.kind().equals("signaler") && player.getUUID().equals(entry.player());
            if (!accused && !player.getGameProfile().getName().equals(entry.by()) && inTeam(player)) {
                player.sendSystemMessage(Component.literal("⚑ " + line).withStyle(
                    entry.kind().equals("signaler") ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            }
        }
        return new Outcome(true, message);
    }

    /** L'équipe : qui peut rendre muet, par ses droits LuckPerms ou comme opérateur. */
    private static boolean inTeam(ServerPlayer player) {
        CommandNode<CommandSourceStack> mute =
            player.server.getCommands().getDispatcher().getRoot().getChild("muet");
        return mute != null && mute.canUse(player.createCommandSourceStack());
    }

    static String say(Entry entry) {
        String done = switch (entry.kind()) {
            case "muet" -> entry.name() + " rendu muet par " + entry.by()
                + (entry.until() == 0 ? " pour toujours" : " pour " + Duration.say(entry.until() - entry.when()));
            case "parole" -> "Parole rendue à " + entry.name() + " par " + entry.by();
            case "avertir" -> entry.name() + " averti par " + entry.by();
            case "signaler" -> entry.name() + " signalé par " + entry.by();
            case "expulser" -> entry.name() + " expulsé par " + entry.by();
            case "bannir" -> entry.name() + " banni par " + entry.by();
            case "gracier" -> entry.name() + " gracié par " + entry.by();
            default -> entry.name() + ", " + entry.kind() + " par " + entry.by();
        };
        return done + (entry.reason().isEmpty() ? "" : " : " + entry.reason())
            + (entry.place().isEmpty() ? "" : " (" + entry.place() + ")");
    }

    private static Component silenced(Entry entry) {
        long left = entry.until() - System.currentTimeMillis();
        return Component.literal("Tu es muet" + (entry.until() == 0 ? "" : " encore " + Duration.say(left))
            + (entry.reason().isEmpty() ? "." : " : " + entry.reason())).withStyle(ChatFormatting.RED);
    }

    private static void show(ServerPlayer player, Entry warning) {
        Component reason = Component.literal(warning.reason()).withStyle(ChatFormatting.GOLD);
        player.connection.send(new ClientboundSetSubtitleTextPacket(reason));
        player.connection.send(new ClientboundSetTitleTextPacket(
            Component.literal("Avertissement").withStyle(ChatFormatting.RED)));
        player.sendSystemMessage(Component.literal("⚑ Avertissement de l'équipe : ")
            .withStyle(ChatFormatting.RED).append(reason));
    }

    private static void tell(MinecraftServer server, UUID player, Component message) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            online.sendSystemMessage(message);
        }
    }

    private static String clean(String reason) {
        String one = reason.replaceAll("§.", "").replaceAll("\\p{Cntrl}+", " ").strip();
        return one.length() > MAX_REASON ? one.substring(0, MAX_REASON) : one;
    }

    // ------------------------------------------------------------------ faire taire

    /** Vrai si ce joueur est muet, et le lui dit. */
    private static boolean hushed(ServerPlayer player) {
        ModerationLedger book = ledger;
        Entry silence = book == null ? null : book.silence(player.getUUID(), System.currentTimeMillis());
        if (silence != null) {
            player.sendSystemMessage(silenced(silence));
        }
        return silence != null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChat(ServerChatEvent event) {
        if (hushed(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCommand(CommandEvent event) {
        var context = event.getParseResults().getContext();
        if (!context.getNodes().isEmpty() && SPEECH.contains(context.getNodes().get(0).getNode().getName())
                && context.getSource().getEntity() instanceof ServerPlayer player && hushed(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onSignPlaced(BlockEvent.EntityPlaceEvent event) {
        if (event.getPlacedBlock().getBlock() instanceof SignBlock
                && event.getEntity() instanceof ServerPlayer player && hushed(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onSignTouched(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().getBlockState(event.getPos()).getBlock() instanceof SignBlock
                && event.getEntity() instanceof ServerPlayer player && hushed(player)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ aller et venir

    @SubscribeEvent
    public static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        SEEN.put(player.getGameProfile().getName().toLowerCase(), player.getGameProfile());
        ModerationLedger book = ModerationLedger.of(player.server);
        book.collect(player.getUUID()).forEach(warning -> show(player, warning));
        Entry silence = book.silence(player.getUUID(), System.currentTimeMillis());
        if (silence != null) {
            player.sendSystemMessage(silenced(silence));
            VoiceSilence.apply(player.server, silence);
        }
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        ledger = ModerationLedger.of(event.getServer());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ledger = null;
        SEEN.clear();
        ModerationCommands.forget();
    }
}
