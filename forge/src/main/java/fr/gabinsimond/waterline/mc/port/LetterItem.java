package fr.gabinsimond.waterline.mc.port;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Une lettre cachetée. Elle porte le numéro de son contrat et sa destination. */
public class LetterItem extends Item {

    public LetterItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines,
                                TooltipFlag flag) {
        String mark = Goods.markOf(stack);
        if (!mark.isEmpty()) {
            lines.add(Component.literal(mark).withStyle(ChatFormatting.GOLD));
        }
    }
}
