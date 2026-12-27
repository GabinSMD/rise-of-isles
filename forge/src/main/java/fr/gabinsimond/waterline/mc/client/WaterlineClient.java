package fr.gabinsimond.waterline.mc.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;

/**
 * Rendu de {@code bilge_water}.
 *
 * <p>On réutilise les textures de l'eau vanilla, teintées d'un vert trouble : l'eau de cale n'est
 * pas de l'eau de mer, et la distinguer d'un coup d'œil aide le joueur à comprendre ce qu'il
 * regarde quand il descend dans sa propre coque.
 *
 * <p><strong>Cette classe ne doit jamais être chargée côté serveur.</strong> Elle n'est nommée
 * que dans {@code FluidType.initializeClient}, méthode que Forge n'appelle que sur le client :
 * la JVM d'un serveur dédié ne la résout donc jamais, et {@code IClientFluidTypeExtensions}
 * n'y manque à personne.
 */
public final class WaterlineClient {

    private static final ResourceLocation STILL =
        new ResourceLocation("minecraft", "block/water_still");
    private static final ResourceLocation FLOW =
        new ResourceLocation("minecraft", "block/water_flow");
    private static final ResourceLocation OVERLAY =
        new ResourceLocation("minecraft", "block/water_overlay");

    /** Vert trouble : de l'eau de cale, pas de l'eau de mer. */
    private static final int TINT = 0xFF3A6B4A;

    private WaterlineClient() {}

    public static IClientFluidTypeExtensions bilgeWaterExtensions() {
        return new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return STILL;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return FLOW;
            }

            @Override
            public ResourceLocation getOverlayTexture() {
                return OVERLAY;
            }

            @Override
            public int getTintColor() {
                return TINT;
            }
        };
    }
}
