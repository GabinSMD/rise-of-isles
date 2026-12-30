package fr.gabinsimond.waterline.mc.client.wind;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Une traînée de vent : un trait de gros pixels couché dans le sens du vent, qui se dessine puis s'efface par la queue. */
final class Gust extends TextureSheetParticle {

    /** Les pixels de l'image, et leur taille en blocs. */
    private static final int LONG = 32;
    private static final int TALL = 8;
    private static final float PIXEL = 1 / 6f;

    /** Le temps de se dessiner, puis de s'effacer, en ticks. */
    private static final float DRAWN = 9;

    /** Plus près de l'œil, elle barrerait la vue : elle s'efface entre ces deux distances. */
    private static final float HIDDEN = 7;
    private static final float CLEAR = 13;

    private final Vector3f along;

    Gust(ClientLevel level, double x, double y, double z, double east, double south, SpriteSet sprites) {
        super(level, x, y, z);
        xd = east;
        zd = south;
        yd = 0;
        hasPhysics = false;
        lifetime = 26 + random.nextInt(16);
        double speed = Math.hypot(east, south);
        along = speed < 1e-4 ? new Vector3f(1, 0, 0) : new Vector3f((float) (east / speed), 0, (float) (south / speed));
        alpha = Mth.clamp(0.45f + (float) speed * 0.6f, 0.45f, 0.9f);
        pickSprite(sprites);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        x += xd;
        z += zd;
    }

    @Override
    public void render(VertexConsumer sink, Camera camera, float partial) {
        Vec3 eye = camera.getPosition();
        Vector3f middle = new Vector3f((float) (Mth.lerp(partial, xo, x) - eye.x), (float) (Mth.lerp(partial, yo, y) - eye.y),
            (float) (Mth.lerp(partial, zo, z) - eye.z));
        Vector3f up = new Vector3f(along).cross(middle);
        float seen = alpha * Mth.clamp((middle.length() - HIDDEN) / (CLEAR - HIDDEN), 0, 1);
        if (seen == 0 || up.lengthSquared() < 1e-4f) {
            return; // trop près, ou vu pile dans l'axe
        }
        up.normalize(TALL * PIXEL / 2);
        if (up.y < 0) {
            up.negate();
        }
        float lived = age + partial;
        // Par pixels entiers : le trait avance, il ne s'étire pas.
        int head = Mth.floor(LONG * Mth.clamp(lived / DRAWN, 0, 1));
        int tail = Mth.floor(LONG * Mth.clamp((lived - lifetime + DRAWN) / DRAWN, 0, 1));
        if (head <= tail) {
            return;
        }
        int light = getLightColor(partial);
        for (boolean back : new boolean[] {false, true}) {
            int near = back ? head : tail;
            int far = back ? tail : head;
            corner(sink, middle, up, near, -1, seen, light);
            corner(sink, middle, up, far, -1, seen, light);
            corner(sink, middle, up, far, 1, seen, light);
            corner(sink, middle, up, near, 1, seen, light);
        }
    }

    private void corner(VertexConsumer sink, Vector3f middle, Vector3f up, int pixel, int side, float seen, int light) {
        float out = (pixel - LONG / 2f) * PIXEL;
        sink.vertex(middle.x + along.x * out + up.x * side, middle.y + up.y * side, middle.z + along.z * out + up.z * side)
            .uv(Mth.lerp(pixel / (float) LONG, getU0(), getU1()), side > 0 ? getV0() : getV1())
            .color(rCol, gCol, bCol, seen).uv2(light).endVertex();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
