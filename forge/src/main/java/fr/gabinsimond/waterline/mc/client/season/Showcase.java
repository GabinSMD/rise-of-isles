package fr.gabinsimond.waterline.mc.client.season;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.client.trinket.TrinketClient;
import fr.gabinsimond.waterline.mc.season.Gifts;
import fr.gabinsimond.waterline.mc.trinket.TrinketItem;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/** Une récompense de rang, montrée en vrai dans un rectangle d'écran : le pavillon, le singe, ou le joueur habillé. */
public final class Showcase {

    private Showcase() {}

    public static void draw(GuiGraphics graphics, int x, int y, int width, int height, Worn piece) {
        graphics.enableScissor(x, y, x + width, y + height);
        float time = Util.getMillis() / 50f % 72_000;
        if (piece.reward().kind() == Reward.Kind.ITEM) {
            ItemStack stack = Gifts.stack(piece.season(), piece.reward(), "");
            if (stack.getItem() instanceof TrinketItem one) {
                boolean behind = one.trinket() == Trinket.LANTERNE;
                TrinketClient.trying(Set.of(one.trinket()), () ->
                    person(graphics, x + width / 2, y + height * 9 / 10, height * 2 / 5, behind ? 215 : 25, piece));
            } else {
                graphics.pose().pushPose();
                graphics.pose().translate(x + width / 2f - 32, y + height / 2f - 32, 0);
                graphics.pose().scale(4, 4, 4);
                graphics.renderItem(stack, 0, 0);
                graphics.pose().popPose();
            }
        } else if (piece.reward().kind() == Reward.Kind.FLAG) {
            float size = Math.min(width / 4.6f, height / 4.2f);
            still(graphics, x + width / 2f - 1.7f * size, y + height / 2f + 1.8f * size, size, 18,
                () -> FlagRenderer.draw(Minecraft.getInstance().getEntityModels().bakeLayer(Sculpture.layer("hampe")),
                    FlagRenderer.cloth(piece), graphics.pose(), graphics.bufferSource(), LightTexture.FULL_BRIGHT, time));
        } else if (piece.reward() == Reward.SINGE) {
            float size = height * 0.62f;
            still(graphics, x + width / 2f, y + height * 0.8f, size, 35 + 12 * (float) Math.sin(time * 0.03), () -> {
                graphics.pose().scale(-1, -1, 1);
                graphics.pose().translate(0, -1.501f, 0);
                new Monkeys.Figure(Minecraft.getInstance().getEntityModels().bakeLayer(Sculpture.layer("singe")))
                    .draw(graphics.pose(), graphics.bufferSource(), LightTexture.FULL_BRIGHT, time, 0, 0, 1, 0, 0);
            });
        } else {
            boolean parrot = piece.reward().kind() == Reward.Kind.FAMILIAR;
            person(graphics, x + width / 2 + (parrot ? 20 : 0), y + (parrot ? height * 27 / 20 : height * 9 / 10),
                parrot ? height * 7 / 12 : height * 2 / 5, parrot ? 24 : piece.reward().kind() == Reward.Kind.COAT ? 205 : 25, piece);
        }
        graphics.disableScissor();
    }

    /** Un objet posé debout, tourné de {@code angle} degrés. */
    private static void still(GuiGraphics graphics, float x, float y, float size, float angle, Runnable drawing) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 150);
        pose.scale(size, -size, size);
        pose.mulPose(Axis.XP.rotationDegrees(8));
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        Lighting.setupForEntityInInventory();
        drawing.run();
        graphics.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
    }

    private static void person(GuiGraphics graphics, int x, int y, int size, float angle, Worn piece) {
        var player = Minecraft.getInstance().player;
        float body = player.yBodyRot;
        float bodyBefore = player.yBodyRotO;
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        float head = player.yHeadRot;
        float headBefore = player.yHeadRotO;
        float turned = 180 + angle + 8 * (float) Math.sin(Util.getMillis() / 1900.0);
        player.yBodyRot = turned;
        player.yBodyRotO = turned;
        player.setYRot(turned);
        player.setXRot(0);
        player.yHeadRot = turned;
        player.yHeadRotO = turned;
        Finery.trying(piece, () -> InventoryScreen.renderEntityInInventory(graphics, x, y, size,
            new Quaternionf().rotateZ((float) Math.PI), null, player));
        player.yBodyRot = body;
        player.yBodyRotO = bodyBefore;
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yHeadRot = head;
        player.yHeadRotO = headBefore;
    }
}
