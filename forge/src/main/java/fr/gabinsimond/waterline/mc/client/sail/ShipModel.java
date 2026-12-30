package fr.gabinsimond.waterline.mc.client.sail;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.client.season.Livery;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.primitives.AABBdc;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * La maquette d'un navire dans un écran : celui où l'on se tient, ou un marchand quand on est à terre. Bâtie une
 * fois, puis gardée par la carte graphique : la tourner ne coûte rien.
 */
public final class ShipModel implements AutoCloseable {

    /** Plus grand, on montre le marchand : la bâtir figerait l'écran. */
    private static final int LARGEST = 60_000;

    private static final double MARGIN = 3;

    private final Shelf shelf;
    private final List<Canvas> sails;
    private final Map<RenderType, VertexBuffer> parts = new LinkedHashMap<>();
    private final Reward livery;
    private final Vector3f size;

    private ShipModel(Map<BlockPos, BlockState> cells, Vector3f size, int lowered, Reward livery) {
        this.shelf = new Shelf(cells);
        this.size = size;
        this.livery = livery;
        Map<BlockPos, BlockState> cloth = new HashMap<>();
        cells.forEach((at, state) -> {
            if (state.is(WaterlineBlocks.SAIL.get())) {
                cloth.put(at, state);
            }
        });
        sails = cloth.isEmpty() ? List.of() : Sails.split(shelf, cloth);
        build(lowered);
    }

    /** @param livery ce qu'il porte, ou rien pour son bois */
    public static ShipModel of(Reward livery) {
        ClientLevel level = Minecraft.getInstance().level;
        ClientShip ship = level == null ? null : aboard(level);
        Map<BlockPos, BlockState> cells = ship == null ? Map.of() : read(level, ship);
        if (cells.isEmpty()) {
            cells = plan();
        }
        return of(cells, livery);
    }

    /**
     * Celle de blocs qui ne sont nulle part dans le monde, comme un plan. À appeler depuis le fil d'affichage, et à
     * fermer quand l'écran se ferme.
     *
     * @param cells où est chaque bloc, dans n'importe quel repère ; ceux dont le dessin est une entité sont omis
     * @param livery ce qu'il porte, ou rien pour son bois
     */
    public static ShipModel of(Map<BlockPos, BlockState> cells, Reward livery) {
        int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        int[] high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (BlockPos at : cells.keySet()) {
            int[] spot = {at.getX(), at.getY(), at.getZ()};
            for (int i = 0; i < 3; i++) {
                low[i] = Math.min(low[i], spot[i]);
                high[i] = Math.max(high[i], spot[i]);
            }
        }
        Map<BlockPos, BlockState> home = new HashMap<>();
        cells.forEach((at, state) -> home.put(at.offset(-low[0], -low[1], -low[2]), state));
        return new ShipModel(home, cells.isEmpty() ? new Vector3f(1)
            : new Vector3f(high[0] - low[0] + 1, high[1] - low[1] + 1, high[2] - low[2] + 1), cells.isEmpty() ? 0 : low[1], livery);
    }

    private static ClientShip aboard(ClientLevel level) {
        var player = Minecraft.getInstance().player;
        ClientShip best = null;
        double near = Double.MAX_VALUE;
        for (ClientShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            AABBdc hull = ship.getWorldAABB();
            double far = Math.hypot((hull.minX() + hull.maxX()) / 2 - player.getX(), (hull.minZ() + hull.maxZ()) / 2 - player.getZ());
            if (far < near && player.getX() > hull.minX() - MARGIN && player.getX() < hull.maxX() + MARGIN
                    && player.getZ() > hull.minZ() - MARGIN && player.getZ() < hull.maxZ() + MARGIN
                    && player.getY() > hull.minY() - MARGIN && player.getY() < hull.maxY() + MARGIN) {
                near = far;
                best = ship;
            }
        }
        return best;
    }

    private static Map<BlockPos, BlockState> read(ClientLevel level, ClientShip ship) {
        AABBic box = ship.getShipAABB();
        Map<BlockPos, BlockState> cells = new HashMap<>();
        if (box == null || (long) (box.maxX() - box.minX()) * (box.maxY() - box.minY()) * (box.maxZ() - box.minZ()) > 40L * LARGEST) {
            return Map.of();
        }
        for (BlockPos at : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(at);
            if (!state.isAir()) {
                cells.put(at.immutable(), state);
                if (cells.size() > LARGEST) {
                    return Map.of();
                }
            }
        }
        return cells;
    }

    /** Le marchand de nos mers, lu dans son plan. */
    private static Map<BlockPos, BlockState> plan() {
        try (InputStream in = ShipModel.class.getResourceAsStream("/data/" + Waterline.MOD_ID + "/structures/mer/marchand.nbt")) {
            if (in == null) {
                return Map.of();
            }
            return read(NbtIo.readCompressed(in));
        } catch (IOException e) {
            Waterline.LOGGER.error("maquette : plan illisible", e);
            return Map.of();
        }
    }

