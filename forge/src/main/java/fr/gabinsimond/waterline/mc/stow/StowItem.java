package fr.gabinsimond.waterline.mc.stow;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Un coffre de bord en objet. Il ne se pose que sur un navire, et seulement s'il y reste une place. */
final class StowItem extends BlockItem {

    private final boolean shared;

    StowItem(Block block, boolean shared) {
        super(block, new Item.Properties().stacksTo(16));
        this.shared = shared;
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (context.getLevel().isClientSide) {
            return super.place(context);
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.FAIL;
        }
        Stowage.Verdict verdict = Stowage.placing(player, context.getClickedPos(), shared);
        if (!verdict.allowed()) {
            player.displayClientMessage(Component.literal(verdict.words()), true);
            player.inventoryMenu.sendAllDataToRemote(); // son jeu croit déjà le coffre posé
            return InteractionResult.FAIL;
        }
        InteractionResult result = super.place(context);
        if (result.consumesAction()) {
            player.displayClientMessage(Component.literal(verdict.words()), true);
        }
        return result;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        for (String line : shared
                ? List.of("À poser à bord. Tout l'équipage s'en sert.", "Coulé ou pillé, il est perdu.")
                : List.of("À poser à bord. Vous seul l'ouvrez.", "Ce qu'il contient vous suit de navire en navire.")) {
            lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
    }
}
