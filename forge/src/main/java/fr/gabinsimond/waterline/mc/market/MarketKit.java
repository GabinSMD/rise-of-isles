package fr.gabinsimond.waterline.mc.market;

import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.RegistryObject;

/** Un marché en pièces : on clique le sol, et il se monte devant soi. */
public final class MarketKit extends Item {

    public static final RegistryObject<Item> ITEM = WaterlineBlocks.ITEMS.register("market_kit",
        () -> new MarketKit(new Properties().stacksTo(1)));

    private MarketKit(Properties properties) {
        super(properties);
    }

    /** Charge la classe avant {@link WaterlineBlocks#register}, qui publie l'objet. */
    public static void register() {}

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            BlockPos at = context.getClickedPos().above();
            Direction gaze = context.getHorizontalDirection();
            boolean ground = context.getClickedFace() == Direction.UP;
            // Après le clic : pendant, Forge prend tout bloc posé pour le sien, et la garde des îles le lui refuse.
            player.server.tell(new TickTask(player.server.getTickCount(), () -> build(player, at, gaze, ground)));
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    private static void build(ServerPlayer player, BlockPos at, Direction gaze, boolean ground) {
        ItemStack kit = player.getMainHandItem().is(ITEM.get()) ? player.getMainHandItem() : player.getOffhandItem();
        if (!kit.is(ITEM.get())) {
            return; // il l'a lâché entre-temps
        }
        Outcome outcome = ground ? Markets.build(player, at, gaze)
            : new Outcome(false, "Cliquez le sol, là où sera le comptoir.");
        if (outcome.done() && !player.isCreative()) {
            kit.shrink(1);
        }
        player.sendSystemMessage(Component.literal(outcome.message())
            .withStyle(outcome.done() ? ChatFormatting.GOLD : ChatFormatting.RED));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal("Clic droit au sol, sur une île de votre équipage").withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("Prend 13 blocs sur 7, à peu près plats").withStyle(ChatFormatting.GRAY));
    }
}
