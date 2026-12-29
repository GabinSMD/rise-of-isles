package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.sea.Tentacle;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.sea.Beast;
import fr.gabinsimond.waterline.mc.sea.KrakenArm;
import fr.gabinsimond.waterline.mc.sea.KrakenHead;
import fr.gabinsimond.waterline.mc.sea.SeaRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * Le corps du kraken. Des boîtes ne se tordent pas : il est fait de tubes, calculés à chaque image, avec la peau peinte
 * par {@code scripts/peindre_kraken.py}. Rien à ajouter au modpack.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class KrakenClient {

    private static final ResourceLocation ARM = sheet("tentacule");
    private static final ResourceLocation MANTLE = sheet("manteau");
    private static final ResourceLocation EYE = sheet("oeil");
    private static final ResourceLocation GLOW = sheet("oeil_lueur");

    private KrakenClient() {}

    private static ResourceLocation sheet(String name) {
        return new ResourceLocation(Waterline.MOD_ID, "textures/entity/kraken/" + name + ".png");
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SeaRegistry.KRAKEN_ARM.get(), ArmRenderer::new);
        event.registerEntityRenderer(SeaRegistry.KRAKEN.get(), HeadRenderer::new);
    }

    // ------------------------------------------------------------------ la chair

    /** Une ligne de l'espace, d'un paramètre entre 0 et 1. */
    private interface Line {
        Vector3f at(float u);
    }

    private interface Girth {
        float at(float u);
    }

    /** Où l'on dessine, et sous quelle lumière. */
    private record Brush(PoseStack.Pose pose, VertexConsumer ink, int light, int overlay) {
        void dot(Vector3f at, Vector3f normal, float u, float v) {
            ink.vertex(pose.pose(), at.x, at.y, at.z).color(255, 255, 255, 255).uv(u, v).overlayCoords(overlay)
                .uv2(light).normal(pose.normal(), normal.x, normal.y, normal.z).endVertex();
        }
    }

    /** Un anneau du tube : son centre, le côté du dessous et le côté droit. */
    private record Ring(Vector3f middle, Vector3f under, Vector3f right, float radius) {
        Vector3f out(float angle) {
            return new Vector3f(under).mul(Mth.cos(angle)).add(new Vector3f(right).mul(Mth.sin(angle)));
        }

        Vector3f rim(float angle, float flat, float bulge) {
            return new Vector3f(under).mul(Mth.cos(angle) * radius * flat * bulge)
                .add(new Vector3f(right).mul(Mth.sin(angle) * radius * bulge)).add(middle);
        }
    }

    /** @param right une direction en travers de la courbe, constante : le dessous ne tourne donc jamais d'un coup */
    private static Ring ring(Line line, Girth girth, Vector3f right, float u) {
        Vector3f way = line.at(Math.min(1, u + 0.01f)).sub(line.at(Math.max(0, u - 0.01f))).normalize();
        Vector3f under = new Vector3f(way).cross(right).normalize();
        return new Ring(line.at(u), under, new Vector3f(under).cross(way).normalize(), girth.at(u));
    }

    private static float hide(int side, int sides) {
        return Mth.TWO_PI * side / sides - Mth.PI;
    }

    private static void tentacle(Brush brush, Line line, Girth girth, Vector3f right, int rings, int sides) {
        Ring[] body = new Ring[rings + 1];
        for (int i = 0; i <= rings; i++) {
            body[i] = ring(line, girth, right, (float) i / rings);
        }
        for (int i = 0; i < rings; i++) {
            for (int side = 0; side < sides; side++) {
                for (int[] corner : new int[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
                    Ring one = body[i + corner[0]];
                    float angle = hide(side + corner[1], sides);
                    brush.dot(one.rim(angle, 1, 1), one.out(angle), (float) (side + corner[1]) / sides,
                        0.875f * (i + corner[0]) / rings);
                }
            }
        }
        // La pointe n'est jamais tout à fait fermée : trop fine pour qu'on y voie.
        float u = 0.2f;
        for (int n = 0; u < 0.96f; n++) {
            Ring one = ring(line, girth, right, u);
            float size = 0.36f * one.radius();
            for (int row = -1; row <= 1; row += 2) {
                sucker(brush, one, row * 0.48f, size);
            }
            Vector3f here = one.middle();
            float next = u + 0.004f;
            while (next < 1 && line.at(next).distance(here) < 2.5f * size + 0.05f) {
                next += 0.004f;
            }
            u = next;
        }
    }

    private static void sucker(Brush brush, Ring ring, float angle, float size) {
        Vector3f out = ring.out(angle);
        Vector3f root = ring.rim(angle, 1, 0.96f);
        Vector3f a = new Vector3f(ring.under()).cross(ring.right()).normalize();
        Vector3f b = new Vector3f(out).cross(a).normalize();
        Vector3f lip = new Vector3f(out).mul(size * 0.55f).add(root);
        Vector3f pit = new Vector3f(out).mul(size * 0.12f).add(root);
        int sides = size > 0.2f ? 8 : 6;
        for (int i = 0; i < sides; i++) {
            float from = Mth.TWO_PI * i / sides;
            float to = Mth.TWO_PI * (i + 1) / sides;
            Vector3f one = new Vector3f(a).mul(Mth.cos(from)).add(new Vector3f(b).mul(Mth.sin(from)));
            Vector3f two = new Vector3f(a).mul(Mth.cos(to)).add(new Vector3f(b).mul(Mth.sin(to)));
            float edge = 0.48f;
            wedge(brush, one, two, root, size * 1.15f, lip, size, from, to, edge, edge * 0.8f, null);
            wedge(brush, one, two, lip, size, pit, 0, from, to, edge * 0.8f, 0, out);
        }
    }

    private static void wedge(Brush brush, Vector3f one, Vector3f two, Vector3f low, float wide, Vector3f high,
                              float narrow, float from, float to, float outer, float inner, Vector3f normal) {
        float cu = 0.25f;
        float cv = 480f / 512;
        for (int i = 0; i < 4; i++) {
            Vector3f way = i == 0 || i == 3 ? one : two;
            float angle = i == 0 || i == 3 ? from : to;
            boolean bottom = i < 2;
            float r = bottom ? outer : inner;
            brush.dot(new Vector3f(way).mul(bottom ? wide : narrow).add(bottom ? low : high),
                normal == null ? way : normal, cu + 0.5f * r * Mth.cos(angle), cv + 0.125f * r * Mth.sin(angle));
        }
    }

    /** Sous l'eau il ferait noir : on prend la lumière qui tombe sur les vagues, au-dessus. */
    private static int daylight(Beast beast) {
        int light = LevelRenderer.getLightColor(beast.level(), BlockPos.containing(beast.getX(), beast.getY() + 4, beast.getZ()));
        return LightTexture.pack(Math.max(2, LightTexture.block(light)), LightTexture.sky(light));
    }

    private static int bruise(Beast beast) {
        return OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(beast.hurtTime > 0 && !beast.isDeadOrDying()));
    }

    // ------------------------------------------------------------------ les tentacules

    private static final class ArmRenderer extends EntityRenderer<KrakenArm> {

        ArmRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(KrakenArm arm, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            Vector3f aim = arm.aim();
            float far = Math.max(0.01f, (float) Math.hypot(aim.x, aim.z));
            Tentacle shape = arm.shape();
            float age = arm.tickCount + partial + arm.getId() * 40;
            Vector3f right = new Vector3f(-aim.z / far, 0, aim.x / far);
            Line line = u -> {
                double[] at = shape.at(u, partial);
                // Un frisson qui court jusqu'à la pointe.
                float ripple = 0.55f * u * u * Mth.sin(age * 0.11f - u * 9);
                return new Vector3f((float) at[0] + ripple * right.x, (float) at[1], (float) at[2] + ripple * right.z);
            };
            tentacle(new Brush(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(ARM)), daylight(arm), bruise(arm)),
                line, u -> (float) Tentacle.radius(u), right, 36, 12);
        }

        @Override
        public ResourceLocation getTextureLocation(KrakenArm arm) {
            return ARM;
        }
    }

    // ------------------------------------------------------------------ la tête

    private static final class HeadRenderer extends EntityRenderer<KrakenHead> {

        /** Le dos, de la gorge à la crête : y vers le haut, z vers le navire. */
        private static final float[][] SPINE = {{-4, 1.2f, 2.7f}, {0, 0.8f, 3.0f}, {3, 0.4f, 3.3f}, {6, -0.6f, 4.4f},
            {9.5f, -2, 4.8f}, {13, -3.8f, 4.2f}, {16, -6, 2.7f}, {18.2f, -8.4f, 0.25f}};
        private static final int RINGS = 30;
        private static final int SIDES = 28;
        private static final Vector3f RIGHT = new Vector3f(-1, 0, 0);

        HeadRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        private static float spine(float u, int axis) {
            float t = u * (SPINE.length - 1);
            int i = Math.min(SPINE.length - 2, (int) t);
            return Mth.catmullrom(t - i, SPINE[Math.max(0, i - 1)][axis], SPINE[i][axis], SPINE[i + 1][axis],
                SPINE[Math.min(SPINE.length - 1, i + 2)][axis]);
        }

        @Override
        public void render(KrakenHead head, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            double depth = head.depth(partial);
            if (depth > 28) {
                return;
            }
            float age = head.tickCount + partial;
            pose.pushPose();
            pose.translate(0, -depth + 0.25 * Mth.sin(age * 0.05f), 0);
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, head.yRotO, head.getYRot())));
            pose.mulPose(Axis.ZP.rotationDegrees(2.5f * Mth.sin(age * 0.037f)));
            pose.scale(KrakenHead.SCALE, KrakenHead.SCALE, KrakenHead.SCALE);
            int day = daylight(head);
            int bruise = bruise(head);

            Brush skin = new Brush(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(MANTLE)), day, bruise);
            mantle(skin, age);
            thorns(skin);
            for (int side = -1; side <= 1; side += 2) {
                fin(skin, side, age);
                lid(skin, side, age);
            }
            Brush limbs = new Brush(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(ARM)), day, bruise);
            for (int i = 0; i < 8; i++) {
                limb(limbs, i, age);
            }
            Brush eyes = new Brush(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(EYE)), day, bruise);
            eye(eyes, -1, 1.2f);
            eye(eyes, 1, 1.2f);
            if (!head.isDeadOrDying()) {
                Brush glow = new Brush(pose.last(), buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
                eye(glow, -1, 1.21f);
                eye(glow, 1, 1.21f);
            }
            pose.popPose();
        }

        private static void mantle(Brush brush, float age) {
            Line line = u -> new Vector3f(0, spine(u, 0), spine(u, 1));
            float breath = Mth.sin(age * 0.06f);
            // Il respire par vagues, de la gorge à la crête.
            Girth girth = u -> spine(u, 2) * (1 + 0.035f * Mth.sin(age * 0.06f - u * 3) * (1 - u) + 0.01f * breath);
            Ring[] body = new Ring[RINGS + 1];
            for (int i = 0; i <= RINGS; i++) {
                body[i] = ring(line, girth, RIGHT, (float) i / RINGS);
            }
            for (int i = 0; i < RINGS; i++) {
                for (int side = 0; side < SIDES; side++) {
                    for (int[] corner : new int[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
                        Ring one = body[i + corner[0]];
                        float u = (float) (i + corner[0]) / RINGS;
                        float angle = hide(side + corner[1], SIDES); // zéro regarde le navire
                        float fold = 1 + 0.045f * Mth.cos(7 * angle) * Mth.sin(Mth.PI * u);
                        brush.dot(one.rim(angle, 0.88f, fold), one.out(angle), (float) (side + corner[1]) / SIDES, u);
                    }
                }
            }
        }

        /** Des épines émoussées, en couronne au-dessus des yeux puis le long du dos. */
        private static void thorns(Brush brush) {
            Line line = u -> new Vector3f(0, spine(u, 0), spine(u, 1));
            Girth girth = u -> spine(u, 2);
            for (int row = 0; row < 7; row++) {
                float u = 0.36f + 0.075f * row;
                Ring ring = ring(line, girth, RIGHT, u);
                int pairs = row == 0 ? 3 : 2;
                for (int i = 0; i < pairs; i++) {
                    for (int side = -1; side <= 1; side += 2) {
                        float angle = side * (0.3f + 0.5f * i + 0.12f * (row % 2));
                        float size = (row == 0 ? 0.62f : 0.46f) * (1 - 0.06f * row);
                        thorn(brush, ring, angle, size, size * (row == 0 ? 2.1f : 1.6f), 0.3f + 0.05f * row);
                    }
                }
            }
        }

        private static void thorn(Brush brush, Ring ring, float angle, float wide, float tall, float v) {
            Vector3f out = ring.out(angle);
            Vector3f root = ring.rim(angle, 0.86f, 1);
            Vector3f a = new Vector3f(out).cross(new Vector3f(0, 1, 0)).normalize();
            Vector3f b = new Vector3f(a).cross(out).normalize();
            // La pointe se recourbe vers le haut.
            Vector3f tip = new Vector3f(out).mul(tall).add(root).add(new Vector3f(b).mul(tall * 0.45f));
            for (int i = 0; i < 6; i++) {
                Vector3f[] way = new Vector3f[2];
                for (int k = 0; k < 2; k++) {
                    float turn = Mth.TWO_PI * (i + k) / 6;
                    way[k] = new Vector3f(a).mul(Mth.cos(turn)).add(new Vector3f(b).mul(Mth.sin(turn)));
                }
                float u = 0.05f + 0.012f * i;
                brush.dot(new Vector3f(way[0]).mul(wide).add(root), way[0], u, v);
                brush.dot(new Vector3f(way[1]).mul(wide).add(root), way[1], u + 0.012f, v);
                brush.dot(new Vector3f(way[1]).mul(wide * 0.12f).add(tip), way[1], u + 0.012f, v + 0.05f);
                brush.dot(new Vector3f(way[0]).mul(wide * 0.12f).add(tip), way[0], u, v + 0.05f);
            }
        }

        /** Deux voiles de chair au sommet, qui battent lentement. */
        private static void fin(Brush brush, int side, float age) {
            int along = 10;
            int out = 5;
            for (int i = 0; i < along; i++) {
                for (int j = 0; j < out; j++) {
                    for (int[] corner : new int[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
                        float s = (float) (i + corner[0]) / along;
                        float t = (float) (j + corner[1]) / out;
                        float u = 0.56f + 0.42f * s;
                        float reach = 5.2f * Mth.sin(Mth.PI * Math.min(1, 0.12f + 0.88f * s)) * (0.8f + 0.2f * Mth.cos(s * 12));
                        float wave = Mth.sin(age * 0.08f - t * 2 - s * 3) * t;
                        Vector3f at = new Vector3f(side * (spine(u, 2) * 0.86f + reach * t), spine(u, 0) + 0.7f * wave - 0.8f * t,
                            spine(u, 1) - 1.6f * t + 1.1f * wave);
                        brush.dot(at, new Vector3f(side * 0.25f, 0.35f, 0.9f), 0.2f + 0.2f * t, 0.45f + 0.4f * s);
                    }
                }
            }
        }

        /** Les bras autour de la bouche. Ils plongent, et leur pointe ressort en se tordant. */
        private static void limb(Brush brush, int rank, float age) {
            float way = Mth.TWO_PI * (rank + 0.5f) / 8;
            float dx = Mth.sin(way);
            float dz = Mth.cos(way);
            float sway = Mth.sin(age * 0.05f + rank * 1.9f);
            float lift = Mth.sin(age * 0.036f + rank * 2.7f);
            Vector3f right = new Vector3f(-dz, 0, dx);
            float[][] points = {{1.4f, 0.6f, 0}, {6.5f, 5.2f + lift, sway}, {9, -6, 2.5f * sway}, {13 + sway, 6.5f + 2.5f * lift, -4 * sway}};
            Line line = u -> {
                float v = 1 - u;
                float[] weight = {v * v * v, 3 * v * v * u, 3 * v * u * u, u * u * u};
                float toward = 0;
                float up = 0;
                float aside = 0;
                for (int i = 0; i < 4; i++) {
                    toward += weight[i] * points[i][0];
                    up += weight[i] * points[i][1];
                    aside += weight[i] * points[i][2];
                }
                return new Vector3f(dx * toward + right.x * aside, up, 0.8f + dz * toward + right.z * aside);
            };
            tentacle(brush, line, u -> 1.25f * (0.08f + 0.92f * (float) Math.pow(1 - u, 0.9)), right, 24, 10);
        }

        private static final float EYE_X = 2.75f;
        private static final float EYE_Y = 3.6f;
        private static final float EYE_Z = 1.75f;

        /** Le regard, un peu vers l'avant et vers le pont. */
        private static Vector3f gaze(int side) {
            return new Vector3f(side * 0.62f, -0.06f, 0.78f).normalize();
        }

        private static Vector3f dome(Vector3f gaze, float polar, float turn) {
            Vector3f right = new Vector3f(0, 1, 0).cross(gaze).normalize();
            Vector3f up = new Vector3f(gaze).cross(right).normalize();
            return new Vector3f(gaze).mul(Mth.cos(polar)).add(right.mul(Mth.sin(polar) * Mth.cos(turn)))
                .add(up.mul(Mth.sin(polar) * Mth.sin(turn)));
        }

        private static void eye(Brush brush, int side, float size) {
            Vector3f gaze = gaze(side);
            Vector3f middle = new Vector3f(side * EYE_X, EYE_Y, EYE_Z);
            int polar = 6;
            int turns = 16;
            for (int i = 0; i < polar; i++) {
                for (int j = 0; j < turns; j++) {
                    for (int[] corner : new int[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
                        float p = Mth.HALF_PI * 1.1f * (i + corner[0]) / polar;
                        float t = Mth.TWO_PI * (j + corner[1]) / turns;
                        Vector3f out = dome(gaze, p, t);
                        float r = 0.49f * Math.min(1, p / 1.25f);
                        brush.dot(new Vector3f(out).mul(size).add(middle), out, 0.5f + r * Mth.cos(t), 0.5f - r * Mth.sin(t));
                    }
                }
            }
        }

        /** La paupière : une calotte de peau, basse vers le nez, qui lui donne l'air mauvais. Elle cligne parfois. */
        private static void lid(Brush brush, int side, float age) {
            Vector3f gaze = gaze(side);
            Vector3f middle = new Vector3f(side * EYE_X, EYE_Y, EYE_Z);
            float beat = age % 130;
            float shut = beat < 8 ? Mth.sin(Mth.PI * beat / 8) : 0;
            float tilt = side * 0.5f;
            int across = 12;
            int down = 6;
            for (int i = 0; i < across; i++) {
                for (int j = 0; j < down; j++) {
                    for (int[] corner : new int[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
                        // Un quartier de sphère qui tourne autour de l'axe de l'œil, du sommet vers la pupille.
                        float a = Mth.PI * (i + corner[0]) / across;
                        float b = Mth.lerp((float) (j + corner[1]) / down, 2.5f, Mth.lerp(shut, 0.72f, -0.5f));
                        Vector3f right = new Vector3f(0, 1, 0).cross(gaze).normalize();
                        Vector3f up = new Vector3f(gaze).cross(right).normalize();
                        Vector3f hinge = new Vector3f(right).mul(Mth.cos(tilt)).add(new Vector3f(up).mul(Mth.sin(tilt)));
                        Vector3f above = new Vector3f(gaze).cross(hinge).normalize();
                        Vector3f out = new Vector3f(hinge).mul(Mth.cos(a))
                            .add(new Vector3f(gaze).mul(Mth.sin(a) * Mth.cos(b)))
                            .add(new Vector3f(above).mul(Mth.sin(a) * Mth.sin(b)));
                        float thick = 1.36f + 0.16f * (j + corner[1] == down ? 1 : 0);
                        brush.dot(new Vector3f(out).mul(thick).add(middle), out, 0.62f + 0.08f * (i + corner[0]) / across,
                            0.4f + 0.05f * (j + corner[1]) / down);
                    }
                }
            }
        }

        @Override
        public ResourceLocation getTextureLocation(KrakenHead head) {
            return MANTLE;
        }
    }
}
