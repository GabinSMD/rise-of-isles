package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.RegistryObject;

/** Le mât de pavillon. Il n'a pas d'objet : une île se fonde, elle ne se fabrique pas. */
public final class IsleRegistry {

    private IsleRegistry() {}

    public static final RegistryObject<Block> MAST = WaterlineBlocks.BLOCKS.register("flag_mast",
        () -> new FlagMastBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(-1.0f, 3_600_000.0f)
            .sound(SoundType.WOOD)
            .pushReaction(PushReaction.BLOCK)
            .noLootTable()
            .noOcclusion()));

    /** Charge la classe avant {@link WaterlineBlocks#register}, qui publie le bloc. */
    public static void register() {}
}
