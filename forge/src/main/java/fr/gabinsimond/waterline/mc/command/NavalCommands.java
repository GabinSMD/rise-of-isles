package fr.gabinsimond.waterline.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.HullGrid;
import fr.gabinsimond.waterline.core.SailingReading;
import fr.gabinsimond.waterline.core.SeaTrial;
import fr.gabinsimond.waterline.core.gunnery.GunSpec;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.mc.NavalTicker;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.sea.Lookout;
import fr.gabinsimond.waterline.mc.season.Liveries;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlock;
import fr.gabinsimond.waterline.mc.gunnery.CannonFiring;
import fr.gabinsimond.waterline.mc.gunnery.GunneryRegistry;
import fr.gabinsimond.waterline.mc.isle.Isles;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.rig.HelmAssembler;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.fluid.WaterlineFluids;
import fr.gabinsimond.waterline.mc.ship.HullModel;
import fr.gabinsimond.waterline.mc.ship.NavalDamageAttachment;
import fr.gabinsimond.waterline.mc.ship.SeaLevelSampler;
import fr.gabinsimond.waterline.mc.shipyard.Stalls;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import fr.gabinsimond.waterline.mc.town.Town;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/**
 * Outillage de diagnostic naval — la commande {@code /naval} de la spec §8.5.
 *
 * <p>Des sous-commandes conçues pour que l'essai en jeu soit <strong>reproductible sans
 * joueur</strong>, donc exécutable par RCON. Le protocole manuel demandait dix minutes de
 * construction : trop long pour être répété, donc jamais répété, donc inutile comme filet de
 * sécurité.
 *
 * <p>{@code debug} rend surtout la <strong>gîte en degrés</strong>. « Le navire penche-t-il ? »
 * est une question qu'on ne peut trancher qu'à l'œil ; « la gîte vaut 11,4° vers −x » se lit
 * dans un journal et se compare d'une exécution à l'autre.
 */
public final class NavalCommands {

    /** Au-delà, on considère que le joueur ne visait pas ce navire. */
    private static final double SEARCH_RADIUS = 64.0;

    /** Au-delà de tant de compartiments, {@code debug} tait les plus petits, en m³. */
    private static final int CROWDED = 20;
    private static final double SMALL = 5;

