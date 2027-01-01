package fr.gabinsimond.waterline.mc.block;

import fr.gabinsimond.waterline.mc.Waterline;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les six blocs de la navigation, et leurs objets. */
public final class WaterlineBlocks {

    private WaterlineBlocks() {}

    public static final DeferredRegister<Block> BLOCKS =
        DeferredRegister.create(ForgeRegistries.BLOCKS, Waterline.MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
        DeferredRegister.create(ForgeRegistries.ITEMS, Waterline.MOD_ID);

    public static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Waterline.MOD_ID);

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(2.0f)
            .sound(SoundType.WOOD);
    }

    private static BlockBehaviour.Properties cloth() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOL)
            .strength(0.8f)
            .sound(SoundType.WOOL)
            .noOcclusion();
    }

    public static final RegistryObject<Block> MAST =
        register("mast", () -> new RotatedPillarBlock(wood()));
    public static final RegistryObject<Block> YARD =
        register("yard", () -> new YardBlock(wood().noOcclusion())); // dessinée plus fine que son bloc
    public static final RegistryObject<Block> SAIL =
        register("sail", () -> new SailBlock(cloth()));
    public static final RegistryObject<Block> HELM =
        register("helm", () -> new HelmBlock(wood().noOcclusion()));
    public static final RegistryObject<Block> RUDDER =
        register("rudder", () -> new RudderBlock(wood()));
    public static final RegistryObject<Block> ANCHOR =
        register("anchor", () -> new AnchorBlock(wood().strength(4.0f)));

    /** Les figures de proue, de la plus petite à la plus grande. Modèles et recettes : scripts/sculpter_proues.py. */
    public static final List<RegistryObject<Block>> FIGUREHEADS = Stream.of("goeland", "dauphin", "espadon", "hippocampe",
            "sirene", "loup", "lion", "serpent", "victoire", "faucheur")
        .map(name -> register("proue_" + name, () -> new FigureheadBlock(wood().noOcclusion().noCollission()))).toList();

    /** Sans onglet, un objet n'apparaît nulle part en créatif, pas même dans la recherche. */
    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("waterline",
        () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.waterline"))
            .icon(() -> new ItemStack(HELM.get()))
            .displayItems((parameters, output) ->
                ITEMS.getEntries().forEach(item -> output.accept(item.get())))
            .build());

    private static RegistryObject<Block> register(String name, Supplier<Block> block) {
        RegistryObject<Block> registered = BLOCKS.register(name, block);
        ITEMS.register(name, () -> new BlockItem(registered.get(), new Item.Properties()));
        return registered;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
    }
}
