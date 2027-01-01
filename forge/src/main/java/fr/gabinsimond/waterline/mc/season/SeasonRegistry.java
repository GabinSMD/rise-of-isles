package fr.gabinsimond.waterline.mc.season;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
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

/** Le grand pavillon et le singe : ce que les récompenses de rang ajoutent au jeu. */
public final class SeasonRegistry {

    private static final DeferredRegister<Block> BLOCKS =
        DeferredRegister.create(ForgeRegistries.BLOCKS, Waterline.MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
        DeferredRegister.create(ForgeRegistries.ITEMS, Waterline.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Waterline.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    public static final RegistryObject<Block> FLAG = BLOCKS.register("great_flag",
        () -> new GreatFlagBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOL).strength(0.8f)
            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Item> FLAG_ITEM = ITEMS.register("great_flag",
        () -> new GreatFlagItem(FLAG.get(), new Item.Properties().stacksTo(1)));

    public static final RegistryObject<BlockEntityType<GreatFlag>> FLAG_ENTITY = BLOCK_ENTITIES.register("great_flag",
        () -> BlockEntityType.Builder.of(GreatFlag::new, FLAG.get(), IsleRegistry.MAST.get()).build(null));

    /** Il ne vit que chez qui le regarde : jamais sauvegardé, jamais invoqué. */
    public static final RegistryObject<EntityType<ShipMonkey>> MONKEY = ENTITIES.register("ship_monkey",
        () -> EntityType.Builder.of(ShipMonkey::new, MobCategory.MISC).sized(0.5f, 0.7f).noSave().noSummon()
            .clientTrackingRange(0).build("ship_monkey"));

    private SeasonRegistry() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
    }
}
