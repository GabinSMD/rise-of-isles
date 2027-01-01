package fr.gabinsimond.waterline.mc.trinket;

import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les accessoires et l'écran où ils se portent. */
public final class TrinketRegistry {

    private static final DeferredRegister<MenuType<?>> MENUS =
        DeferredRegister.create(ForgeRegistries.MENU_TYPES, Waterline.MOD_ID);

    private static final Map<Trinket, RegistryObject<Item>> ITEMS = new EnumMap<>(Trinket.class);

    static {
        for (Trinket one : Trinket.values()) {
            ITEMS.put(one, WaterlineBlocks.ITEMS.register(one.id(), () -> new TrinketItem(one)));
        }
    }

    public static final RegistryObject<MenuType<TrinketMenu>> MENU = MENUS.register("parure",
        () -> new MenuType<>(TrinketMenu::new, FeatureFlags.VANILLA_SET));

    private TrinketRegistry() {}

    public static Item item(Trinket trinket) {
        return ITEMS.get(trinket).get();
    }

    /** À appeler avant {@link WaterlineBlocks#register}, qui publie nos objets avec les siens. */
    public static void register(IEventBus bus) {
        MENUS.register(bus);
    }
}
