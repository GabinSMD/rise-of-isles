package fr.gabinsimond.waterline.mc.pet;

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

/** Le sifflet de bosco. Pointé sur quelqu'un, il envoie le singe ; sinon, il appelle le familier et lui parle. */
public final class WhistleItem extends Item {

    WhistleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer one) {
            player.getCooldowns().addCooldown(this, 15);
            Pets.whistle(one);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal("Clic droit : appeler son familier, lui donner un ordre").withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("En visant quelqu'un : lui envoyer son singe").withStyle(ChatFormatting.GRAY));
    }
}
