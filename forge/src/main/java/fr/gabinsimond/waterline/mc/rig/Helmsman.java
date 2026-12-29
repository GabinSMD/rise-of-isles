package fr.gabinsimond.waterline.mc.rig;

import fr.gabinsimond.waterline.core.Propulsion;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.quest.Quests;
import fr.gabinsimond.waterline.mc.block.HelmBlock;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.entity.ShipMountingEntity;

/**
 * Le timonier : assis derrière la barre, il la tourne avec ses touches gauche et droite.
 *
 * <p>Aucun message réseau à nous : Minecraft envoie déjà au serveur les touches de qui est assis.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Helmsman {

    /** Cinq crans par bord, comme en tournant le gouvernail à la main. */
    private static final int NOTCHES = 5;
    private static final double STEP = Propulsion.MAX_RUDDER_ANGLE / NOTCHES;

    /** Touche gardée enfoncée, un cran tous les tant de ticks. */
    private static final int REPEAT = 5;

    /** Tick du prochain cran, pour qui garde une touche enfoncée. */
    private static final Map<ServerPlayer, Long> NEXT = new WeakHashMap<>();

    private Helmsman() {}

    /**
     * Prend place à l'arrière de la barre, face à l'avant du navire.
     */
    public static void sit(ServerPlayer player, BlockPos helm, boolean captured) {
        if (player.getVehicle() instanceof ShipMountingEntity) {
            return; // déjà assis : un second clic ne change rien
        }
        Component hint = Component.empty()
            .append(Component.keybind("key.left")).append(" et ")
            .append(Component.keybind("key.right")).append(" : tourner la barre. ")
            .append(Component.keybind("key.sneak")).append(" : se lever.");
        Direction ahead = HelmBlock.ahead(player.level().getBlockState(helm));
        switch (Seat.take(player, helm.relative(ahead.getOpposite()), ahead, hint)) {
            case BLOCKED -> say(player, Component.literal(
                "Dégagez la place à l'arrière de la barre."));
            case TAKEN -> say(player, Component.literal("Quelqu'un tient déjà la barre."));
            case SEATED -> { }
        }
        if (captured) {
            // Dans la discussion : la ligne du bas sert déjà au mode d'emploi.
            player.displayClientMessage(Component.literal("Ce navire est à vous."), false);
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || !(player.getVehicle() instanceof ShipMountingEntity)) {
            return;
        }
        // Positif vers la gauche, comme la touche de Minecraft.
        if (Math.abs(player.xxa) < 0.3f) {
            NEXT.remove(player);
            return;
        }
        long now = player.level().getGameTime();
        if (NEXT.getOrDefault(player, now) > now) {
            return;
        }
        helmOf(player).map(helm -> VSGameUtilsKt.getLoadedShipManagingPos(player.serverLevel(), helm))
            .ifPresent(ship -> {
                NEXT.put(player, now + REPEAT);
                say(player, Component.literal(turn(ship, player.xxa < 0)));
                Quests.helmed(player);
            });
    }

    /** La barre que tient cette personne, ou vide si elle est assise ailleurs. */
    private static Optional<BlockPos> helmOf(ServerPlayer player) {
        BlockPos seat = player.getVehicle().blockPosition();
        return Direction.Plane.HORIZONTAL.stream().filter(ahead -> {
            BlockState state = player.level().getBlockState(seat.relative(ahead));
            return state.is(WaterlineBlocks.HELM.get()) && HelmBlock.ahead(state) == ahead;
        }).findFirst().map(seat::relative);
    }

    /** Un cran de barre. Rend ce qu'il faut en dire. */
    public static String turn(LoadedServerShip ship, boolean starboard) {
        RigAttachment rigging = ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new);
        rigging.setRudderAngle(rigging.getRudderAngle() + (starboard ? STEP : -STEP));
        long degrees = Math.round(Math.toDegrees(rigging.getRudderAngle()));
        return degrees == 0 ? "Barre au milieu"
            : "Barre à " + (degrees > 0 ? "tribord" : "bâbord") + ", " + Math.abs(degrees) + "°";
    }

    private static void say(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }
}