    private NavalCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var port = Commands.literal("port");
        for (Harbour harbour : Harbour.values()) {
            port.then(Commands.literal(harbour.id())
                .executes(ctx -> foundPort(ctx.getSource(), harbour)));
        }
        port.then(Commands.literal("batir").executes(ctx -> {
            int built = 0;
            for (Harbour harbour : Harbour.values()) {
                built += IsleCommands.report(ctx.getSource(), Town.build(ctx.getSource().getServer(), harbour, false));
            }
            return built;
        }));
        port.then(Commands.literal("rebatir")
            .executes(ctx -> {
                ctx.getSource().sendSuccess(() -> Component.literal("Les deux ports seront démontés puis rebâtis "
                    + "avec les bâtiments de cette version. Ce que des joueurs ont construit autour reste. Il n'y a pas "
                    + "de retour en arrière : sauvegardez le monde, puis lancez /naval port rebatir confirmer"), false);
                return 0;
            })
            .then(Commands.literal("confirmer").executes(ctx -> {
                int built = 0;
                for (Harbour harbour : Harbour.values()) {
                    built += IsleCommands.report(ctx.getSource(), Town.rebuild(ctx.getSource().getServer(), harbour));
                }
                return built;
            })));
        var start = Commands.literal("depart").then(Commands.literal("batir")
            .executes(ctx -> {
                ctx.getSource().sendSuccess(() -> Component.literal("L'île de départ sera posée en mer, entre les deux "
                    + "ports. Il n'y a pas de retour en arrière : sauvegardez le monde, puis lancez "
                    + "/naval depart batir confirmer"), false);
                return 0;
            })
            .then(Commands.literal("confirmer").executes(ctx -> IsleCommands.report(ctx.getSource(),
                StartIsle.build(ctx.getSource().getServer(), false)))));
        dispatcher.register(Commands.literal("naval")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("debug")
                .executes(ctx -> debug(ctx.getSource(), null))
                .then(Commands.argument("ship", LongArgumentType.longArg())
                    .executes(ctx -> debug(ctx.getSource(),
                        LongArgumentType.getLong(ctx, "ship")))))
            .then(Commands.literal("testhull")
                .executes(ctx -> testHull(ctx.getSource()))
                .then(Commands.literal("rigged")
                    .executes(ctx -> riggedTestHull(ctx.getSource())))
                .then(Commands.literal("mouillage")
                    .executes(ctx -> mooredTestHull(ctx.getSource(), false)))
                .then(Commands.literal("arme")
                    .executes(ctx -> mooredTestHull(ctx.getSource(), true)))
                .then(Commands.literal("canons")
                    .executes(ctx -> testGuns(ctx.getSource())))
                .then(Commands.literal("ports")
                    .executes(ctx -> testPorts(ctx.getSource()))))
            .then(port)
            .then(start)
            .then(Commands.literal("etal")
                .then(Commands.literal("poser").executes(ctx -> IsleCommands.report(ctx.getSource(),
                    Stalls.move(ctx.getSource().getLevel(), BlockPos.containing(ctx.getSource().getPosition()),
                        Direction.fromYRot(ctx.getSource().getRotation().y)))))
                .then(Commands.literal("retirer").executes(ctx -> IsleCommands.report(ctx.getSource(),
                    Stalls.remove(ctx.getSource().getLevel(), BlockPos.containing(ctx.getSource().getPosition()))))))
            .then(HandsCommands.trial())
            .then(HandsCommands.roll())
            .then(TrialCommands.bench())
            .then(Commands.literal("ile")
                .then(Commands.argument("id", StringArgumentType.word())
                    .then(Commands.argument("nom", StringArgumentType.greedyString())
                        .executes(ctx -> IsleCommands.report(ctx.getSource(), Isles.found(
                            ctx.getSource().getLevel(), StringArgumentType.getString(ctx, "id"),
                            StringArgumentType.getString(ctx, "nom"),
                            BlockPos.containing(ctx.getSource().getPosition())))))))
            .then(Commands.literal("bataille")
                .then(Commands.argument("id", StringArgumentType.word())
                    .executes(ctx -> IsleCommands.report(ctx.getSource(), Isles.hasten(
                        ctx.getSource().getServer(), StringArgumentType.getString(ctx, "id"))))))
            .then(Commands.literal("vue")
                .executes(ctx -> {
                    String told = Lookout.told(ctx.getSource().getPlayerOrException());
                    ctx.getSource().sendSuccess(() -> Component.literal(told), false);
                    return 1;
                }))
            .then(Commands.literal("couronner")
                .executes(ctx -> IsleCommands.report(ctx.getSource(),
                    Isles.crown(ctx.getSource().getServer()))))
            .then(Commands.literal("decouronner")
                .executes(ctx -> IsleCommands.report(ctx.getSource(),
                    Isles.uncrown(ctx.getSource().getServer()))))
            .then(Commands.literal("fire")
                .then(Commands.argument("from", Vec3Argument.vec3(false))
                    .then(Commands.argument("to", Vec3Argument.vec3(false))
                        .then(Commands.argument("charges",
                                IntegerArgumentType.integer(1, GunSpec.MAX_CHARGES))
                            .executes(ctx -> fire(ctx.getSource(),
                                Vec3Argument.getVec3(ctx, "from"), Vec3Argument.getVec3(ctx, "to"),
                                IntegerArgumentType.getInteger(ctx, "charges")))))))
            .then(Commands.literal("breach")
                .then(Commands.argument("ship", LongArgumentType.longArg())
                    .executes(ctx -> breach(ctx.getSource(),
                        LongArgumentType.getLong(ctx, "ship")))))
            .then(Commands.literal("disassemble")
                .then(Commands.argument("ship", LongArgumentType.longArg())
                    .executes(ctx -> disassemble(ctx.getSource(),
                        LongArgumentType.getLong(ctx, "ship")))))
            .then(Commands.literal("scuttle")
                .then(Commands.argument("ship", LongArgumentType.longArg())
                    .executes(ctx -> scuttle(ctx.getSource(),
                        LongArgumentType.getLong(ctx, "ship"))))));
    }

    // ------------------------------------------------------------------ debug

    private static int debug(CommandSourceStack source, Long shipId) {
        ServerLevel level = source.getLevel();
        LoadedServerShip ship = shipId != null ? byId(level, shipId) : nearest(source);
        if (ship == null) {
            reportNoShip(source, level);
            return 0;
        }

        source.sendSuccess(() -> Component.literal(
            "navire " + ship.getId() + " — gîte " + heelDescription(ship)), false);

        NavalDamageAttachment attachment = ship.getAttachment(NavalDamageAttachment.class);

        // Diagnostic : sans ces trois valeurs, un navire qui ne s'inonde pas ne dit pas
        // pourquoi — plan d'eau introuvable, drapeau jamais armé, ou balayage jamais déclenché
        // se ressemblent tous vus de l'extérieur.
        double sampled = SeaLevelSampler.sample(level, ship);
        AABBdc worldBox = ship.getWorldAABB();
        String diag = String.format(
            "  eau échantillonnée %s · plan d'eau %s · sale %s · coque monde y %.1f→%.1f · %s"
                + " · %s",
            Double.isNaN(sampled) ? "AUCUNE" : String.format("y=%.2f", sampled),
            attachment != null && attachment.seaPlane() != null ? "posé" : "ABSENT",
            attachment != null && attachment.gate().isDirty() ? "oui" : "non",
            worldBox == null ? Double.NaN : worldBox.minY(),
            worldBox == null ? Double.NaN : worldBox.maxY(),
            // Un navire statique ne bouge sous aucune force : sans cette mention, une coque
            // immobile ne dit pas si le modèle est faux ou si le corps est simplement figé.
            ship.isStatic() ? "STATIQUE" : "libre",
            clearanceUnderKeel(level, worldBox));
        source.sendSuccess(() -> Component.literal(diag), false);
        String trace = "  dernier plan d'eau : "
            + (attachment == null ? "pas d'attachment" : attachment.seaPlaneTrace());
        source.sendSuccess(() -> Component.literal(trace), false);

        // Quelle ligne de shipToWorld produit le y monde ? JOML nomme ses éléments en
        // colonnes : m10 est « colonne 1, ligne 0 ». Se tromper de convention donne une ligne
        // nulle, donc un plan d'eau refusé, donc aucune force appliquée — en silence.
        String forces = "  forces : "
            + (attachment == null ? "pas d'attachment" : attachment.forceTrace());
        source.sendSuccess(() -> Component.literal(forces), false);
        String paint = "  peintre : " + NavalTicker.paintTrace(ship.getId());
        source.sendSuccess(() -> Component.literal(paint), false);
        RigAttachment rigging = ship.getAttachment(RigAttachment.class);
        String rig = "  gréement : " + (rigging == null
            ? "aucun" : rigging.rig().panels().size() + " pan(s), "
                + rigging.rig().hoistedCount() + " hissé(s) · " + rigging.forceTrace());
        source.sendSuccess(() -> Component.literal(rig), false);
        Liveries.of(source.getServer()).worn(ship.getId()).ifPresent(livery -> source.sendSuccess(() ->
            Component.literal("  livrée : " + livery.reward().title() + ", saison " + livery.season()), false));
        String sailing = "  marche : " + sailingDescription(ship, rigging);
        source.sendSuccess(() -> Component.literal(sailing), false);

        HullModel model = attachment == null ? null : attachment.model();
        if (model == null) {
            source.sendSuccess(() -> Component.literal("  géométrie pas encore calculée"), false);
            return 1;
        }

        List<Compartment> comps = model.compartments();
        double[] water = attachment.waterSnapshot();
        source.sendSuccess(() -> Component.literal(
            "  génération " + model.generation() + ", " + comps.size()
                + " compartiment(s)"), false);

        for (int i = 0; i < comps.size(); i++) {
            Compartment c = comps.get(i);
            if (comps.size() > CROWDED && c.volume() < SMALL) {
                continue; // des recoins sous le gréement : cent lignes cacheraient les cales
            }
            double filled = i < water.length ? water[i] : 0.0;
            int percent = (int) Math.round(100.0 * filled / Math.max(1.0, c.volume()));
            String line = String.format(
                "  #%d point bas (%d,%d,%d) — %.0f m³, eau %.1f m³ (%d %%), %d brèche(s), "
                    + "%d bloc(s) peint(s)",
                i, c.sumpX(), c.sumpY(), c.sumpZ(), c.volume(), filled, percent,
                c.breaches().size(), paintedCells(source.getLevel(), model.grid(), c));
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    /**
     * Vitesse, cap, giration, voilure et barre sur une ligne : tout ce que l'essai de navigation
     * demande de consigner.
     */
    private static String sailingDescription(LoadedServerShip ship, RigAttachment rigging) {
        SailingReading reading = rigging == null ? null : rigging.sailing();
        if (reading == null) {
            return "aucun tick physique";
        }
        double rudder = Math.toDegrees(rigging.getRudderAngle());
        String side = rudder > 0.5 ? " tribord" : rudder < -0.5 ? " bâbord" : "";
        Vector3dc at = ship.getTransform().getPositionInWorld();
        return String.format("%s · voilure %.1f m² · barre %.0f°%s · à %s, %s%s",
            reading.describe(), rigging.rig().deployedArea(), Math.abs(rudder), side,
            Math.round(at.x() * 10) / 10.0, Math.round(at.z() * 10) / 10.0,
            // Un corps statique ne passe plus forcément par physTick : le relevé peut dater.
            ship.isStatic() ? " — à l'ancre, relevé d'avant le mouillage" : "");
    }

    /**
     * Supprime un navire et ses blocs, par identifiant.
     *
     * <p>La commande {@code /vs delete} de Valkyrien Skies attend un sélecteur qui exige un
     * contexte joueur : elle est inutilisable depuis la console ou RCON, alors que c'est
     * précisément là qu'on enchaîne les coques d'essai. Celle-ci prend un identifiant, celui
     * qu'affichent {@code /naval testhull} et {@code /naval debug}.
     */
    private static int scuttle(CommandSourceStack source, long shipId) {
        ServerLevel level = source.getLevel();
        LoadedServerShip ship = byId(level, shipId);
        if (ship == null) {
            source.sendFailure(Component.literal("aucun navire " + shipId + " dans ce monde"));
            return 0;
        }
        int removed = ShipAssembler.INSTANCE.deleteShip(level, ship, true, false); // sans rien lâcher : mille objets figeaient le serveur
        source.sendSuccess(() -> Component.literal(
            "navire " + shipId + " sabordé — " + removed + " bloc(s) retiré(s)"), true);
        return 1;
    }

    /** Rend un navire au monde, comme accroupi + clic droit sur la barre, mais sans joueur. */
    private static int disassemble(CommandSourceStack source, long shipId) {
        ServerLevel level = source.getLevel();
        LoadedServerShip ship = byId(level, shipId);
        if (ship == null) {
            source.sendFailure(Component.literal("aucun navire " + shipId + " dans ce monde"));
            return 0;
        }
        String refusal = HelmAssembler.disassemble(level, ship).orElse(null);
        if (refusal != null) {
            source.sendFailure(Component.literal(refusal));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("navire " + shipId + " désassemblé"), true);
        return 1;
    }

    /**
     * Hauteur d'eau libre sous la quille, en blocs.
     *
     * <p>Un navire posé sur le fond ne coule pas, ne gîte qu'à moitié et n'obéit à rien — et vu
     * du journal, il ressemble trait pour trait à un navire dont le modèle serait faux. La
     * question « reste-t-il de la place pour s'enfoncer ? » revenait à chaque essai ; elle se
     * mesure, alors autant la mesurer.
     *
     * <p>Cinq colonnes sondées — le centre et les quatre coins de l'emprise — et la plus faible
     * l'emporte : c'est le premier point qui touche qui décide.
     */
    private static String clearanceUnderKeel(ServerLevel level, AABBdc box) {
        if (box == null) {
            return "fond inconnu";
        }
        int keel = (int) Math.floor(box.minY());
        int worst = Integer.MAX_VALUE;
        double[][] columns = {
            {(box.minX() + box.maxX()) / 2, (box.minZ() + box.maxZ()) / 2},
            {box.minX(), box.minZ()}, {box.minX(), box.maxZ()},
            {box.maxX(), box.minZ()}, {box.maxX(), box.maxZ()}};

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (double[] column : columns) {
            int depth = 0;
            for (int y = keel - 1; y >= level.getMinBuildHeight(); y--) {
                cursor.set((int) Math.floor(column[0]), y, (int) Math.floor(column[1]));
                BlockState below = level.getBlockState(cursor);
                if (!below.isAir() && below.getFluidState().isEmpty()) {
                    break; // sol atteint
                }
                depth++;
            }
            worst = Math.min(worst, depth);
        }
        return worst <= 1 ? "POSÉ SUR LE FOND" : "fond à " + worst + " blocs sous la quille";
    }

    /**
     * Compte les blocs d'eau de cale réellement posés dans un compartiment.
     *
     * <p>C'est une lecture du monde, pas de l'état du peintre : demander au peintre ce qu'il a
     * peint ne prouverait rien, puisqu'il répondrait exactement ce qu'il croit avoir fait. Ce
     * compteur est le seul moyen de savoir si le pinceau touche vraiment la toile.
     */
    private static int paintedCells(ServerLevel level, HullGrid grid, Compartment compartment) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int found = 0;
        for (int cell : compartment.voxels()) {
            cursor.set(grid.xOf(cell), grid.yOf(cell), grid.zOf(cell));
            if (level.getBlockState(cursor).is(WaterlineFluids.BLOCK.get())) {
                found++;
            }
        }
        return found;
    }

    /**
     * Angle entre la verticale du navire et celle du monde, et direction du penchement.
     *
     * <p>C'est la mesure qui remplace « regarde s'il penche ». Un navire droit rend 0,0° ; une
     * cale noyée à bâbord doit produire un angle croissant vers les x négatifs.
     */
    private static String heelDescription(LoadedServerShip ship) {
        Quaterniondc rotation = ship.getTransform().getShipToWorldRotation();
        Vector3d up = rotation.transform(new Vector3d(0, 1, 0));

        double degrees = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, up.y))));
        if (degrees < 0.05) {
            return "0,0° (droit)";
        }
        // Le mât s'incline dans le sens (up.x, up.z) : le navire penche à l'opposé.
        String towards = Math.abs(up.x) >= Math.abs(up.z)
            ? (up.x > 0 ? "x−" : "x+")
            : (up.z > 0 ? "z−" : "z+");
        return String.format("%.1f° vers %s", degrees, towards);
    }

    // ------------------------------------------------------------------ testhull

    private static int testHull(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        Vec3 at = source.getPosition();
        int bx = (int) Math.floor(at.x);
        int by = (int) Math.floor(at.y);
        int bz = (int) Math.floor(at.z);

        // Un bassin, sans quoi il n'y a rien pour flotter.
        fill(level, bx, by - 8, bz, bx + 20, by - 1, bz + 20, Blocks.STONE);
        fill(level, bx + 1, by - 7, bz + 1, bx + 19, by - 2, bz + 19, Blocks.WATER);

        // La coque : 9 × 5 × 5, évidée, avec une cloison pleine au milieu.
        int x0 = bx + 6;
        int y0 = by - 4;
        int z0 = bz + 8;
        fill(level, x0, y0, z0, x0 + 8, y0 + 4, z0 + 4, Blocks.OAK_PLANKS);
        fill(level, x0 + 1, y0 + 1, z0 + 1, x0 + 7, y0 + 3, z0 + 3, Blocks.AIR);
        fill(level, x0 + 4, y0 + 1, z0 + 1, x0 + 4, y0 + 3, z0 + 3, Blocks.OAK_PLANKS);

        Set<BlockPos> hull = new HashSet<>();
        for (int x = x0; x <= x0 + 8; x++) {
            for (int y = y0; y <= y0 + 4; y++) {
                for (int z = z0; z <= z0 + 4; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.getBlockState(pos).isAir()) {
                        hull.add(pos);
                    }
                }
            }
        }
        if (hull.isEmpty()) {
            source.sendFailure(Component.literal("la coque n'a pas pu être bâtie"));
            return 0;
        }

        ServerShip ship = ShipAssembler.assembleToShip(level, hull, 1.0);
        if (ship == null) {
            source.sendFailure(Component.literal("l'assemblage a échoué"));
            return 0;
        }

        long id = ship.getId();
        int blocks = hull.size();
        source.sendSuccess(() -> Component.literal(
            "coque d'essai assemblée — navire " + id + ", " + blocks + " blocs, "
                + "deux cales de 3×3×3 attendues"), false);
        return 1;
    }

    /**
     * Creuse un bassin profond vers le nord et y lance un navire gréé, prêt à hisser.
     *
     * <p>La géométrie vient entièrement de {@link SeaTrial}, où sa flottaison et sa stabilité
     * sont prouvées sans le jeu. Ici, on ne fait que poser.
     */
    private static int riggedTestHull(CommandSourceStack source) {
        return riggedTestHull(source, false);
    }

    private static int riggedTestHull(CommandSourceStack source, boolean armed) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition());
        SeaTrial.Layout plan = SeaTrial.at(at.getX(), at.getY(), at.getZ());
        if (plan.stone().minY() < level.getMinBuildHeight()
                || plan.headroom().maxY() >= level.getMaxBuildHeight()) {
            source.sendFailure(Component.literal(
                "pas la place : le bassin irait de y=" + plan.stone().minY() + " à y="
                    + plan.headroom().maxY()));
            return 0;
        }

        fill(level, plan.stone(), Blocks.STONE);
        fill(level, plan.water(), Blocks.WATER);
        fill(level, plan.headroom(), Blocks.AIR);
        // La carène est creusée à sec avant d'être bâtie : ses cales doivent naître vides.
        fill(level, plan.berth(), Blocks.AIR);

        ServerShip ship = build(level, plan, 0, armed);
        if (ship == null) {
            source.sendFailure(Component.literal("l'assemblage a échoué"));
            return 0;
        }

        long id = ship.getId();
        if (source.getPlayer() != null) {
            CrewLedger.of(level.getServer()).take(id, source.getPlayer().getUUID());
        }
        source.sendSuccess(() -> Component.literal(
            "navire gréé " + id + " lancé, étrave au nord — " + plan.ship().size() + " blocs, "
                + "bassin de " + plan.water().sizeX() + "×" + plan.water().sizeZ() + " sur "
                + plan.water().sizeY() + " de fond. Clic droit sur la vergue pour hisser."),
            false);
        return 1;
    }

    /**
     * Le même navire, mis à l'eau en pleine mer ou au port, sans creuser de bassin : centré sur la
     * commande, l'étrave du côté où elle regarde.
     */
    private static int mooredTestHull(CommandSourceStack source, boolean armed) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getSeaLevel());
        Direction ahead = Direction.fromYRot(source.getRotation().y);
        Rotation turn = Arrays.stream(Rotation.values())
            .filter(rotation -> rotation.rotate(Direction.NORTH) == ahead).findFirst().orElseThrow();
        SeaTrial.Layout plan = SeaTrial.at(0, 0, SeaTrial.LENGTH - 3);
        UnaryOperator<BlockPos> berthed = pos -> at.offset(pos.rotate(turn));
        SeaTrial.Box berth = plan.berth();
        for (BlockPos pos : BlockPos.betweenClosed(berth.minX() - 1, berth.minY() - 1, berth.minZ() - 1,
                berth.maxX() + 1, berth.maxY(), berth.maxZ() + 1)) {
            BlockPos spot = berthed.apply(pos);
            if (!level.getFluidState(spot).is(FluidTags.WATER)) {
                source.sendFailure(Component.literal("pas assez d'eau libre ici, en "
                    + spot.toShortString()));
                return 0;
            }
        }
        ServerShip ship = build(level, plan, berthed, turn, armed);
        if (ship == null) {
            source.sendFailure(Component.literal("l'assemblage a échoué"));
            return 0;
        }
        if (source.getPlayer() != null) {
            CrewLedger.of(level.getServer()).take(ship.getId(), source.getPlayer().getUUID());
        }
        source.sendSuccess(() -> Component.literal(
            "navire gréé " + ship.getId() + " mouillé"), false);
        return 1;
    }

    /**
     * Bâtit puis assemble le navire du plan, décalé de {@code aside} blocs vers l'est.
     *
     * @param armed deux canons, un par bord, et une pompe au-dessus de la cale arrière
     */
    private static ServerShip build(ServerLevel level, SeaTrial.Layout plan, int aside,
                                    boolean armed) {
        return build(level, plan, pos -> pos.east(aside), Rotation.NONE, armed);
    }

    /**
     * @param berthed d'une case du plan à sa place dans le monde
     * @param turn    le quart de tour que {@code berthed} fait faire au plan
     */
    private static ServerShip build(ServerLevel level, SeaTrial.Layout plan,
                                    UnaryOperator<BlockPos> berthed, Rotation turn, boolean armed) {
        SeaTrial.Box berth = plan.berth();
        BlockPos from = berthed.apply(new BlockPos(berth.minX(), berth.minY(), berth.minZ()));
        BlockPos to = berthed.apply(new BlockPos(berth.maxX(), berth.maxY(), berth.maxZ()));
        fill(level, from, to, Blocks.AIR);
        Map<BlockPos, BlockState> parts = new HashMap<>();
        for (SeaTrial.Cell cell : plan.ship()) {
            parts.put(new BlockPos(cell.x(), cell.y(), cell.z()), stateOf(cell.part()));
        }
        if (armed) {
            BlockPos waist = new BlockPos(berth.minX() + SeaTrial.BEAM / 2,
                berth.minY() + SeaTrial.HULL_HEIGHT, berth.minZ() + 9);
            BlockState cannon = GunneryRegistry.CANNON.get().defaultBlockState();
            for (Direction side : List.of(Direction.EAST, Direction.WEST)) {
                parts.put(waist.relative(side, 3), cannon.setValue(CannonBlock.FACING, side));
            }
            parts.put(waist.offset(2, 0, -2), GunneryRegistry.PUMP.get().defaultBlockState());
        }
        Set<BlockPos> hull = new HashSet<>();
        parts.forEach((cell, state) -> {
            BlockPos pos = berthed.apply(cell);
            level.setBlock(pos, state.rotate(level, pos, turn), Block.UPDATE_CLIENTS);
            hull.add(pos);
        });
        ServerShip ship = ShipAssembler.assembleToShip(level, hull, 1.0);
        // Le navire est parti dans son chantier et laisse un trou d'air à sa place. Rien ne
        // garantit que l'eau voisine le comble, et c'est là que se mesure le plan d'eau.
        fill(level, from, to, Blocks.WATER);
        return ship;
    }

    /** Un navire armé, une cible sans maître par son travers, et de quoi tirer. */
    private static int testGuns(CommandSourceStack source) {
        if (riggedTestHull(source, true) == 0) {
            return 0;
        }
        BlockPos at = BlockPos.containing(source.getPosition());
        ServerShip target = build(source.getLevel(),
            SeaTrial.at(at.getX(), at.getY(), at.getZ()), 17, false);
        if (target == null) {
            source.sendFailure(Component.literal("l'assemblage de la cible a échoué"));
            return 0;
        }
        if (source.getPlayer() != null) {
            Goods.give(source.getPlayer(), new ItemStack(GunneryRegistry.POWDER.get(), 16));
            Goods.give(source.getPlayer(), new ItemStack(GunneryRegistry.SHOT.get(), 16));
            Goods.give(source.getPlayer(), new ItemStack(Blocks.OAK_PLANKS, 32));
        }
        long id = target.getId();
        source.sendSuccess(() -> Component.literal("cible " + id + " à l'est. Canon : gargousse, "
            + "boulet, puis main vide pour s'asseoir ; clic gauche pour tirer."), false);
        return 1;
    }

    /** Un tir sans pièce ni canonnier, de la console aussi. */
    private static int fire(CommandSourceStack source, Vec3 from, Vec3 to, int charges) {
        if (from.distanceToSqr(to) < 0.01) {
            source.sendFailure(Component.literal("visez ailleurs que la bouche"));
            return 0;
        }
        CannonFiring.fire(source.getLevel(), from, to.subtract(from).normalize(), charges,
            source.getEntity());
        source.sendSuccess(() -> Component.literal("feu, " + charges + " gargousse(s)"), true);
        return 1;
    }

    /** Le bassin et le navire gréé, avec un port à chaque bout : une traversée complète à essayer. */
    private static int testPorts(CommandSourceStack source) {
        if (riggedTestHull(source) == 0) {
            return 0;
        }
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition());
        SeaTrial.Box stone = SeaTrial.at(at.getX(), at.getY(), at.getZ()).stone();
        IsleCommands.report(source, Ports.found(level, Harbour.BRAISE,
            new BlockPos(at.getX() + 8, at.getY(), stone.maxZ() + 3), Direction.NORTH));
        return IsleCommands.report(source, Ports.found(level, Harbour.GALET,
            new BlockPos(at.getX(), at.getY(), stone.minZ() - 3), Direction.SOUTH));
    }

    // ------------------------------------------------------------------ port

    /** Fonde un port aux pieds du joueur, le quai tourné du côté où il regarde. */
    private static int foundPort(CommandSourceStack source, Harbour harbour) {
        return IsleCommands.report(source, Ports.found(source.getLevel(), harbour,
            BlockPos.containing(source.getPosition()),
            Direction.fromYRot(source.getRotation().y)));
    }

    private static BlockState stateOf(SeaTrial.Part part) {
        return switch (part) {
            case HULL -> Blocks.OAK_PLANKS.defaultBlockState();
            case MAST -> WaterlineBlocks.MAST.get().defaultBlockState();
            // En croix : la vergue est perpendiculaire à l'axe du navire.
            case YARD -> WaterlineBlocks.YARD.get().defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
            case SAIL -> WaterlineBlocks.SAIL.get().defaultBlockState();
            // La roue du côté du timonier, qui se tient à l'arrière.
            case HELM -> WaterlineBlocks.HELM.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH);
            case RUDDER -> WaterlineBlocks.RUDDER.get().defaultBlockState();
            case ANCHOR -> WaterlineBlocks.ANCHOR.get().defaultBlockState();
        };
    }

    // ------------------------------------------------------------------ breach

    /**
     * Perce le flanc du premier compartiment, au plus bas, d'un seul côté.
     *
     * <p>Les coordonnées du point bas sont déjà des coordonnées de chantier : le bloc à percer
     * se trouve donc juste à côté, sans transformation.
     */
    private static int breach(CommandSourceStack source, long shipId) {
        ServerLevel level = source.getLevel();
        LoadedServerShip ship = byId(level, shipId);
        if (ship == null) {
            source.sendFailure(Component.literal("navire " + shipId + " introuvable"));
            return 0;
        }

        NavalDamageAttachment attachment = ship.getAttachment(NavalDamageAttachment.class);
        HullModel model = attachment == null ? null : attachment.model();
        if (model == null || model.compartments().isEmpty()) {
            source.sendFailure(Component.literal("géométrie pas encore calculée"));
            return 0;
        }

        Compartment first = model.compartments().get(0);
        int sx = first.sumpX();
        int sy = first.sumpY();
        int sz = first.sumpZ();

        int[][] directions = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        for (int[] d : directions) {
            BlockPos target = new BlockPos(sx + d[0], sy + d[1], sz + d[2]);
            if (!level.getBlockState(target).isAir()) {
                level.setBlock(target, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                source.sendSuccess(() -> Component.literal(
                    "brèche ouverte en (" + target.getX() + "," + target.getY() + ","
                        + target.getZ() + ") sur le navire " + shipId), false);
                return 1;
            }
        }
        source.sendFailure(Component.literal("aucun bloc de flanc trouvé autour du point bas"));
        return 0;
    }

    // ------------------------------------------------------------------ recherche

    static LoadedServerShip byId(ServerLevel level, long id) {
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (ship.getId() == id) {
                return ship;
            }
        }
        return null;
    }

    /**
     * Le navire visé par le joueur.
     *
     * <p>Assembler une structure la déplace dans le chantier, une région lointaine du monde, et
     * VS2 ne fait que la rendre à la position du navire. Chercher à la position monde du joueur
     * ne rend donc jamais rien — c'est ce qui répondait « aucun navire » à quelqu'un debout sur
     * son pont.
     */
    private static LoadedServerShip nearest(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        ServerPlayer player = source.getPlayer();
        if (player != null) {
            LoadedServerShip inShipyard =
                VSGameUtilsKt.getLoadedShipManagingPos(level, player.blockPosition());
            if (inShipyard != null) {
                return inShipyard;
            }
        }

        Vec3 at = source.getPosition();
        LoadedServerShip best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            AABBdc box = ship.getWorldAABB();
            if (box == null) {
                continue;
            }
            double distance = distanceTo(box, at.x, at.y, at.z);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = ship;
            }
        }
        return bestDistance <= SEARCH_RADIUS ? best : null;
    }

    private static double distanceTo(AABBdc box, double x, double y, double z) {
        double dx = Math.max(Math.max(box.minX() - x, 0.0), x - box.maxX());
        double dy = Math.max(Math.max(box.minY() - y, 0.0), y - box.maxY());
        double dz = Math.max(Math.max(box.minZ() - z, 0.0), z - box.maxZ());
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Un échec qui explique : « aucun navire » et « navire à 90 blocs » n'ont pas la même cause. */
    private static void reportNoShip(CommandSourceStack source, ServerLevel level) {
        Vec3 at = source.getPosition();
        List<String> found = new ArrayList<>();
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            AABBdc box = ship.getWorldAABB();
            if (box != null) {
                found.add(String.format("#%d à %.0f blocs", ship.getId(),
                    distanceTo(box, at.x, at.y, at.z)));
            }
        }
        if (found.isEmpty()) {
            source.sendFailure(Component.literal(
                "aucun navire chargé — essayez /naval testhull pour en fabriquer un"));
        } else {
            source.sendFailure(Component.literal(
                "aucun navire à moins de " + (int) SEARCH_RADIUS
                    + " blocs. Chargés : " + String.join(", ", found)
                    + ". Utilisez /naval debug <id>."));
        }
    }

    private static void fill(ServerLevel level, BlockPos from, BlockPos to, Block block) {
        fill(level, from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), block);
    }

    private static void fill(ServerLevel level, SeaTrial.Box box, Block block) {
        fill(level, box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ(), block);
    }

    private static void fill(ServerLevel level, int x1, int y1, int z1,
                             int x2, int y2, int z2, Block block) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    cursor.set(x, y, z);
                    level.setBlock(cursor, block.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
