package fr.gabinsimond.waterline.mc.client.sail;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.client.season.Breeze;
import fr.gabinsimond.waterline.mc.client.season.Livery;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.mod.common.VSClientGameUtils;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** Où sont les voiles que ce joueur peut voir, et leur dessin. Rien n'en vient du serveur que les blocs. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class Sails {

    /** Au-delà, un navire est déjà dans la brume. */
    private static final double SIGHT = 256;

    /** Une voile de plus que ça est un mur : on le découpe, plutôt que de le suivre sans fin. */
    private static final int LARGEST = 1024;

    /** En dessous, ce n'est pas une voile mais un bout de la voisine. */
    private static final int SCRAP = 12;

    /** Jusqu'où l'on voit les blocs d'une voile en chantier. */
    private static final double WORKSHOP = 32;

    /** La clé des voiles posées à terre. Les navires ont la leur, jamais négative. */
    private static final long GROUND = -1;

    private static final Map<LevelChunk, Map<BlockPos, BlockState>> FOUND = new HashMap<>();
    private static final Set<LevelChunk> STALE = new HashSet<>();
    private static final Map<Long, List<Canvas>> HUNG = new HashMap<>();

    private static ClientLevel world;

    private Sails() {}

    /** Des blocs de ce tronçon ont changé. Le compte se fait au tic suivant, une fois pour tous. */
    public static void changed(LevelChunk chunk) {
        synchronized (STALE) {
            STALE.add(chunk);
        }
    }

    @SubscribeEvent
    public static void onUnload(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide() && event.getChunk() instanceof LevelChunk chunk && FOUND.containsKey(chunk)) {
            changed(chunk);
            FOUND.put(chunk, Map.of());
        }
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void clear() {
        world = null;
        FOUND.clear();
        HUNG.clear();
        synchronized (STALE) {
            STALE.clear();
        }
    }

    private static long owner(ClientLevel level, LevelChunk chunk) {
        ClientShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, chunk.getPos());
        return ship == null ? GROUND : ship.getId();
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (event.phase != TickEvent.Phase.END || level == null) {
            return;
        }
        if (level != world) { // les voiles d'un autre monde n'ont rien à faire dans celui-ci
            world = level;
            FOUND.clear();
            HUNG.clear();
        }
        List<LevelChunk> stale;
        synchronized (STALE) {
            if (STALE.isEmpty()) {
                return;
            }
            stale = List.copyOf(STALE);
            STALE.clear();
        }
        Set<Long> touched = new HashSet<>();
        for (LevelChunk chunk : stale) {
            if (chunk.getLevel() != level) {
                continue;
            }
            Map<BlockPos, BlockState> before = FOUND.remove(chunk);
            boolean gone = before != null && before.isEmpty();
            Map<BlockPos, BlockState> now = gone ? Map.of() : scan(chunk);
            if (!now.isEmpty()) {
                FOUND.put(chunk, now);
            }
            if (before != null || !now.isEmpty()) {
                long owner = owner(level, chunk);
                if (owner == GROUND && VSGameUtilsKt.isChunkInShipyard(level, chunk.getPos().x, chunk.getPos().z)) {
                    if (!now.isEmpty()) {
                        changed(chunk); // ses blocs sont là avant lui : on repasse
                    } else {
                        HUNG.entrySet().removeIf(one -> one.getKey() != GROUND
                            && VSGameUtilsKt.getLoadedShipManagingPos(level, one.getValue().get(0).origin) == null);
                    }
                    continue;
                }
                touched.add(owner);
            }
        }
        for (long owner : touched) {
            Map<BlockPos, BlockState> all = new HashMap<>();
            FOUND.forEach((chunk, cells) -> {
                if (owner(level, chunk) == owner) {
                    all.putAll(cells);
                }
            });
            List<Canvas> hung = split(level, all);
            List<Canvas> before = HUNG.getOrDefault(owner, List.of());
            hung.forEach(sail -> sail.follow(before));
            if (hung.isEmpty()) {
                HUNG.remove(owner);
            } else {
                HUNG.put(owner, hung);
            }
        }
    }

    private static Map<BlockPos, BlockState> scan(LevelChunk chunk) {
        Map<BlockPos, BlockState> cells = new HashMap<>();
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            if (sections[i].hasOnlyAir() || !sections[i].maybeHas(state -> state.is(WaterlineBlocks.SAIL.get()))) {
                continue;
            }
            int bottom = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int n = 0; n < 4096; n++) {
                BlockState state = sections[i].getBlockState(n & 15, n >> 8, n >> 4 & 15);
                if (state.is(WaterlineBlocks.SAIL.get())) {
                    cells.put(new BlockPos(chunk.getPos().getMinBlockX() + (n & 15), bottom + (n >> 8),
                        chunk.getPos().getMinBlockZ() + (n >> 4 & 15)), state);
                }
            }
        }
        return cells;
    }

    /** Une voile par groupe de blocs qui se touchent, même par un coin, et sont hissés ou repliés ensemble. */
    static List<Canvas> split(BlockGetter level, Map<BlockPos, BlockState> all) {
        List<Canvas> sails = new ArrayList<>();
        for (boolean hoisted : new boolean[] {true, false}) {
            Set<BlockPos> left = new HashSet<>();
            all.forEach((at, state) -> {
                if (state.getValue(SailBlock.HOISTED) == hoisted) {
                    left.add(at);
                }
            });
            while (!left.isEmpty()) {
                for (List<BlockPos> one : unpin(take(left, 0))) {
                    Map<BlockPos, BlockState> cells = new HashMap<>();
                    one.forEach(at -> cells.put(at, all.get(at)));
                    sails.add(new Canvas(cells, at -> !level.getBlockState(at).isAir()));
                }
            }
        }
        return sails;
    }

    /** Deux grandes voiles qui ne se touchent que par un coin, vues de face, en sont deux. */
    private static List<List<BlockPos>> unpin(List<BlockPos> group) {
        int wideX = group.stream().mapToInt(BlockPos::getX).max().orElse(0)
            - group.stream().mapToInt(BlockPos::getX).min().orElse(0);
        int wideZ = group.stream().mapToInt(BlockPos::getZ).max().orElse(0)
            - group.stream().mapToInt(BlockPos::getZ).min().orElse(0);
        Set<BlockPos> left = new HashSet<>(group);
        List<List<BlockPos>> large = new ArrayList<>();
        List<List<BlockPos>> small = new ArrayList<>();
        while (!left.isEmpty()) {
            List<BlockPos> part = take(left, wideX >= wideZ ? 1 : 2);
            (part.size() < SCRAP ? small : large).add(part);
        }
        if (large.isEmpty()) {
            return List.of(group);
        }
        for (List<BlockPos> scrap : small) { // un bout de toile reste avec la voile la plus proche
            large.stream().min(Comparator.comparingInt(sail -> sail.stream()
                .mapToInt(at -> at.distManhattan(scrap.get(0))).min().orElse(0))).orElseThrow().addAll(scrap);
        }
        return large;
    }

    /** Ôte du tas un groupe d'un seul tenant. « plane » : 0 par les coins aussi, 1 ou 2 sans les coins vus de face. */
    private static List<BlockPos> take(Set<BlockPos> left, int plane) {
        BlockPos first = left.iterator().next();
        left.remove(first);
        List<BlockPos> found = new ArrayList<>(List.of(first));
        for (int i = 0; i < found.size(); i++) {
            BlockPos at = found.get(i);
            for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                int across = Math.abs(plane == 1 ? near.getX() - at.getX() : near.getZ() - at.getZ());
                if (found.size() < LARGEST && (plane == 0 || across + Math.abs(near.getY() - at.getY()) < 2)
                        && left.contains(near)) {
                    BlockPos kept = near.immutable();
                    left.remove(kept);
                    found.add(kept);
                }
            }
        }
        return found;
    }

    // ------------------------------------------------------------------ dessiner

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || level == null || HUNG.isEmpty()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 eye = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        float time = level.getGameTime() % 72_000 + event.getPartialTick();
        List<Canvas> seen = new ArrayList<>();
        // Une voile repliée ne montre que son rouleau : qui en construit une doit voir où sont ses blocs.
        Player player = Minecraft.getInstance().player;
        boolean building = player != null && player.isHolding(WaterlineBlocks.SAIL.get().asItem());
        HUNG.forEach((owner, sails) -> {
            ClientShip ship = owner == GROUND ? null
                : VSGameUtilsKt.getLoadedShipManagingPos(level, sails.get(0).origin);
            if (ship == null && owner != GROUND) {
                return; // parti, ou pas encore revenu
            }
            if (ship != null) {
                var box = ship.getRenderAABB();
                AABB space = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
                if (space.distanceToSqr(eye) > SIGHT * SIGHT || !event.getFrustum().isVisible(space)) {
                    return;
                }
            }
            Vector3d wind = Breeze.felt(ship, time);
            Vec3 hand = ship == null ? eye : inside(ship, eye);
            for (Canvas sail : sails) {
                if (ship == null && (sail.middle.distToCenterSqr(eye) > SIGHT * SIGHT
                        || !event.getFrustum().isVisible(new AABB(sail.middle).inflate(16)))) {
                    continue;
                }
                pose.pushPose();
                if (ship == null) {
                    pose.translate(sail.origin.getX() - eye.x, sail.origin.getY() - eye.y, sail.origin.getZ() - eye.z);
                } else {
                    VSClientGameUtils.transformRenderWithShip(ship.getRenderTransform(), pose, sail.origin,
                        eye.x, eye.y, eye.z);
                }
                sail.trim(pose.last(), level, time, (float) wind.x / 5, (float) wind.z / 5, Breeze.storm(),
                    Canvas.cloth(Livery.at(sail.origin)), new Vector3f());
                seen.add(sail);
                if (building && !sail.hoisted() && sail.middle.distToCenterSqr(hand) < WORKSHOP * WORKSHOP) {
                    VertexConsumer chalk = buffers.getBuffer(RenderType.lines());
                    for (BlockPos at : sail.cells()) {
                        BlockPos from = at.subtract(sail.origin);
                        LevelRenderer.renderLineBox(pose, chalk, new AABB(from).deflate(0.02), 0.95f, 0.88f, 0.68f, 0.7f);
                    }
                }
                pose.popPose();
            }
        });
        buffers.endBatch(RenderType.lines());
        for (int layer = 0; layer < Canvas.LAYERS.size() && !seen.isEmpty(); layer++) {
            VertexConsumer sink = buffers.getBuffer(Canvas.LAYERS.get(layer));
            for (Canvas sail : seen) {
                sail.draw(layer, sink);
            }
            buffers.endBatch(Canvas.LAYERS.get(layer));
        }
    }

    private static Vec3 inside(ClientShip ship, Vec3 eye) {
        Vector3d at = ship.getRenderTransform().getWorldToShip().transformPosition(new Vector3d(eye.x, eye.y, eye.z));
        return new Vec3(at.x, at.y, at.z);
    }
}
