package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import java.util.Arrays;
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

/** Un bâtiment en pièces : on clique le sol, et il se monte devant soi. */
public final class Kit extends Item {

    /** Monte le bâtiment, ou dit ce qui l'en empêche. */
    @FunctionalInterface
    public interface Builder {
        Outcome build(ServerPlayer player, BlockPos at, Direction gaze);
    }

    private final Builder builder;
    private final List<Component> hints;

    public Kit(Builder builder, String... hints) {
        super(new Properties().stacksTo(1));
        this.builder = builder;
        this.hints = Arrays.stream(hints).map(line -> (Component) Component.literal(line).withStyle(ChatFormatting.GRAY)).toList();
    }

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

    private void build(ServerPlayer player, BlockPos at, Direction gaze, boolean ground) {
        ItemStack kit = player.getMainHandItem().is(this) ? player.getMainHandItem() : player.getOffhandItem();
        if (!kit.is(this)) {
            return; // il l'a lâché entre-temps
        }
        Outcome outcome = ground ? builder.build(player, at, gaze)
            : new Outcome(false, "Cliquez le sol, là où sera l'entrée.");
        if (outcome.done() && !player.isCreative()) {
            kit.shrink(1);
        }
        player.sendSystemMessage(Component.literal(outcome.message())
            .withStyle(outcome.done() ? ChatFormatting.GOLD : ChatFormatting.RED));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.addAll(hints);
    }
}
