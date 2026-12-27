package fr.gabinsimond.waterline.mc.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.fluids.ForgeFlowingFluid;

/**
 * L'eau embarquée : elle a toutes les propriétés de l'eau, sauf celle de couler.
 *
 * <p>C'est le point entier du plan. L'eau vanilla s'écoule vers le bas du repère où elle vit ;
 * sur un navire gîté de 20°, elle resterait parallèle au pont. Un fluide statique laisse
 * {@code naval-core} décider où est l'eau, et le monde ne fait que l'afficher — donc elle reste
 * horizontale pendant que le navire penche.
 *
 * <p>Bénéfice secondaire, considérable : zéro tick de fluide. Une cale de 200 m³ ne coûte rien
 * en simulation, là où 200 blocs d'eau vanilla feraient ramer le serveur.
 */
public abstract class BilgeWaterFluid extends ForgeFlowingFluid {

    protected BilgeWaterFluid(Properties properties) {
        super(properties);
    }

    /**
     * Jamais. C'est toute la raison d'être de ce fluide.
     *
     * <p>Neutraliser la propagation à sa source plutôt qu'à ses conditions : {@code spread} est
     * le seul point de passage, donc l'immobilité ne dépend d'aucune subtilité de voisinage.
     */
    @Override
    protected void spread(Level level, BlockPos pos, FluidState state) {
        // volontairement vide
    }

    @Override
    protected boolean canSpreadTo(BlockGetter level, BlockPos from, BlockState fromState,
                                  Direction direction, BlockPos to, BlockState toState,
                                  FluidState fluidState, Fluid fluid) {
        return false;
    }

    /** Aucun tick n'est jamais programmé, mais la valeur doit rester valide. */
    @Override
    public int getTickDelay(LevelReader level) {
        return Integer.MAX_VALUE;
    }

    @Override
    protected boolean canConvertToSource(Level level) {
        return false;
    }

    public static class Source extends BilgeWaterFluid {
        public Source(Properties properties) {
            super(properties);
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }

    public static class Flowing extends BilgeWaterFluid {
        public Flowing(Properties properties) {
            super(properties);
        }

        @Override
        protected void createFluidStateDefinition(
                StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }
}
