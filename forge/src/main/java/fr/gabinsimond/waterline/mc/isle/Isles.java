package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.conquest.Conquest.Hold;
import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.conquest.News;
import fr.gabinsimond.waterline.core.conquest.Presence;
import fr.gabinsimond.waterline.core.conquest.Siege;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.crew.CrewRoster;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewBanner;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.isle.FlagMastBlock.Flag;
import fr.gabinsimond.waterline.mc.market.MarketStands;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.net.CrewView;
import fr.gabinsimond.waterline.mc.net.CrownView;
import fr.gabinsimond.waterline.mc.net.CrownView.Line;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Ce qu'un joueur peut faire sur une île. L'écran et la commande {@code /ile} passent tous deux par
 * ici, et {@link Conquest} décide.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Isles {

    /** Le pied du mât, en blocs. On s'y bat, et on n'y bâtit rien. */
    private static final double FOOT = 8.0;

    /** Les eaux d'une île fondée à la commande. Celles de la carte viennent avec elle. */
    private static final int WATERS = 100;

    /** Au-delà, les îles se recouvrent sur la carte de l'écran. */
    private static final int MAPPED = 16;

    /** Les rois que l'écran montre : à huit semaines par saison, de quoi remonter plus de sept ans. */
    private static final int REIGNS = 50;

    private static final DateTimeFormatter DAY =
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);

    private Isles() {}

    // ------------------------------------------------------------------ fonder

    /** Dresse le mât d'une île à prendre. Si elle existait déjà, il déménage. */
    public static Outcome found(ServerLevel level, String id, String name, BlockPos mast) {
        try {
            return found(level, new Isle(id, name.strip(), mast.getX(), mast.getZ(), WATERS), mast);
        } catch (IllegalArgumentException refused) {
            return Ports.no("Un identifiant d'île s'écrit en minuscules, chiffres et tirets.");
        }
    }

    public static Outcome found(ServerLevel level, Isle isle, BlockPos mast) {
        IsleLedger ledger = IsleLedger.of(level.getServer());
        GlobalPos place = GlobalPos.of(level.dimension(), mast.immutable());
        GlobalPos old = ledger.mastOf(isle.id()).orElse(null);
        if (!place.equals(old) && !level.getBlockState(mast).canBeReplaced()) {
            return Ports.no("La place du mât est prise : reculez d'un bloc.");
        }
        if (old != null && !old.equals(place)) {
            ServerLevel before = level.getServer().getLevel(old.dimension());
            if (before != null && before.getBlockState(old.pos()).is(IsleRegistry.MAST.get())) {
                before.removeBlock(old.pos(), false);
            }
        }
        ledger.found(isle, place);
        paint(level.getServer(), ledger, isle);
        return Ports.yes(isle.name() + " est à prendre : mât en " + mast.getX() + ", "
            + mast.getY() + ", " + mast.getZ() + ".");
    }

    public static Outcome hasten(MinecraftServer server, String isle) {
        IsleLedger ledger = IsleLedger.of(server);
        if (!ledger.conquest().hasten(isle, now())) {
            return Ports.no("Aucun blocus ni bataille à venir sur « " + isle + " ».");
        }
        ledger.setDirty();
        return Ports.yes("La bataille commence.");
    }

    /** Le dernier assaut n'a pas eu lieu : l'île et ses blocs redeviennent ce qu'ils étaient. */
    public static Outcome annul(MinecraftServer server, String isle) {
        IsleLedger ledger = IsleLedger.of(server);
        Conquest conquest = ledger.conquest();
        List<News> news = new ArrayList<>();
        Optional<String> refusal = conquest.annul(isle, now(), news);
        if (refusal.isPresent()) {
            return Ports.no(refusal.get());
        }
        Conquest.Assault assault = conquest.lastAssault(isle).orElseThrow();
        int blocks = IsleRestorer.restore(server, ledger, conquest.isle(isle).orElseThrow(),
            new IsleJournal.Window(assault.start(), assault.end()));
        changed(server, ledger, news);
        return undoable(blocks, isle);
    }

    /** Défait tout ce qui a changé sur l'île depuis tant de minutes, sans toucher à qui la tient. */
    public static Outcome rewind(MinecraftServer server, String isle, int minutes) {
        long now = now();
        return replay(server, isle, IsleJournal.Window.since(now - minutes * 60_000L, now));
    }

    /** Défait la dernière remise en état. La refaire ensuite marche aussi. */
    public static Outcome undo(MinecraftServer server, String isle) {
        IsleJournal.Window last = IsleLedger.of(server).lastRestored(isle).orElse(null);
        return last == null ? Ports.no("Rien à défaire sur « " + isle + " ».")
            : replay(server, isle, last);
    }

    private static Outcome replay(MinecraftServer server, String id, IsleJournal.Window window) {
        IsleLedger ledger = IsleLedger.of(server);
        Isle isle = ledger.conquest().isle(id).orElse(null);
        if (isle == null) {
            return Ports.no("Aucune île « " + id + " ».");
        }
        return undoable(IsleRestorer.restore(server, ledger, isle, window), id);
    }

    private static Outcome undoable(int blocks, String isle) {
        return Ports.yes(blocks == 0 ? "Aucun bloc à remettre."
            : blocks + (blocks > 1 ? " blocs" : " bloc") + " remis. Pour revenir en arrière : /naval restaurer defaire " + isle);
    }

    /** Ce qu'un opérateur doit savoir avant de remettre une île en état. */
    public static Outcome history(MinecraftServer server, String id) {
        Conquest conquest = IsleLedger.of(server).conquest();
        Isle isle = conquest.isle(id).orElse(null);
        if (isle == null) {
            return Ports.no("Aucune île « " + id + " ».");
        }
        CrewRoster roster = CrewLedger.of(server).roster();
        String holder = conquest.holdOf(id).map(h -> "tenue par " + name(roster, h.crew()))
            .orElse("libre");
        String last = conquest.lastAssault(id).map(a -> "dernier assaut par "
            + name(roster, a.attacker()) + ", il y a " + (now() - a.start()) / 60_000L + " min, "
            + (!a.over() ? "en cours" : a.won() ? "île prise" : "sans effet ou annulé"))
            .orElse("aucun assaut récent");
        return Ports.yes(isle.name() + " (" + id + "), " + holder + " ; " + last + ".");
    }

    public static List<String> ids(MinecraftServer server) {
        return IsleLedger.of(server).conquest().isles().stream().map(Isle::id).toList();
    }

    /** L'île où se trouve ce point, pour les commandes qui la devinent. */
    public static Optional<String> at(ServerLevel level, BlockPos pos) {
        return Optional.ofNullable(IsleLedger.of(level.getServer()).isleAt(level, pos)).map(Isle::id);
    }

    public static Outcome crown(MinecraftServer server) {
        IsleLedger ledger = IsleLedger.of(server);
        if (ledger.conquest().seasonStart() == 0) {
            return Ports.no("Aucune saison en cours : elle commence à la première île prise.");
        }
        List<News> news = new ArrayList<>();
        ledger.conquest().crown(now(), news);
        changed(server, ledger, news);
        return Ports.yes("Saison close. Par erreur ? /naval decouronner la reprend.");
    }

    /** Le couronnement était une erreur : chacun retrouve ses îles. */
    public static Outcome uncrown(MinecraftServer server) {
        IsleLedger ledger = IsleLedger.of(server);
        List<News> news = new ArrayList<>();
        Optional<String> refusal = ledger.conquest().uncrown(now(), news);
        if (refusal.isPresent()) {
            return Ports.no(refusal.get());
        }
        changed(server, ledger, news);
        CrewBanner.refresh(server);
        Seasons.resumed(server);
        return Ports.yes("La saison reprend, avec ses îles et ses pavillons.");
    }

    /** L'équipage du dernier roi, ou zéro. Il porte la couronne devant son nom jusqu'au suivant. */
    public static int reigning(MinecraftServer server) {
        List<Conquest.Crown> crowns = IsleLedger.of(server).conquest().crowns();
        return crowns.isEmpty() ? 0 : crowns.get(crowns.size() - 1).id();
    }

    // ------------------------------------------------------------------ bâtir

    /** L'île de son équipage où se tient ce joueur, ou la raison pour laquelle il n'y bâtira rien. */
    public record Ground(Isle isle, int crew, String refusal) {}

    /** @param what « Un marché », « Un phare » */
    public static Ground ground(ServerPlayer player, String what) {
        Isle isle = isleAt(player.serverLevel(), player.blockPosition()).orElse(null);
        int crew = crewOf(player).map(Crew::id).orElse(0);
        String refusal = isle == null ? what + " se bâtit sur une île."
            : crew == 0 || holder(player.server, isle.id()) != crew
                ? "Cette île n'est pas à votre équipage : hissez d'abord votre pavillon au mât."
            : IsleLedger.of(player.server).conquest().siegeOf(isle.id()).isPresent()
                ? "Pas pendant un siège." : null;
        return new Ground(isle, crew, refusal);
    }

    // ------------------------------------------------------------------ au pied du mât

    /** L'île dont le mât est à portée du joueur. */
    private static Optional<Isle> nearby(ServerPlayer player) {
        IsleLedger ledger = IsleLedger.of(player.server);
        return ledger.conquest().isles().stream()
            .filter(isle -> atFoot(player, ledger.mastOf(isle.id()).orElseThrow())).findFirst();
    }

    private static boolean atFoot(ServerPlayer player, GlobalPos mast) {
        return mast.dimension().equals(player.level().dimension())
            && mast.pos().closerToCenterThan(player.position(), FOOT);
    }

    private static Optional<Crew> crewOf(ServerPlayer player) {
        return CrewLedger.of(player.server).roster().of(player.getUUID());
    }

    public static Outcome hoist(ServerPlayer player) {
        return gesture(player, (ledger, isle, crew) -> {
            List<News> news = new ArrayList<>();
            Optional<String> refusal = ledger.conquest().hoist(crew.id(), isle.id(),
                presence(player.server, ledger, isle), now(), news);
            if (refusal.isPresent()) {
                return Ports.no(refusal.get());
            }
            changed(player.server, ledger, news);
            return Ports.yes(ledger.conquest().siegeOf(isle.id()).isPresent()
                ? "Blocus commencé : gardez un navire dans ces eaux."
                : "Votre pavillon flotte sur " + isle.name() + "."
                    + (MarketStands.of(player.server).stand(isle.id()).isEmpty() ? " Pour y ouvrir un marché : /ile marche"
                        : ""));
        });
    }

    public static Outcome collect(ServerPlayer player) {
        return gesture(player, (ledger, isle, crew) -> {
            if (!holds(ledger, isle, crew)) {
                return Ports.no("Cette île n'est pas à votre équipage.");
            }
            int yield = ledger.conquest().collect(isle.id(), now());
            if (yield == 0) {
                return Ports.no("Rien à toucher pour l'instant.");
            }
            ledger.setDirty();
            Goods.pay(player, yield);
            return Ports.yes(yield + " doublons de " + isle.name() + ".");
        });
    }

    /** Décharge les caisses des navires de l'équipage qui mouillent dans les eaux de l'île. */
    public static Outcome supply(ServerPlayer player) {
        return gesture(player, (ledger, isle, crew) -> {
            if (!holds(ledger, isle, crew)) {
                return Ports.no("Cette île n'est pas à votre équipage.");
            }
            int owed = ledger.conquest().owed(isle.id());
            if (owed == 0) {
                return Ports.no("Cette île a tout ce qu'il lui faut cette semaine.");
            }
            List<BlockPos> crates = Goods.cargoOn(player, ship -> inWaters(ship, isle));
            if (crates.isEmpty()) {
                return Ports.no("Aucune caisse de marchandise posée à bord, dans ces eaux.");
            }
            List<BlockPos> taken = crates.subList(0, Math.min(owed, crates.size()));
            Goods.unload(player.serverLevel(), taken);
            ledger.conquest().deliver(isle.id(), taken.size());
            ledger.setDirty();
            int left = owed - taken.size();
            return Ports.yes(taken.size() + (taken.size() > 1 ? " caisses livrées." : " caisse livrée.")
                + (left == 0 ? " Tout y est." : " Il en manque " + left + "."));
        });
    }

    public static Outcome proclaim(ServerPlayer player, String text) {
        Crew crew = crewOf(player).orElse(null);
        if (crew == null) {
            return noCrew();
        }
        IsleLedger ledger = IsleLedger.of(player.server);
        List<News> news = new ArrayList<>();
        Optional<String> refusal = ledger.conquest().proclaim(crew.id(), text, now(), news);
        if (refusal.isPresent()) {
            return Ports.no(refusal.get());
        }
        changed(player.server, ledger, news);
        return Ports.yes("Loi proclamée.");
    }

    @FunctionalInterface
    private interface Gesture {
        Outcome make(IsleLedger ledger, Isle isle, Crew crew);
    }

    private static Outcome gesture(ServerPlayer player, Gesture gesture) {
        Isle isle = nearby(player).orElse(null);
        if (isle == null) {
            return Ports.no("Aucun mât d'île à portée.");
        }
        return crewOf(player)
            .map(crew -> gesture.make(IsleLedger.of(player.server), isle, crew))
            .orElseGet(Isles::noCrew);
    }

    private static Outcome noCrew() {
        return Ports.no("Il faut un équipage : /equipage fonder <nom>");
    }

    private static boolean holds(IsleLedger ledger, Isle isle, Crew crew) {
        return ledger.conquest().holdOf(isle.id()).filter(h -> h.crew() == crew.id()).isPresent();
    }

    // ------------------------------------------------------------------ le temps qui passe

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = event.getServer();
        if (event.phase != TickEvent.Phase.END || server.getTickCount() % 20 != 0) {
            return;
        }
        IsleLedger ledger = IsleLedger.of(server);
        Conquest conquest = ledger.conquest();
        if (conquest.isles().isEmpty()) {
            return;
        }
        Set<Integer> crews = CrewLedger.of(server).roster().all().stream().map(Crew::id)
            .collect(Collectors.toSet());
        boolean dissolved = conquest.retainCrews(crews);
        List<News> news = conquest.tick(now(), isle -> presence(server, ledger, isle));
        if (dissolved || !news.isEmpty()) {
            changed(server, ledger, news);
        } else if (conquest.isles().stream().anyMatch(i -> conquest.siegeOf(i.id()).isPresent())) {
            ledger.setDirty();
            guide(server, ledger);
        }
    }

    /** Pendant un siège, ceux qui sont sur place voient où il en est. */
    private static void guide(MinecraftServer server, IsleLedger ledger) {
        Conquest conquest = ledger.conquest();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            conquest.watersAt(player.getX(), player.getZ())
                .filter(isle -> ledger.mastOf(isle.id()).orElseThrow().dimension()
                    .equals(player.level().dimension()))
                .flatMap(isle -> conquest.siegeOf(isle.id())
                    .filter(siege -> siege.stage() != Siege.Stage.ANNOUNCED)
                    .map(siege -> isle.name() + " : " + progress(conquest, siege)))
                .ifPresent(text -> player.displayClientMessage(Component.literal(text), true));
        }
    }

    private static String progress(Conquest conquest, Siege siege) {
        return switch (siege.stage()) {
            case BLOCKADE -> "blocus à " + 100 * siege.progress()
                / (conquest.rules().blockadeMinutes() * 60) + " %";
            case ANNOUNCED -> "bataille " + conquest.when(siege.battleAt(), now());
            case BATTLE -> "mât tenu " + siege.progress() + " s sur "
                + conquest.rules().holdSeconds();
        };
    }

    private static Presence presence(MinecraftServer server, IsleLedger ledger, Isle isle) {
        GlobalPos mast = ledger.mastOf(isle.id()).orElseThrow();
        CrewLedger crews = CrewLedger.of(server);
        CrewRoster roster = crews.roster();
        Set<Integer> online = new HashSet<>();
        Map<Integer, Integer> foot = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            roster.of(player.getUUID()).ifPresent(crew -> {
                online.add(crew.id());
                if (player.isAlive() && !player.isSpectator() && atFoot(player, mast)) {
                    foot.merge(crew.id(), 1, Integer::sum);
                }
            });
        }
        Map<Integer, Integer> ships = new HashMap<>();
        ServerLevel level = server.getLevel(mast.dimension());
        if (level != null) {
            String dimension = VSGameUtilsKt.getDimensionId(level);
            for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
                if (dimension.equals(ship.getChunkClaimDimension()) && inWaters(ship, isle)
                        && !HavenGuard.docked(level, ship)) { // à l'abri d'un port, on ne bloque rien
                    // Une épave n'a plus de maître : elle ne compte pour personne.
                    crews.masterOf(ship.getId()).flatMap(roster::of)
                        .ifPresent(crew -> ships.merge(crew.id(), 1, Integer::sum));
                }
            }
        }
        return new Presence(online, ships, foot);
    }

    /** Les navires qui mouillent dans les eaux d'une île. */
    public static Predicate<LoadedServerShip> offshore(Isle isle) {
        return ship -> inWaters(ship, isle);
    }

    private static boolean inWaters(LoadedServerShip ship, Isle isle) {
        AABBdc hull = ship.getWorldAABB();
        return isle.watersHold((hull.minX() + hull.maxX()) / 2, (hull.minZ() + hull.maxZ()) / 2);
    }

    private static void changed(MinecraftServer server, IsleLedger ledger, List<News> news) {
        ledger.setDirty();
        IsleJournal.mark();
        for (Isle isle : ledger.conquest().isles()) {
            paint(server, ledger, isle);
        }
        ledger.conquest().feats().forEach(feat -> Seasons.feat(server, feat));
        for (News one : news) {
            IsleReport.tell(one);
            Waterline.LOGGER.info("conquête, {} : {}", one.kind().id(), one.text());
            server.getPlayerList().broadcastSystemMessage(
                Component.literal(one.text()).withStyle(ChatFormatting.GOLD), false);
            if (one.kind() == News.Kind.COURONNE) {
                if (one.crew() != 0) {
                    List<Conquest.Crown> crowns = ledger.conquest().crowns();
                    Coronation.celebrate(server, crowns.get(crowns.size() - 1));
                }
                Seasons.closed(server, one.crew());
            }
        }
    }

    /** Met le mât aux couleurs du tenant, et le redresse s'il a disparu. */
    private static void paint(MinecraftServer server, IsleLedger ledger, Isle isle) {
        GlobalPos mast = ledger.mastOf(isle.id()).orElseThrow();
        ServerLevel level = server.getLevel(mast.dimension());
        if (level == null || !level.isLoaded(mast.pos())) {
            return; // l'île dort : onPlayerTick s'en chargera à la première visite
        }
        BlockState due = IsleRegistry.MAST.get().defaultBlockState().setValue(FlagMastBlock.FLAG,
            Flag.of(ledger.conquest().holdOf(isle.id()).map(Hold::crew).orElse(0)));
        if (level.getBlockState(mast.pos()) != due) {
            level.setBlockAndUpdate(mast.pos(), due);
        } else if (!level.getChunkAt(mast.pos()).getBlockEntities().containsKey(mast.pos())) {
            level.getBlockEntity(mast.pos()); // un mât d'avant les étendards : le jeu crée le sien, puis l'envoie
            level.sendBlockUpdated(mast.pos(), due, due, Block.UPDATE_CLIENTS);
        }
    }

    /** Un mât peut avoir changé de main pendant que personne n'était sur l'île. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.tickCount % 100 == 0) {
            IsleLedger ledger = IsleLedger.of(player.server);
            ledger.conquest().watersAt(player.getX(), player.getZ())
                .ifPresent(isle -> paint(player.server, ledger, isle));
        }
    }

    /** Ce qui attend le joueur ce soir, dès qu'il arrive. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Conquest conquest = IsleLedger.of(player.server).conquest();
            for (Isle isle : conquest.isles()) {
                conquest.siegeOf(isle.id()).ifPresent(siege -> player.sendSystemMessage(
                    Component.literal(isle.name() + " : " + progress(conquest, siege) + ".")
                        .withStyle(ChatFormatting.GOLD)));
            }
        }
    }

    // ------------------------------------------------------------------ garder le mât dégagé

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && event.getEntity() instanceof ServerPlayer player && !player.hasPermissions(2)
                && IsleLedger.of(level.getServer()).masts().stream()
                    .anyMatch(mast -> mast.dimension().equals(level.dimension())
                        && mast.pos().closerThan(event.getPos(), FOOT))) {
            player.displayClientMessage(
                Component.literal("Le pied du mât reste dégagé : on s'y bat."), true);
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ prime

    /** La prime d'un navire coulé, selon son maître. Zéro presque toujours. */
    public static int bounty(MinecraftServer server, UUID owner) {
        IsleLedger ledger = IsleLedger.of(server);
        int bounty = CrewLedger.of(server).roster().of(owner)
            .map(crew -> ledger.conquest().bounty(crew.id(), now())).orElse(0);
        if (bounty > 0) {
            ledger.setDirty();
        }
        return bounty;
    }

    // ------------------------------------------------------------------ montrer

    /** L'écran de la couronne, avec les gestes de l'île si le joueur est au pied de son mât. */
    public static void show(ServerPlayer player, String message, boolean open) {
        show(player, message, open, false);
    }

    /** @param hall vrai pour ouvrir l'écran sur les rois des saisons passées */
    public static void show(ServerPlayer player, String message, boolean open, boolean hall) {
        IsleLedger ledger = IsleLedger.of(player.server);
        Conquest conquest = ledger.conquest();
        long now = now();
        CrewRoster roster = CrewLedger.of(player.server).roster();
        Isle here = nearby(player).orElse(null);
        int mine = crewOf(player).map(Crew::id).orElse(0);

        List<CrownView.Dot> dots = new ArrayList<>();
        for (Isle isle : around(conquest, player)) {
            dots.add(new CrownView.Dot(isle.name(), isle.x(), isle.z(),
                Flag.of(conquest.holdOf(isle.id()).map(Hold::crew).orElse(0)).argb(),
                conquest.siegeOf(isle.id()).isPresent(), isle == here));
        }
        List<CrownView.Rank> ranks = new ArrayList<>();
        for (Conquest.Rank rank : conquest.ranking()) {
            ranks.add(new CrownView.Rank(name(roster, rank.crew()), Flag.of(rank.crew()).argb(),
                rank.isles()));
        }
        boolean held = here != null && conquest.holdOf(here.id())
            .filter(h -> h.crew() == mine).isPresent();
        int yield = held ? conquest.yieldOf(here.id(), now) : 0;
        int owed = held ? conquest.owed(here.id()) : 0;
        long end = conquest.seasonEnd();
        String season = conquest.opening() > now ? "Entre deux saisons"
            : "Saison " + conquest.season() + ", semaine " + conquest.weekOf(now) + "/"
                + conquest.rules().seasonWeeks();
        String ending = conquest.opening() > now
            ? "La saison " + conquest.season() + " s'ouvre " + conquest.when(conquest.opening(), now) + "."
            : end == 0 ? "La saison commencera à la première île prise."
            : "La saison finit " + conquest.when(end, now) + ".";
        String footer = !message.isEmpty() ? message
            : !conquest.law().isEmpty() ? "Loi : « " + conquest.law() + " »" : ending;
        List<CrownView.Reign> reigns = new ArrayList<>();
        List<Conquest.Crown> crowns = conquest.crowns();
        for (int i = crowns.size() - 1; i >= 0 && reigns.size() < REIGNS; i--) {
            Conquest.Crown crown = crowns.get(i);
            reigns.add(new CrownView.Reign(crown.season(), crown.crew(), Flag.of(crown.id()).argb(),
                crown.isles(), crown.at() == 0 ? "" : DAY.format(
                    Instant.ofEpochMilli(crown.at()).atZone(conquest.rules().zone())),
                String.join(", ", crown.sailors())));
        }
        WaterlineNetwork.show(player, new CrownView(season, ending, dots, ranks, reigns, hall,
            here == null ? "Porter la couronne" : here.name(),
            here == null ? burden(conquest, roster) : details(conquest, roster, here, now),
            footer, here != null, held, yield, owed, open));
    }

    /** La couleur d'un équipage, la même partout. Zéro : celle d'une île libre. */
    public static int colour(int crew) {
        return Flag.of(crew).argb();
    }

    /** Le nom de cette couleur dans Minecraft : « red », « blue »… */
    public static String dye(int crew) {
        return crew <= 0 ? "light_gray" : Flag.of(crew).getSerializedName();
    }

    /** L'équipage qui tient cette île, ou zéro. */
    public static int holder(MinecraftServer server, String isle) {
        return IsleLedger.of(server).conquest().holdOf(isle).map(Hold::crew).orElse(0);
    }

    /** L'île où se trouve ce point. */
    public static Optional<Isle> isleAt(ServerLevel level, BlockPos pos) {
        return Optional.ofNullable(IsleLedger.of(level.getServer()).isleAt(level, pos));
    }

    /** Les îles d'un équipage : celles qu'on lui dispute d'abord, puis celles qui rapportent. */
    public static List<CrewView.Holding> holdings(MinecraftServer server, int crew) {
        Conquest conquest = IsleLedger.of(server).conquest();
        long now = now();
        return conquest.isles().stream()
            .filter(isle -> conquest.holdOf(isle.id()).filter(h -> h.crew() == crew).isPresent())
            .map(isle -> new CrewView.Holding(isle.name(), conquest.yieldOf(isle.id(), now),
                conquest.owed(isle.id()), conquest.siegeOf(isle.id()).isPresent()))
            .sorted(Comparator.comparing(CrewView.Holding::contested)
                .thenComparingInt(CrewView.Holding::yield).reversed())
            .toList();
    }

    /** Ce que la carte en jeu dit des îles découvertes, les plus proches d'un point d'abord. */
    public static List<ChartView.Land> onChart(MinecraftServer server, Vec3 from, int most) {
        IsleLedger ledger = IsleLedger.of(server);
        Conquest conquest = ledger.conquest();
        CrewRoster roster = CrewLedger.of(server).roster();
        return conquest.isles().stream()
            .filter(isle -> ledger.mastOf(isle.id()).orElseThrow().dimension() == Level.OVERWORLD)
            .sorted(Comparator.comparingDouble(isle -> Math.hypot(isle.x() - from.x, isle.z() - from.z)))
            .limit(most).map(isle -> {
                int crew = conquest.holdOf(isle.id()).map(Hold::crew).orElse(0);
                // Les eaux débordent des terres de la moitié d'un détroit : voir core.world.Isle.
                int radius = Math.max(40, (isle.waters() - Archipelago.STRAIT / 2) * 2 / 3);
                return new ChartView.Land(isle.name(), isle.x(), isle.z(), radius,
                    crew == 0 ? "" : name(roster, crew), Flag.of(crew).argb(),
                    conquest.siegeOf(isle.id()).isPresent(), MarketStands.open(server, isle.id()));
            }).toList();
    }

    /** La mer est sans fin : la carte montre les îles connues les plus proches. */
    private static List<Isle> around(Conquest conquest, ServerPlayer player) {
        return conquest.isles().stream().sorted(Comparator.comparingDouble(
            isle -> Math.hypot(isle.x() - player.getX(), isle.z() - player.getZ()))).limit(MAPPED).toList();
    }

    private static List<Line> burden(Conquest conquest, CrewRoster roster) {
        Conquest.Rank first = conquest.ranking().stream().findFirst().orElse(null);
        if (first == null) {
            return conquest.opening() > now() ? List.of(new Line("Les îles se reposent.", "", 0))
                : List.of(new Line("Toutes les îles sont libres.", "", 0),
                    new Line("Hissez votre pavillon à un mât.", "", 0));
        }
        int bounty = conquest.bountyOn(first.crew());
        boolean feared = conquest.feared().isPresent();
        int owed = conquest.owed(first.crew());
        return List.of(new Line("Meneur", name(roster, first.crew()), 0),
            new Line("Caisses à livrer", String.valueOf(owed), owed > 0 ? -1 : 0),
            new Line("Prime sur ses navires", String.valueOf(bounty), bounty > 0 ? -1 : 0),
            new Line("Alliances contre lui", feared ? "ouvertes" : "fermées", feared ? 1 : 0));
    }

    private static List<Line> details(Conquest conquest, CrewRoster roster, Isle isle, long now) {
        Hold hold = conquest.holdOf(isle.id()).orElse(null);
        if (hold == null) {
            return List.of(new Line("Tenue par", "personne", 1),
                new Line("Production", conquest.rules().dailyYield() + " par jour", 0));
        }
        List<Line> lines = new ArrayList<>();
        lines.add(new Line("Tenue par", name(roster, hold.crew()), 0));
        lines.add(new Line("Production", conquest.yieldOf(isle.id(), now) + " doublons", 0));
        Siege siege = conquest.siegeOf(isle.id()).orElse(null);
        if (siege != null) {
            lines.add(new Line("Attaquée par", name(roster, siege.attacker()), -1));
            lines.add(new Line(capital(progress(conquest, siege)), "", -1));
        } else if (now < hold.truce()) {
            lines.add(new Line("Trêve jusqu'à", conquest.when(hold.truce(), now), 1));
        }
        return lines;
    }

    private static String capital(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String name(CrewRoster roster, int crew) {
        return roster.byId(crew).map(Crew::name).orElse("un équipage dissous");
    }

    private static long now() {
        return System.currentTimeMillis();
    }
}
