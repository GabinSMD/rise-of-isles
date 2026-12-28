package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les gens de mer. */
public final class SeaRegistry {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    /** Ni monstre ni animal : le mode paisible ne vide pas un pont, et le jeu n'en sème nulle part. */
    public static final RegistryObject<EntityType<Sailor>> SAILOR =
        ENTITIES.register("sailor", () -> EntityType.Builder.of(Sailor::new, MobCategory.MISC)
            .sized(0.6f, 1.8f)
            .clientTrackingRange(10)
            .build("sailor"));

    private SeaRegistry() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) ->
            event.put(SAILOR.get(), Sailor.attributes().build()));
    }
}
