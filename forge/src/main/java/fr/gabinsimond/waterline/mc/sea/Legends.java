package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.LostShip;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.town.StartIsle;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ce que la mer garde pour une histoire : une épave dont les mâts dépassent de l'eau, un coffre par joueur, et des
 * monstres qui viennent quand on arrive au bon endroit, sans rien laisser au hasard.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Legends {

    /** À cette distance de l'épave, le combat commence. */
    private static final double HERE = 90;
    /** De quoi souffler après un combat perdu. En tours de jeu. */
    private static final int RESPITE = 40 * 20;
    /** L'épave est posée avant qu'on puisse la voir. */
    private static final double SEEN = 260;
    /** Du milieu de l'île de départ à l'épave : au plus près, puis au plus loin. */
    private static final int NEAREST = 450;
    private static final int FARTHEST = 3000;

    private static final ResourceLocation HULL = new ResourceLocation(Waterline.MOD_ID, "chantier/trois_mats");
    /** La quille s'est enfoncée dans la vase. */
    private static final int BURIED = 2;

    /** Quand un monstre tournait encore autour de lui. */
    private static final Map<ServerPlayer, Long> FOUGHT = new WeakHashMap<>();

    /** Une mer sans place pour elle ne se fouille pas à chaque seconde : quand chercher de nouveau. */
    private static final Map<MinecraftServer, Long> SEARCH = new WeakHashMap<>();
    private static final int PATIENCE = 10 * 60 * 20;

    private Legends() {}

    // ------------------------------------------------------------------ où aller

    /** Où ce joueur trouvera ce monstre : son coffre pour le grand crabe, l'épave pour les autres. */
    public static Optional<BlockPos> lair(ServerPlayer player, Foe foe) {
        return foe == Foe.CRABE ? Treasure.sought(player).map(hoard -> hoard.pos) : wreck(player.server);
    }

    /** L'épave, choisie la première fois qu'on la cherche. Elle ne bouge plus ensuite. */
    public static Optional<BlockPos> wreck(MinecraftServer server) {
        SeaLedger ledger = SeaLedger.of(server);
        if (ledger.wreck().isEmpty()) {
            Archipelago world = ArchipelWorld.of(server).orElse(null);
            BlockPos heart = StartIsle.middle(server).orElse(null);
            if (world == null || heart == null) {
                return Optional.empty();
            }
            ServerLevel level = server.overworld();
            if (level.getGameTime() < SEARCH.getOrDefault(server, 0L)) {
                return Optional.empty();
            }
            SEARCH.put(server, level.getGameTime() + PATIENCE);
            LostShip.of(world, heart.getX(), heart.getZ(), NEAREST, FARTHEST, (x, z) ->
                    !Voyages.awayFromPorts(level, x, z) || Roads.neutral(level, x, z))
                .ifPresent(site -> {
                    ledger.wreck(new BlockPos(site.x(), Archipelago.WATER_TOP, site.z()), false);
                    Waterline.LOGGER.info("histoire : une épave dort en {}, {}", site.x(), site.z());
                });
        }
        return ledger.wreck();
    }

    /** La carte qui mène à son coffre. */
    public static void chart(ServerPlayer player) {
        Treasure.chart(player).ifPresent(map -> Goods.give(player, map));
    }

    // ------------------------------------------------------------------ appeler

    /** Une fois par seconde, pour qui doit affronter ce monstre : il vient dès que tout est en place. */
    public static void summon(ServerPlayer player, Foe foe) {
        if (player.isSpectator() || !player.isAlive()) {
            return;
        }
        if (foe == Foe.CRABE) {
            Treasure.sought(player).ifPresent(hoard -> Treasure.guard(player, hoard));
            return;
        }
        BlockPos lair = wreck(player.server).orElse(null);
        if (lair == null || Math.hypot(player.getX() - lair.getX(), player.getZ() - lair.getZ()) > HERE) {
            return;
        }
        long now = player.level().getGameTime();
        if (SeaFight.around(player)) {
            FOUGHT.put(player, now);
        } else if (now - FOUGHT.getOrDefault(player, now - RESPITE) >= RESPITE && !rouse(player, foe)
                && player.tickCount / 20 % 6 == 0) {
            player.displayClientMessage(Component.literal(Voyages.under(player).isEmpty()
                ? "L'épave est là. Il faut un navire sous vos pieds."
                : foe == Foe.NOYES && !Haunting.dark(player.serverLevel()) ? "Rien ne bouge. Attendez la nuit."
                : "Rien ne bouge. Restez au-dessus du grand fond."), true);
        }
    }

    private static boolean rouse(ServerPlayer player, Foe foe) {
        return switch (foe) {
            case KRAKEN -> Kraken.rouse(player);
            case SERPENT -> SerpentFight.rouse(player);
            case NOYES -> Haunting.rouse(player);
            case CRABE -> false;
        };
    }

    // ------------------------------------------------------------------ l'épave

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % 40 != 11) {
            return;
        }
        SeaLedger ledger = SeaLedger.of(level.getServer());
        BlockPos at = ledger.wreck().orElse(null);
        if (at == null || ledger.sunk() || level.players().stream().noneMatch(player ->
                Math.hypot(player.getX() - at.getX(), player.getZ() - at.getZ()) < SEEN)) {
            return;
        }
        StructureTemplate hull = level.getStructureManager().get(HULL).orElse(null);
        if (hull == null) {
            return;
        }
        Vec3i size = hull.getSize();
        BlockPos corner = at.offset(-size.getX() / 2, 0, -size.getZ() / 2);
        if (!level.hasChunksAt(corner, corner.offset(size.getX(), 0, size.getZ()))) {
            return;
        }
        ledger.wreck(at, true);
        IsleJournal.unrecorded(() -> {
            lay(level, hull, corner, at);
            return null;
        });
    }

    /** Une coque rongée, sans voiles ni canons : rien à piller, sinon du bois mouillé. */
    private static void lay(ServerLevel level, StructureTemplate hull, BlockPos corner, BlockPos at) {
        BlockPos.MutableBlockPos floor = at.mutable();
        while (floor.getY() > level.getMinBuildHeight() && !level.getBlockState(floor).blocksMotion()) {
            floor.move(0, -1, 0);
        }
        BlockPos origin = corner.atY(floor.getY() + 1 - BURIED);
        StructurePlaceSettings settings = new StructurePlaceSettings();
        RandomSource dice = RandomSource.create(at.asLong());
        BlockPos top = null;
        for (Block kind : BuiltInRegistries.BLOCK) {
            BlockState worn = worn(kind);
            if (worn == null) {
                continue;
            }
            for (StructureTemplate.StructureBlockInfo one : hull.filterBlocks(origin, settings, kind)) {
                boolean mast = worn != KEEP;
                if (!mast && dice.nextInt(100) < 16) {
                    continue; // un trou de plus
                }
                BlockState state = mast ? worn : one.state();
                boolean wet = one.pos().getY() < Archipelago.SEA_LEVEL;
                if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                    state = state.setValue(BlockStateProperties.WATERLOGGED, wet);
                }
                level.setBlock(one.pos(), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (mast && (top == null || one.pos().getY() > top.getY())) {
                    top = one.pos();
                }
            }
        }
        if (top != null) {
            // Le feu qu'on voit de loin, de nuit.
            level.setBlock(top.above(), Blocks.SOUL_LANTERN.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        Waterline.LOGGER.info("histoire : épave posée en {}, le fond à {}, le mât à {}", at.toShortString(), floor.getY(),
            top == null ? "aucun" : top.getY());
    }

    private static final BlockState KEEP = Blocks.STONE.defaultBlockState();

    /** Ce que devient un bloc du plan : gardé tel quel, changé, ou perdu ({@code null}). */
    private static BlockState worn(Block kind) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(kind);
        if (id.getNamespace().equals(Waterline.MOD_ID)) {
            return id.getPath().equals("mast") ? Blocks.DARK_OAK_LOG.defaultBlockState() : null;
        }
        String name = id.getPath();
        boolean wood = name.endsWith("_planks") || name.endsWith("_slab") || name.endsWith("_stairs")
            || name.endsWith("_fence") || name.endsWith("_trapdoor");
        return id.getNamespace().equals("minecraft") && wood ? KEEP : null;
    }
}
