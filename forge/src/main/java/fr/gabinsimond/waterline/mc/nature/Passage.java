package fr.gabinsimond.waterline.mc.nature;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les bêtes de passage : oiseaux des ports, singes des jungles, tortues géantes, dauphins et baleine au large. Elles
 * viennent près des joueurs et s'effacent derrière eux : un monde déjà bâti les reçoit aussi, et rien ne s'accumule.
 * Celles d'Alex's Mobs ne viennent que s'il est installé.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Passage {

    static final String TAG = "waterline_passage";
    private static final int EVERY = 10 * 20;
    private static final int ROUNDS_PER_MINUTE = 60 * 20 / EVERY;

    private static final ResourceLocation GULL = new ResourceLocation("alexsmobs", "seagull");
    private static final ResourceLocation MONKEY = new ResourceLocation("alexsmobs", "capuchin_monkey");

    /** Autour d'un tableau de port, en blocs. */
    private static final int HARBOUR = 110;
    /** Plus loin que ça de tout joueur, une bête de passage s'en va. */
    private static final double GONE = 112;
    private static final int POD = 4;
    private static final double ALONE = 140;

    private Passage() {}

    // ------------------------------------------------------------------ venir

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || (player.tickCount + player.getId()) % EVERY != EVERY / 2 || player.isSpectator()
                || player.serverLevel().dimension() != Level.OVERWORLD
                || !player.serverLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        RandomSource dice = level.getRandom();
        Ports.nearest(player).map(Ports.Desk::board)
            .filter(board -> board.closerToCenterThan(player.position(), HARBOUR))
            .ifPresentOrElse(board -> birds(level, board, dice), () -> beasts(level, player, dice));
        escort(level, player, dice);
    }

    private static void birds(ServerLevel level, BlockPos board, RandomSource dice) {
        kind(GULL).ifPresent(gull -> flock(level, board, dice, gull, NatureSettings.GULLS.get(), 9));
        flock(level, board, dice, EntityType.PARROT, NatureSettings.PARROTS.get(), 1);
    }

    /** Deux de plus à chaque fois, jusqu'au compte. */
    private static void flock(ServerLevel level, BlockPos board, RandomSource dice, EntityType<?> bird, int most, int up) {
        int missing = most - count(level, board, bird, HARBOUR);
        for (int i = Math.min(2, missing); i > 0; i--) {
            BlockPos at = surface(level, board.getX() + dice.nextInt(61) - 30, board.getZ() + dice.nextInt(61) - 30);
            if (at != null) {
                put(level, bird, at.above(up));
            }
        }
    }

    private static void beasts(ServerLevel level, ServerPlayer player, RandomSource dice) {
        if (StartIsle.holds(level, player.blockPosition())) {
            return;
        }
        double way = dice.nextDouble() * 2 * Math.PI;
        double far = 24 + dice.nextInt(28);
        BlockPos at = surface(level, Mth.floor(player.getX() + far * Math.sin(way)), Mth.floor(player.getZ() + far * Math.cos(way)));
        if (at == null || !level.getFluidState(at.below()).isEmpty()) {
            return;
        }
        Holder<Biome> biome = level.getBiome(at);
        BlockState ground = level.getBlockState(at.below());
        boolean soil = ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND);
        if (biome.is(BiomeTags.IS_JUNGLE) && dice.nextInt(3) == 0) {
            kind(MONKEY).ifPresent(monkey -> {
                int missing = NatureSettings.MONKEYS.get() - count(level, player.blockPosition(), monkey, 72);
                for (int i = Math.min(3, missing); i > 0; i--) {
                    put(level, monkey, at);
                }
            });
        }
        boolean warm = biome.is(BiomeTags.IS_JUNGLE) || biome.is(BiomeTags.IS_SAVANNA) || biome.is(Biomes.BEACH);
        if (soil && warm && at.getY() < level.getSeaLevel() + 24 && dice.nextInt(3) == 0
                && count(level, player.blockPosition(), NatureRegistry.TORTOISE.get(), 90) < NatureSettings.TORTOISES.get()) {
            put(level, NatureRegistry.TORTOISE.get(), at);
        }
    }

    // ------------------------------------------------------------------ suivre un navire

    private static void escort(ServerLevel level, ServerPlayer player, RandomSource dice) {
        boolean pod = dice.nextInt(100 * ROUNDS_PER_MINUTE) < NatureSettings.DOLPHINS.get();
        boolean whale = dice.nextInt(100 * ROUNDS_PER_MINUTE) < NatureSettings.WHALES.get();
        if (pod || whale) {
            Voyages.under(player).flatMap(ship -> Wake.of(level, ship.getId())).filter(Wake::underway).ifPresent(wake -> {
                if (pod) {
                    dolphins(level, wake, dice);
                }
                if (whale) {
                    whale(level, player, wake, dice);
                }
            });
        }
    }

    /** Vrai si un banc rejoint ce navire. */
    static boolean dolphins(ServerLevel level, Wake wake, RandomSource dice) {
        double[] at = wake.station(-6, (dice.nextBoolean() ? 1 : -1) * (wake.halfBeam() + 12));
        BlockPos spot = BlockPos.containing(at[0], level.getSeaLevel() - 3, at[1]);
        if (Wake.depth(level, at[0], at[1]) < 7 || count(level, spot, EntityType.DOLPHIN, 64) >= POD) {
            return false;
        }
        for (int i = 0; i < POD; i++) {
            put(level, EntityType.DOLPHIN, spot.offset(dice.nextInt(5) - 2, 0, dice.nextInt(5) - 2));
        }
        return true;
    }

    /** Vrai si une baleine se met à suivre ce navire. Une seule à la fois dans un coin de mer. */
    static boolean whale(ServerLevel level, ServerPlayer player, Wake wake, RandomSource dice) {
        int side = dice.nextBoolean() ? 1 : -1;
        for (int bord : new int[] {side, -side}) {
            double[] at = wake.station(-22, bord * (wake.halfBeam() + 24));
            double[] ahead = wake.station(70, bord * (wake.halfBeam() + 20));
            BlockPos spot = BlockPos.containing(at[0], level.getSeaLevel() - 10, at[1]);
            if (Wake.depth(level, at[0], at[1]) < 15 || Wake.depth(level, ahead[0], ahead[1]) < 15
                    || count(level, spot, NatureRegistry.HUMPBACK.get(), ALONE) > 0) {
                continue;
            }
            Humpback one = NatureRegistry.HUMPBACK.get().create(level);
            if (one == null) {
                return false;
            }
            one.moveTo(at[0], level.getSeaLevel() - 10, at[1]);
            one.follow(wake, bord, NatureSettings.MINUTES.get() * 1200);
            level.addFreshEntity(one);
            player.displayClientMessage(Component.literal("Une baleine suit le navire, par "
                + (bord > 0 ? "tribord." : "bâbord.")).withStyle(ChatFormatting.AQUA), true);
            return true;
        }
        return false;
    }

    /** Pour l'essai et les animateurs : {@code /naval escorte dauphins|baleine [joueur]}. */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        var order = Commands.literal("escorte");
        for (String who : List.of("dauphins", "baleine")) {
            order.then(Commands.literal(who)
                .executes(context -> order(context.getSource(), who, context.getSource().getPlayerOrException()))
                .then(Commands.argument("joueur", EntityArgument.player())
                    .executes(context -> order(context.getSource(), who, EntityArgument.getPlayer(context, "joueur")))));
        }
        event.getDispatcher().register(Commands.literal("naval")
            .then(order.requires(source -> source.hasPermission(2))));
    }

    private static int order(CommandSourceStack source, String who, ServerPlayer player) {
        if (!call(player, who.equals("baleine"))) {
            source.sendFailure(Component.literal("pas ici : il faut un navire en route, et assez d'eau autour"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("escorte appelée : " + who), true);
        return 1;
    }

    private static boolean call(ServerPlayer player, boolean whale) {
        ServerLevel level = player.serverLevel();
        return Voyages.under(player).flatMap(ship -> Wake.of(level, ship.getId())).filter(Wake::underway)
            .filter(wake -> whale ? whale(level, player, wake, level.getRandom()) : dolphins(level, wake, level.getRandom()))
            .isPresent();
    }

    /** Tout dauphin sait suivre un navire, d'où qu'il vienne. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof Dolphin dolphin) {
            dolphin.goalSelector.addGoal(1, new BowRide(dolphin));
        }
    }

    // ------------------------------------------------------------------ repartir

    /** Apprivoisée, nommée ou en laisse, elle est à quelqu'un : elle reste. */
    @SubscribeEvent
    public static void onDespawn(MobSpawnEvent.AllowDespawn event) {
        Mob mob = (Mob) event.getEntity();
        if (mob.getTags().contains(TAG) && !mob.hasCustomName() && !mob.isLeashed() && !mob.isPassenger()
                && !(mob instanceof TamableAnimal pet && pet.isTame())
                && mob.level().getNearestPlayer(mob, GONE) == null) {
            event.setResult(Event.Result.ALLOW);
        }
    }

    // ------------------------------------------------------------------ outils

    private static Optional<EntityType<?>> kind(ResourceLocation id) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(id);
    }

    private static int count(ServerLevel level, BlockPos around, EntityType<?> kind, double reach) {
        return level.getEntitiesOfClass(Entity.class, new AABB(around).inflate(reach), one -> one.getType() == kind).size();
    }

    private static BlockPos surface(ServerLevel level, int x, int z) {
        BlockPos at = new BlockPos(x, level.getSeaLevel(), z);
        return level.isPositionEntityTicking(at) ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at) : null;
    }

    private static void put(ServerLevel level, EntityType<?> kind, BlockPos at) {
        Entity one = kind.spawn(level, at, MobSpawnType.NATURAL);
        if (one != null) {
            one.addTag(TAG);
        }
    }
}
