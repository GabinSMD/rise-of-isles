package fr.gabinsimond.waterline.mc.lookout;

import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.isle.Kit;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

/** Un phare en pièces. */
public final class LightKit {

    public static final RegistryObject<Item> ITEM = WaterlineBlocks.ITEMS.register("light_kit",
        () -> new Kit(Lighthouses::build, "Clic droit au sol, sur une île de votre équipage",
            "Prend 11 blocs sur 11, à peu près plats"));

    private LightKit() {}

    /** Charge la classe avant {@link WaterlineBlocks#register}, qui publie l'objet. */
    public static void register() {}
}
