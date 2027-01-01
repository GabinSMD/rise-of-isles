package fr.gabinsimond.waterline.mc.trinket;

import fr.gabinsimond.waterline.core.trinket.Trinket;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Un accessoire de pirate. Clic droit pour le mettre, ou par l'onglet Parure. */
public final class TrinketItem extends Item {

    private final Trinket trinket;

    TrinketItem(Trinket trinket) {
        super(new Properties().stacksTo(1));
        this.trinket = trinket;
    }

    public Trinket trinket() {
        return trinket;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (player instanceof ServerPlayer one) {
            return InteractionResultHolder.success(Trinkets.swap(one, trinket.place(), held));
        }
        return InteractionResultHolder.success(held);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal(trinket.words()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("Parure : " + trinket.place().title().toLowerCase()).withStyle(ChatFormatting.GOLD));
    }
}
