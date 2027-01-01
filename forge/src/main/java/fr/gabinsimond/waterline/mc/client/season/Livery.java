package fr.gabinsimond.waterline.mc.client.season;

import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.block.YardBlock;
import fr.gabinsimond.waterline.mc.net.LiveryView;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Repeint les bois d'un navire au dessin. Les blocs restent ce qu'ils sont : poids, dureté et réparations ne
 * changent pas, et un navire sans livrée ne coûte rien.
 */
public final class Livery {

    /** Force une livrée, là où il n'y a pas de navire : la maquette de l'écran. */
    public static final ModelProperty<Reward> WORN = new ModelProperty<>();

    /** De combien la maquette a descendu le navire : ses bandes tombent aux mêmes hauteurs qu'en mer. */
    public static final ModelProperty<Integer> LOWERED = new ModelProperty<>();

    private static final ModelProperty<Look> LOOK = new ModelProperty<>();

    /** Lu par les fils qui préparent les blocs. */
    private static final Map<Long, Reward> SHIPS = new ConcurrentHashMap<>();

    static final Set<SoundType> WOODS = Set.of(SoundType.WOOD, SoundType.CHERRY_WOOD, SoundType.NETHER_WOOD,
        SoundType.BAMBOO_WOOD);

    /** Entre le sapin et le chêne : un navire en deux bois garde ses deux tons. */
    private static final int DARK = 110;

    /** Au-delà, un modèle fabrique ses faces à chaque fois : inutile de les retenir. */
    private static final int MOST = 4096;

    /** Ce qu'une livrée distingue sur un navire. */
    private enum Part { COQUE, BORDAGE, LISSE, MEMBRURE, MAT }

    /** Une peinture. Celles en OR portent un filet doré, en haut pour les planches, en bague pour les fûts. */
    private enum Look {
        COQUE, COQUE_OR, BORDAGE, BORDAGE_OR, BANDE, BANDE_OR, FRISE, PONT, LISSE, MAT, MAT_OR;

        /** Les flancs en bandes de couleur selon la hauteur, leur bord libre souligné d'or. */
        static Look of(Part part, int height, boolean open) {
            int band = Math.floorMod(height, 6);
            return switch (part) {
                case LISSE -> LISSE;
                case MEMBRURE -> MAT_OR;
                case MAT -> band % 3 == 0 ? MAT_OR : MAT;
                case COQUE -> band == 5 ? FRISE : band == 4 ? open ? BANDE_OR : BANDE : open ? COQUE_OR : COQUE;
                case BORDAGE -> band == 5 ? FRISE : band == 4 ? open ? COQUE_OR : COQUE : open ? BORDAGE_OR : BORDAGE;
            };
        }

        /** Ce qu'on foule est un pont, quelle que soit la bande. */
        Look facing(Direction side) {
            return side == Direction.UP && ordinal() < PONT.ordinal() ? PONT : this;
        }
    }

    private Livery() {}

    public static void receive(LiveryView view) {
        Map<Long, Reward> before = Map.copyOf(SHIPS);
        if (view.all()) {
            SHIPS.clear();
        }
        view.ships().forEach((berth, livery) -> {
            if (livery == null) {
                SHIPS.remove(berth);
            } else {
                SHIPS.put(berth, livery);
            }
        });
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (Ship ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            long berth = LiveryView.berth(ship.getChunkClaim().getXMiddle(), ship.getChunkClaim().getZMiddle());
            if (before.get(berth) != SHIPS.get(berth) && ship.getShipAABB() != null) {
                int low = ship.getShipAABB().minY() >> 4;
                int high = ship.getShipAABB().maxY() >> 4;
                ship.getActiveChunksSet().forEach((x, z) -> {
                    for (int y = low; y <= high; y++) {
                        Minecraft.getInstance().levelRenderer.setSectionDirty(x, y, z);
                    }
                });
            }
        }
    }

    /** La livrée du navire à qui est ce bloc, ou rien. */
    public static Reward at(BlockPos pos) {
        return SHIPS.isEmpty() ? null : SHIPS.get(LiveryView.berth(pos.getX() >> 4, pos.getZ() >> 4));
    }