    /** Les blocs d'un plan au format « structure » du jeu, sans l'air ni les repères. */
    public static Map<BlockPos, BlockState> read(CompoundTag plan) {
        Map<BlockPos, BlockState> cells = new HashMap<>();
        List<BlockState> palette = new ArrayList<>();
        for (Tag one : plan.getList("palette", Tag.TAG_COMPOUND)) {
            palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), (CompoundTag) one));
        }
        for (Tag raw : plan.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ListTag at = one.getList("pos", Tag.TAG_INT);
            BlockState state = palette.get(one.getInt("state"));
            if (!state.isAir() && !state.is(Blocks.STRUCTURE_BLOCK) && !state.is(Blocks.STRUCTURE_VOID)) {
                cells.put(new BlockPos(at.getInt(0), at.getInt(1), at.getInt(2)), state);
            }
        }
        return cells;
    }

    private void build(int lowered) {
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        Map<RenderType, BufferBuilder> open = new LinkedHashMap<>();
        PoseStack pose = new PoseStack();
        RandomSource random = RandomSource.create();
        shelf.cells.forEach((at, state) -> {
            if (state.getRenderShape() != RenderShape.MODEL) {
                return;
            }
            var model = blocks.getBlockModel(state);
            ModelData data = livery == null ? ModelData.EMPTY : model.getModelData(shelf, at, state,
                ModelData.builder().with(Livery.WORN, livery).with(Livery.LOWERED, lowered).build());
            random.setSeed(state.getSeed(at));
            for (RenderType type : model.getRenderTypes(state, random, data)) {
                BufferBuilder buffer = open.computeIfAbsent(type, one -> {
                    BufferBuilder fresh = new BufferBuilder(one.bufferSize());
                    fresh.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
                    return fresh;
                });
                pose.pushPose();
                pose.translate(at.getX(), at.getY(), at.getZ());
                blocks.renderBatched(state, at, shelf, pose, buffer, true, random, data, type);
                pose.popPose();
            }
        });
        open.forEach((type, buffer) -> {
            VertexBuffer kept = new VertexBuffer(VertexBuffer.Usage.STATIC);
            kept.bind();
            kept.upload(buffer.end());
            parts.put(type, kept);
        });
        VertexBuffer.unbind();
    }

    /**
     * Dessine la maquette, entière, au milieu de ce rectangle.
     *
     * @param turn en degrés, de profil à zéro
     * @param tilt en degrés, vue de dessus à quatre-vingt-dix
     */
    public void draw(GuiGraphics graphics, int x, int y, int width, int height, float turn, float tilt, float zoom) {
        graphics.flush();
        float across = (float) Math.hypot(size.x, size.z);
        float scale = zoom * Math.min(width / across, height / (size.y + across * 0.25f)) * 0.96f;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + width / 2f, y + height / 2f, 400);
        pose.scale(scale, -scale, scale);
        pose.last().normal().scaling(1, -1, 1); // celui du jeu se trompe de longueur quand un axe est retourné
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.translate(-size.x / 2, -size.y / 2, -size.z / 2);

        Matrix4f place = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        float fog = RenderSystem.getShaderFogStart();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        parts.forEach((type, part) -> {
            type.setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            if (shader.CHUNK_OFFSET != null) {
                shader.CHUNK_OFFSET.set(0f, 0f, 0f);
            }
            part.bind();
            part.drawWithShader(place, RenderSystem.getProjectionMatrix(), shader);
            type.clearRenderState();
        });
        VertexBuffer.unbind();

        // Du haut et de devant, comme en mer : l'éclairage des objets zèbre la toile.
        RenderSystem.setShaderLights(new Vector3f(0.2f, -1, 0.7f).normalize(), new Vector3f(-0.3f, -1, 0.4f).normalize());
        float time = Util.getMillis() / 50f % 72_000;
        Vector3f eye = new Vector3f(x + width / 2f, y + height / 2f, 20_000); // sans perspective : l'œil est très loin
        for (Canvas sail : sails) {
            pose.pushPose();
            pose.translate(sail.origin.getX(), sail.origin.getY(), sail.origin.getZ());
            sail.trim(pose.last(), shelf, time, 0.45f, 0.45f, 0, Canvas.cloth(livery), eye);
            pose.popPose();
        }
        for (int layer = 0; layer < Canvas.LAYERS.size() && !sails.isEmpty(); layer++) {
            var sink = graphics.bufferSource().getBuffer(Canvas.LAYERS.get(layer));
            for (Canvas sail : sails) {
                sail.draw(layer, sink);
            }
            graphics.bufferSource().endBatch(Canvas.LAYERS.get(layer));
        }
        Lighting.setupFor3DItems();
        RenderSystem.setShaderFogStart(fog);
        pose.popPose();
    }

    @Override
    public void close() {
        parts.values().forEach(VertexBuffer::close);
        parts.clear();
    }

    /** Les blocs du navire sur leur étagère, en plein jour. */
    private record Shelf(Map<BlockPos, BlockState> cells) implements BlockAndTintGetter {

        @Override
        public BlockState getBlockState(BlockPos at) {
            return cells.getOrDefault(at, Blocks.AIR.defaultBlockState());
        }

        @Override
        public FluidState getFluidState(BlockPos at) {
            return Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos at) {
            return null;
        }

        @Override
        public float getShade(Direction side, boolean shaded) {
            return Minecraft.getInstance().level.getShade(side, shaded);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return Minecraft.getInstance().level.getLightEngine();
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos at) {
            return 15;
        }

        @Override
        public int getRawBrightness(BlockPos at, int dark) {
            return 15;
        }

        @Override
        public int getBlockTint(BlockPos at, ColorResolver resolver) {
            return Minecraft.getInstance().level.getBlockTint(Minecraft.getInstance().player.blockPosition(), resolver);
        }

        @Override
        public int getHeight() {
            return 512;
        }

        @Override
        public int getMinBuildHeight() {
            return 0;
        }
    }
}
