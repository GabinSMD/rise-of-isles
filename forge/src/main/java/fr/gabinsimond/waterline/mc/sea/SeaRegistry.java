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

    /** Placés à chaque tour de jeu, d'où l'envoi à chaque tour : sinon le tentacule tremble contre la coque. */
    public static final RegistryObject<EntityType<KrakenHead>> KRAKEN =
        ENTITIES.register("kraken", () -> beast(KrakenHead::new).build("kraken"));
    public static final RegistryObject<EntityType<KrakenArm>> KRAKEN_ARM =
        ENTITIES.register("kraken_arm", () -> beast(KrakenArm::new).build("kraken_arm"));

    private SeaRegistry() {}

    private static <T extends Beast> EntityType.Builder<T> beast(EntityType.EntityFactory<T> factory) {
        return EntityType.Builder.of(factory, MobCategory.MISC).sized(1, 1).clientTrackingRange(10).updateInterval(1)
            .fireImmune().noSave();
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(SAILOR.get(), Sailor.attributes().build());
            event.put(KRAKEN.get(), Beast.attributes().build());
            event.put(KRAKEN_ARM.get(), Beast.attributes().build());
        });
    }
}
