package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.FloodModel;
import fr.gabinsimond.waterline.core.Plane;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.sea.Sighting;
import fr.gabinsimond.waterline.core.sea.Sighting.Detail;
import fr.gabinsimond.waterline.core.sea.Sighting.Trim;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.crew.Names;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlockEntity;
import fr.gabinsimond.waterline.mc.gunnery.Shipwrecks;
import fr.gabinsimond.waterline.mc.hands.Shipmate;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.net.SightView;
import fr.gabinsimond.waterline.mc.net.SightView.Line;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.CrateBlockEntity;
import fr.gabinsimond.waterline.mc.ship.HullModel;
import fr.gabinsimond.waterline.mc.ship.NavalDamageAttachment;
import fr.gabinsimond.waterline.mc.ship.ShipBlocks;
import fr.gabinsimond.waterline.mc.ship.ShipSettings;
import fr.gabinsimond.waterline.mc.staff.Watch;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpyglassItem;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.primitives.AABBdc;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Ce qu'un joueur lit d'un navire dans sa longue-vue. Tout se décide ici : le serveur sait déjà qui a l'œil à la lunette
 * et où il regarde, le client ne demande rien et n'apprend que ce que la distance permet.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Lookout {

    /** Quatre fois par seconde : assez pour suivre un navire du regard. */
    private static final int GLANCE = 5;

    /** Les marchandises nommées ; le reste se compte d'un bloc. */
    private static final int NAMED = 3;

    /** Ce que chacun a sous les yeux, pour n'envoyer que ce qui change. */
    private static final Map<ServerPlayer, SightView> SHOWN = new WeakHashMap<>();

    private Lookout() {}

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % GLANCE != 0) {
            return;
        }
        SightView view = player.isScoping() ? look(player) : SightView.NOTHING;
        if (!view.equals(SHOWN.getOrDefault(player, SightView.NOTHING))) {
            SHOWN.put(player, view);
            WaterlineNetwork.show(player, view);
        }
    }

    /**
     * Minecraft baisse la longue-vue au bout d'une minute. Le client la relève aussitôt, mais le serveur, un peu en
     * retard, refuse ce second geste et croit l'œil ailleurs. On ne la laisse donc jamais arriver au bout, des deux côtés.
     */
    @SubscribeEvent
    public static void onHold(LivingEntityUseItemEvent.Tick event) {
        if (event.getItem().is(Items.SPYGLASS) && event.getDuration() < 100) {
            event.setDuration(SpyglassItem.USE_DURATION);
        }
    }

    /** Ce que ce joueur lit en ce moment, en une ligne : pour l'essai automatique. */
    public static String told(ServerPlayer player) {
        if (!player.isScoping()) {
            return "l'œil n'est pas à la lunette";
        }
        SightView view = SHOWN.getOrDefault(player, SightView.NOTHING);
        return view.equals(SightView.NOTHING) ? "rien en vue" : view.toString();
    }

    // ------------------------------------------------------------------ viser

    private static SightView look(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = VSGameUtilsKt.toWorldCoordinates(level, player.getEyePosition());
        Vector3d toward = gaze(player);
        LoadedServerShip own = Voyages.under(player).orElse(null);
        LoadedServerShip target = null;
        double nearest = Double.POSITIVE_INFINITY;
        String dimension = VSGameUtilsKt.getDimensionId(level);
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (own != null && ship.getId() == own.getId() || !dimension.equals(ship.getChunkClaimDimension())) {
                continue;
            }
            double away = entry(ship, eye, toward);
            if (away < nearest) { // faux aussi quand le regard passe à côté
                nearest = away;
                target = ship;
            }
        }
        return target == null || hidden(level, eye, toward, nearest) ? SightView.NOTHING
            : read(player, target, nearest);
    }

    /** Assis sur un navire, on regarde dans le repère du pont : le roulis emporte le regard. */
    private static Vector3d gaze(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        Vector3d toward = new Vector3d(look.x, look.y, look.z);
        LoadedServerShip seat = player.getVehicle() == null ? null
            : VSGameUtilsKt.getLoadedShipManagingPos(player.serverLevel(), player.getVehicle().blockPosition());
        return seat == null ? toward : seat.getTransform().getShipToWorld().transformDirection(toward).normalize();
    }

    /** Dans le repère du navire, sa boîte est au plus juste, quel que soit son cap. */
    private static double entry(LoadedServerShip ship, Vec3 eye, Vector3d toward) {
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return Double.NaN;
        }
        Matrix4dc inward = ship.getTransform().getWorldToShip();
        Vector3d from = inward.transformPosition(new Vector3d(eye.x, eye.y, eye.z));
        Vector3d along = inward.transformDirection(new Vector3d(toward)).normalize();
        return Sighting.entry(new double[] {from.x, from.y, from.z}, new double[] {along.x, along.y, along.z},
            new double[] {box.minX(), box.minY(), box.minZ()},
            new double[] {box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1});
    }

    /** Une île ou une maison entre les deux. On lit les morceaux en mémoire, sans jamais en faire charger. */
    private static boolean hidden(ServerLevel level, Vec3 eye, Vector3d toward, double distance) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (double way = 1; way < distance; way += 0.5) {
            at.set(eye.x + way * toward.x, eye.y + way * toward.y, eye.z + way * toward.z);
            LevelChunk chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
            if (chunk != null && chunk.getBlockState(at).canOcclude()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ lire

    private static SightView read(ServerPlayer player, LoadedServerShip ship, double distance) {
        ServerLevel level = player.serverLevel();
        MinecraftServer server = level.getServer();
        CrewLedger crews = CrewLedger.of(server);
        Voyager voyager = SeaLedger.of(server).voyager(ship.getId()).orElse(null);
        UUID master = crews.masterOf(ship.getId()).orElse(null);
        Crew crew = master == null ? null : crews.roster().of(master).orElse(null);
        boolean wreck = crews.isWreck(ship.getId());
        String title;
        String kind = "";
        int mood = 0;
        int bounty = 0;
        if (voyager != null) {
            title = voyager.name();
            kind = voyager.trade();
            mood = voyager.pirate() ? -1 : 0;
            bounty = voyager.manned() && !wreck ? voyager.bounty() : 0;
        } else if (wreck) {
            title = "Épave";
        } else if (master == null) {
            title = "Navire sans maître";
        } else {
            String captain = Names.of(server, master);
            title = crew == null ? "Navire de " + captain : crew.name();
            kind = crew == null ? "Sans pavillon" : "Mené par " + captain;
            mood = master.equals(player.getUUID()) || crews.roster().together(master, player.getUUID()) ? 1 : 0;
            bounty = crew == null ? 0 : IsleLedger.of(server).conquest().bountyOn(crew.id());
        }

        List<Line> lines = new ArrayList<>();
        if (bounty > 0) {
            lines.add(new Line("Prime", bounty + " doublons", 0));
        }
        double speed = Math.hypot(ship.getVelocity().x(), ship.getVelocity().z());
        if (!wreck) {
            double heading = Voyages.heading(ship);
            lines.add(new Line("Cap", Sighting.course(Math.sin(heading), -Math.cos(heading)), 0));
            lines.add(new Line("Allure", speed < 0.3 ? "à l'arrêt" : String.format(Locale.FRENCH, "%.1f blocs/s", speed), 0));
        }

        Detail detail = Detail.at(distance);
        // Endormi, personne n'est assez près pour que ses blocs se lisent.
        if (detail == Detail.SILHOUETTE || !ShipBlocks.awake(level, ship)) {
            return new SightView(title, kind, mood, (int) Math.round(distance), lines, -1,
                "Plus près : l'équipage et l'état.");
        }
        if (!wreck) {
            int hands = voyager != null ? voyager.hands() + players(level, ship) : souls(level, ship);
            lines.add(new Line("Équipage", hands == 0 ? "personne" : hands + (hands > 1 ? " marins" : " marin"), 0));
        }
        Hold hold = Hold.of(level, ship);
        lines.add(new Line("Canons", hold.guns == 0 ? "aucun" : String.valueOf(hold.guns), 0));
        cargo(lines, hold, detail);
        double flooded = 0;
        Trim trim = Trim.EPAVE;
        NavalDamageAttachment hull = ship.getAttachment(NavalDamageAttachment.class);
        HullModel model = hull == null ? null : hull.model();
        if (!wreck) {
            flooded = model == null ? 0 : flooded(model, hull.waterSnapshot());
            trim = Trim.of(flooded, model != null && Shipwrecks.awash(hull));
        }
        if (trim.compareTo(Trim.SOMBRE) >= 0) {
            flooded = 1; // éventré, il n'a plus de cale à mesurer
        }
        lines.add(new Line("Flottaison", trim.title(), trim == Trim.A_FLOT ? 1 : -1));
        if (detail == Detail.CALE && !wreck && model != null) {
            damage(lines, model, hull, trim);
        }
        return new SightView(title, kind, mood, (int) Math.round(distance), lines, (int) Math.round(100 * flooded),
            detail == Detail.CALE ? "" : "Plus près : sa cargaison et ses trous.");
    }

    private static double flooded(HullModel model, double[] water) {
        double in = 0;
        double room = 0;
        for (int i = 0; i < water.length && i < model.compartments().size(); i++) {
            Compartment hold = model.compartments().get(i);
            if (hold.volume() >= Shipwrecks.SMALLEST_HOLD) {
                in += water[i];
                room += hold.volume();
            }
        }
        return room == 0 ? 0 : Math.min(1, in / room);
    }

    /** Les trous ouverts, l'eau qu'ils font entrer, et le temps qu'il reste. Une coque saine n'en dit rien. */
    private static void damage(List<Line> lines, HullModel model, NavalDamageAttachment hull, Trim trim) {
        Plane sea = hull.seaPlane();
        double[] water = hull.waterSnapshot();
        List<Compartment> holds = model.compartments();
        if (sea == null || water.length != holds.size()) {
            return; // la coque vient de changer : au prochain coup d'œil
        }
        int holes = 0;
        double in = 0;
        double whole = 0;
        double[] room = new double[water.length];
        double[] rate = new double[water.length];
        for (int i = 0; i < water.length; i++) {
            Compartment hold = holds.get(i);
            if (hold.volume() >= Shipwrecks.SMALLEST_HOLD) { // un recoin du gréement est toujours ouvert
                holes += (int) hold.breaches().stream().filter(hole -> hole.torn()
                    || sea.signedDistance(hole.centroidX(), hole.centroidY(), hole.centroidZ()) < 0).count();
                room[i] = hold.volume();
                // Ce que le naufrage lui-même fera dans la seconde, pompes du bord comprises.
                rate[i] = FloodModel.tick(model.grid(), hold, sea, water[i], 1, ShipSettings.tuning().flood()) - water[i];
                in += rate[i];
                whole += room[i];
            }
        }
        if (holes > 0) {
            lines.add(new Line("Trous", String.valueOf(holes), -1));
        }
        long pace = whole == 0 ? 0 : Math.round(60 * 100 * in / whole);
        if (pace != 0) {
            lines.add(new Line(pace > 0 ? "L'eau monte" : "L'eau baisse", Math.abs(pace) + " %/min", pace > 0 ? -1 : 1));
        }
        double left = Sighting.founders(water, room, rate);
        if (trim.compareTo(Trim.SOMBRE) < 0 && Double.isFinite(left)) {
            lines.add(new Line("Sombre dans", Sighting.delay(left), -1));
        }
    }

    private static void cargo(List<Line> lines, Hold hold, Detail detail) {
        if (detail != Detail.CALE) {
            lines.add(new Line("Cale", Sighting.burden(hold.crates), 0));
            return;
        }
        lines.add(new Line("Cargaison", hold.crates == 0 ? "aucune"
            : hold.crates + (hold.crates > 1 ? " caisses" : " caisse"), 0));
        hold.goods.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(NAMED)
            .forEach(one -> lines.add(new Line("  " + one.getKey(), String.valueOf(one.getValue()), 0)));
        if (hold.chests > 0) {
            lines.add(new Line("Coffres", String.valueOf(hold.chests), 0));
        }
    }

    /** Joueurs et marins engagés. */
    private static int souls(ServerLevel level, LoadedServerShip ship) {
        AABBdc hull = ship.getWorldAABB();
        AABB around = new AABB(hull.minX(), hull.minY(), hull.minZ(), hull.maxX(), hull.maxY(), hull.maxZ()).inflate(2);
        return players(level, ship) + (int) level.getEntitiesOfClass(Shipmate.class, around, LivingEntity::isAlive)
            .stream().filter(mate -> mate.serves(ship.getId())).count();
    }

    private static int players(ServerLevel level, LoadedServerShip ship) {
        return (int) level.players().stream()
            .filter(one -> one.isAlive() && !one.isSpectator() && !Watch.hidden(one))
            .filter(one -> Voyages.under(one).filter(deck -> deck.getId() == ship.getId()).isPresent()).count();
    }

    /** Ce que portent les blocs du navire. Du contenu des coffres, une longue-vue ne dit rien. */
    private static final class Hold {

        int guns;
        int crates;
        int chests;
        final Map<String, Integer> goods = new TreeMap<>();

        static Hold of(ServerLevel level, LoadedServerShip ship) {
            Hold hold = new Hold();
            ship.getActiveChunksSet().forEach((x, z) -> {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk != null) {
                    chunk.getBlockEntities().values().forEach(hold::add);
                }
            });
            return hold;
        }

        private void add(BlockEntity holder) {
            if (holder instanceof CannonBlockEntity) {
                guns++;
            } else if (holder instanceof CrateBlockEntity crate) {
                crates++;
                goods.merge(Commodity.byId(crate.cargo()).map(Commodity::title).orElse("Fret"), 1, Integer::sum);
            } else if (holder instanceof Container) {
                chests++;
            }
        }
    }
}
