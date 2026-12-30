package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Orders;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * La touche du panel. Elle ne fait rien pour qui n'est pas de l'équipe : le serveur ne lui en parle pas.
 *
 * <p>Les classes internes ne portent pas les noms de celles d'{@link OrdersKey} : dans un même paquet, Forge
 * confondrait leurs écouteurs et la touche ne serait jamais déclarée.
 */
final class PanelKey {

    static final KeyMapping KEY = new KeyMapping("key.waterline.panel", KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.waterline");

    private PanelKey() {}

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class PanelKeys {
        private PanelKeys() {}

        @SubscribeEvent
        static void keys(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }
    }

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
    static final class PanelPress {
        private PanelPress() {}

        @SubscribeEvent
        static void tick(TickEvent.ClientTickEvent event) {
            Minecraft minecraft = Minecraft.getInstance();
            if (event.phase == TickEvent.Phase.END && KEY.consumeClick() && minecraft.screen == null
                    && Orders.known("panel")) {
                Orders.ask("panel");
            }
        }
    }
}
