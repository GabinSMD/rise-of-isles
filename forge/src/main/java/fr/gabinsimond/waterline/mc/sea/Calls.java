package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.sea.Rendezvous;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.trade.Fair;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Les appels : de temps en temps, tout le serveur apprend qu'il y a quelque chose à prendre, dans un cercle à fouiller.
 * Le lieu est choisi pour que chacun ait à peu près la même route, et le cercle se resserre : on finit par s'y croiser.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Calls {

    /** Ce qui attend là n'apparaît que quand quelqu'un vient, avant qu'il puisse le voir. */
    private static final double NEAR = 140;
    /** Tant que quelqu'un est là, on ne lui retire pas ce qu'il vient de trouver. */
    static final double BUSY = 90;
    /** Le cercle après chaque resserrement, en parts du premier. */
    private static final double[] NARROW = {0.55, 0.25};

    private static final List<String> LOST = List.of("La Belle Morte", "Le Vieux Malouin", "La Sans-Retour",
        "Le Goéland", "La Reine Anne", "Le Bel Orage", "La Désirade", "Le Grand Largue");

    /** Secondes de jeu avant le prochain appel. Négatif : à tirer. */
    private static int wait = -1;

    private Calls() {}

    // ------------------------------------------------------------------ lancer

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) {
            return;
        }
        SeaLedger ledger = SeaLedger.of(level.getServer());
        Ruin.clear(level, ledger);
        Call call = ledger.call();
        if (call != null) {
            play(level, ledger, call);
            return;
        }
        // Sans personne pour l'entendre, le temps ne passe pas.
        if (!SeaSettings.ACTIVE.get() || !SeaSettings.CALLS.get() || sailors(level).isEmpty()
                || ArchipelWorld.of(level.getServer()).isEmpty()) {
            return;
        }
        if (wait < 0) {
            int least = SeaSettings.CALL_SOONEST.get() * 60;
            wait = least + level.getRandom().nextInt(Math.max(1, SeaSettings.CALL_LATEST.get() * 60 - least + 1));
        }
        if (--wait <= 0) {
            boolean done = SeaEvent.draw(odds(level), new Random(level.getRandom().nextLong()))
                .filter(drawn -> raise(level, drawn)).isPresent();
            wait = done ? -1 : 60;
        }
    }

    /** Les chances de chacun, sans ceux dont ce n'est pas l'heure. */
    private static Map<SeaEvent, Integer> odds(ServerLevel level) {
        Map<SeaEvent, Integer> odds = SeaSettings.callOdds();
        odds.keySet().removeIf(kind -> !Affair.of(kind).ready(level));
        return odds;
    }

    /** Lance un appel à tous. Faux s'il y en a déjà un, ou si aucun endroit ne convient. */
    static boolean raise(ServerLevel level, SeaEvent kind) {
        SeaLedger ledger = SeaLedger.of(level.getServer());
        Archipelago world = ArchipelWorld.of(level.getServer()).orElse(null);
        if (world == null || ledger.call() != null || !Affair.of(kind).ready(level)) {
            return false;
        }
        Random dice = new Random(level.getRandom().nextLong());
        long started = System.nanoTime();
        Call call = Affair.of(kind).plan(level, world, dice).orElse(null);
        long spent = (System.nanoTime() - started) / 1_000_000;
        if (call == null) {
            Waterline.LOGGER.info("appel : pas d'endroit pour « {} » ({} ms)", kind.id(), spent);
            return false;
        }
        Spot spot = call.spot;
        ledger.call(call);
        Waterline.LOGGER.info("appel : « {} » en {}, {}, cercle de {} blocs en {}, {} ({} ms)", kind.id(), spot.x(),
            spot.z(), call.zone.radius(), call.zone.x(), call.zone.z(), spent);
        level.players().forEach(player -> announce(player, call));
        HarbourLink.tell(kind.id(), Affair.of(kind).told(call) + near(level, spot), null, null);
        return true;
    }

    /** Un endroit de ce genre, à peu près aussi loin de tous. */
    static Optional<Spot> seek(ServerLevel level, Archipelago world, Rendezvous.Ground ground, Random dice) {
        return Rendezvous.between(
            sailors(level).stream().map(player -> at(player)).map(at -> new double[] {at.x, at.z}).toList(),
            SeaSettings.CALL_NEAREST.get(), Math.max(SeaSettings.CALL_NEAREST.get() + 200, SeaSettings.CALL_FARTHEST.get()),
            (x, z) -> ground.suits(x, z) && free(level, world, x, z), dice);
    }

    static String name(Random dice) {
        return LOST.get(dice.nextInt(LOST.size()));
    }

    /** Ni devant un port, ni dans les eaux d'un équipage : il y serait chez lui. */
    static boolean free(ServerLevel level, Archipelago world, int x, int z) {
        var conquest = IsleLedger.of(level.getServer()).conquest();
        return Voyages.awayFromPorts(level, x, z)
            && world.watersAt(x, z).filter(isle -> conquest.holdOf(isle.id()).isPresent()
                || Math.hypot(isle.port().x() - x, isle.port().z() - z) < 130).isEmpty();
    }

    private static List<ServerPlayer> sailors(ServerLevel level) {
        return level.players().stream().filter(player -> !player.isSpectator()).toList();
    }

    /** Sa place sur la mer : assis à la barre, un joueur compte dans son navire. */
    static Vec3 at(ServerPlayer player) {
        return VSGameUtilsKt.toWorldCoordinates(player.level(), player.position());
    }

    static boolean anyone(ServerLevel level, double x, double z, double reach) {
        return level.players().stream().map(Calls::at).anyMatch(at -> Math.hypot(at.x - x, at.z - z) < reach);
    }

    // ------------------------------------------------------------------ mener

    private static void play(ServerLevel level, SeaLedger ledger, Call call) {
        long age = level.getGameTime() - call.born;
        Affair affair = Affair.of(call.kind);
        long most = affair.minutes() * 1200L;
        affair.advance(level, ledger, call);
        Spot spot = call.spot;
        if (age > 2 * most || affair.left(level, call) <= 0 && !affair.busy(level, call)) {
            String news = affair.settle(level, ledger, call);
            close(level, call);
            tell(level, news, ChatFormatting.GRAY);
            return;
        }
        if (!call.found && call.narrowed < NARROW.length
                && age > (call.narrowed + 1L) * SeaSettings.CALL_NARROW.get() * 1200) {
            int radius = (int) Math.round(SeaSettings.CALL_RADIUS.get() * NARROW[call.narrowed]);
            // Le réglage a pu grandir entre-temps : un cercle ne s'élargit jamais.
            if (radius < call.zone.radius()) {
                call.zone = Rendezvous.narrow(call.zone, spot, radius, new Random(level.getRandom().nextLong()));
            }
            call.narrowed++;
            ledger.setDirty();
            tell(level, call.title() + " : la zone de recherche se resserre.", ChatFormatting.YELLOW);
        }
        if (!call.built) {
            if (anyone(level, spot.x(), spot.z(), NEAR)) {
                call.built = affair.build(level, ledger, call);
                ledger.setDirty();
            }
            return;
        }
        if (affair.over(level, ledger, call)) {
            close(level, call);
        }
    }

    /** L'appel est fini : le suivant peut venir. */
    static void close(ServerLevel level, Call call) {
        SeaLedger.of(level.getServer()).call(null);
        Affair.of(call.kind).tidy(level, call);
    }

    /** Oublie l'appel en cours, sans rien en dire. */
    static void calm(ServerLevel level) {
        Call call = SeaLedger.of(level.getServer()).call();
        if (call != null) {
            close(level, call);
        }
    }

    /** La foire en cours, qui change les prix d'un comptoir. */
    public static Optional<Fair> fair(MinecraftServer server) {
        return GreatFair.fair(SeaLedger.of(server).call());
    }

    /** Quelqu'un y est : tout le monde sait maintenant où. */
    static void found(ServerPlayer player, Call call, String news) {
        call.found = true;
        SeaLedger.of(player.server).setDirty();
        tell(player.server.overworld(), news + " L'endroit exact est sur la carte.", ChatFormatting.GOLD);
        HarbourLink.tell(call.kind.id(), news, player.getUUID(), CrewReport.of(player.server, player.getUUID()));
    }

    // ------------------------------------------------------------------ dire

    /** « Au large de Rochenoire. », si quelqu'un a déjà découvert une île par là. */
    private static String near(ServerLevel level, Spot spot) {
        return IsleLedger.of(level.getServer()).conquest().isles().stream()
            .filter(isle -> spot.away(isle.x(), isle.z()) < 1200)
            .min(Comparator.comparingDouble(isle -> spot.away(isle.x(), isle.z())))
            .map(isle -> " Au large de " + isle.name() + ".").orElse("");
    }

    static void announce(ServerPlayer player, Call call) {
        Vec3 at = at(player);
        String where = WreckSite.direction((int) (call.zone.x() - at.x), (int) (call.zone.z() - at.z));
        player.sendSystemMessage(Component.literal("⚑ " + call.title() + " ! ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal(Affair.of(call.kind).told(call) + " À " + where + ". ")
                .withStyle(style -> style.withBold(false).withColor(ChatFormatting.YELLOW)))
            .append(Component.literal("[Voir la carte]").withStyle(style -> style.withBold(false).withUnderlined(true)
                .withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/carte")))));
        player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 1.5f, 0.7f);
    }

    static void tell(ServerLevel level, String news, ChatFormatting colour) {
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal(news).withStyle(colour), false);
    }

    /** Qui arrive en cours de route n'a rien manqué. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SeaLedger.of(player.server).settle(player);
        }
        if (event.getEntity() instanceof ServerPlayer player && player.level().dimension() == Level.OVERWORLD) {
            Call call = SeaLedger.of(player.server).call();
            if (call != null) {
                announce(player, call);
            }
        }
    }

    /** Ce que la carte en montre : un cercle à fouiller, ou l'endroit exact s'il est trouvé. */
    public static List<ChartView.Zone> zones(ServerPlayer player) {
        Call call = SeaLedger.of(player.server).call();
        if (call == null || player.level().dimension() != Level.OVERWORLD) {
            return List.of();
        }
        Affair affair = Affair.of(call.kind);
        long left = affair.left(player.serverLevel(), call);
        return affair.zones(call, (int) Math.max(1, left / 1200));
    }

    /** Ce qu'en dit {@code /mer}. */
    static List<String> describe(ServerPlayer player) {
        return zones(player).stream().map(zone -> {
            Vec3 at = at(player);
            return zone.name() + ", à " + WreckSite.direction((int) (zone.x() - at.x), (int) (zone.z() - at.z)) + ". "
                + zone.clue() + ".";
        }).toList();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        wait = -1;
        SunkenWreck.forget();
        Regatta.forget();
    }
}
