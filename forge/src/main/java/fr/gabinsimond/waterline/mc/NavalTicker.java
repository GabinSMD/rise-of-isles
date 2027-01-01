package fr.gabinsimond.waterline.mc;

import fr.gabinsimond.waterline.mc.command.ContractCommands;
import fr.gabinsimond.waterline.mc.command.CounterCommands;
import fr.gabinsimond.waterline.mc.command.CrewCommands;
import fr.gabinsimond.waterline.mc.command.HandsCommands;
import fr.gabinsimond.waterline.mc.command.IsleCommands;
import fr.gabinsimond.waterline.mc.command.NavalCommands;
import fr.gabinsimond.waterline.mc.command.RankCommands;
import fr.gabinsimond.waterline.mc.command.ReputeCommands;
import fr.gabinsimond.waterline.mc.command.TrinketCommands;
import fr.gabinsimond.waterline.mc.command.ShipyardCommands;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.season.Liveries;
import fr.gabinsimond.waterline.mc.gunnery.Shipwrecks;
import fr.gabinsimond.waterline.mc.hands.HandsLedger;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.rig.RigScanner;
import fr.gabinsimond.waterline.mc.ship.HullModel;
import fr.gabinsimond.waterline.mc.ship.HullScanner;
import fr.gabinsimond.waterline.mc.ship.HullSnapshot;
import fr.gabinsimond.waterline.mc.ship.HullWorker;
import fr.gabinsimond.waterline.mc.ship.NavalDamageAttachment;
import fr.gabinsimond.waterline.mc.ship.SeaLevelSampler;
import fr.gabinsimond.waterline.mc.ship.ShipBlocks;
import fr.gabinsimond.waterline.mc.ship.ShipSettings;
import fr.gabinsimond.waterline.mc.ship.WaterPainter;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.core.api.world.ServerShipWorld;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Orchestration côté serveur : arme, temporise, balaye, publie.
 *
 * <p>C'est le seul endroit qui a le droit de lire le monde. Le mixin lui signale les blocs
 * modifiés, le tick décide quand un balayage vaut la peine, et le worker fait le calcul.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class NavalTicker {

    /** Une demi-seconde, comme le debounce : l'œil ne distingue pas plus fin. */
    private static final int PAINT_INTERVAL = 10;

    /**
     * Cadence de relecture du gréement, en ticks.
     *
     * <p>Une seconde, et sur une cadence fixe plutôt que sur le drapeau « sale ». Ce drapeau est
     * armé par le mixin qui intercepte la <em>destruction</em> de blocs : monter un mât ou hisser
     * une voile ne le lève donc jamais, et le gréement resterait éternellement vide. Le faire
     * dépendre d'une notification qu'on ne reçoit pas est précisément le genre de panne muette
     * déjà rencontrée deux fois sur ce projet.
     */
    private static final int RIG_INTERVAL = 20;

    /** Un naufrage s'annonce à cinq secondes près. */
    private static final int WRECK_INTERVAL = 100;

    /** Un peintre par navire : chacun retient l'eau qu'il a lui-même posée. */
    private static final Map<Long, WaterPainter> PAINTERS = new ConcurrentHashMap<>();

    private NavalTicker() {}

    /** Appelé par le mixin, sur le thread qui modifie le bloc. */
    public static void markDirty(ServerLevel level, BlockPos pos) {
        if (WaterPainter.isPainting()) {
            return; // notre propre eau : elle ne change jamais la géométrie de la coque
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) {
            return; // bloc du monde ordinaire, ou navire déchargé : rien à recalculer
        }
        attachmentOf(ship).gate().markDirty();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        // L'horloge du monde, et non un compteur à nous : ce passage a lieu une fois par
        // dimension, donc un compteur commun avancerait de 3, 4 ou 5 à la fois. Avec une
        // dimension de plus, l'Overworld ne tombait jamais sur un multiple de vingt, et ni les
        // voiles ni l'eau de cale ne se mettaient à jour.
        long tick = level.getGameTime();

        // getLoadedShips, surtout pas getAllShips : ce dernier rend des Ship qui ne sont pas
        // des LoadedServerShip, donc un filtre par instanceof les écartait tous et le mod ne
        // calculait jamais rien. Un navire déchargé n'a de toute façon ni blocs à lire ni
        // physique à alimenter.
        // getShipObjectWorld rend le monde de navires du SERVEUR, pas celui de la dimension :
        // sans le filtre ci-dessous, chaque navire est traité une fois par dimension. Les
        // passages Nether et End n'échantillonnent aucune eau aux mêmes coordonnées, donc ils
        // effaçaient le plan d'eau que le passage Overworld venait de poser — et un navire sans
        // plan d'eau ne reçoit aucune force. Le symptôme était muet : ni exception, ni journal.
        ServerShipWorld shipWorld = VSGameUtilsKt.getShipObjectWorld(level);
        String dimension = VSGameUtilsKt.getDimensionId(level);
        for (LoadedServerShip ship : shipWorld.getLoadedShips()) {
            if (!dimension.equals(ship.getChunkClaimDimension())) {
                continue; // navire d'une autre dimension : ce niveau n'a rien à en dire
            }
            if (!ShipBlocks.awake(level, ship) || !SeaLevelSampler.awake(level, ship)) {
                continue; // personne autour : il garde sa dernière lecture jusqu'au réveil
            }
            NavalDamageAttachment attachment = attachmentOf(ship);

            double waterY = SeaLevelSampler.sample(level, ship);
            publishSeaPlane(ship, attachment, waterY);

            if (Double.isNaN(waterY)) {
                continue; // hors de l'eau : inutile de balayer
            }
            if (attachment.boxChanged(ship.getShipAABB())) {
                attachment.gate().markDirty(); // corrigée après le réveil, elle montre enfin la coque
            }
            if (attachment.model() == null || attachment.gate().shouldRescan(tick)) {
                HullSnapshot snapshot = HullScanner.scan(level, ship, waterY);
                if (snapshot != null) {
                    HullWorker.submit(snapshot, attachment::acceptModel);
                }
            }

            // Le gréement suit la même cadence que la coque : un joueur qui hisse une
            // voile accepte volontiers une demi-seconde de latence, et repasser sur tous les
            // blocs du navire soixante fois par seconde n'apporterait rien.
            RigAttachment rigging = ship.getOrPutAttachment(
                RigAttachment.class, RigAttachment::new);
            if (tick % RIG_INTERVAL == 0) {
                ShipSettings.refresh();
                rigging.acceptRig(RigScanner.scan(level, ship, tick));
                attachment.acceptBow(rigging.rig().bow());
            }

            HullModel model = attachment.model();
            if (model != null && attachment.seaPlane() != null
                    && tick % PAINT_INTERVAL == 0) {
                WaterPainter painter = painterOf(ship);
                painter.paint(level, model, attachment.seaPlane(), attachment.waterSnapshot());
                painter.unseen(attachment);
                rigging.acceptBilge(1000.0 * painter.painted());
            }
            if (tick % WRECK_INTERVAL == 0) {
                Shipwrecks.check(level, ship, attachment);
            }
        }

        // Un navire coulé et désassemblé ne doit pas laisser un peintre derrière lui : la carte
        // est statique, donc ce qu'on n'oublie pas ici fuit pour la durée de vie du serveur.
        if (tick % 200 == 0) {
            Set<Long> alive = new HashSet<>();
            for (Ship any : VSGameUtilsKt.getAllShips(level)) {
                alive.add(any.getId());
            }
            PAINTERS.keySet().retainAll(alive);
            CrewLedger.of(level.getServer()).retainShips(alive);
            Liveries.of(level.getServer()).retainShips(alive);
            HandsLedger.of(level.getServer()).retainShips(alive);
        }
    }

    private static WaterPainter painterOf(LoadedServerShip ship) {
        return PAINTERS.computeIfAbsent(ship.getId(), id -> new WaterPainter());
    }

    /** Dernier passage du peintre d'un navire, pour {@code /naval debug}. */
    public static String paintTrace(long shipId) {
        WaterPainter painter = PAINTERS.get(shipId);
        return painter == null ? "aucun peintre" : painter.trace();
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        NavalCommands.register(event.getDispatcher());
        ContractCommands.register(event.getDispatcher());
        CounterCommands.register(event.getDispatcher());
        CrewCommands.register(event.getDispatcher());
        HandsCommands.register(event.getDispatcher());
        IsleCommands.register(event.getDispatcher());
        RankCommands.register(event.getDispatcher());
        ReputeCommands.register(event.getDispatcher());
        TrinketCommands.register(event.getDispatcher());
        ShipyardCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        // En solo la JVM survit au monde : rien de celui-ci ne doit passer dans le suivant.
        HullWorker.shutdown();
        PAINTERS.clear();
        Shipwrecks.clear();
    }

    private static void publishSeaPlane(LoadedServerShip ship, NavalDamageAttachment attachment,
                                        double waterY) {
        if (Double.isNaN(waterY)) {
            attachment.setSeaPlaneRow(0, 1, 0, 0, Double.NaN);
            return;
        }
        ShipTransform transform = ship.getTransform();
        Matrix4dc m = transform.getShipToWorld();
        // La LIGNE qui produit le y monde, pas la colonne. JOML nomme ses éléments
        // m<colonne><ligne> : transformPosition calcule y = m01·x + m11·y + m21·z + m31. Passer
        // m10/m11/m12 revenait à prendre l'image de l'axe Y du navire — identique sur un navire
        // d'aplomb, d'où des essais tous verts, et faux dès qu'il gîte. Le plan mélangeait alors
        // la normale d'une ligne et le décalage d'une autre, plus aucune cellule n'était jugée
        // immergée, et le navire coulait sans qu'une exception soit levée.
        attachment.setSeaPlaneRow(m.m01(), m.m11(), m.m21(), m.m31(), waterY);
    }

    /**
     * Récupère l'attachment du navire, en le créant au premier passage.
     *
     * <p>Un navire créé par le Ship Creator de VS2 n'a évidemment aucun attachment Waterline :
     * on le pose à la volée, ce qui rend le mod utilisable sur un monde existant.
     *
     * <p>{@code getOrPutAttachment} fait les deux d'un coup. Le couple get-puis-save de
     * l'ancienne API de VS2 laissait une fenêtre où deux threads pouvaient créer chacun le
     * leur, et le second écrasait silencieusement l'eau embarquée du premier.
     */
    private static NavalDamageAttachment attachmentOf(LoadedServerShip ship) {
        return ship.getOrPutAttachment(
            NavalDamageAttachment.class, NavalDamageAttachment::new);
    }
}