    static TextureAtlasSprite sprite(String path) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
            .apply(new ResourceLocation(Waterline.MOD_ID, path));
    }

    /** La même face, au même endroit d'une autre texture. */
    static BakedQuad cover(BakedQuad quad, TextureAtlasSprite now) {
        TextureAtlasSprite old = quad.getSprite();
        int[] points = quad.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int at = i * points.length / 4 + 4;
            points[at] = Float.floatToRawIntBits(now.getU(old.getUOffset(Float.intBitsToFloat(points[at]))));
            points[at + 1] = Float.floatToRawIntBits(now.getV(old.getVOffset(Float.intBitsToFloat(points[at + 1]))));
        }
        return new BakedQuad(points, quad.getTintIndex(), quad.getDirection(), now, quad.isShade(),
            quad.hasAmbientOcclusion());
    }

    private static Part part(Block block) {
        BlockState state = block.defaultBlockState();
        if (!WOODS.contains(state.getSoundType())) {
            return null;
        }
        if (state.is(WaterlineBlocks.MAST.get()) || block instanceof YardBlock) {
            return Part.MAT;
        }
        if (block instanceof RotatedPillarBlock) {
            return Part.MEMBRURE;
        }
        if (block instanceof FenceBlock || block instanceof FenceGateBlock || block instanceof TrapDoorBlock) {
            return Part.LISSE;
        }
        if (block instanceof StairBlock || block instanceof SlabBlock
                || BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("planks")) {
            int colour = block.defaultMapColor().col;
            return ((colour >> 16 & 255) * 3 + (colour >> 8 & 255) * 6 + (colour & 255)) / 10 < DARK
                ? Part.COQUE : Part.BORDAGE;
        }
        return null;
    }

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
    static final class Leaving {

        @SubscribeEvent
        public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
            SHIPS.clear();
        }
    }

    @Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class Models {

        @SubscribeEvent
        public static void onBake(ModelEvent.ModifyBakingResult event) {
            for (Block block : BuiltInRegistries.BLOCK) {
                Part part = part(block);
                if (part != null) {
                    for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                        event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                            (name, model) -> model instanceof Painted ? model : new Painted(model, part));
                    }
                }
            }
        }
    }

    private static final class Painted extends BakedModelWrapper<BakedModel> {

        private final Part part;
        private final Map<Reward, Map<Look, Map<BakedQuad, BakedQuad>>> done = new EnumMap<>(Reward.class);

        Painted(BakedModel model, Part part) {
            super(model);
            this.part = part;
            for (Reward one : Reward.values()) {
                if (one.kind() == Reward.Kind.LIVERY) {
                    Map<Look, Map<BakedQuad, BakedQuad>> looks = new EnumMap<>(Look.class);
                    for (Look look : Look.values()) {
                        looks.put(look, new ConcurrentHashMap<>());
                    }
                    done.put(one, looks);
                }
            }
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            ModelData known = super.getModelData(level, pos, state, data);
            Reward livery = known.has(WORN) ? known.get(WORN) : at(pos);
            if (livery == null) {
                return known;
            }
            int height = pos.getY() + (known.has(LOWERED) ? known.get(LOWERED) : 0);
            return known.derive().with(WORN, livery)
                .with(LOOK, Look.of(part, height, level.getBlockState(pos.above()).isAir())).build();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
            List<BakedQuad> quads = super.getQuads(state, side, random, data, type);
            Reward livery = quads.isEmpty() ? null : data.get(WORN);
            if (livery == null) {
                return quads;
            }
            Look worn = data.has(LOOK) ? data.get(LOOK) : Look.of(part, 0, false);
            Map<Look, Map<BakedQuad, BakedQuad>> looks = done.get(livery);
            return quads.stream().map(quad -> {
                Look look = worn.facing(quad.getDirection());
                Map<BakedQuad, BakedQuad> known = looks.get(look);
                BakedQuad painted = known.get(quad);
                if (painted == null) {
                    painted = paint(quad, livery, look);
                    if (known.size() < MOST) {
                        known.put(quad, painted);
                    }
                }
                return painted;
            }).toList();
        }

        private BakedQuad paint(BakedQuad quad, Reward livery, Look look) {
            return cover(quad, sprite("block/" + livery.id().replace('-', '_') + "_" + look.name().toLowerCase(Locale.ROOT)));
        }
    }
}
