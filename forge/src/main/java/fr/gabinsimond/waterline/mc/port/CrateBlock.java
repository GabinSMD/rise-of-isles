package fr.gabinsimond.waterline.mc.port;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Une caisse de marchandise : un vrai bloc, lourd, qu'on charge à la main dans une cale.
 *
 * <p>Sa masse est dans {@code data/waterline/vs_mass}. Au fond de l'eau, elle lâche des bulles :
 * c'est à elles qu'on repère une épave depuis le pont.
 */
public class CrateBlock extends BaseEntityBlock {

    /**
     * En kg, comme dans {@code vs_mass/cargaison.json}. Une cale pleine pèse alors un sixième du navire : il s'enfonce
     * et ralentit, et ne coule pas. À 1,5 tonne, toute cale remplie envoyait le sien par le fond.
     */
    public static final double WEIGHT = 200;

    public CrateBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrateBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /**
     * En créatif, casser un bloc ne rend rien. Une caisse pleine serait alors perdue, et son
     * contrat impossible à finir : elle tombe quand même, comme une boîte de Shulker pleine.
     */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative()
                && level.getBlockEntity(pos) instanceof CrateBlockEntity crate
                && (crate.contract() != 0 || !crate.cargo().isEmpty())) {
            Block.dropResources(state, level, pos, crate);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!level.getFluidState(pos.above()).isEmpty()) {
            level.addAlwaysVisibleParticle(ParticleTypes.BUBBLE_COLUMN_UP,
                pos.getX() + random.nextDouble(), pos.getY() + 1.1,
                pos.getZ() + random.nextDouble(), 0.0, 0.08, 0.0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> lines,
                                TooltipFlag flag) {
        String mark = Goods.markOf(stack);
        if (!mark.isEmpty()) {
            lines.add(Component.literal(mark).withStyle(ChatFormatting.GOLD));
        }
    }
}
