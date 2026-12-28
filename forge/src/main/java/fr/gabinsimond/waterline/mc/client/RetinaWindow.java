package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeCocoa;
import org.lwjgl.system.JNI;
import org.lwjgl.system.macosx.ObjCRuntime;

/**
 * Sur un écran Retina, dessine le jeu à la taille de la fenêtre au lieu du double.
 *
 * <p>macOS fait calculer quatre fois plus de pixels qu'il n'y en a dans la fenêtre. Sur un portable
 * c'est ce qui coûte le plus : 60 à 85 images par seconde ainsi, 132 sans, sur un MacBook Pro
 * de 2018. Le joueur qui préfère la finesse garde le choix.
 *
 * <p>GLFW ne lit cette option qu'à la création de la fenêtre, que Forge ouvre avant les mods : il
 * faut donc la demander directement à la vue de macOS.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class RetinaWindow {

    private static final ForgeConfigSpec.BooleanValue FULL;
    public static final ForgeConfigSpec CONFIG;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder().push("affichage");
        FULL = builder.comment("Mac à écran Retina : true rend l'image plus fine, mais calcule "
            + "quatre fois plus de pixels et fait chauffer la machine. Se lit au démarrage.")
            .define("pleine_definition", false);
        CONFIG = builder.pop().build();
    }

    private RetinaWindow() {}

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        if (Util.getPlatform() == Util.OS.OSX && !FULL.get()) {
            event.enqueueWork(RetinaWindow::reduce); // macOS n'accepte ces appels que du fil principal
        }
    }

    private static void reduce() {
        long window = Minecraft.getInstance().getWindow().getWindow();
        long send = ObjCRuntime.getLibrary().getFunctionAddress("objc_msgSend");
        long view = JNI.invokePPP(GLFWNativeCocoa.glfwGetCocoaWindow(window),
            ObjCRuntime.sel_getUid("contentView"), send);
        JNI.invokePPV(view, ObjCRuntime.sel_getUid("setWantsBestResolutionOpenGLSurface:"),
            false, send);
        // Le jeu ne relit la taille de l'image que si la fenêtre change de taille.
        int[] width = new int[1];
        int[] height = new int[1];
        GLFW.glfwGetWindowSize(window, width, height);
        GLFW.glfwSetWindowSize(window, width[0] + 1, height[0]);
        GLFW.glfwSetWindowSize(window, width[0], height[0]);
        int[] pixels = new int[1];
        GLFW.glfwGetFramebufferSize(window, pixels, null);
        Waterline.LOGGER.info("Écran Retina : fenêtre de {} points, image de {} pixels de large",
            width[0], pixels[0]);
    }
}
