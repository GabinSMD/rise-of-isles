package fr.gabinsimond.waterline.mc.pet;

import fr.gabinsimond.waterline.core.pet.Species;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les familiers à aptitude, le sifflet qui leur parle et les cages où ils voyagent. */
public final class PetRegistry {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Waterline.MOD_ID);

    /** Jamais sauvegardé : le registre fait renaître ceux qui ont un maître, les autres sont de passage. */
    public static final RegistryObject<EntityType<Pet>> PET =
        ENTITIES.register("familiar", () -> EntityType.Builder.of(Pet::new, MobCategory.CREATURE)
            .sized(0.6f, 0.75f).clientTrackingRange(8).updateInterval(2).noSave().build("familiar"));

    public static final RegistryObject<Item> WHISTLE = WaterlineBlocks.ITEMS.register("sifflet",
        () -> new WhistleItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> EMPTY_CAGE = WaterlineBlocks.ITEMS.register("cage_vide",
        () -> new Item(new Item.Properties().stacksTo(16)));
    private static final Map<Species, RegistryObject<Item>> CAGES = new EnumMap<>(Species.class);

    static {
        for (Species one : Species.values()) {
            CAGES.put(one, WaterlineBlocks.ITEMS.register("cage_" + one.id(),
                () -> new CageItem(one, new Item.Properties().stacksTo(1))));
        }
    }

    private PetRegistry() {}

    public static Item cage(Species species) {
        return CAGES.get(species).get();
    }

    /** À appeler avant {@link WaterlineBlocks#register}, qui publie nos objets avec ses blocs. */
    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(PET.get(), Pet.attributes().build()));
    }
}
