package fr.gabinsimond.waterline.mc.quest;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les bêtes des quêtes. */
public final class QuestRegistry {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    public static final RegistryObject<EntityType<Crab>> CRAB =
        ENTITIES.register("crabe", () -> EntityType.Builder.of(Crab::new, MobCategory.MONSTER)
            .sized(0.8f, 0.55f)
            .clientTrackingRange(6)
            .build("crabe"));

    private QuestRegistry() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(CRAB.get(), Crab.attributes().build()));
    }
}
