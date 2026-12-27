package fr.gabinsimond.waterline.mc.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Une toile. Elle porte deux choses que le calcul lira : son état et son usure.
 *
 * <p>L'intégrité tient en cinq crans parce qu'un blockstate ne porte que des valeurs discrètes.
 * Cinq suffisent à voir une voile se déchirer et donnent la fraction {@code cran / 4} que le
 * cœur attend.
 */
public class SailBlock extends Block {

    public static final BooleanProperty HOISTED = BooleanProperty.create("hoisted");
    public static final IntegerProperty INTEGRITY = IntegerProperty.create("integrity", 0, 4);

    public SailBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
            .setValue(HOISTED, Boolean.FALSE)
            .setValue(INTEGRITY, 4));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HOISTED, INTEGRITY);
    }
}
