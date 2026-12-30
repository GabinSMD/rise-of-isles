package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les gens de mer, et ses bêtes. */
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

    public static final RegistryObject<EntityType<SeaSerpent>> SEA_SERPENT =
        ENTITIES.register("sea_serpent", () -> beast(SeaSerpent::new).build("sea_serpent"));

    /** Un revenant n'est pas sauvegardé : au redémarrage, son combat est fini. */
    public static final RegistryObject<EntityType<Revenant>> DROWNED_SAILOR =
        ENTITIES.register("drowned_sailor", () -> EntityType.Builder.of(Revenant::new, MobCategory.MISC)
            .sized(0.6f, 1.95f).clientTrackingRange(10).noSave().build("drowned_sailor"));
    public static final RegistryObject<EntityType<Revenant>> DROWNED_CAPTAIN =
        ENTITIES.register("drowned_captain", () -> EntityType.Builder.of(Revenant::new, MobCategory.MISC)
            .sized(0.8f, 2.5f).clientTrackingRange(10).noSave().build("drowned_captain"));

    public static final RegistryObject<EntityType<GiantCrab>> GIANT_CRAB =
        ENTITIES.register("giant_crab", () -> EntityType.Builder.of(GiantCrab::new, MobCategory.MISC)
            .sized(4, 2.7f).clientTrackingRange(10).fireImmune().build("giant_crab"));
    public static final RegistryObject<EntityType<ShoreCrab>> SHORE_CRAB =
        ENTITIES.register("shore_crab", () -> EntityType.Builder.of(ShoreCrab::new, MobCategory.MISC)
            .sized(0.6f, 0.4f).clientTrackingRange(6).build("shore_crab"));
    public static final RegistryObject<EntityType<Siren>> SIREN =
        ENTITIES.register("siren", () -> EntityType.Builder.of(Siren::new, MobCategory.MISC)
            .sized(0.7f, 1.8f).clientTrackingRange(8).build("siren"));

    private static final DeferredRegister<ParticleType<?>> PARTICLES =
        DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, Waterline.MOD_ID);

    /** Le vent qu'on voit : une traînée, un embrun. */
    public static final RegistryObject<SimpleParticleType> GUST =
        PARTICLES.register("gust", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SPRAY =
        PARTICLES.register("spray", () -> new SimpleParticleType(false));

    private SeaRegistry() {}

    private static <T extends Beast> EntityType.Builder<T> beast(EntityType.EntityFactory<T> factory) {
        return EntityType.Builder.of(factory, MobCategory.MISC).sized(1, 1).clientTrackingRange(10).updateInterval(1)
            .fireImmune().noSave();
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        PARTICLES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(SAILOR.get(), Sailor.attributes().build());
            event.put(KRAKEN.get(), Beast.attributes().build());
            event.put(KRAKEN_ARM.get(), Beast.attributes().build());
            event.put(SEA_SERPENT.get(), Beast.attributes().build());
            event.put(DROWNED_SAILOR.get(), Revenant.attributes().build());
            event.put(DROWNED_CAPTAIN.get(), Revenant.captain().build());
            event.put(GIANT_CRAB.get(), GiantCrab.attributes().build());
            event.put(SHORE_CRAB.get(), ShoreCrab.attributes().build());
            event.put(SIREN.get(), Siren.attributes().build());
        });
    }
}
