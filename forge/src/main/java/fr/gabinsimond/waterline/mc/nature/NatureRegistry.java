package fr.gabinsimond.waterline.mc.nature;

import fr.gabinsimond.waterline.core.nature.Harvest;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BowlFoodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les bêtes et les plantes des îles. */
public final class NatureRegistry {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    public static final RegistryObject<EntityType<GiantTortoise>> TORTOISE =
        ENTITIES.register("giant_tortoise", () -> EntityType.Builder.of(GiantTortoise::new, MobCategory.CREATURE)
            .sized(1.6f, 1.35f).clientTrackingRange(8).build("giant_tortoise"));

    /** Pas sauvegardée : elle suit un navire, et s'en va avec lui. */
    public static final RegistryObject<EntityType<Humpback>> HUMPBACK =
        ENTITIES.register("humpback_whale", () -> EntityType.Builder.of(Humpback::new, MobCategory.MISC)
            .sized(3.6f, 2.8f).clientTrackingRange(12).updateInterval(1).noSave().build("humpback_whale"));

    private static final Map<Harvest, RegistryObject<Item>> PLANTS = new EnumMap<>(Harvest.class);

    static {
        for (Harvest one : Harvest.values()) {
            RegistryObject<Block> block = WaterlineBlocks.BLOCKS.register(one.id(), () -> new WildPlantBlock(one,
                BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().instabreak().randomTicks()
                    .sound(SoundType.SWEET_BERRY_BUSH).pushReaction(PushReaction.DESTROY)));
            Item.Properties properties = new Item.Properties();
            switch (one) {
                case ANANAS -> properties.food(new FoodProperties.Builder().nutrition(4).saturationMod(0.4f).build());
                case PIMENT -> properties.food(new FoodProperties.Builder().nutrition(1).saturationMod(0.1f).fast().build());
                default -> { }
            }
            PLANTS.put(one, WaterlineBlocks.ITEMS.register(one.id(), () -> new ItemNameBlockItem(block.get(), properties)));
        }
    }

    public static final RegistryObject<Item> STEW = WaterlineBlocks.ITEMS.register("ragout_du_boucanier",
        () -> new BowlFoodItem(new Item.Properties().stacksTo(16)
            .food(new FoodProperties.Builder().nutrition(10).saturationMod(0.8f).meat().build())));
    public static final RegistryObject<Item> SALAD = WaterlineBlocks.ITEMS.register("salade_du_gabier",
        () -> new SailorsMeal(new Item.Properties().stacksTo(16)
            .food(new FoodProperties.Builder().nutrition(6).saturationMod(0.6f).build()), true));
    public static final RegistryObject<Item> PUNCH = WaterlineBlocks.ITEMS.register("punch_des_iles",
        () -> new SailorsMeal(new Item.Properties().stacksTo(16)
            .food(new FoodProperties.Builder().nutrition(5).saturationMod(0.5f).alwaysEat().build()), false));

    private NatureRegistry() {}

    public static Item item(Harvest one) {
        return PLANTS.get(one).get();
    }

    /** À appeler avant {@link WaterlineBlocks#register}, qui publie nos plantes avec ses blocs. */
    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(TORTOISE.get(), GiantTortoise.attributes().build());
            event.put(HUMPBACK.get(), Humpback.attributes().build());
        });
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            for (Harvest one : Harvest.values()) {
                ComposterBlock.COMPOSTABLES.put(item(one), 0.65f);
            }
        }));
    }
}
