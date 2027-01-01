package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.HullGrid;
import fr.gabinsimond.waterline.core.Plane;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.crew.Names;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.sea.Voyager;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import fr.gabinsimond.waterline.mc.season.Seasons;
import fr.gabinsimond.waterline.mc.ship.HullModel;
import fr.gabinsimond.waterline.mc.ship.NavalDamageAttachment;
import fr.gabinsimond.waterline.mc.tally.Tallies;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Reconnaît un naufrage, l'annonce une fois et dit à qui on le doit.
 *
 * <p>Une épave n'a plus de maître : sa cargaison est à qui plonge la chercher.
 */
public final class Shipwrecks {

    /** En dessous, c'est un recoin sous le gréement, pas une cale. */
    public static final double SMALLEST_HOLD = 8.0;

    /** Le pont d'un navire noyé est sous l'eau quand le plafond de toutes les cales est à cette profondeur. */
    private static final double DEEP = 1.0;

    /** Un navire chargé, cales sèches, flotte très bien avec ses cales sous la flottaison : il lui en faut bien plus. */
    private static final double DEEP_WHEN_DRY = 5.0;

    /** Après dix minutes sans coup au but, un naufrage n'est plus une victoire de personne. */
    private static final long CREDIT_TICKS = 10 * 60 * 20;

    private static final long HOT_TICKS = 30 * 20;

    /** Abordé ou couché par une lame, un navire peut plonger un instant : on attend de voir s'il remonte. */
    private static final long DROWNED_TICKS = 80;

    private static final Map<Long, Long> UNDER = new ConcurrentHashMap<>();

    private record Hit(UUID gunner, long tick) {}

    private static final Map<Long, Hit> HITS = new ConcurrentHashMap<>();

    private Shipwrecks() {}

    static void hit(long ship, UUID gunner, long tick) {
        HITS.put(ship, new Hit(gunner, tick));
    }

    /** Vrai si un boulet vient de toucher ce navire : on n'échappe pas à un combat en mouillant. */
    public static boolean underFire(long ship, long now) {
        Hit hit = HITS.get(ship);
        return hit != null && now - hit.tick() < HOT_TICKS;
    }

    /** Qui a touché ce navire depuis moins de tant de ticks, ou vide. */
    public static Optional<UUID> assailant(long ship, long now, long within) {
        return Optional.ofNullable(HITS.get(ship)).filter(hit -> now - hit.tick() < within).map(Hit::gunner);
    }

    /** En solo la JVM survit au monde : rien de celui-ci ne doit passer dans le suivant. */
    public static void clear() {
        HITS.clear();
        UNDER.clear();
    }

    /** À appeler de temps en temps pour chaque navire chargé. */
    public static void check(ServerLevel level, LoadedServerShip ship,
                             NavalDamageAttachment hull) {
        CrewLedger ledger = CrewLedger.of(level.getServer());
        if (ledger.isWreck(ship.getId()) || !sunk(hull.model(), hull.waterSnapshot(), hull.seaPlane())) {
            UNDER.remove(ship.getId());
            return;
        }
        long now = level.getGameTime();
        if (now - UNDER.computeIfAbsent(ship.getId(), id -> now) < DROWNED_TICKS) {
            return;
        }
        UNDER.remove(ship.getId());
        UUID owner = ledger.masterOf(ship.getId()).orElse(null);
        ledger.wreck(ship.getId());
        if (owner != null) {
            Tallies.lost(level.getServer(), owner);
        }
        Hit hit = HITS.remove(ship.getId());
        boolean credited = hit != null && level.getGameTime() - hit.tick() < CREDIT_TICKS
            && (owner == null || !ledger.roster().together(owner, hit.gunner()));
        MinecraftServer server = level.getServer();
        Voyager voyager = Voyages.sunk(level, ship).orElse(null);
        String ofWhom = voyager != null ? voyager.title() : owner == null ? "un navire sans maître"
            : "le navire de " + Names.sailor(server, owner);
        String news = credited
            ? Names.sailor(server, hit.gunner()) + " a coulé " + ofWhom + "."
            : Character.toUpperCase(ofWhom.charAt(0)) + ofWhom.substring(1) + " a sombré.";
        if (credited && (owner != null || voyager != null)) {
            int bounty = voyager != null ? voyager.bounty() : Isles.bounty(server, owner);
            ServerPlayer winner = server.getPlayerList().getPlayer(hit.gunner());
            if (bounty > 0 && winner != null) {
                Goods.pay(winner, bounty);
                news += " Prime : " + bounty + " doublons.";
            }
            if (winner != null && (voyager == null || voyager.manned())) {
                Seasons.share(winner, voyager == null ? Deed.NAVIRE : voyager.deed());
                if (voyager == null) {
                    Reputation.sank(winner, owner);
                } else {
                    Reputation.act(winner, voyager.act());
                }
            }
        }
        Waterline.LOGGER.info("naufrage du navire {} : {}", ship.getId(), news);
        server.getPlayerList().broadcastSystemMessage(Component.literal(news), false);
        UUID told = credited ? hit.gunner() : owner;
        HarbourLink.tell("naufrage", news, told, told == null ? null : CrewReport.of(server, told));
    }

    /** Vrai quand la mer passe par-dessus toutes ses cales : il plonge, et ne remontera sans doute pas. */
    public static boolean awash(NavalDamageAttachment hull) {
        return sunk(hull.model(), hull.waterSnapshot(), hull.seaPlane());
    }

    static boolean sunk(HullModel model, double[] water, Plane sea) {
        if (model == null || sea == null) {
            return false;
        }
        HullGrid grid = model.grid();
        double room = 0;
        double flooded = 0;
        for (int i = 0; i < model.compartments().size(); i++) {
            if (model.compartments().get(i).volume() >= SMALLEST_HOLD) {
                room += model.compartments().get(i).volume();
                flooded += i < water.length ? water[i] : 0;
            }
        }
        double deep = flooded > room / 2 ? DEEP : DEEP_WHEN_DRY;
        boolean hasHold = false;
        for (Compartment hold : model.compartments()) {
            if (hold.volume() < SMALLEST_HOLD) {
                continue;
            }
            hasHold = true;
            for (int cell : hold.voxels()) {
                if (sea.signedDistance(grid.xOf(cell) + 0.5, grid.yOf(cell) + 1.0,
                        grid.zOf(cell) + 0.5) > -deep) {
                    return false;
                }
            }
        }
        // Éventré au point de n'avoir plus de cale : c'est alors le milieu de la coque qui parle.
        return hasHold || sea.signedDistance(grid.originX() + grid.sizeX() / 2.0,
            grid.originY() + grid.sizeY() / 2.0, grid.originZ() + grid.sizeZ() / 2.0) < -DEEP;
    }
}
