package fr.gabinsimond.waterline.mc.stow;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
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

/** Le coffre d'équipage et le coffre de marin. */
public final class StowRegistry {

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Waterline.MOD_ID);

    public static final RegistryObject<Block> CREW_CHEST = WaterlineBlocks.BLOCKS.register("crew_chest",
        () -> new StowBlock(wood(), true));
    public static final RegistryObject<Block> LOCKER = WaterlineBlocks.BLOCKS.register("locker",
        () -> new StowBlock(wood(), false));

    public static final RegistryObject<Item> CREW_CHEST_ITEM = WaterlineBlocks.ITEMS.register("crew_chest",
        () -> new StowItem(CREW_CHEST.get(), true));
    public static final RegistryObject<Item> LOCKER_ITEM = WaterlineBlocks.ITEMS.register("locker",
        () -> new StowItem(LOCKER.get(), false));

    static final RegistryObject<BlockEntityType<CrewChest>> CREW_CHEST_ENTITY = ENTITIES.register("crew_chest",
        () -> BlockEntityType.Builder.of(CrewChest::new, CREW_CHEST.get()).build(null));
    static final RegistryObject<BlockEntityType<Locker>> LOCKER_ENTITY = ENTITIES.register("locker",
        () -> BlockEntityType.Builder.of(Locker::new, LOCKER.get()).build(null));

    private StowRegistry() {}

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f).sound(SoundType.WOOD).noOcclusion()
            .pushReaction(PushReaction.BLOCK);
    }

    /** À appeler avant {@link WaterlineBlocks#register}, qui publie nos blocs avec les siens. */
    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
    }
}
