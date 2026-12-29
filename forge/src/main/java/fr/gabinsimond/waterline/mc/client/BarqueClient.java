package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.season.Sculpture;
import fr.gabinsimond.waterline.mc.mooring.Barque;
import fr.gabinsimond.waterline.mc.mooring.MooringRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** L'allure de la barque, sculptée par {@code scripts/modeler_barque.py}, et le mouvement de ses rames. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class BarqueClient {

    private static final ModelLayerLocation LAYER =
        new ModelLayerLocation(new ResourceLocation(Waterline.MOD_ID, "barque"), "main");
    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/entity/barque.png");

    /** Le retard du second rameur, en radians : deux hommes ne tirent jamais tout à fait ensemble. */
    private static final float BEHIND = 0.25f;

    private BarqueClient() {}

    @SubscribeEvent
    public static void models(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, () -> Sculpture.read("barque"));
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(MooringRegistry.BARQUE.get(), Portrait::new);
    }

    /** Où en est le coup de rame : l'angle vers l'arrière, et la pelle dans l'eau ou en l'air, de −1 à 1. */
    public static float[] stroke(Barque barque, int side, int rower, float partial) {
        float time = barque.getRowingTime(side, partial);
        if (time == 0) {
            return new float[] {0, 0.35f};
        }
        time -= rower * BEHIND;
        return new float[] {Mth.sin(time), -Mth.cos(time)};
    }

    private static final class Portrait extends EntityRenderer<Barque> {

        private final ModelPart root;

        Portrait(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 1.1f;
            root = context.bakeLayer(LAYER);
        }

        @Override
        public ResourceLocation getTextureLocation(Barque barque) {
            return TEXTURE;
        }

        @Override
        public void render(Barque barque, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
            float hurt = barque.getHurtTime() - partial;
            if (hurt > 0) {
                pose.mulPose(Axis.ZP.rotationDegrees(
                    Mth.sin(hurt) * hurt * Math.max(0, barque.getDamage() - partial) / 10 * barque.getHurtDir()));
            }
            // Un léger roulis : elle est petite, la mer la porte.
            float time = barque.tickCount + partial + barque.getId() * 37;
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.07f) * 1.6f));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(time * 0.05f) * 0.9f));
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.5f, 0);

            int rowers = Math.min(2, barque.getPassengers().size());
            row(barque, "nage", 0, partial, true);
            row(barque, "pointe", 1, partial, rowers > 1);
            root.getChild("rangees").visible = rowers < 2;
            ModelPart glow = root.getChild("lueur");
            ModelPart mask = root.getChild("etanche");
            glow.visible = false;
            mask.visible = false;
            root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
            glow.visible = true;
            glow.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY);
            if (!barque.isUnderWater()) {
                // Efface la mer à l'intérieur de la coque, comme dans un canot de Minecraft.
                mask.visible = true;
                mask.render(pose, buffers.getBuffer(RenderType.waterMask()), light, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
            super.render(barque, yaw, partial, pose, buffers, light);
        }

        private void row(Barque barque, String pair, int rower, float partial, boolean manned) {
            for (int side = 0; side < 2; side++) {
                ModelPart oar = root.getChild("rame_" + pair + (side == 0 ? "_gauche" : "_droite"));
                oar.visible = manned;
                float[] stroke = stroke(barque, side, rower, partial);
                float out = side == 0 ? 1 : -1;
                oar.yRot = out * stroke[0] * 0.55f;
                oar.zRot = out * (0.27f - stroke[1] * 0.17f);
            }
        }
    }
}
