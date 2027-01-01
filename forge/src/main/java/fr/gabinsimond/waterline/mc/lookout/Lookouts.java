package fr.gabinsimond.waterline.mc.lookout;

import fr.gabinsimond.waterline.core.Rig;
import fr.gabinsimond.waterline.core.SailPanel;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.crew.CrewRoster;
import fr.gabinsimond.waterline.core.lookout.SightingLog;
import fr.gabinsimond.waterline.core.lookout.SightingLog.Sighting;
import fr.gabinsimond.waterline.core.lookout.Sightline;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.lookout.Lighthouses.Post;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.sea.SeaEvents;
import fr.gabinsimond.waterline.mc.sea.Storm;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3dc;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Ce que les phares voient passer, et qui l'apprend. Un navire ne compte que s'il porte quelqu'un : celui d'un joueur
 * qui dort n'est jamais signalé, ni celui qui est à l'abri d'un port ou de la rade.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Lookouts {

    private static final int WATCH = 100;

    /** Sous cette part de sa toile, un navire passe plus discrètement. */
    private static final double FURLED = 0.5;

    /** Un redémarrage l'oublie : ce qu'on y lirait serait déjà vieux. */
    private static final SightingLog LOG = new SightingLog();

    /** Un navire en vue de quelqu'un. @param sailors les joueurs à bord */
    private record Sail(LoadedServerShip ship, String kind, List<ServerPlayer> sailors) {}

    private Lookouts() {}

    // ------------------------------------------------------------------ veiller

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = event.getServer();
        if (event.phase != TickEvent.Phase.END || server.getTickCount() % WATCH != 0) {
            return;
        }
        long now = System.currentTimeMillis();
        ServerLevel level = server.overworld();
        List<Post> posts = Lighthouses.posts(server);
        List<Post> lit = posts.stream().filter(Post::lit).toList();
        for (Sail sail : lit.isEmpty() ? List.<Sail>of() : sails(level)) {
            watch(server, lit, sail, now);
        }
        announce(server, posts, now);
        LOG.forget(now, LightSettings.delay() + LightSettings.memory());
    }

    private static List<Sail> sails(ServerLevel level) {
        Map<Long, Sail> all = new HashMap<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.isAlive()) {
                Voyages.under(player).ifPresent(ship ->
                    all.computeIfAbsent(ship.getId(), id -> new Sail(ship, "", new ArrayList<>())).sailors.add(player));
            }
        }
        // Un navire sans joueur, mais pas celui qu'un joueur vient de prendre.
        SeaEvents.sailing(level).forEach((ship, kind) -> all.putIfAbsent(ship.getId(), new Sail(ship, kind, List.of())));
        all.values().removeIf(sail -> HavenGuard.docked(level, sail.ship) || Roads.within(level, sail.ship));
        return List.copyOf(all.values());
    }

    private static void watch(MinecraftServer server, List<Post> posts, Sail sail, long now) {
        Vector3dc at = sail.ship.getTransform().getPositionInWorld();
        double length = length(sail.ship);
        boolean furled = furled(sail.ship);
        Crew crew = CrewLedger.of(server).masterOf(sail.ship.getId())
            .flatMap(CrewLedger.of(server).roster()::of).filter(one -> sail.kind.isEmpty()).orElse(null);
        boolean feared = crew != null
            && IsleLedger.of(server).conquest().feared().filter(first -> first == crew.id()).isPresent();
        List<String> open = new ArrayList<>();
        List<String> closed = new ArrayList<>();
        for (Post post : posts) {
            double distance = Math.hypot(at.x() - post.x(), at.z() - post.z());
            double reach = Sightline.reach(post.range(), length, furled, Storm.brewing());
            if (distance > reach || !post.open() && crew != null && crew.id() == post.crew()) {
                continue; // un équipage n'a pas besoin de son phare pour savoir où il est
            }
            // Le premier du classement se reconnaît de loin.
            boolean known = crew != null && (feared || Sightline.readsFlag(distance, reach));
            boolean fresh = LOG.see(new Sighting(post.id(), sail.ship.getId(), now, (int) at.x(), (int) at.z(),
                Math.floorMod((int) Math.round(Math.toDegrees(Voyages.heading(sail.ship))), 360),
                sail.kind.isEmpty() ? Sightline.Size.of(length).title() : sail.kind,
                known ? crew.name() : "", known ? crew.id() : 0));
            if (fresh) {
                (post.open() ? open : closed).add(post.title());
            }
        }
        warn(sail, open, "tous sauront");
        warn(sail, closed, "son équipage saura");
    }

    /** Celui qu'on a vu le sait avant ceux qui le cherchent : il a le temps de changer de cap. */
    private static void warn(Sail sail, List<String> posts, String who) {
        if (!posts.isEmpty()) {
            String first = String.join(" et ", posts);
            Component news = line(Character.toUpperCase(first.charAt(0)) + first.substring(1)
                + (posts.size() > 1 ? " vous ont vus. Dans " : " vous a vus. Dans ") + Lighthouses.minutes(LightSettings.delay())
                + ", " + who + " où vous étiez.");
            sail.sailors.forEach(one -> one.sendSystemMessage(news));
        }
    }

    /** Un équipage apprend ce que son phare a vu, une fois par passage. Pour les phares publics, il faut regarder la carte. */
    private static void announce(MinecraftServer server, List<Post> posts, long now) {
        Map<String, Post> mine = posts.stream().filter(post -> !post.open() && post.crew() != 0)
            .collect(Collectors.toMap(Post::id, post -> post));
        CrewRoster roster = CrewLedger.of(server).roster();
        for (Sighting seen : LOG.arrived(now, LightSettings.delay())) {
            Post post = mine.get(seen.post());
            if (post == null) {
                continue;
            }
            Component news = line(seen.what() + (seen.flag().isEmpty() ? "" : ", pavillon « " + seen.flag() + " »")
                + ", vu il y a " + Lighthouses.minutes(now - seen.at()) + " à "
                + WreckSite.direction(seen.x() - post.x(), seen.z() - post.z()) + " " + post.title().replaceFirst("^le phare", "du phare")
                + ". Carte : touche N.");
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (roster.of(player.getUUID()).filter(crew -> crew.id() == post.crew()).isPresent()) {
                    player.sendSystemMessage(news);
                }
            }
        }
    }

    private static Component line(String text) {
        return Component.literal("Phare : ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    private static double length(LoadedServerShip ship) {
        AABBic hull = ship.getShipAABB();
        return hull == null ? 0 : Math.max(hull.maxX() - hull.minX(), hull.maxZ() - hull.minZ());
    }

    private static boolean furled(LoadedServerShip ship) {
        RigAttachment rigging = ship.getAttachment(RigAttachment.class);
        Rig rig = rigging == null ? Rig.BARE : rigging.rig();
        double all = rig.panels().stream().mapToDouble(SailPanel::area).sum();
        double up = rig.panels().stream().filter(SailPanel::hoisted).mapToDouble(SailPanel::area).sum();
        return up <= all * FURLED;
    }

    // ------------------------------------------------------------------ montrer

    private static int crewOf(ServerPlayer player) {
        return CrewLedger.of(player.server).roster().of(player.getUUID()).map(Crew::id).orElse(0);
    }

    /** Les phares, tels que la carte de ce joueur les montre : on voit aussi ceux qu'on ferait mieux d'éviter. */
    public static List<ChartView.Light> lights(ServerPlayer player) {
        int mine = crewOf(player);
        CrewRoster roster = CrewLedger.of(player.server).roster();
        return Lighthouses.posts(player.server).stream().map(post -> new ChartView.Light(post.title(), post.x(), post.z(),
            post.lit() ? post.range() : 0, post.open(), post.tells(mine),
            post.crew() == 0 ? "" : roster.byId(post.crew()).map(Crew::name).orElse(""),
            Isles.colour(post.crew()), post.id().startsWith("port/"))).toList();
    }

    /** Ce que les phares qu'il consulte ont dit à ce joueur. */
    private static List<Sighting> told(ServerPlayer player) {
        int mine = crewOf(player);
        Set<String> posts = Lighthouses.posts(player.server).stream().filter(post -> post.tells(mine)).map(Post::id)
            .collect(Collectors.toCollection(HashSet::new));
        return LOG.shown(System.currentTimeMillis(), LightSettings.delay(), posts::contains);
    }

    public static List<ChartView.Report> reports(ServerPlayer player) {
        long now = System.currentTimeMillis();
        long fade = LightSettings.delay() + LightSettings.memory();
        int mine = crewOf(player);
        Map<String, String> titles = Lighthouses.posts(player.server).stream().collect(Collectors.toMap(Post::id, Post::title));
        return told(player).stream().map(seen -> new ChartView.Report(seen.what(), seen.flag(), Isles.colour(seen.crew()),
            seen.crew() != 0 && seen.crew() == mine, seen.x(), seen.z(), seen.heading(), (int) ((now - seen.at()) / 1000),
            (int) (fade / 1000), titles.getOrDefault(seen.post(), "un phare"))).toList();
    }

    /** {@code /ile phares} : la même chose, en mots. */
    public static List<Component> bulletin(ServerPlayer player) {
        Vec3 here = VSGameUtilsKt.toWorldCoordinates(player.level(), player.position());
        List<Component> lines = new ArrayList<>();
        reports(player).stream().limit(10).forEach(seen -> lines.add(line(seen.what()
            + (seen.flag().isEmpty() ? "" : ", « " + seen.flag() + " »") + ", vu il y a "
            + Lighthouses.minutes(seen.age() * 1000L) + " par " + seen.light() + ", à "
            + WreckSite.direction((int) (seen.x() - here.x), (int) (seen.z() - here.z)))));
        if (lines.isEmpty()) {
            lines.add(line("aucun navire signalé. Un équipage qui tient une île peut y bâtir le sien : /ile phare"));
        }
        return lines;
    }

    /** En solo la JVM survit au monde. */
    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        LOG.clear();
    }
}
