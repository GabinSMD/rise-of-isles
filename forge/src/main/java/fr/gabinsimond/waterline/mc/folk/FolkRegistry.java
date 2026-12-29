package fr.gabinsimond.waterline.mc.folk;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les gens de terre. */
public final class FolkRegistry {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    public static final RegistryObject<EntityType<Townsman>> TOWNSMAN =
        ENTITIES.register("townsman", () -> EntityType.Builder.of(Townsman::new, MobCategory.MISC)
            .sized(0.6f, 1.85f)
            .clientTrackingRange(10)
            .build("townsman"));

    private FolkRegistry() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) ->
            event.put(TOWNSMAN.get(), Villager.createAttributes().build()));
    }
}
