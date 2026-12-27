package fr.gabinsimond.waterline.mc.fluid;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.WaterlineClient;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Enregistrement de {@code bilge_water} : le type, la source, l'écoulement et le bloc. */
public final class WaterlineFluids {

    private WaterlineFluids() {}

    /** Textures empruntées à l'eau vanilla, posées par l'extension client de la tâche 6. */
    public static final ResourceLocation STILL =
        new ResourceLocation("minecraft", "block/water_still");
    public static final ResourceLocation FLOW =
        new ResourceLocation("minecraft", "block/water_flow");

    public static final DeferredRegister<FluidType> FLUID_TYPES =
        DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, Waterline.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS =
        DeferredRegister.create(ForgeRegistries.FLUIDS, Waterline.MOD_ID);
    public static final DeferredRegister<Block> BLOCKS =
        DeferredRegister.create(ForgeRegistries.BLOCKS, Waterline.MOD_ID);

    public static final RegistryObject<FluidType> FLUID_TYPE = FLUID_TYPES.register(
        "bilge_water",
        () -> new FluidType(FluidType.Properties.create()
            .density(1000)
            .viscosity(1000)
            .canSwim(true)
            .canDrown(true)
            .canPushEntity(true)
            .supportsBoating(false)
            .fallDistanceModifier(0f)) {

            /**
             * Forge 1.20.1 n'a pas d'événement d'enregistrement des extensions de fluide :
             * c'est le type lui-même qui les porte, et cette méthode n'est appelée que sur le
             * client. {@code WaterlineClient} n'est donc jamais chargé sur un serveur dédié.
             */
            @Override
            public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
                consumer.accept(WaterlineClient.bilgeWaterExtensions());
            }
        });

    public static final RegistryObject<ForgeFlowingFluid> SOURCE = FLUIDS.register(
        "bilge_water", () -> new BilgeWaterFluid.Source(properties()));

    public static final RegistryObject<ForgeFlowingFluid> FLOWING = FLUIDS.register(
        "bilge_water_flowing", () -> new BilgeWaterFluid.Flowing(properties()));

    public static final RegistryObject<LiquidBlock> BLOCK = BLOCKS.register(
        "bilge_water",
        () -> new LiquidBlock(SOURCE,
            BlockBehaviour.Properties.of()
                .mapColor(MapColor.WATER)
                .replaceable()
                .noCollission()
                .strength(100f)
                .pushReaction(PushReaction.DESTROY)
                .noLootTable()
                .liquid()));

    private static ForgeFlowingFluid.Properties properties() {
        return new ForgeFlowingFluid.Properties(FLUID_TYPE, SOURCE, FLOWING)
            .block(BLOCK);
    }

    public static void register(IEventBus bus) {
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
        BLOCKS.register(bus);
    }
}
