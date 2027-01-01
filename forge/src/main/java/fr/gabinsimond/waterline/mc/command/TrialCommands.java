package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.HullGrid;
import fr.gabinsimond.waterline.core.Plane;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.ship.HullModel;
import fr.gabinsimond.waterline.mc.ship.NavalDamageAttachment;
import fr.gabinsimond.waterline.mc.shipyard.Shipyard;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * {@code /naval banc} : lancer un navire, le charger, le barrer et le trouer sans joueur, pour mesurer sa marche et
 * son naufrage toujours de la même façon. Voir {@code scripts/essai_equilibre.py}.
 */
final class TrialCommands {

    /** En dessous, ce n'est pas une cale. */
    private static final double HOLD = 8;

    private TrialCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> bench() {
        return Commands.literal("banc")
            .then(Commands.literal("lancer").then(Commands.argument("plan", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Shipyard.trials(), builder))
                .executes(ctx -> launch(ctx.getSource(), StringArgumentType.getString(ctx, "plan")))))
            .then(Commands.literal("barre").then(ship()
                .then(Commands.argument("degres", DoubleArgumentType.doubleArg(-45, 45)).executes(ctx ->
                    steer(ctx.getSource(), LongArgumentType.getLong(ctx, "navire"),
                        DoubleArgumentType.getDouble(ctx, "degres"))))))
            .then(Commands.literal("caisses").then(ship().then(count().executes(ctx ->
                load(ctx.getSource(), LongArgumentType.getLong(ctx, "navire"),
                    IntegerArgumentType.getInteger(ctx, "combien"))))))
            .then(Commands.literal("trous").then(ship().then(count().executes(ctx ->
                hole(ctx.getSource(), LongArgumentType.getLong(ctx, "navire"),
                    IntegerArgumentType.getInteger(ctx, "combien"))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Long> ship() {
        return Commands.argument("navire", LongArgumentType.longArg());
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> count() {
        return Commands.argument("combien", IntegerArgumentType.integer(1, 2000));
    }

    private static int say(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int fail(CommandSourceStack source, String text) {
        source.sendFailure(Component.literal(text));
        return 0;
    }

    /** Toile hissée, sans ancre : il part aussitôt, du côté où regarde la commande. */
    private static int launch(CommandSourceStack source, String plan) {
        return Shipyard.trial(source.getLevel(), plan, source.getPosition().x, source.getPosition().z,
                Direction.fromYRot(source.getRotation().y))
            .map(ship -> {
                var yard = ship.getShipAABB();
                // Sans joueur, ses tronçons ne restent en mémoire que si on les y force.
                return say(source, "navire " + ship.getId() + " lancé, chantier " + yard.minX() + " " + yard.minY() + " "
                    + yard.minZ() + " " + yard.maxX() + " " + yard.maxY() + " " + yard.maxZ());
            })
            .orElseGet(() -> fail(source, "pas de plan « " + plan + " », ou pas assez d'eau libre"));
    }

    private static int steer(CommandSourceStack source, long id, double degrees) {
        LoadedServerShip ship = NavalCommands.byId(source.getLevel(), id);
        if (ship == null) {
            return fail(source, "navire " + id + " introuvable");
        }
        ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new).setRudderAngle(Math.toRadians(degrees));
        return say(source, "barre à " + degrees + "°");
    }

    /** La coque du navire telle que calculée, ou {@code null}. */
    private static HullModel model(ServerLevel level, long id) {
        LoadedServerShip ship = NavalCommands.byId(level, id);
        NavalDamageAttachment hull = ship == null ? null : ship.getAttachment(NavalDamageAttachment.class);
        return hull == null || hull.seaPlane() == null ? null : hull.model();
    }

    /** Des caisses au fond des cales, réparties sur toute la longueur. */
    private static int load(CommandSourceStack source, long id, int wanted) {
        ServerLevel level = source.getLevel();
        HullModel model = model(level, id);
        if (model == null) {
            return fail(source, "coque pas encore calculée");
        }
        HullGrid grid = model.grid();
        List<BlockPos> room = new ArrayList<>();
        for (Compartment hold : model.compartments()) {
            if (hold.volume() >= HOLD) {
                for (int cell : hold.voxels()) {
                    room.add(new BlockPos(grid.xOf(cell), grid.yOf(cell), grid.zOf(cell)));
                }
            }
        }
        room.removeIf(pos -> !level.getBlockState(pos).isAir());
        int middle = grid.originZ() + grid.sizeZ() / 2;
        room.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY())
            .thenComparingInt(pos -> Math.abs(pos.getZ() - middle)).thenComparing(pos -> pos));
        int stowed = Math.min(wanted, room.size());
        for (BlockPos pos : room.subList(0, stowed)) {
            level.setBlock(pos, PortRegistry.CRATE.get().defaultBlockState(), Block.UPDATE_ALL);
        }
        return say(source, stowed + " caisses à bord, " + room.size() + " places en cale");
    }

    /** Des trous d'un bloc dans le bordé, un à deux blocs sous l'eau, répartis entre les cales puis sur leur longueur. */
    private static int hole(CommandSourceStack source, long id, int wanted) {
        ServerLevel level = source.getLevel();
        HullModel model = model(level, id);
        if (model == null) {
            return fail(source, "coque pas encore calculée");
        }
        Plane sea = NavalCommands.byId(level, id).getAttachment(NavalDamageAttachment.class).seaPlane();
        HullGrid grid = model.grid();
        Set<BlockPos> inside = new HashSet<>();
        List<List<BlockPos>> flanks = new ArrayList<>();
        List<Compartment> holds = model.compartments().stream().filter(hold -> hold.volume() >= HOLD)
            .sorted(Comparator.comparingDouble(Compartment::volume).reversed()).toList();
        for (Compartment hold : holds) {
            for (int cell : hold.voxels()) {
                inside.add(new BlockPos(grid.xOf(cell), grid.yOf(cell), grid.zOf(cell)));
            }
        }
        for (Compartment hold : holds) {
            List<BlockPos> flank = new ArrayList<>();
            for (int cell : hold.voxels()) {
                BlockPos air = new BlockPos(grid.xOf(cell), grid.yOf(cell), grid.zOf(cell));
                double depth = -sea.signedDistance(air.getX() + 0.5, air.getY() + 0.5, air.getZ() + 0.5);
                if (depth < 1 || depth > 2) {
                    continue;
                }
                for (Direction side : List.of(Direction.EAST, Direction.WEST)) {
                    BlockPos plank = air.relative(side);
                    BlockPos beyond = plank.relative(side);
                    if (!inside.contains(plank) && !inside.contains(beyond)
                            && !level.getBlockState(plank).isAir() && level.getBlockState(beyond).isAir()) {
                        flank.add(plank);
                    }
                }
            }
            flank.sort(Comparator.comparingInt((BlockPos pos) -> pos.getZ()).thenComparing(pos -> pos));
            if (!flank.isEmpty()) {
                flanks.add(flank);
            }
        }
        if (flanks.isEmpty()) {
            return fail(source, "aucun bordé à percer sous l'eau");
        }
        StringBuilder where = new StringBuilder();
        int made = 0;
        for (int i = 0; i < wanted; i++) {
            List<BlockPos> flank = flanks.get(i % flanks.size());
            int turn = i / flanks.size();
            int turns = (wanted + flanks.size() - 1) / flanks.size();
            BlockPos plank = flank.get((int) ((turn + 0.5) / turns * flank.size()));
            if (!level.getBlockState(plank).isAir()) {
                level.setBlock(plank, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                where.append(' ').append(plank.getX()).append(',').append(plank.getY()).append(',').append(plank.getZ());
                made++;
            }
        }
        return say(source, made + " trous dans " + Math.min(wanted, flanks.size()) + " cales :" + where);
    }
}
