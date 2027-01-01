package fr.gabinsimond.waterline.mc.client.season;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.pet.PetClient;
import fr.gabinsimond.waterline.mc.season.SeasonRegistry;
import fr.gabinsimond.waterline.mc.season.ShipMonkey;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Les singes de gabier : les faire apparaître près de leur maître, et les dessiner. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class Monkeys {

    /** Loin de tout numéro que le serveur donne, pour ne jamais remplacer un être à lui. */
    private static final int NUMBERS = -1_700_000_000;

    private static final Map<UUID, ShipMonkey> ALIVE = new HashMap<>();

    private Monkeys() {}

    /** Vrai si ce joueur a choisi le singe de gabier. Qui a un vrai singe lui en met l'habit. */
    public static boolean gabier(Player player) {
        return Finery.of(player, Reward.Kind.FAMILIAR) == Reward.SINGE;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (event.phase != TickEvent.Phase.END || level == null) {
            return;
        }
        ALIVE.values().removeIf(monkey -> {
            Player master = monkey.level() == level ? monkey.master() : null;
            if (master == null || !gabier(master) || PetClient.accompanied(master)) {
                monkey.discard();
            }
            return monkey.isRemoved();
        });
        for (Player player : level.players()) {
            if (gabier(player) && !PetClient.accompanied(player) && !ALIVE.containsKey(player.getUUID())) {
                ShipMonkey monkey = new ShipMonkey(SeasonRegistry.MONKEY.get(), level);
                monkey.setId(NUMBERS + player.getId());
                monkey.follow(player);
                level.putNonPlayerEntity(monkey.getId(), monkey);
                ALIVE.put(player.getUUID(), monkey);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class MonkeyRenderers {

        private MonkeyRenderers() {}

        @SubscribeEvent
        public static void monkey(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(SeasonRegistry.MONKEY.get(), Portrait::new);
        }
    }

    /** Le corps du singe et ses gestes. */
    public static final class Figure {

        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart head;
        private final ModelPart[] arms;
        private final ModelPart[] legs;
        private final ModelPart[] tail = new ModelPart[3];

        public Figure(ModelPart root) {
            this.root = root;
            body = root.getChild("corps");
            head = body.getChild("tete");
            arms = new ModelPart[] {body.getChild("bras_droit"), body.getChild("bras_gauche")};
            legs = new ModelPart[] {body.getChild("jambe_droit"), body.getChild("jambe_gauche")};
            tail[0] = body.getChild("queue");
            tail[1] = tail[0].getChild("queue_2");
            tail[2] = tail[1].getChild("queue_3");
        }

        void draw(PoseStack pose, MultiBufferSource buffers, int light, float age, float step, float pace,
                  float seated, float lookYaw, float lookPitch) {
            draw("singe", pose, buffers, light, age, step, pace, seated, lookYaw, lookPitch);
        }

        /**
         * @param skin   sa peau, parmi les modèles sculptés sur les mêmes os
         * @param seated de zéro, sur ses pattes, à un, assis
         */
        public void draw(String skin, PoseStack pose, MultiBufferSource buffers, int light, float age, float step,
                         float pace, float seated, float lookYaw, float lookPitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float bound = Mth.cos(step * 0.9f) * pace;
            body.xRot = -0.8f * seated + 0.12f * bound;
            body.y += 4.7f * seated - Math.abs(Mth.sin(step * 0.9f)) * 1.6f * pace;
            head.xRot = 0.72f * seated + lookPitch * Mth.DEG_TO_RAD - 0.1f * bound;
            head.yRot = lookYaw * Mth.DEG_TO_RAD;
            head.zRot = 0.16f * seated * Mth.sin(age * 0.05f) * (Mth.sin(age * 0.013f) > 0.4f ? 1 : 0);
            for (int side = 0; side < 2; side++) {
                float out = side == 0 ? 1 : -1;
                arms[side].xRot = 0.45f * seated + (1.1f * bound + 0.12f * out * pace);
                legs[side].xRot = -0.75f * seated - (1.1f * bound + 0.12f * out * pace);
                legs[side].yRot = 0.35f * out * seated;
            }
            float sway = Mth.sin(age * 0.08f);
            tail[0].xRot += 0.5f * seated - 0.35f * pace;
            tail[0].yRot = 0.22f * sway;
            tail[1].yRot = 0.28f * Mth.sin(age * 0.08f - 0.7f);
            tail[2].yRot = 0.35f * Mth.sin(age * 0.08f - 1.4f);
            Sculpture.draw(root, skin, pose, buffers, light);
        }
    }

    private static final class Portrait extends EntityRenderer<ShipMonkey> {

        private final Figure figure;

        Portrait(EntityRendererProvider.Context context) {
            super(context);
            figure = new Figure(context.bakeLayer(Sculpture.layer("singe")));
            shadowRadius = 0.25f;
        }

        @Override
        public void render(ShipMonkey monkey, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
                           int light) {
            Player master = monkey.master();
            Minecraft game = Minecraft.getInstance();
            boolean perched = monkey.perched();
            shadowStrength = perched ? 0 : 1;
            if (master == null || master.isInvisible() || master.isSpectator()
                    || perched && master == game.getCameraEntity() && game.options.getCameraType().isFirstPerson()) {
                return;
            }
            pose.pushPose();
            float facing = Mth.rotLerp(partial, monkey.yRotO, monkey.getYRot());
            float scale = 0.85f;
            if (perched) {
                facing = Mth.rotLerp(partial, master.yBodyRotO, master.yBodyRot);
                var at = master.getPosition(partial).subtract(monkey.getPosition(partial));
                pose.translate(at.x, at.y + (master.isCrouching() ? 1.12 : 1.4), at.z);
                scale = 0.6f;
            }
            pose.mulPose(Axis.YP.rotationDegrees(180 - facing));
            if (perched) {
                pose.translate(-0.36, 0, 0.02);
            }
            pose.scale(-scale, -scale, scale);
            pose.translate(0, -1.501f, 0);
            float look = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, master.yHeadRotO, master.yHeadRot) - facing),
                -60, 60);
            float up = 0;
            if (!perched) {
                var eye = master.getEyePosition(partial).subtract(monkey.getPosition(partial).add(0, 0.5, 0));
                look = Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-eye.x, eye.z)) - facing), -60, 60);
                up = Mth.clamp((float) -Math.toDegrees(Math.atan2(eye.y, eye.horizontalDistance())), -35, 30);
            }
            figure.draw(pose, buffers, light, monkey.tickCount + partial, monkey.walk.position(partial),
                perched ? 0 : Math.min(1, monkey.walk.speed(partial)), perched ? 0.9f : monkey.seated(partial), look, up);
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(ShipMonkey monkey) {
            return Sculpture.texture("singe");
        }
    }
}
