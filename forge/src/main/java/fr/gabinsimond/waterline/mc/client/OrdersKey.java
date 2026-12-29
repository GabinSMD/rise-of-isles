package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** La touche des ordres : elle ouvre la même fenêtre que {@code /ordres}, d'où qu'on soit à bord. */
final class OrdersKey {

    static final KeyMapping KEY = new KeyMapping("key.waterline.orders", KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "key.categories.waterline");

    private OrdersKey() {}

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class Registration {
        private Registration() {}

        @SubscribeEvent
        static void keys(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }
    }

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
    static final class Press {
        private Press() {}

        @SubscribeEvent
        static void tick(TickEvent.ClientTickEvent event) {
            Minecraft minecraft = Minecraft.getInstance();
            if (event.phase == TickEvent.Phase.END && KEY.consumeClick() && minecraft.screen == null
                    && minecraft.player != null) {
                minecraft.player.connection.sendUnsignedCommand("ordres");
            }
        }
    }
}
