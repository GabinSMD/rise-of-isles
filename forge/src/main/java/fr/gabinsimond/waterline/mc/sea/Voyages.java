package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.Propulsion;
import fr.gabinsimond.waterline.core.gunnery.Vec3;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.sea.Gunlayer;
import fr.gabinsimond.waterline.core.sea.Lane;
import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.core.world.Isle;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlock;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlockEntity;
import fr.gabinsimond.waterline.mc.gunnery.CannonFiring;
import fr.gabinsimond.waterline.mc.gunnery.Shipwrecks;
import fr.gabinsimond.waterline.mc.gunnery.Vectors;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.port.CrateBlockEntity;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.rig.KeelAttachment;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.season.Seasons;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.primitives.AABBd;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;
import org.valkyrienskies.mod.common.entity.ShipMountingEntity;

/**
 * Les navires qui mènent seuls leur route : les lancer, les barrer, tirer, les perdre.
 *
 * <p>Le principe vient de Valkyrien Pirates (MIT) : on règle la barre, et une pièce se tait quand son servant est
 * mort. Le pilote, lui, est à nous : le leur ne voit pas les côtes, le nôtre connaît les fonds de l'archipel.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Voyages {

    /** Un coup d'œil à la mer, un geste à la barre : deux fois par seconde. */
    private static final int WATCH = 10;

    /** Le chasseur voit jusque-là, et perd sa proie au-delà. */
    static final double SIGHT = 280;

    /** Une proie tombée à l'eau ou montée au mât ne met pas fin à la chasse tout de suite. En tours de jeu. */
    private static final long PATIENCE = 600;

    /** Jusqu'où, sous les pieds d'un joueur, on cherche le pont : un saut, un pas dans les airs. */
    private static final double REACH = 4;

    /** Autour d'un port, la mer est sûre. */
    private static final double SAFE = 260;

    /** Sans personne à cette distance, un navire qui n'a plus rien à faire s'efface. */
    private static final double UNSEEN = 190;

    /** Quatre fois plus lourds que le navire d'essai, il leur faut un gouvernail à leur mesure. */
    private static final double RUDDER = 17;

    /** La frégate est deux fois plus lourde que le pirate, et doit pouvoir faire demi-tour sur lui. */
    private static final double GREAT_RUDDER = 34;

    private static final List<String> PIRATES = List.of("La Murène", "Le Sans-Quartier", "La Veuve Noire",
        "Le Requin borgne", "La Male-Mort", "Le Pendu", "La Gorgone", "Le Dernier Soupir");
    private static final List<String> MERCHANTS = List.of("La Bonne Espérance", "Le Saint-Elme", "La Marie-Galante",
        "L'Étoile du Nord", "La Belle Aurore", "Le Prudent", "La Fortune", "Le Bon Marcheur", "La Providence",
        "Le Petit Caboteur", "La Constance", "Le Grand Négoce", "La Jeune Adèle", "Le Vent d'Ouest");
    private static final List<String> FRIGATES = List.of("Le Vigilant", "L'Inflexible", "La Loyale", "Le Sceptre",
        "La Vaillante", "Le Régent", "L'Incorruptible", "La Fidèle");

    /** À cette distance, on se salue. */
    private static final double GREETING = 75;

    /** Un autre navire plus près que ça, droit devant : chacun vient sur tribord. */
    private static final double COLLISION = 70;

    /** Ce qui se recalcule après un redémarrage. */
    private static final class Watch {
        final Map<BlockPos, Long> guns = new HashMap<>();
        long surveyed = -1000; // pas Long.MIN_VALUE : la soustraction déborderait
        /** Quand la proie a été vue pour la dernière fois. Zéro : jamais. */
        long seen;
        double course;
        boolean fired;
        /** Depuis quand la Marine poursuit ce navire : la sommation court à partir de là. */
        long hunted;
        long quarry;
        final Set<UUID> greeted = new HashSet<>();
    }

    private static final Map<Long, Watch> WATCHES = new HashMap<>();

    private Voyages() {}

    // ------------------------------------------------------------------ qui est à bord

    /**
     * Le navire que ce joueur a sous les pieds, ou sur lequel il est assis. Valkyrien Skies sait seulement qui un navire
     * emporte, et l'oublie dès qu'on saute, qu'on grimpe au mât ou qu'on ne bouge plus : on regarde donc les blocs.
     */
    public static Optional<LoadedServerShip> under(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (player.getVehicle() != null) {
            return Optional.ofNullable(VSGameUtilsKt.getLoadedShipManagingPos(level, player.getVehicle().blockPosition()));
        }
        AABBd feet = new AABBd(player.getX() - 0.5, player.getY() - REACH, player.getZ() - 0.5,
            player.getX() + 0.5, player.getY() + 1, player.getZ() + 0.5);
        for (Ship near : VSGameUtilsKt.getShipsIntersecting(level, feet)) {
            for (double down = 0; down <= REACH; down += 0.5) {
                Vector3d at = near.getTransform().getWorldToShip()
                    .transformPosition(new Vector3d(player.getX(), player.getY() + 0.3 - down, player.getZ()));
                if (!level.getBlockState(BlockPos.containing(at.x, at.y, at.z)).isAir()) {
                    return loaded(level, near.getId());
                }
            }
        }
        return Optional.empty();
    }

    public static Optional<LoadedServerShip> loaded(ServerLevel level, long id) {
        String dimension = VSGameUtilsKt.getDimensionId(level);
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (ship.getId() == id && dimension.equals(ship.getChunkClaimDimension())) {
                return Optional.of(ship);
            }
        }
        return Optional.empty();
    }

    /** Vrai en mer, hors de l'abri des ports et de la rade. */
    public static boolean awayFromPorts(ServerLevel level, double x, double z) {
        PortLedger ports = PortLedger.of(level.getServer());
        for (Harbour harbour : Harbour.values()) {
            if (ports.where(harbour).filter(at -> at.dimension() == level.dimension()
                    && Math.hypot(at.pos().getX() - x, at.pos().getZ() - z) < SAFE).isPresent()) {
                return false;
            }
        }
        return !Roads.neutral(level, x, z);
    }

    // ------------------------------------------------------------------ partir

    /** Un pirate prend ce joueur en chasse. Faux si la mer est trop encombrée autour de lui. */
    static boolean pirate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Archipelago world = ArchipelWorld.of(level.getServer()).orElse(null);
        double[] at = world == null ? null
            : Shipwright.offing(level, world, player.getX(), player.getZ(), course(player)).orElse(null);
        if (at == null) {
            return false;
        }
        double heading = Pilot.bearing(player.getX() - at[0], player.getZ() - at[1]);
        Voyager one = sail(level, Voyager.Kind.PIRATE, at[0], at[1], heading, 0, 0).orElse(null);
        if (one == null) {
            return false;
        }
        hail(level, at[0], at[1], "Voiles noires " + where(player, at) + " ! " + one.name + " vous prend en chasse.",
            ChatFormatting.RED);
        level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 3, 0.8f);
        return true;
    }

    /** Un convoi passe au large, d'un port à l'autre. */
    static boolean convoy(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Archipelago world = ArchipelWorld.of(level.getServer()).orElse(null);
        double[] at = world == null ? null
            : Shipwright.offing(level, world, player.getX(), player.getZ(), course(player)).orElse(null);
        if (at == null) {
            return false;
        }
        double[] goal = destination(world, player, level.getRandom().nextLong());
        double heading = Pilot.course(world::sounding, at[0], at[1],
            Pilot.bearing(goal[0] - at[0], goal[1] - at[1]), 0);
        List<Voyager> convoy = new ArrayList<>();
        for (int rank = 0; rank < SeaSettings.CONVOY_SHIPS.get(); rank++) {
            for (double[] shift : abreast(at, heading, rank, player)) {
                Voyager one = sail(level, Voyager.Kind.MARCHAND, at[0] + shift[0], at[1] + shift[1], heading,
                    goal[0] + shift[0], goal[1] + shift[1]).orElse(null);
                if (one != null) {
                    convoy.add(one);
                    break;
                }
            }
        }
        if (convoy.isEmpty()) {
            return false;
        }
        hail(level, at[0], at[1], (convoy.size() > 1 ? "Un convoi marchand" : convoy.get(0).name + ", marchand,")
            + " passe " + where(player, at) + ", les ponts chargés.", ChatFormatting.GOLD);
        return true;
    }

    /**
     * Les places d'un navire dans le convoi, par rapport au premier : en file ou de front, les plus proches du joueur
     * d'abord. Trop loin de lui, il existerait sans avancer.
     */
    private static List<double[]> abreast(double[] first, double heading, int rank, ServerPlayer player) {
        if (rank == 0) {
            return List.of(new double[] {0, 0});
        }
        List<double[]> places = new ArrayList<>();
        for (int quarter = 0; quarter < 4; quarter++) {
            double way = heading + quarter * Math.PI / 2;
            double gap = (quarter % 2 == 0 ? 60 : 36) * rank;
            places.add(new double[] {gap * Math.sin(way), -gap * Math.cos(way)});
        }
        ToDoubleFunction<double[]> away = shift ->
            Math.hypot(first[0] + shift[0] - player.getX(), first[1] + shift[1] - player.getZ());
        places.removeIf(shift -> away.applyAsDouble(shift) <= 40);
        places.sort(Comparator.comparingDouble(away));
        return places;
    }

    /** Devant le port d'une île lointaine : un marchand a toujours l'air d'aller quelque part. */
    private static double[] destination(Archipelago world, ServerPlayer player, long seed) {
        List<Isle> isles = world.isles(player.getX(), player.getZ(), 4000).stream()
            .filter(isle -> Math.hypot(isle.x() - player.getX(), isle.z() - player.getZ()) > 1500).toList();
        if (isles.isEmpty()) {
            return new double[] {player.getX() + 3000, player.getZ()};
        }
        Isle isle = isles.get(new Random(seed).nextInt(isles.size()));
        return new double[] {isle.port().x() + isle.port().seaX() * 250.0, isle.port().z() + isle.port().seaZ() * 250.0};
    }

    private static Optional<Voyager> sail(ServerLevel level, Voyager.Kind kind, double x, double z, double heading,
                                          double toX, double toZ) {
        Shipwright.Launched launched = Shipwright.launch(level, kind, x, z, heading).orElse(null);
        if (launched == null) {
            return Optional.empty();
        }
        Voyager one = new Voyager(launched.ship().getId(), kind, name(level, kind), level.getGameTime(), toX, toZ);
        crew(level, one, launched, x, z, complement(kind));
        return Optional.of(one);
    }

    /** Un navire du trafic, là où il en est de sa route, avec ce qui lui reste d'équipage et de caisses. */
    static Optional<Voyager> sail(ServerLevel level, TrafficLedger.Passage passage, Lane.Mark at) {
        Voyager.Kind kind = passage.kind;
        Shipwright.Launched launched = (kind == Voyager.Kind.MARCHAND
            ? Shipwright.launch(level, "mer/" + kind.file, kind.waterline, at.x(), at.z(), Shipwright.toward(at.heading()),
                (places, dice) -> Shipwright.crates(level, places,
                    passage.crates < 0 ? TrafficSettings.MERCHANT_CRATES.get() : passage.crates, dice))
            : Shipwright.launch(level, kind, at.x(), at.z(), at.heading())).orElse(null);
        if (launched == null) {
            return Optional.empty();
        }
        Voyager one = new Voyager(launched.ship().getId(), kind, passage.name, level.getGameTime(), 0, 0);
        one.passage = passage.id;
        crew(level, one, launched, at.x(), at.z(), passage.hands < 0 ? complement(kind) : passage.hands);
        return Optional.of(one);
    }

    /** Un navire d'un appel, déjà à l'eau : son équipage monte. */
    static void man(ServerLevel level, Voyager one, Shipwright.Launched launched, double x, double z, int hands) {
        crew(level, one, launched, x, z, hands);
    }

    private static int complement(Voyager.Kind kind) {
        return switch (kind) {
            case PIRATE -> SeaSettings.PIRATE_CREW.get();
            case MARCHAND -> SeaSettings.CONVOY_CREW.get();
            case MARINE -> TrafficSettings.PATROL_CREW.get();
            case GALION -> SeaSettings.GALLEON_CREW.get();
        };
    }

    /** Un nom que ne porte encore aucun navire en mer. */
    static String name(ServerLevel level, Voyager.Kind kind) {
        List<String> names = new ArrayList<>(switch (kind) {
            case PIRATE -> PIRATES;
            case MARCHAND -> MERCHANTS;
            case MARINE -> FRIGATES;
            case GALION -> Galleon.NAMES;
        });
        SeaLedger.of(level.getServer()).voyagers().forEach(other -> names.remove(other.name));
        TrafficLedger.of(level.getServer()).passages().forEach(other -> names.remove(other.name));
        return names.isEmpty() ? "Le Sans-Nom" : names.get(level.getRandom().nextInt(names.size()));
    }

    private static void crew(ServerLevel level, Voyager one, Shipwright.Launched launched, double x, double z, int wanted) {
        SeaLedger ledger = SeaLedger.of(level.getServer());
        ledger.launch(one); // avant l'équipage : un marin sans navire s'en va
        one.hands = Shipwright.man(level, launched, one.kind, x, z, wanted);
        // Un équipage déjà réduit sert moins de pièces.
        one.crew = Math.max(one.hands, Math.min(complement(one.kind), launched.posts().size()));
        ledger.setDirty();
        Waterline.LOGGER.info("mer : {} (navire {}) prend la mer en {}, {}, {} marins",
            one.title(), one.ship, (int) x, (int) z, one.hands);
    }

    /** Le cap de son navire, ou de son regard. */
    static double course(ServerPlayer player) {
        return under(player).map(Voyages::heading).orElse(Math.toRadians(player.getYRot() + 180));
    }

    public static double heading(LoadedServerShip ship) {
        Vector3d ahead = forward(ship);
        return Pilot.bearing(ahead.x, ahead.z);
    }

    private static Vector3d forward(LoadedServerShip ship) {
        var bow = ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new).rig().bow();
        return ship.getTransform().getShipToWorld().transformDirection(new Vector3d(bow.x(), 0, bow.z()));
    }

    // ------------------------------------------------------------------ naviguer

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % WATCH != 0) {
            return;
        }
        SeaLedger ledger = SeaLedger.of(level.getServer());
        for (Voyager one : ledger.voyagers()) {
            LoadedServerShip ship = loaded(level, one.ship).orElse(null);
            if (ship != null) {
                ship.getOrPutAttachment(KeelAttachment.class, KeelAttachment::new);
                ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new)
                    .setRudderSize(one.kind == Voyager.Kind.MARINE ? GREAT_RUDDER : RUDDER);
            }
            if (ship == null || !one.sails()) {
                one.foe = 0;
            }
            if (finished(level, one, ship)) {
                erase(level, one);
            } else if (ship != null && one.sails()) {
                complain(level, one, ship);
                helm(level, one, ship);
            } else if (ship != null) {
                ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new).limitSpeed(0); // sans maître, il dérive
            }
        }
    }

    /** Vrai quand plus personne ne le regrettera. */
    private static boolean finished(ServerLevel level, Voyager one, LoadedServerShip ship) {
        ServerShip known = ship != null ? ship : known(level, one.ship);
        if (known == null) {
            return true;
        }
        Vector3dc at = known.getTransform().getPositionInWorld();
        // Au bord de la vue, la physique s'arrête : un navire du trafic s'y figerait. Il rentre donc dans la brume juste
        // avant, et continue sur la carte.
        double far = one.passage == 0 && !Galleon.sails(level, one) ? UNSEEN : Math.min(UNSEEN, Shipwright.sight(level) + 68);
        boolean seen = level.players().stream()
            .anyMatch(player -> Math.hypot(player.getX() - at.x(), player.getZ() - at.z()) < far);
        long now = level.getGameTime();
        if (one.ended != 0) {
            return now - one.ended > SeaSettings.LINGER.get() * 1200L
                // Jamais sous les pieds de quelqu'un, sauf une épave qui traîne depuis le double du temps.
                && (!seen || one.sunk || now - one.ended > SeaSettings.LINGER.get() * 2400L)
                && level.players().stream().noneMatch(player -> under(player)
                    .filter(deck -> deck.getId() == one.ship).isPresent());
        }
        return !seen;
    }

    private static ServerShip known(ServerLevel level, long id) {
        for (Ship ship : VSGameUtilsKt.getAllShips(level)) {
            if (ship.getId() == id && ship instanceof ServerShip server) {
                return server;
            }
        }
        return null;
    }

    static void erase(ServerLevel level, Voyager one) {
        Watch watch = WATCHES.get(one.ship);
        Traffic.withdraw(level, one, watch == null || watch.quarry == 0 ? Optional.empty()
            : loaded(level, watch.quarry).map(quarry -> quarry.getTransform().getPositionInWorld()));
        SeaLedger.of(level.getServer()).forget(one.ship);
        WATCHES.remove(one.ship);
        ServerShip ship = known(level, one.ship);
        if (ship == null || CrewLedger.of(level.getServer()).masterOf(one.ship).isPresent()) {
            return;
        }
        level.getEntities(SeaRegistry.SAILOR.get(), sailor -> sailor.getVehicle() instanceof ShipMountingEntity seat
            && ship.getChunkClaim().contains(seat.chunkPosition().x, seat.chunkPosition().z)).forEach(Sailor::discard);
        ShipAssembler.INSTANCE.deleteShip(level, ship, true, false);
        Waterline.LOGGER.info("mer : {} (navire {}) disparaît à l'horizon", one.title(), one.ship);
    }

    private static void helm(ServerLevel level, Voyager one, LoadedServerShip ship) {
        Archipelago world = ArchipelWorld.of(level.getServer()).orElse(null);
        if (world == null) {
            return;
        }
        Watch watch = WATCHES.computeIfAbsent(one.ship, id -> new Watch());
        Vector3dc at = ship.getTransform().getPositionInWorld();
        double heading = heading(ship);
        double wanted;
        double speed = SeaSettings.CONVOY_SPEED.get() / 10.0;
        RigAttachment rigging = ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new);
        if (one.kind == Voyager.Kind.PIRATE) {
            speed = SeaSettings.PIRATE_SPEED.get() / 10.0;
            wanted = hunt(level, one, watch, ship, heading);
        } else if (one.kind == Voyager.Kind.MARINE && pursue(level, one, watch, ship, heading).isPresent()) {
            speed = TrafficSettings.PATROL_CHASE.get() / 10.0;
            wanted = watch.course;
        } else if (Galleon.steer(level, one, at).isPresent()) {
            double[] way = Galleon.steer(level, one, at).orElseThrow();
            wanted = way[0];
            speed = way[1];
        } else if (one.passage != 0) {
            greet(level, one, watch, at);
            double[] way = Traffic.steer(level, one, at).orElse(null);
            if (way == null) { // au mouillage
                rigging.setRudderAngle(0);
                rigging.limitSpeed(0);
                return;
            }
            wanted = giveWay(level, ship, at, heading, way[0]);
            speed = way[1];
        } else {
            wanted = Math.hypot(one.toX - at.x(), one.toZ - at.z()) < 60 ? heading
                : Pilot.bearing(one.toX - at.x(), one.toZ - at.z());
        }
        double course = Pilot.course(world::sounding, at.x(), at.z(), wanted, heading);
        // Autour de la verticale, Valkyrien Skies compte positif vers bâbord.
        rigging.setRudderAngle(Propulsion.MAX_RUDDER_ANGLE
            * Pilot.rudder(heading, course, -ship.getAngularVelocity().y()));
        rigging.limitSpeed(speed);
    }

    // ------------------------------------------------------------------ croiser

    /** Chacun vient sur tribord : à la mer, c'est la règle. Rend le cap voulu si la route est libre. */
    private static double giveWay(ServerLevel level, LoadedServerShip ship, Vector3dc at, double heading, double wanted) {
        String dimension = VSGameUtilsKt.getDimensionId(level);
        for (LoadedServerShip other : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            Vector3dc there = other.getTransform().getPositionInWorld();
            double dx = there.x() - at.x();
            double dz = there.z() - at.z();
            if (other.getId() != ship.getId() && dimension.equals(other.getChunkClaimDimension())
                    && Math.hypot(dx, dz) < COLLISION
                    && Math.abs(Pilot.wrap(Pilot.bearing(dx, dz) - heading)) < Math.toRadians(35)) {
                return Pilot.wrap(Pilot.bearing(dx, dz) + Math.toRadians(60));
            }
        }
        return wanted;
    }

    /** Un mot à qui passe à portée de voix, une fois par rencontre. */
    private static void greet(ServerLevel level, Voyager one, Watch watch, Vector3dc at) {
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || Math.hypot(player.getX() - at.x(), player.getZ() - at.z()) > GREETING
                    || under(player).isEmpty() || Watchlist.wanted(player) || !watch.greeted.add(player.getUUID())) {
                continue;
            }
            String bound = Traffic.bound(level, one);
            player.sendSystemMessage(Component.literal(one.kind == Voyager.Kind.MARINE
                ? one.name + ", de la Marine royale, vous salue. Bon vent !"
                : one.name + " vous salue" + (bound.isEmpty() ? ", au mouillage." : ", en route pour " + bound + "."))
                .withStyle(ChatFormatting.GRAY));
            level.playSound(null, at.x(), at.y() + 4, at.z(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 4, 1);
        }
    }

    /** Un boulet au but sur un marchand ou sur la Marine : le tireur est recherché, et une patrouille se déroute. */
    private static void complain(ServerLevel level, Voyager one, LoadedServerShip ship) {
        if (one.kind == Voyager.Kind.PIRATE) {
            return;
        }
        Shipwrecks.assailant(one.ship, level.getGameTime(), 2 * WATCH)
            .map(gunner -> level.getServer().getPlayerList().getPlayer(gunner))
            .ifPresent(gunner -> offend(level, gunner, ship.getTransform().getPositionInWorld()));
    }

    private static void offend(ServerLevel level, ServerPlayer player, Vector3dc at) {
        if (Watchlist.offend(player)) {
            Traffic.alarm(level, at.x(), at.z());
        }
    }

    /** Les caisses qui restent à bord. */
    static int crates(ServerLevel level, LoadedServerShip ship) {
        return holders(level, ship, any -> any instanceof CrateBlockEntity).size();
    }

    // ------------------------------------------------------------------ chasser

    /** La Marine en chasse : les pirates, et les joueurs recherchés. Vide si la mer est tranquille. */
    private static Optional<LoadedServerShip> pursue(ServerLevel level, Voyager one, Watch watch, LoadedServerShip ship,
                                                     double heading) {
        Vector3dc at = ship.getTransform().getPositionInWorld();
        LoadedServerShip quarry = quarry(level, one, at).orElse(null);
        long now = level.getGameTime();
        one.foe = quarry == null ? 0 : quarry.getId();
        if (quarry == null) {
            if (watch.quarry != 0 && now - watch.seen > PATIENCE) {
                watch.quarry = 0;
                hail(level, at.x(), at.z(), one.name + " reprend sa patrouille.", ChatFormatting.GRAY);
            }
            return Optional.empty();
        }
        Vector3dc there = quarry.getTransform().getPositionInWorld();
        Voyager pirate = SeaLedger.of(level.getServer()).voyager(quarry.getId()).orElse(null);
        if (watch.quarry != quarry.getId()) {
            watch.quarry = quarry.getId();
            watch.hunted = now;
            hail(level, at.x(), at.z(), pirate != null
                ? one.name + ", de la Marine royale, se porte contre " + pirate.name + " !"
                : one.name + ", de la Marine royale : « Au nom du roi, amenez vos voiles ! »",
                pirate != null ? ChatFormatting.GOLD : ChatFormatting.RED);
            level.playSound(null, at.x(), at.y() + 4, at.z(), SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 6, 0.8f);
            Waterline.LOGGER.info("marine : {} (navire {}) chasse le navire {}", one.name, one.ship, quarry.getId());
        }
        watch.seen = now;
        if (pirate != null || now - watch.hunted >= TrafficSettings.SUMMONS.get() * 20L) {
            broadside(level, one, watch, ship, quarry);
        }
        watch.course = Pilot.chase(heading, Pilot.bearing(there.x() - at.x(), there.z() - at.z()),
            Math.hypot(there.x() - at.x(), there.z() - at.z()), SeaSettings.PIRATE_RANGE.get());
        return Optional.of(quarry);
    }

    /** Le plus proche à combattre. Une seule frégate par navire : à deux, elles ne laisseraient aucune chance. */
    private static Optional<LoadedServerShip> quarry(ServerLevel level, Voyager one, Vector3dc at) {
        double sight = TrafficSettings.PATROL_SIGHT.get();
        List<LoadedServerShip> found = new ArrayList<>();
        for (Voyager other : SeaLedger.of(level.getServer()).voyagers()) {
            if (other.kind == Voyager.Kind.PIRATE && other.sails()) {
                loaded(level, other.ship).ifPresent(found::add);
            }
        }
        level.players().stream().filter(player -> !player.isSpectator() && Watchlist.wanted(player))
            .forEach(player -> under(player).filter(deck -> fair(level, deck)).ifPresent(found::add));
        ToDoubleFunction<LoadedServerShip> away = deck -> Math.hypot(deck.getTransform().getPositionInWorld().x() - at.x(),
            deck.getTransform().getPositionInWorld().z() - at.z());
        List<Voyager> consorts = SeaLedger.of(level.getServer()).voyagers().stream()
            .filter(other -> other != one && other.kind == Voyager.Kind.MARINE && other.sails()).toList();
        return found.stream().filter(deck -> away.applyAsDouble(deck) < sight
                && consorts.stream().noneMatch(other -> other.fights(deck.getId()))
                && awayFromPorts(level, deck.getTransform().getPositionInWorld().x(), deck.getTransform().getPositionInWorld().z()))
            .min(Comparator.comparingDouble(away));
    }

    /** Un navire qu'on peut attaquer : pas une épave, pas à quai, et pas un des nôtres. */
    private static boolean fair(ServerLevel level, LoadedServerShip ship) {
        return SeaLedger.of(level.getServer()).voyager(ship.getId()).isEmpty()
            && !CrewLedger.of(level.getServer()).isWreck(ship.getId()) && !HavenGuard.docked(level, ship);
    }

    private static double hunt(ServerLevel level, Voyager one, Watch watch, LoadedServerShip ship, double heading) {
        Vector3dc at = ship.getTransform().getPositionInWorld();
        if (!one.leaving && level.getGameTime() - one.born > SeaSettings.PIRATE_CHASE.get() * 1200L) {
            leave(level, one, at, one.name + " abandonne la chasse.");
        }
        LoadedServerShip prey = one.leaving ? null : prey(level, one, at).orElse(null);
        one.foe = prey == null ? 0 : prey.getId();
        if (prey == null) {
            if (!one.leaving && watch.seen != 0 && level.getGameTime() - watch.seen > PATIENCE) {
                leave(level, one, at, one.name + " vous a perdus de vue.");
            }
            ServerPlayer nearest = nearest(level.players(), at).orElse(null);
            return one.leaving && nearest != null
                ? Pilot.bearing(at.x() - nearest.getX(), at.z() - nearest.getZ()) : heading;
        }
        watch.seen = level.getGameTime();
        Vector3dc there = prey.getTransform().getPositionInWorld();
        double away = Math.hypot(there.x() - at.x(), there.z() - at.z());
        broadside(level, one, watch, ship, prey);
        return Pilot.chase(heading, Pilot.bearing(there.x() - at.x(), there.z() - at.z()), away,
            SeaSettings.PIRATE_RANGE.get());
    }

    private static void leave(ServerLevel level, Voyager one, Vector3dc at, String news) {
        one.leaving = true;
        SeaLedger.of(level.getServer()).setDirty();
        hail(level, at.x(), at.z(), news, ChatFormatting.GRAY);
    }

    /** La frégate qui le combat de près, ou le navire du joueur le plus proche, ni à quai, ni sous la garde d'un port. */
    private static Optional<LoadedServerShip> prey(ServerLevel level, Voyager one, Vector3dc at) {
        LoadedServerShip frigate = SeaLedger.of(level.getServer()).voyagers().stream()
            .filter(other -> other.kind == Voyager.Kind.MARINE && other.fights(one.ship))
            .flatMap(other -> loaded(level, other.ship).stream())
            .filter(deck -> deck.getTransform().getPositionInWorld().distance(at) < 2 * SeaSettings.PIRATE_RANGE.get())
            .findFirst().orElse(null);
        if (frigate != null) {
            return Optional.of(frigate);
        }
        return level.players().stream().filter(player -> player.isAlive() && !player.isSpectator()
                && Math.hypot(player.getX() - at.x(), player.getZ() - at.z()) < SIGHT
                && awayFromPorts(level, player.getX(), player.getZ())
                && under(player).filter(ship -> fair(level, ship)).isPresent())
            .min(Comparator.comparingDouble(player -> player.distanceToSqr(at.x(), at.y(), at.z())))
            .flatMap(Voyages::under);
    }

    private static Optional<ServerPlayer> nearest(Collection<ServerPlayer> players, Vector3dc at) {
        return players.stream().min(Comparator.comparingDouble(player -> player.distanceToSqr(at.x(), at.y(), at.z())));
    }

    /** Chaque pièce qui porte tire à son tour, tant qu'il reste des marins pour la servir. */
    private static void broadside(ServerLevel level, Voyager one, Watch watch, LoadedServerShip ship,
                                  LoadedServerShip prey) {
        long now = level.getGameTime();
        if (now - watch.surveyed > 100) {
            watch.surveyed = now;
            List<BlockPos> found = holders(level, ship, holder -> holder instanceof CannonBlockEntity).stream()
                .map(BlockEntity::getBlockPos).toList();
            watch.guns.keySet().retainAll(found);
            int reload = SeaSettings.PIRATE_RELOAD.get() * 20;
            // La première bordée laisse le temps de voir venir, et les pièces ne partent pas ensemble.
            found.forEach(gun -> watch.guns.computeIfAbsent(gun, any -> now + 60 + level.getRandom().nextInt(reload)));
        }
        int served = one.crew == 0 ? 0 : (int) Math.ceil(6.0 * one.hands / one.crew);
        double speed = CannonFiring.PIECE.muzzleVelocity(SeaSettings.PIRATE_CHARGES.get());
        Vec3 drift = Vectors.core(ship.getVelocity());
        Vec3 target = Vectors.core(aim(level, prey));
        Vec3 up = Vectors.direction(ship.getTransform().getShipToWorld(), Vec3.UP);
        int rank = 0;
        for (Map.Entry<BlockPos, Long> gun : new ArrayList<>(watch.guns.entrySet())) {
            BlockState piece = level.getBlockState(gun.getKey());
            if (rank++ >= served || gun.getValue() > now || !(piece.getBlock() instanceof CannonBlock)) {
                continue;
            }
            Direction facing = piece.getValue(CannonBlock.FACING);
            var toWorld = ship.getTransform().getShipToWorld();
            Vec3 axis = Vectors.direction(toWorld, new Vec3(facing.getStepX(), 0, facing.getStepZ()));
            BlockPos pos = gun.getKey();
            Vec3 muzzle = Vectors.point(toWorld, new Vec3(pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5))
                .plus(axis.scale(CannonFiring.MUZZLE));
            Gunlayer.lay(muzzle, axis, up, speed, target, Vectors.core(prey.getVelocity()).minus(drift))
                .ifPresent(shot -> {
                    if (!watch.fired) {
                        watch.fired = true;
                        Waterline.LOGGER.info("mer : {} (navire {}) ouvre le feu à {} blocs", one.title(), one.ship,
                            (int) target.minus(muzzle).length());
                    }
                    CannonFiring.volley(level, muzzle, shot, SeaSettings.PIRATE_CHARGES.get(),
                        Math.toRadians(SeaSettings.PIRATE_ERROR.get() / 10.0), drift, null);
                    watch.guns.put(pos, now + SeaSettings.PIRATE_RELOAD.get() * 20L + level.getRandom().nextInt(60));
                });
        }
    }

    /** À la flottaison, au milieu de la coque : de quoi faire peur, trouer, parfois démâter. */
    private static Vector3d aim(ServerLevel level, LoadedServerShip prey) {
        var box = prey.getWorldAABB();
        return new Vector3d((box.minX() + box.maxX()) / 2, level.getSeaLevel() - 0.3 + 2 * level.getRandom().nextDouble(),
            (box.minZ() + box.maxZ()) / 2);
    }

    /** Les blocs à contenu d'un navire. Par tronçon : lire chaque bloc coûterait cent fois plus. */
    private static List<BlockEntity> holders(ServerLevel level, LoadedServerShip ship, Predicate<BlockEntity> wanted) {
        AABBic box = ship.getShipAABB();
        List<BlockEntity> found = new ArrayList<>();
        if (box != null) {
            for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
                for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                    level.getChunk(cx, cz).getBlockEntities().values().stream().filter(wanted).forEach(found::add);
                }
            }
        }
        return found;
    }

    // ------------------------------------------------------------------ perdre

    /** Un marin de moins. Au dernier, le navire est à prendre. */
    static void lost(ServerLevel level, long ship, LivingEntity winner) {
        SeaLedger ledger = SeaLedger.of(level.getServer());
        Voyager one = ledger.voyager(ship).orElse(null);
        if (one == null || !one.sails()) {
            return;
        }
        one.hands = Math.max(0, one.hands - 1);
        if (one.kind != Voyager.Kind.PIRATE && winner instanceof ServerPlayer player) {
            loaded(level, ship).ifPresent(deck -> offend(level, player, deck.getTransform().getPositionInWorld()));
        }
        ledger.setDirty();
        if (one.hands > 0) {
            return;
        }
        one.ended = level.getGameTime();
        loaded(level, ship).ifPresent(deck -> {
            RigAttachment rigging = deck.getOrPutAttachment(RigAttachment.class, RigAttachment::new);
            rigging.setRudderAngle(0);
            rigging.limitSpeed(0);
            Vector3dc at = deck.getTransform().getPositionInWorld();
            hail(level, at.x(), at.z(), one.name + " n'a plus d'équipage."
                + (SeaSettings.PRIZES.get() ? " Prenez la barre, et il est à vous." : ""), ChatFormatting.GOLD);
        });
        // Le dernier est tombé à l'eau : la victoire est à qui se battait contre lui.
        LivingEntity credited = winner != null ? winner
            : loaded(level, ship).flatMap(deck -> nearest(level.players().stream().filter(player -> !player.isSpectator()
                && under(player).filter(there -> there.getId() == ship).isPresent()).toList(),
                deck.getTransform().getPositionInWorld())).orElse(null);
        if (credited instanceof ServerPlayer player) {
            Seasons.share(player, one.deed());
            Reputation.act(player, one.act());
            int bounty = one.bounty();
            if (bounty > 0) {
                Goods.pay(player, bounty);
            }
            tell(player, player.getGameProfile().getName() + " a vaincu l'équipage " + of(one) + "."
                + (bounty > 0 ? " Prime : " + bounty + " doublons." : ""));
        }
        Galleon.fallen(level, one, credited instanceof ServerPlayer player ? player : null);
    }

    private static String of(Voyager one) {
        return switch (one.kind) {
            case PIRATE -> "du pirate « ";
            case MARCHAND -> "du marchand « ";
            case MARINE -> "de la frégate royale « ";
            case GALION -> "du galion « ";
        } + one.name + " »";
    }

    /** Vient de sombrer : ce qu'il portait remonte. Vide si c'était le navire d'un joueur. */
    public static Optional<Voyager> sunk(ServerLevel level, LoadedServerShip ship) {
        SeaLedger ledger = SeaLedger.of(level.getServer());
        Voyager one = ledger.voyager(ship.getId()).orElse(null);
        if (one == null) {
            if (ledger.voyagers().stream().anyMatch(other -> other.kind == Voyager.Kind.MARINE && other.fights(ship.getId()))) {
                Vector3dc at = ship.getTransform().getPositionInWorld();
                level.players().stream().filter(player -> Math.hypot(player.getX() - at.x(), player.getZ() - at.z()) < COLLISION)
                    .forEach(Watchlist::settle);
            }
            return Optional.empty();
        }
        // Avant d'ôter les blocs : un coffre retiré plein répandrait son contenu au fond.
        List<ItemStack> flotsam = new ArrayList<>();
        for (BlockEntity holder : holders(level, ship, any -> any instanceof CrateBlockEntity || any instanceof Container)) {
            if (holder instanceof Container chest) {
                for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                    flotsam.add(chest.removeItemNoUpdate(slot));
                }
            } else {
                flotsam.add(CrateBlockEntity.packed(holder));
                level.setBlock(holder.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        Vector3dc at = ship.getTransform().getPositionInWorld();
        flotsam.stream().filter(stack -> !stack.isEmpty()).forEach(stack -> adrift(level, at.x(), at.z(), 7, stack));
        one.ended = level.getGameTime();
        one.sunk = true;
        ledger.setDirty();
        Galleon.fallen(level, one, null);
        return Optional.of(one);
    }

    /** Laisse un objet flotter, entouré d'un halo : dans la houle, on ne le verrait pas. */
    static ItemEntity adrift(ServerLevel level, double x, double z, double spread, ItemStack stack) {
        ItemEntity float_ = new ItemEntity(level, x + spread * (level.getRandom().nextDouble() * 2 - 1),
            level.getSeaLevel() + 0.2, z + spread * (level.getRandom().nextDouble() * 2 - 1), stack);
        float_.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        float_.setGlowingTag(true);
        float_.lifespan = 10 * 1200;
        level.addFreshEntity(float_);
        return float_;
    }

    /** Pourquoi la barre se refuse, ou vide si elle est libre. */
    public static Optional<String> refusesHelm(ServerLevel level, long ship) {
        if (GhostShip.holds(level, ship)) {
            return Optional.of("La barre est glacée et ne tourne pas. Les morts la tiennent.");
        }
        return SeaLedger.of(level.getServer()).voyager(ship).flatMap(one ->
            one.sails() ? Optional.of("L'équipage tient encore la barre : " + one.hands
                + (one.hands > 1 ? " marins à vaincre." : " marin à vaincre."))
            : SeaSettings.PRIZES.get() ? Optional.empty() : Optional.of("La barre est brisée : ce navire ne se prend pas."));
    }

    /** Un joueur prend la barre : désormais ce navire est comme les autres. */
    public static void taken(ServerPlayer player, long ship) {
        SeaLedger ledger = SeaLedger.of(player.server);
        ledger.voyager(ship).ifPresent(one -> {
            ledger.forget(ship);
            WATCHES.remove(ship);
            loaded(player.serverLevel(), ship).ifPresent(deck -> deck.getOrPutAttachment(RigAttachment.class,
                RigAttachment::new).limitSpeed(Double.POSITIVE_INFINITY));
            tell(player, player.getGameProfile().getName() + " s'est emparé " + of(one) + ".");
        });
    }

    // ------------------------------------------------------------------ dire

    private static void tell(ServerPlayer player, String news) {
        MinecraftServer server = player.server;
        server.getPlayerList().broadcastSystemMessage(Component.literal(news), false);
        HarbourLink.tell("prise", news, player.getUUID(), CrewReport.of(server, player.getUUID()));
    }

    /** À portée de voix, ou de longue-vue. */
    static void hail(ServerLevel level, double x, double z, String news, ChatFormatting colour) {
        level.players().stream().filter(player -> Math.hypot(player.getX() - x, player.getZ() - z) < SIGHT)
            .forEach(player -> player.sendSystemMessage(Component.literal(news).withStyle(colour)));
    }

    static String where(ServerPlayer player, double[] at) {
        return where(at[0] - player.getX(), at[1] - player.getZ());
    }

    static String where(double dx, double dz) {
        return "à " + WreckSite.direction((int) dx, (int) dz);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        WATCHES.clear();
    }
}
