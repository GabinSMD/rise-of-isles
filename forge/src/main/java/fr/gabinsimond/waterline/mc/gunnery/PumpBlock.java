package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.mc.ship.NavalDamageAttachment;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * La pompe. Un clic droit est un coup de bras ; en gardant le bouton, on pompe sans arrêt.
 *
 * <p>Elle vide la cale qui est sous elle. Dans une petite cale encore ouverte, elle ne fait que
 * ralentir l'eau : boucher reste la vraie réponse, pomper donne le temps de le faire.
 */
public class PumpBlock extends Block {

    /** Un coup de bras, en m³. Le bouton gardé en donne cinq par seconde. */
    static final double STROKE = 0.25;

    /** Longueur du tuyau, en blocs, du pont jusqu'à la cale. */
    public static final int HOSE = 8;

    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 16, 12);

    public PumpBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                               CollisionContext context) {
        return SHAPE;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(server, pos);
        NavalDamageAttachment hull = ship == null ? null
            : ship.getAttachment(NavalDamageAttachment.class);
        double left = hull == null ? Double.NaN : hull.pump(pos.getX(), pos.getY(), pos.getZ(),
            HOSE, STROKE);
        if (Double.isNaN(left)) {
            player.displayClientMessage(Component.literal("Aucune cale sous cette pompe."), true);
            return InteractionResult.CONSUME;
        }
        level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.4f, 0.7f);
        player.displayClientMessage(Component.literal(left < 0.05 ? "La cale sous cette pompe est sèche."
            : String.format(java.util.Locale.FRENCH, "Encore %.1f m³ d'eau dans cette cale.", left)),
            true);
        return InteractionResult.CONSUME;
    }
}
