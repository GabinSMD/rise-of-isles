package fr.gabinsimond.waterline.mc.port;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.HelmBlock;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlock;
import fr.gabinsimond.waterline.mc.lookout.Lighthouses;
import fr.gabinsimond.waterline.mc.market.MarketStands;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.shipyard.Shipyard;
import fr.gabinsimond.waterline.mc.shipyard.Stalls;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le port est un abri : on n'y démonte ni le quai, ni le navire d'un autre.
 *
 * <p>Au large, rien de tout cela ne vaut. Les opérateurs ne sont jamais arrêtés, sinon ils ne
 * pourraient plus bâtir autour d'un port.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class HavenGuard {

    /** Le quai et ses abords, autour du tableau. */
    static final double QUAY = 12.0;

    /** Largeur d'une rue, et portée de la ville autour de son tableau. */
    private static final int STREET = 8;
    private static final double TOWN = 64;

    private HavenGuard() {}

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (refused(event.getLevel(), event.getPos(), event.getState(), event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (refused(event.getLevel(), event.getPos(), event.getPlacedBlock(), event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Vider un seau n'est pas poser un bloc, pour Minecraft : un seau de lave brûlerait la ville. */
    @SubscribeEvent
    public static void onBucket(FillBucketEvent event) {
        if (event.getTarget() instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && (refused(event.getLevel(), hit.getBlockPos(), Blocks.WATER.defaultBlockState(), event.getEntity())
                || refused(event.getLevel(), hit.getBlockPos().relative(hit.getDirection()),
                    Blocks.WATER.defaultBlockState(), event.getEntity()))) {
            event.setCanceled(true);
        }
    }

    /** La lave d'un décor n'allume rien autour d'elle. */
    @SubscribeEvent
    public static void onSpark(BlockEvent.FluidPlaceBlockEvent event) {
        if (event.getNewState().is(BlockTags.FIRE) && event.getLevel() instanceof ServerLevel level
                && built(level, event.getPos())) {
            event.setNewState(event.getOriginalState());
        }
    }

    /** La foudre y tombe pour le spectacle. */
    @SubscribeEvent
    public static void onLightning(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof LightningBolt bolt && event.getLevel() instanceof ServerLevel level
                && built(level, bolt.blockPosition())) {
            bolt.setVisualOnly(true);
        }
    }

    /** Coffres, barre, ancre et voiles d'un navire à quai : pour son équipage seulement. */
    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.hasPermissions(2)
                && sheltered(player.serverLevel(), event.getPos(), player)) {
            tell(player, "Ce navire à quai n'est pas le vôtre.");
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    /** La barre et les pièces du port : on n'emmène pas son voilier. */
    @SubscribeEvent
    public static void onUseWorks(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Block block = level.getBlockState(event.getPos()).getBlock();
        if ((block instanceof HelmBlock || block instanceof CannonBlock) && built(level, event.getPos())) {
            tell(player, "Ceci appartient au port.");
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) {
            event.getAffectedBlocks().removeIf(pos -> safe(level, pos));
        }
    }

    /** Vrai si rien ne doit casser ce bloc : quai, ou navire à quai qui a un maître. */
    public static boolean safe(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) {
            return onQuay(level, pos);
        }
        return docked(level, ship)
            && CrewLedger.of(level.getServer()).masterOf(ship.getId()).isPresent();
    }

    /** Vrai sur le quai d'un port, à bord d'un navire qui y est amarré, et partout dans la rade : on n'y tire pas. */
    public static boolean inHaven(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        return ship == null ? onQuay(level, pos) : docked(level, ship) || Roads.within(level, ship);
    }

    /** Vrai pour un navire dont le bord est à portée de livraison d'un port, à l'ancre dans la rade de l'île de départ, ou neuf. */
    public static boolean docked(ServerLevel level, LoadedServerShip ship) {
        return Roads.moored(level, ship) || Shipyard.guards(level, ship) || Ports.boardWithin(level,
            board -> Goods.distance(ship.getWorldAABB(), board) <= Goods.DOCKSIDE).isPresent();
    }

    private static boolean onQuay(ServerLevel level, BlockPos pos) {
        return Ports.boardWithin(level, board -> board.closerThan(pos, QUAY)).isPresent()
            || built(level, pos);
    }

    /** Vrai sur l'île de départ, dans un bâtiment du port, sur son ponton ou à bord du voilier qui y est à demeure. */
    public static boolean built(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) {
            return false;
        }
        PortLedger ledger = PortLedger.of(level.getServer());
        for (Harbour harbour : Harbour.values()) {
            for (BoundingBox work : ledger.works(harbour)) {
                if (work.isInside(pos)) {
                    return true;
                }
            }
        }
        return StartIsle.holds(level, pos) || Stalls.holds(level, pos) || MarketStands.holds(level, pos)
            || Lighthouses.holds(level, pos);
    }

    /** Vrai si cette place mord sur la ville d'un port, ses rues comprises. */
    public static boolean crowds(ServerLevel level, BoundingBox place) {
        PortLedger ledger = PortLedger.of(level.getServer());
        BoundingBox wide = place.inflatedBy(STREET);
        return level.dimension() == Level.OVERWORLD && (Arrays.stream(Harbour.values())
                .anyMatch(harbour -> ledger.works(harbour).stream().anyMatch(wide::intersects))
            || Ports.boardWithin(level, board -> board.closerThan(place.getCenter(), TOWN)).isPresent());
    }

    private static boolean sheltered(ServerLevel level, BlockPos pos, ServerPlayer player) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        return ship != null && docked(level, ship)
            && !CrewLedger.of(level.getServer()).mayUse(ship.getId(), player.getUUID());
    }

    private static boolean refused(LevelAccessor where, BlockPos pos, BlockState state,
                                   Entity who) {
        if (!(where instanceof ServerLevel level) || !(who instanceof ServerPlayer player)
                || player.hasPermissions(2)) {
            return false;
        }
        if (VSGameUtilsKt.getLoadedShipManagingPos(level, pos) != null) {
            if (!sheltered(level, pos, player)) {
                return false;
            }
            tell(player, "Ce navire à quai n'est pas le vôtre.");
            return true;
        }
        // Les caisses se posent et se reprennent partout, sinon on ne pourrait rien charger.
        if (state.is(PortRegistry.CRATE.get()) || !onQuay(level, pos)) {
            return false;
        }
        tell(player, StartIsle.holds(level, pos) ? "L'île de départ est à tout le monde : on n'y touche pas."
            : MarketStands.holds(level, pos) ? "Le marché ne se casse pas. Son équipage le démonte : /ile marche demonter"
            : Lighthouses.holds(level, pos) ? "Un phare ne se casse pas. Son équipage démonte le sien : /ile phare demonter"
            : "Le quai appartient au port : seules les caisses s'y posent.");
        return true;
    }

    private static void tell(ServerPlayer player, String why) {
        player.displayClientMessage(Component.literal(why), true);
    }
}
