package fr.gabinsimond.waterline.mc.port;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les blocs et objets des ports : tableau, caisse, lettre, doublon. */
public final class PortRegistry {

    private PortRegistry() {}

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Waterline.MOD_ID);

    /**
     * Le tableau n'a pas d'objet : un port se fonde avec {@code /naval port}, qui l'inscrit au
     * registre. Un tableau posé à la main n'appartiendrait à aucun port.
     */
    public static final RegistryObject<Block> BOARD = WaterlineBlocks.BLOCKS.register("port_board",
        () -> new PortBoardBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(-1.0f, 3_600_000.0f)
            .sound(SoundType.WOOD)
            .pushReaction(PushReaction.BLOCK)
            .noLootTable()
            .noOcclusion()));

    public static final RegistryObject<Block> CRATE = WaterlineBlocks.BLOCKS.register("crate",
        () -> new CrateBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Item> CRATE_ITEM = WaterlineBlocks.ITEMS.register("crate",
        () -> new BlockItem(CRATE.get(), new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> LETTER = WaterlineBlocks.ITEMS.register("letter",
        () -> new LetterItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> DOUBLOON = WaterlineBlocks.ITEMS.register("doubloon",
        () -> new Item(new Item.Properties()));

    public static final RegistryObject<BlockEntityType<CrateBlockEntity>> CRATE_ENTITY =
        ENTITIES.register("crate", () -> BlockEntityType.Builder
            .of(CrateBlockEntity::new, CRATE.get()).build(null));

    /** À appeler avant {@link WaterlineBlocks#register}, qui publie nos blocs avec les siens. */
    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
    }
}
