package fr.gabinsimond.waterline.mc.market;

import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.isle.Kit;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

/** Un marché en pièces. */
public final class MarketKit {

    public static final RegistryObject<Item> ITEM = WaterlineBlocks.ITEMS.register("market_kit",
        () -> new Kit(Markets::build, "Clic droit au sol, sur une île de votre équipage",
            "Prend 13 blocs sur 7, à peu près plats"));

    private MarketKit() {}

    /** Charge la classe avant {@link WaterlineBlocks#register}, qui publie l'objet. */
    public static void register() {}
}
