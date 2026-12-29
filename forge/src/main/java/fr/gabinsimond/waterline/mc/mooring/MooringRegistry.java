package fr.gabinsimond.waterline.mc.mooring;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** La barque, telle que Minecraft la connaît. */
public final class MooringRegistry {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    public static final RegistryObject<EntityType<Barque>> BARQUE =
        ENTITIES.register("barque", () -> EntityType.Builder.<Barque>of(Barque::new, MobCategory.MISC)
            .sized(1.7f, 0.6f)
            .clientTrackingRange(10)
            .build("barque"));

    private MooringRegistry() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
    }
}
