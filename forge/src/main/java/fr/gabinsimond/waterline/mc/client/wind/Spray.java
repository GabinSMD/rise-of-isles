package fr.gabinsimond.waterline.mc.client.wind;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;

/** Un embrun : une goutte carrée arrachée à la crête, que le vent emporte avant qu'elle ne retombe. */
final class Spray extends TextureSheetParticle {

    private final double sea;

    Spray(ClientLevel level, double x, double y, double z, double east, double up, double south, SpriteSet sprites) {
        super(level, x, y, z);
        xd = east;
        yd = up;
        zd = south;
        sea = level.getSeaLevel() - 0.2;
        hasPhysics = false;
        gravity = 0.45f;
        friction = 0.97f;
        lifetime = 14 + random.nextInt(18);
        quadSize = 0.08f + random.nextFloat() * 0.1f;
        alpha = 0.85f;
        pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (yd < 0 && y < sea) {
            remove();
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
