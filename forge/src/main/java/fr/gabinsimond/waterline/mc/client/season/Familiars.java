package fr.gabinsimond.waterline.mc.client.season;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.FamiliarView;
import fr.gabinsimond.waterline.mc.season.SeasonFlags;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ParrotModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les familiers, sur l'épaule de leur maître.
 *
 * <p>Le modèle et l'allure sont ceux du perroquet d'épaule de Minecraft ; le plumage est à nous. Aucun
 * animal n'existe dans le monde : il ne gêne pas un tir, ne tombe pas du pont et ne coûte rien au serveur.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class Familiars {

    /** En moyenne, un cri par minute : on ne le voit pas sur sa propre épaule, on l'entend. */
    private static final int CALLS = 1200;

    private static final Map<UUID, Worn> WORN = new HashMap<>();

    /** Celui que l'écran fait essayer au joueur, le temps d'un dessin. */
    private static Worn tried;

    private Familiars() {}

    public static void receive(FamiliarView view) {
        view.worn().ifPresentOrElse(worn -> WORN.put(view.player(), worn), () -> WORN.remove(view.player()));
    }

    /** Dessine avec ce familier sur l'épaule de tous ceux qu'on dessine. */
    public static void trying(Worn worn, Runnable drawing) {
        tried = worn;
        try {
            drawing.run();
        } finally {
            tried = null;
        }
    }

    private static ResourceLocation plumage(Worn worn) {
        String name = worn.reward() == Reward.PERROQUET_OR ? "or"
            : (SeasonFlags.theme(worn.season()) + 1) + (worn.reward() == Reward.PERROQUET_BANDEAU ? "_bandeau" : "");
        return new ResourceLocation(Waterline.MOD_ID, "textures/entity/perroquet_" + name + ".png");
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        WORN.clear();
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase == TickEvent.Phase.END && player == Minecraft.getInstance().player
                && WORN.containsKey(player.getUUID()) && !player.isUnderWater()
                && player.getRandom().nextInt(CALLS) == 0) {
            player.level().playLocalSound(player.getX(), player.getEyeY(), player.getZ(),
                SoundEvents.PARROT_AMBIENT, SoundSource.PLAYERS, 0.35f,
                0.9f + 0.2f * player.getRandom().nextFloat(), false);
        }
    }

    /** Le jeu détaille chaque motif d'une bannière ; ici, le nom dit déjà tout. */
    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (SeasonFlags.is(event.getItemStack())) {
            event.getToolTip().removeIf(line -> line.getContents() instanceof TranslatableContents text
                && text.getKey().startsWith("block.") && text.getKey().contains(".banner."));
        }
    }

    // ------------------------------------------------------------------ dessiner

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class FamiliarLayers {

        private FamiliarLayers() {}

        @SubscribeEvent
        public static void familiars(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                    renderer.addLayer(new Perch(renderer, event.getEntityModels()));
                }
            }
        }
    }

    private static final class Perch extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

        private final ParrotModel parrot;

        Perch(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet models) {
            super(parent);
            parrot = new ParrotModel(models.bakeLayer(ModelLayers.PARROT));
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partial, float age, float headYaw,
                           float headPitch) {
            Worn worn = tried != null ? tried : WORN.get(player.getUUID());
            // Un vrai perroquet garde la place : le jeu pose les siens à gauche d'abord.
            if (worn == null || player.isInvisible() || player.isSpectator()
                    || !player.getShoulderEntityRight().isEmpty()) {
                return;
            }
            pose.pushPose();
            pose.translate(-0.4, player.isCrouching() ? -1.3 : -1.5, 0);
            parrot.renderOnShoulder(pose, buffers.getBuffer(parrot.renderType(plumage(worn))), light,
                OverlayTexture.NO_OVERLAY, limbSwing, limbSwingAmount, headYaw, headPitch, player.tickCount);
            pose.popPose();
        }
    }
}
