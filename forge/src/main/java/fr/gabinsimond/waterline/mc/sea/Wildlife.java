package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les bêtes qu'on croise sans combat : crabes sur les plages, sirène au large. Le jeu compte ses créatures par
 * familles, et les chauves-souris des grottes prennent toutes les places de la leur : on pose donc les nôtres soi-même.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Wildlife {

    private static final int EVERY = 10 * 20;
    private static final int CRABS = 7;
    /** Une seule voix à la fois dans un coin de mer. */
    private static final double ALONE = 160;

    private Wildlife() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || (player.tickCount + player.getId()) % EVERY != 0 || player.isSpectator()
                || player.serverLevel().dimension() != Level.OVERWORLD
                || !player.serverLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        RandomSource dice = level.getRandom();
        if (count(level, player, ShoreCrab.class, 48) < CRABS) {
            crabs(level, player, dice);
        }
        if (dice.nextInt(600) < SeaSettings.SIREN_ODDS.get()) {
            siren(level, player, dice);
        }
    }

    private static int count(ServerLevel level, ServerPlayer player, Class<? extends Mob> kind, double around) {
        return level.getEntitiesOfClass(kind, new AABB(player.blockPosition()).inflate(around)).size();
    }

    /** La surface à tant de blocs du joueur, d'un côté pris au hasard ; rien si l'endroit n'est pas chargé. */
    private static BlockPos around(ServerLevel level, ServerPlayer player, RandomSource dice, int least, int most) {
        double way = dice.nextDouble() * 2 * Math.PI;
        double far = least + dice.nextInt(most - least);
        BlockPos at = BlockPos.containing(player.getX() + far * Math.sin(way), 0, player.getZ() + far * Math.cos(way));
        return level.isPositionEntityTicking(at)
            ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at) : null;
    }

    /** Pas sur l'île de départ : on y chasse d'autres crabes, pour les quêtes, et ceux-ci ne compteraient pas. */
    private static void crabs(ServerLevel level, ServerPlayer player, RandomSource dice) {
        for (int tries = 0; tries < 24; tries++) {
            BlockPos at = around(level, player, dice, 18, 42);
            if (at != null && beach(level, at) && !StartIsle.holds(level, at)) {
                for (int i = 1 + dice.nextInt(3); i > 0; i--) {
                    BlockPos one = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        at.offset(dice.nextInt(5) - 2, 0, dice.nextInt(5) - 2));
                    if (beach(level, one)) {
                        put(level, SeaRegistry.SHORE_CRAB.get(), one);
                    }
                }
                return;
            }
        }
    }

    /** Du sable au bord de l'eau, ou n'importe quel sol d'un rivage : beaucoup des nôtres sont de galets et de roche. */
    private static boolean beach(ServerLevel level, BlockPos at) {
        BlockState ground = level.getBlockState(at.below());
        return Math.abs(at.getY() - level.getSeaLevel()) < 5 && (ground.is(BlockTags.SAND)
            || ground.isSolidRender(level, at.below())
                && (level.getBiome(at).is(BiomeTags.IS_BEACH) || level.getBiome(at).is(Biomes.STONY_SHORE)));
    }

    private static void siren(ServerLevel level, ServerPlayer player, RandomSource dice) {
        BlockPos at = around(level, player, dice, 26, 40);
        if (at != null && at.getY() == level.getSeaLevel() && level.getFluidState(at.below(5)).is(FluidTags.WATER)
                && level.getFluidState(at.below()).is(FluidTags.WATER)
                && Voyages.awayFromPorts(level, at.getX(), at.getZ()) && count(level, player, Siren.class, ALONE) == 0) {
            put(level, SeaRegistry.SIREN.get(), at.below(3));
        }
    }

    private static void put(ServerLevel level, EntityType<? extends Mob> kind, BlockPos at) {
        kind.spawn(level, at, MobSpawnType.NATURAL);
    }
}
