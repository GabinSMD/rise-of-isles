package fr.gabinsimond.waterline.mc.client.wind;

import fr.gabinsimond.waterline.core.sea.Wind;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.ClientSettings;
import fr.gabinsimond.waterline.mc.client.season.Breeze;
import fr.gabinsimond.waterline.mc.net.WindView;
import fr.gabinsimond.waterline.mc.sea.SeaRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.world.RaycastUtilsKt;

/** Le vent qu'on voit passer : des traînées au-dessus de l'eau, et des embruns quand il force. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class WindOnSea {

    private static final double REACH = 34;

    /** Sous un pont, rien ne passe à moins de tant de blocs. */
    private static final double ROOM = 12;

    /** Une bonne brise, en blocs par tick. */
    private static final double SPEED = 0.28;

    /** À partir de cette force, le vent arrache l'eau des crêtes. */
    private static final double TEARING = 1.15;

    private static boolean indoors;

    private WindOnSea() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        double share = ClientSettings.GUSTS.get() / 100.0;
        if (event.phase != TickEvent.Phase.END || level == null || minecraft.isPaused() || share == 0
                || Breeze.told() == null || level.dimension() != Level.OVERWORLD) {
            return;
        }
        Vec3 eye = minecraft.gameRenderer.getMainCamera().getPosition();
        if (level.getGameTime() % 10 == 0) {
            indoors = RaycastUtilsKt.clipIncludeShips(level, new ClipContext(eye, eye.add(0, 16, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, minecraft.player)).getType() != HitResult.Type.MISS;
        }
        Wind wind = Breeze.now();
        RandomSource random = level.random;
        for (int i = times(random, share * (1.1 * wind.force() * wind.force() + 1.8 * Breeze.storm())); i > 0; i--) {
            // Un peu au vent de l'œil : la traînée passe devant lui.
            Vec3 at = around(random, eye.add(-8 * wind.east(), 0, -8 * wind.south()));
            double low = level.getSeaLevel() + 0.6;
            double y = Math.max(low, eye.y - 5) + random.nextDouble() * 13;
            fly(level, SeaRegistry.GUST.get(), eye, at.x, y, at.z, wind.east(), 0, wind.south(),
                SPEED * wind.force() * (0.8 + 0.4 * random.nextDouble()));
        }
        for (int i = times(random, share * 40 * Math.max(0, wind.force() - TEARING)); i > 0; i--) {
            Vec3 at = around(random, eye);
            fly(level, SeaRegistry.SPRAY.get(), eye, at.x, level.getSeaLevel(), at.z, wind.east(),
                0.1 + 0.2 * random.nextDouble(), wind.south(), SPEED * wind.force() * (0.4 + 0.6 * random.nextDouble()));
        }
        bow(level, eye, wind, share);
    }

    /** L'eau que fend l'étrave du navire où l'on est, rabattue par le vent. */
    private static void bow(ClientLevel level, Vec3 eye, Wind wind, double share) {
        WindView told = Breeze.told();
        Ship ship = WindDial.ship(level, told);
        AABBic hull = ship == null ? null : ship.getShipAABB();
        if (hull == null) {
            return;
        }
        double speed = ship.getVelocity().length();
        RandomSource random = level.random;
        for (int i = times(random, share * Math.max(0, speed - 1.5) * (1 + 3 * Breeze.storm())); i > 0; i--) {
            double side = random.nextBoolean() ? 0.5 : -0.5;
            double along = 0.3 + 0.12 * random.nextDouble();
            int x = told.bow().x();
            int z = told.bow().z();
            double wide = hull.maxX() - hull.minX();
            double deep = hull.maxZ() - hull.minZ();
            Vector3d at = ship.getTransform().getShipToWorld().transformPosition(new Vector3d(
                (hull.minX() + hull.maxX()) / 2.0 + wide * (x * along - z * side),
                (hull.minY() + hull.maxY()) / 2.0,
                (hull.minZ() + hull.maxZ()) / 2.0 + deep * (z * along + x * side)));
            fly(level, SeaRegistry.SPRAY.get(), eye, at.x, level.getSeaLevel(), at.z, wind.east(),
                0.1 + 0.05 * speed * random.nextDouble(), wind.south(), SPEED * wind.force() * 0.5 * random.nextDouble());
        }
    }

    private static void fly(ClientLevel level, ParticleOptions kind, Vec3 eye, double x, double y, double z,
                            double east, double up, double south, double speed) {
        if (indoors && Math.hypot(x - eye.x, z - eye.z) < ROOM) {
            return;
        }
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, BlockPos.containing(x, y, z)).below();
        if (!level.getFluidState(top).isEmpty()) {
            level.addParticle(kind, x, y, z, east * speed, up, south * speed);
        }
    }

    private static Vec3 around(RandomSource random, Vec3 eye) {
        double angle = random.nextDouble() * 2 * Math.PI;
        double far = 3 + (REACH - 3) * Math.sqrt(random.nextDouble());
        return new Vec3(eye.x + far * Math.cos(angle), eye.y, eye.z + far * Math.sin(angle));
    }

    /** « 0,3 par tick », c'est une fois sur trois. */
    private static int times(RandomSource random, double each) {
        return (int) (each + random.nextDouble());
    }

    /** Pas « Setup » : Forge confond deux classes du même paquet qui ont le même nom court et la même méthode. */
    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class GustSetup {

        private GustSetup() {}

        @SubscribeEvent
        static void particles(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(SeaRegistry.GUST.get(), sprites -> (kind, level, x, y, z, east, up, south) ->
                new Gust(level, x, y, z, east, south, sprites));
            event.registerSpriteSet(SeaRegistry.SPRAY.get(), sprites -> (kind, level, x, y, z, east, up, south) ->
                new Spray(level, x, y, z, east, up, south, sprites));
        }
    }
}
