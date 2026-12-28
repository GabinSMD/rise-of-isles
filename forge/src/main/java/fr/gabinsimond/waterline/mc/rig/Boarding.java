package fr.gabinsimond.waterline.mc.rig;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.AnchorBlock;
import fr.gabinsimond.waterline.mc.block.HelmBlock;
import fr.gabinsimond.waterline.mc.block.RudderBlock;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.block.YardBlock;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlock;
import fr.gabinsimond.waterline.mc.gunnery.PumpBlock;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.EntityDraggingInformation;
import org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider;

/**
 * Monter à bord sans échelle : main vide, clic droit sur la coque, depuis le quai, un canot ou l'eau.
 *
 * <p>Seulement sur un navire à soi, à son équipage ou à personne. Pour l'abordage d'un ennemi, il faut
 * toujours sauter ou grimper.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Boarding {

    /** Hauteur de coque qu'on escalade, au-dessus du bloc visé. */
    private static final int CLIMB = 7;

    /** Plus bas que cela, on monte d'un pas ou d'un saut : le clic garde son sens habituel. */
    private static final double STEP = 1.1;

    /** Et de plus près que cela, on enjambe. */
    private static final double STRIDE = 2.2;

    private Boarding() {}

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()
                || !(event.getEntity() instanceof ServerPlayer player) || player.isShiftKeyDown()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, event.getPos());
        if (ship == null || answers(level.getBlockState(event.getPos())) || aboard(player, ship)) {
            return;
        }
        Vec3 deck = deck(level, ship, event.getPos()).orElse(null);
        if (deck == null || deck.y - player.getY() < STEP
                && Math.hypot(deck.x - player.getX(), deck.z - player.getZ()) < STRIDE) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!CrewLedger.of(level.getServer()).mayUse(ship.getId(), player.getUUID())) {
            say(player, "Ce navire n'est pas le vôtre : personne ne vous tend la main.");
            return;
        }
        player.stopRiding();
        player.teleportTo(deck.x, deck.y, deck.z);
        player.resetFallDistance();
        say(player, "Bienvenue à bord.");
    }

    /** Un bloc qui répond déjà au clic : le toucher n'est pas grimper. */
    private static boolean answers(BlockState state) {
        Block block = state.getBlock();
        return block instanceof HelmBlock || block instanceof YardBlock || block instanceof SailBlock
            || block instanceof RudderBlock || block instanceof AnchorBlock
            || block instanceof CannonBlock || block instanceof PumpBlock
            || block instanceof BaseEntityBlock || block instanceof DoorBlock
            || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
            || block instanceof ButtonBlock || block instanceof LeverBlock;
    }

    /** Vrai pour qui a déjà les pieds sur ce navire, ou y est assis. */
    private static boolean aboard(ServerPlayer player, LoadedServerShip ship) {
        if (player.getVehicle() != null && VSGameUtilsKt.getLoadedShipManagingPos(
                player.serverLevel(), player.getVehicle().blockPosition()) == ship) {
            return true;
        }
        EntityDraggingInformation drag =
            ((IEntityDraggingInformationProvider) player).getDraggingInformation();
        return drag.isEntityBeingDraggedByAShip() && drag.getLastShipStoodOn() != null
            && drag.getLastShipStoodOn() == ship.getId() && player.onGround();
    }

    /**
     * Où poser les pieds : au-dessus du bloc visé, un pas vers l'axe du navire si possible, pour ne pas
     * retomber au premier roulis. En coordonnées du monde.
     */
    private static Optional<Vec3> deck(ServerLevel level, LoadedServerShip ship, BlockPos hull) {
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return Optional.empty();
        }
        double toX = (box.minX() + box.maxX()) / 2.0 - hull.getX();
        double toZ = (box.minZ() + box.maxZ()) / 2.0 - hull.getZ();
        // Vers l'axe : de côté, là où la coque est étroite.
        boolean narrowX = box.maxX() - box.minX() <= box.maxZ() - box.minZ();
        int dx = narrowX ? (int) Math.signum(toX) : 0;
        int dz = narrowX ? 0 : (int) Math.signum(toZ);
        for (int in : new int[] {1, 2, 0}) {
            for (int up = 0; up <= CLIMB; up++) {
                BlockPos feet = hull.offset(dx * in, up + 1, dz * in);
                if (stands(level, feet)) {
                    Vector3d at = VSGameUtilsKt.toWorldCoordinates(ship,
                        feet.getX() + 0.5, feet.getY() + 0.1, feet.getZ() + 0.5);
                    // Une cale n'est pas un pont : il faut voir le ciel, ou du moins l'air libre.
                    if (open(level, feet)) {
                        return Optional.of(new Vec3(at.x, at.y, at.z));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static boolean stands(ServerLevel level, BlockPos feet) {
        return !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
            && passes(level, feet) && passes(level, feet.above());
    }

    /** Rien de solide sur quelques blocs au-dessus : on est sur le pont, pas dans la cale. */
    private static boolean open(ServerLevel level, BlockPos feet) {
        for (int up = 2; up <= 3; up++) {
            if (!passes(level, feet.above(up))) {
                return false;
            }
        }
        return true;
    }

    private static boolean passes(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static void say(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }
}
