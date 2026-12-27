package fr.gabinsimond.waterline.mc.rig;

import fr.gabinsimond.waterline.mc.Waterline;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.entity.ShipMountingEntity;

/**
 * Une place à bord, derrière une pièce ou une barre.
 *
 * <p>Le siège est celui de Valkyrien Skies : la caméra suit alors le roulis du pont. Il disparaît
 * seul quand on se lève.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Seat {

    public enum Result { SEATED, BLOCKED, TAKEN }

    /**
     * Minecraft affiche « Appuyez sur … pour descendre » en s'asseyant, et effacerait notre mode
     * d'emploi s'il partait aussitôt. En ticks.
     */
    private static final int HINT_DELAY = 20;

    private static final Map<ServerPlayer, Component> HINTS = new WeakHashMap<>();

    private Seat() {}

    /**
     * Assoit cette personne sur {@code place}, tournée vers {@code facing}, et lui dit quoi faire.
     */
    public static Result take(ServerPlayer player, BlockPos place, Direction facing,
                              Component hint) {
        ServerLevel level = player.serverLevel();
        if (!level.getBlockState(place).getCollisionShape(level, place).isEmpty()) {
            return Result.BLOCKED;
        }
        if (!level.getEntitiesOfClass(ShipMountingEntity.class, new AABB(place),
                Entity::isVehicle).isEmpty()) {
            return Result.TAKEN;
        }
        ShipMountingEntity seat = ValkyrienSkiesMod.SHIP_MOUNTING_ENTITY_TYPE.create(level);
        if (seat == null) {
            return Result.BLOCKED;
        }
        seat.setPos(place.getX() + 0.5, place.getY() + 0.2, place.getZ() + 0.5);
        seat.setYRot(facing.toYRot());
        level.addFreshEntity(seat);
        player.startRiding(seat, true);
        HINTS.put(player, hint);
        return Result.SEATED;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.getVehicle() instanceof ShipMountingEntity seat
                && seat.tickCount >= HINT_DELAY) {
            Component hint = HINTS.remove(player);
            if (hint != null) {
                player.displayClientMessage(hint, true);
            }
        }
    }
}
