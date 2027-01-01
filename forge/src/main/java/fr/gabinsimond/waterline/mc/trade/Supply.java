package fr.gabinsimond.waterline.mc.trade;

import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.gunnery.GunneryRegistry;
import fr.gabinsimond.waterline.mc.stow.StowRegistry;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/**
 * Ce que tout port vend au détail. De quoi réparer, repartir et se défendre sans miner.
 *
 * <p>Le canot est offert : qui vient de couler doit pouvoir reprendre la mer le soir même.
 */
public enum Supply {

    CANOT(() -> Items.OAK_BOAT, 1, 0),
    PLANCHES(() -> Items.OAK_PLANKS, 32, 4),
    VOILES(() -> WaterlineBlocks.SAIL.get(), 6, 6),
    FER(() -> Items.IRON_INGOT, 8, 10),
    VIVRES(() -> Items.COOKED_COD, 8, 3),
    TORCHES(() -> Items.TORCH, 16, 2),
    SABRE(() -> Items.IRON_SWORD, 1, 8),
    BOUCLIER(() -> Items.SHIELD, 1, 6),
    CANON(() -> GunneryRegistry.CANNON.get(), 1, 40),
    GARGOUSSES(() -> GunneryRegistry.POWDER.get(), 8, 6),
    BOULETS(() -> GunneryRegistry.SHOT.get(), 8, 6),
    POMPE(() -> GunneryRegistry.PUMP.get(), 1, 10),
    LONGUE_VUE(() -> Items.SPYGLASS, 1, 8),
    COFFRE_MARIN(() -> StowRegistry.LOCKER_ITEM.get(), 1, 6),
    COFFRE_EQUIPAGE(() -> StowRegistry.CREW_CHEST_ITEM.get(), 1, 12);

    private final Supplier<ItemLike> item;
    private final int count;
    private final int price;

    Supply(Supplier<ItemLike> item, int count, int price) {
        this.item = item;
        this.count = count;
        this.price = price;
    }

    public ItemStack stack() {
        return new ItemStack(item.get(), count);
    }

    public int price() {
        return price;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Optional<Supply> byIndex(int index) {
        return index >= 0 && index < values().length ? Optional.of(values()[index])
            : Optional.empty();
    }
}
