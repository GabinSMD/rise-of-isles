package fr.gabinsimond.waterline.mc.sea;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Ce qui décide quand il se passe quelque chose. Le temps ne compte que pour un navire en mer, avec quelqu'un à bord :
 * rien n'arrive à qui bâtit sur son île, et deux amis sur le même pont n'attirent pas deux pirates.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class SeaEvents {

    /** Quand la mer est trop encombrée pour l'événement tiré, on retente un peu plus loin. En secondes. */
    private static final int RETRY = 40;

    /** Secondes de mer avant le prochain événement, par navire. */
    private static final Map<Long, Integer> WAITS = new HashMap<>();

    private SeaEvents() {}

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0
                || !SeaSettings.ACTIVE.get() || ArchipelWorld.of(level.getServer()).isEmpty()) {
            return;
        }
        SeaLedger ledger = SeaLedger.of(level.getServer());
        Set<Long> seen = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            LoadedServerShip ship = player.isSpectator() ? null : Voyages.under(player).orElse(null);
            if (ship == null || !seen.add(ship.getId()) || ledger.voyager(ship.getId()).isPresent()
                    || HavenGuard.docked(level, ship) || !Voyages.awayFromPorts(level, player.getX(), player.getZ())) {
                continue;
            }
            int left = WAITS.computeIfAbsent(ship.getId(), id -> pause(level)) - 1;
            if (left <= 0) {
                left = SeaEvent.draw(odds(level, ship.getId()), new Random(level.getRandom().nextLong()))
                    .filter(drawn -> !crowded(ledger, drawn) && happen(drawn, player)).isPresent()
                    ? pause(level) : RETRY;
            }
            WAITS.put(ship.getId(), left);
        }
    }

    /** Ce que des pirates laissent passer, un convoi le croise : un forban ne s'ennuie pas pour autant. */
    private static Map<SeaEvent, Integer> odds(ServerLevel level, long ship) {
        Map<SeaEvent, Integer> odds = SeaSettings.odds();
        int pirates = odds.getOrDefault(SeaEvent.PIRATE, 0);
        int left = Reputation.aboard(level, ship).pirates(pirates);
        odds.put(SeaEvent.PIRATE, left);
        odds.merge(SeaEvent.CONVOI, pirates - left, Integer::sum);
        return odds;
    }

    private static int pause(ServerLevel level) {
        int least = SeaSettings.SOONEST.get() * 60;
        int most = Math.max(least, SeaSettings.LATEST.get() * 60);
        return least + level.getRandom().nextInt(most - least + 1);
    }

    private static boolean crowded(SeaLedger ledger, SeaEvent event) {
        return (event == SeaEvent.PIRATE || event == SeaEvent.CONVOI)
            && ledger.voyagers().stream().filter(one -> one.passage == 0).count() >= SeaSettings.SHIPS.get();
    }

    private static boolean happen(SeaEvent event, ServerPlayer player) {
        boolean done = switch (event) {
            case PIRATE -> Voyages.pirate(player);
            case CONVOI -> Voyages.convoy(player);
            case TEMPETE -> Storm.gather(player.serverLevel());
            case TRESOR -> Treasure.bottle(player);
            case KRAKEN -> Kraken.rouse(player);
            case SERPENT -> SerpentFight.rouse(player);
            case NOYES -> Haunting.rouse(player);
            case EPAVE, CARGAISON, RESCAPE, FOIRE, COURSE, FANTOME, GALION -> Calls.raise(player.serverLevel(), event);
        };
        Waterline.LOGGER.info("mer : événement « {} » près de {} : {}", event.id(),
            player.getGameProfile().getName(), done ? "lancé" : "pas la place");
        return done;
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        WAITS.clear();
    }

    // ------------------------------------------------------------------ commandes

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        var order = Commands.literal("evenement");
        for (SeaEvent one : SeaEvent.values()) {
            order.then(Commands.literal(one.id())
                .executes(context -> order(context.getSource(), one, context.getSource().getPlayerOrException()))
                .then(Commands.argument("joueur", EntityArgument.player())
                    .executes(context -> order(context.getSource(), one, EntityArgument.getPlayer(context, "joueur")))));
        }
        order.then(Commands.literal("calme").executes(context -> {
            calm(context.getSource().getServer());
            context.getSource().sendSuccess(() -> Component.literal("beau temps"), true);
            return 1;
        }));
        dispatcher.register(Commands.literal("naval")
            .then(order.requires(source -> source.hasPermission(2))));
        dispatcher.register(Commands.literal("mer").executes(context -> look(context.getSource())));
    }

    private static int order(CommandSourceStack source, SeaEvent event, ServerPlayer player) {
        if (!launch(event, player)) {
            source.sendFailure(Component.literal("pas ici : il faut le large du monde Rise of Isles, avec assez d'eau autour"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("événement lancé : " + event.id()), true);
        return 1;
    }

    /** Lance un événement près de ce joueur. Faux s'il n'a pas la place : il lui faut le large. */
    public static boolean launch(SeaEvent event, ServerPlayer player) {
        return player.level().dimension() == Level.OVERWORLD && !ArchipelWorld.of(player.server).isEmpty()
            && happen(event, player);
    }

    /** Ramène le beau temps, renvoie les monstres et oublie l'appel en cours. */
    public static void calm(MinecraftServer server) {
        Storm.calm(server.overworld());
        SeaFight.calm();
        Calls.calm(server.overworld());
    }

    /** Ce que la carte en jeu montre à ce joueur : les navires à portée de vue, et les croix des cartes qu'il porte. */
    public static List<ChartView.Sight> sights(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<ChartView.Sight> sights = new ArrayList<>();
        if (level.dimension() != Level.OVERWORLD) {
            return sights;
        }
        for (Voyager one : SeaLedger.of(player.server).voyagers()) {
            Voyages.loaded(level, one.ship).filter(ship -> !one.sunk).ifPresent(ship -> {
                var at = ship.getTransform().getPositionInWorld();
                if (Math.hypot(at.x() - player.getX(), at.z() - player.getZ()) < Voyages.SIGHT) {
                    sights.add(new ChartView.Sight(one.name, (int) at.x(), (int) at.z(),
                        Math.floorMod((int) Math.toDegrees(Voyages.heading(ship)), 360),
                        one.kind == Voyager.Kind.PIRATE
                            || one.kind == Voyager.Kind.MARINE && Watchlist.wanted(player)));
                }
            });
        }
        sights.addAll(Traffic.sails(player));
        sights.addAll(Treasure.crosses(player));
        return sights;
    }

    /** Les navires que leurs marins mènent encore, et ce qu'on en dit de loin. */
    public static Map<LoadedServerShip, String> sailing(ServerLevel level) {
        Map<LoadedServerShip, String> all = new HashMap<>();
        for (Voyager one : SeaLedger.of(level.getServer()).voyagers()) {
            if (one.sails() && !one.sunk) {
                String what = switch (one.kind) {
                    case PIRATE -> "Pirate";
                    case MARCHAND -> "Marchand";
                    case MARINE -> "Marine royale";
                    case GALION -> "Galion d'or";
                };
                Voyages.loaded(level, one.ship).ifPresent(ship -> all.put(ship, what));
            }
        }
        return all;
    }

    /** {@code /mer} : ce qu'on voit à l'horizon, et ce que dit la carte qu'on tient. */
    private static int look(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.serverLevel();
        List<String> lines = new ArrayList<>();
        for (Voyager one : SeaLedger.of(player.server).voyagers()) {
            Voyages.loaded(level, one.ship).ifPresent(ship -> {
                var at = ship.getTransform().getPositionInWorld();
                String where = WreckSite.direction((int) (at.x() - player.getX()), (int) (at.z() - player.getZ()));
                String title = Character.toUpperCase(one.title().charAt(0)) + one.title().substring(1);
                lines.add(title + ", à " + where + (one.sunk ? ", coulé." : one.sails()
                    ? ", " + one.hands + (one.hands > 1 ? " marins." : " marin.") : ", sans équipage."));
            });
        }
        lines.add(Winds.describe());
        if (Storm.brewing()) {
            lines.add(Storm.describe(level));
        }
        lines.addAll(SeaFight.describe(player));
        lines.addAll(Calls.describe(player));
        Treasure.read(player).ifPresent(lines::add);
        String all = String.join("\n", lines);
        source.sendSuccess(() -> Component.literal(all), false);
        return 1;
    }
}
