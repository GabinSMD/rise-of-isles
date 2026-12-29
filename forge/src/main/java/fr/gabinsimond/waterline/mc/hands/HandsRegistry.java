package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les marins engagés, et la place où chacun se tient. Jamais sauvegardés : le registre les fait renaître. */
public final class HandsRegistry {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    public static final RegistryObject<EntityType<Shipmate>> SHIPMATE =
        ENTITIES.register("shipmate", () -> EntityType.Builder.of(Shipmate::new, MobCategory.MISC)
            .sized(0.6f, 1.8f).clientTrackingRange(10).noSave().build("shipmate"));

    /** Suivie à chaque tick : c'est elle qui marche. */
    public static final RegistryObject<EntityType<Perch>> PERCH =
        ENTITIES.register("perch", () -> EntityType.Builder.<Perch>of(Perch::new, MobCategory.MISC)
            .sized(0.1f, 0.1f).clientTrackingRange(10).updateInterval(1).noSave().noSummon().build("perch"));

    private HandsRegistry() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) ->
            event.put(SHIPMATE.get(), Shipmate.attributes().build()));
    }
}
