package fr.gabinsimond.waterline.core.world.terraforged;

import static fr.gabinsimond.waterline.core.world.terraforged.Noises.add;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.alpha;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.billow;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.blend;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.boost;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.clampNoise;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.constant;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.cubic;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.gullies;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.invert;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.map;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.mul;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.perlin;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.powCurve;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.pow;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.ridge;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.strata;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.terrace;
import static fr.gabinsimond.waterline.core.world.terraforged.Noises.warp;

/**
 * Les recettes de relief de ReTerraForged ({@code Populators}), chacune entre 0 et 1 environ. Les
 * échelles sont les siennes, réduites : ses continents sont plus grands que nos îles.
 */
public final class Reliefs {

    /** La taille d'un de nos massifs pour un des siens. */
    private static final float SCALE = 0.6F;

    private int seed;

    /** Une graine donne toujours les mêmes reliefs, demandés dans le même ordre. */
    public Reliefs(int seed) {
        this.seed = seed;
    }

    private int next() {
        return seed += 17;
    }

    private static int scaled(int size) {
        return Math.round(size * SCALE);
    }

    public Noise plains() {
        int size = scaled(250);
        Noise erosion = alpha(perlin(next(), size * 2, 3, 3.75F), 0.45F);
        Noise height = mul(perlin(next(), size, 1), erosion);
        height = warp(height, perlin(next(), size / 4, 3, 3.5F), perlin(next(), size / 4, 3, 3.5F), size / 4F);
        return warp(height, next(), scaled(256), 1, 256 * SCALE);
    }

    public Noise hills() {
        Noise height = mul(perlin(next(), scaled(200), 3),
            alpha(billow(next(), scaled(400), 3, 2, 0.5F), 0.5F));
        height = warp(height, next(), 30, 3, 20);
        return warp(height, next(), scaled(400), 3, 200 * SCALE);
    }

    public Noise dales() {
        Noise low = mul(powCurve(billow(next(), scaled(300), 4, 4, 0.8F), 0.5F), 0.75F);
        Noise high = pow(billow(next(), scaled(350), 3, 4, 0.8F), 1.25F);
        Noise selector = map(clampNoise(perlin(next(), scaled(400), 1), 0.3F, 0.6F), 0, 1);
        Noise height = pow(blend(selector, low, high, 0.4F, 0.75F), 1.125F);
        return warp(height, next(), scaled(300), 1, 100 * SCALE);
    }

    /** Des plateaux coupés de vallées. */
    public Noise plateau() {
        Noise valley = invert(ridge(next(), scaled(500), 1));
        valley = warp(valley, next(), scaled(100), 1, 150 * SCALE);
        valley = warp(valley, next(), 20, 1, 15);
        Noise top = ridge(next(), scaled(150), 3, 2.45F, 0.975F);
        top = warp(top, next(), scaled(300), 1, 150 * SCALE);
        top = mul(warp(top, next(), 40, 2, 20), 0.15F);
        top = mul(top, map(clampNoise(valley, 0.02F, 0.1F), 0, 1));
        Noise surface = warp(mul(perlin(next(), 20, 3), 0.05F), next(), 40, 2, 20);
        Noise swell = add(mul(cubic(next(), scaled(500), 1), 0.6F), constant(0.3F));
        Noise base = add(mul(valley, swell), top);
        return add(terrace(base, 0.9F, 0.15F, 0.35F, 0.4F, 4), surface);
    }

    /** Des chaînes aux flancs ravinés. */
    public Noise mountains() {
        Noise height = ridge(next(), scaled(410), 4, 2.35F, 1.15F);
        height = mul(height, alpha(perlin(next(), 24, 4), 0.075F));
        height = warp(height, next(), scaled(350), 1, 150 * SCALE);
        return gullies(height, next(), 2, 0.65F, 128 * SCALE);
    }

    /** Des buttes aux bancs de roche apparents. */
    public Noise torridonian() {
        Noise plains = warp(perlin(next(), scaled(100), 3), next(), scaled(300), 1, 150 * SCALE);
        plains = mul(warp(plains, next(), 20, 1, 40), 0.15F);
        Noise hills = warp(perlin(next(), scaled(150), 4), next(), scaled(300), 1, 200 * SCALE);
        hills = boost(warp(hills, next(), 20, 2, 20));
        Noise mask = add(mul(perlin(next(), scaled(200), 1), 0.5F), constant(0.5F));
        Noise blend = blend(perlin(next(), scaled(200), 3), plains, hills, 0.6F, 0.6F);
        return boost(strata(blend, mul(perlin(next(), scaled(120), 1), 0.25F), mask, 0.5F, 0, 0.3F, 6));
    }

    /** Le pied raviné d'un volcan. */
    public Noise lowlands() {
        return warp(ridge(next(), scaled(150), 3), next(), 30, 1, 30);
    }

    /** Le tracé des vallées : 1 au fond, puis de moins en moins à mesure qu'on s'en éloigne. */
    public Noise valleys() {
        return warp(warp(ridge(next(), scaled(430), 1), next(), scaled(170), 1, 110 * SCALE), next(), 22, 1, 12);
    }

    /** Des dunes : un long dos, puis une crête vive, par paquets. */
    public Noise dunes() {
        Noise crests = powCurve(warp(ridge(next(), 105, 1), next(), 90, 1, 50), 1.5F);
        return mul(crests, map(clampNoise(perlin(next(), 150, 1), 0.4F, 0.65F), 0, 1));
    }

    /** De grands plateaux au bord découpé. */
    public Noise tables() {
        return warp(warp(perlin(next(), scaled(190), 2), next(), 70, 1, 40), next(), 18, 2, 10);
    }

    /** Des pains de sucre : presque rien entre eux, puis une paroi. */
    public Noise towers() {
        return warp(perlin(next(), 78, 2), next(), 26, 2, 18);
    }
}
