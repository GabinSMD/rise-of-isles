package fr.gabinsimond.waterline.mc.season;

import fr.gabinsimond.waterline.mc.client.season.FlagRenderer;
import java.util.function.Consumer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Le grand pavillon dans la main : le même qu'au mât, en plus petit. */
final class GreatFlagItem extends BlockItem {

    GreatFlagItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(FlagRenderer.ITEM);
    }
}
