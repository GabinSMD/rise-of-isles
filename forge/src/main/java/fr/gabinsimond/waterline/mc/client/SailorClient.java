package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.sea.Sailor;
import fr.gabinsimond.waterline.mc.sea.SeaRegistry;
import java.util.List;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** L'allure des marins : le corps d'un joueur, les habits de Valkyrien Pirates (MIT) pour les pirates. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SailorClient {

    private static final ResourceLocation[] FACES = {face("pirate1"), face("pirate2"), face("matelot1"), face("matelot2")};
    /** La Marine royale porte les habits des ports : un officier, puis les soldats de {@link Sailor#SOLDIERS}. */
    private static final List<String> NAVY = List.of("capitaine_h0", "garde_h0", "garde_h1", "garde_h2", "garde_h3");
    private static final List<ResourceLocation> UNIFORMS = NAVY.stream().map(name -> face("habitant/" + name)).toList();

    private SailorClient() {}

    private static ResourceLocation face(String name) {
        return new ResourceLocation(Waterline.MOD_ID, "textures/entity/" + name + ".png");
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SeaRegistry.SAILOR.get(), Portrait::new);
    }

    /** À son poste, un marin est « assis » pour le jeu ; il doit pourtant se tenir debout. */
    private static final class Body extends PlayerModel<Sailor> {
        Body(ModelPart root) {
            super(root, false);
        }

        @Override
        public void setupAnim(Sailor sailor, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
            riding = false;
            super.setupAnim(sailor, limbSwing, limbSwingAmount, age, yaw, pitch);
        }
    }

    private static final class Portrait extends HumanoidMobRenderer<Sailor, PlayerModel<Sailor>> {
        Portrait(EntityRendererProvider.Context context) {
            super(context, new Body(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
            addLayer(new TownsmanClient.Pieces<>(this, context.getModelSet(),
                sailor -> uniform(sailor) < 0 ? "" : NAVY.get(uniform(sailor))));
        }

        @Override
        public ResourceLocation getTextureLocation(Sailor sailor) {
            return uniform(sailor) < 0 ? FACES[sailor.face()] : UNIFORMS.get(uniform(sailor));
        }

        /** Son rang dans la Marine, ou −1. */
        private static int uniform(Sailor sailor) {
            return Math.min(sailor.face() - Sailor.OFFICER, NAVY.size() - 1);
        }
    }
}
