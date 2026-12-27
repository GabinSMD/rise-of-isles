package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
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

/** Le canon, ses munitions, son boulet en vol, et la pompe qui répare ce qu'il fait. */
public final class GunneryRegistry {

    private GunneryRegistry() {}

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Waterline.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    public static final RegistryObject<Block> CANNON = WaterlineBlocks.BLOCKS.register("cannon",
        () -> new CannonBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .strength(3.0f, 6.0f)
            .sound(SoundType.METAL)
            .pushReaction(PushReaction.BLOCK)
            .noOcclusion()));

    public static final RegistryObject<Block> PUMP = WaterlineBlocks.BLOCKS.register("pump",
        () -> new PumpBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(2.0f)
            .sound(SoundType.WOOD)
            .noOcclusion()));

    static {
        WaterlineBlocks.ITEMS.register("cannon",
            () -> new BlockItem(CANNON.get(), new Item.Properties().stacksTo(16)));
        WaterlineBlocks.ITEMS.register("pump",
            () -> new BlockItem(PUMP.get(), new Item.Properties()));
    }

    public static final RegistryObject<Item> POWDER = WaterlineBlocks.ITEMS.register(
        "powder_charge", () -> new Item(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> SHOT = WaterlineBlocks.ITEMS.register(
        "round_shot", () -> new Item(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<BlockEntityType<CannonBlockEntity>> CANNON_ENTITY =
        BLOCK_ENTITIES.register("cannon", () -> BlockEntityType.Builder
            .of(CannonBlockEntity::new, CANNON.get()).build(null));

    /** Suivi à chaque tick : à 200 m/s, une position par seconde ne montrerait rien. */
    public static final RegistryObject<EntityType<CannonballEntity>> CANNONBALL =
        ENTITIES.register("cannonball", () -> EntityType.Builder
            .<CannonballEntity>of(CannonballEntity::new, MobCategory.MISC)
            .sized(0.3f, 0.3f)
            .clientTrackingRange(12)
            .updateInterval(1)
            .setShouldReceiveVelocityUpdates(false)
            .fireImmune()
            .noSave()
            .build("cannonball"));

    /** À appeler avant {@link WaterlineBlocks#register}, qui publie nos blocs avec les siens. */
    public static void register(IEventBus bus) {
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
    }
}
