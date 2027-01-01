package fr.gabinsimond.waterline.mc.client.season;

import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Accorde une figure de proue à son navire : elle prend les couleurs de sa livrée, et sans livrée elle est taillée
 * dans le bois qui la porte. Au dessin seulement, comme {@link Livery}.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
final class Figurehead extends BakedModelWrapper<BakedModel> {

    /** Le bois contre lequel elle est posée. */
    private static final ModelProperty<BlockState> TIMBER = new ModelProperty<>();

    /** Marque les faces de la console : voir proue.mtl. */
    private static final int CONSOLE = 1;

    /** Les bois peints par sculpter_proues.py, et leur couleur sur une carte. Le premier n'a pas de suffixe. */
    private enum Wood {
        SAPIN(0x815631), CHENE_NOIR(0x664C33), CHENE(0x8F7748), BOULEAU(0xF7E9A3),
        /** Le bois biscornu du navire fantôme : la figure est celle de la livrée fantôme. */
        LIVREE_FANTOME(0x398382);

        private final int colour;

        Wood(int colour) {
            this.colour = colour;
        }

        static Wood nearest(int colour) {
            return Arrays.stream(values()).min(Comparator.comparingInt(one -> apart(one.colour, colour))).orElseThrow();
        }

        private static int apart(int one, int two) {
            int sum = 0;
            for (int shift = 0; shift <= 16; shift += 8) {
                int gap = (one >> shift & 0xFF) - (two >> shift & 0xFF);
                sum += gap * gap;
            }
            return sum;
        }

        String suffix() {
            return this == SAPIN ? "" : "_" + name().toLowerCase(Locale.ROOT);
        }
    }

    private record Coat(BakedQuad quad, TextureAtlasSprite sprite) {}

    private final String name;
    private final Map<Coat, BakedQuad> done = new ConcurrentHashMap<>();

    private Figurehead(BakedModel model, String name) {
        super(model);
        this.name = name;
    }

    @SubscribeEvent
    static void onBake(ModelEvent.ModifyBakingResult event) {
        for (var block : WaterlineBlocks.FIGUREHEADS) {
            String name = block.getId().getPath().substring("proue_".length());
            for (BlockState state : block.get().getStateDefinition().getPossibleStates()) {
                event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                    (place, model) -> new Figurehead(model, name));
            }
        }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData known = super.getModelData(level, pos, state, data);
        Reward livery = known.has(Livery.WORN) ? known.get(Livery.WORN) : Livery.at(pos);
        if (livery != null) {
            return known.derive().with(Livery.WORN, livery).build();
        }
        BlockState behind = level.getBlockState(pos.relative(state.getValue(HorizontalDirectionalBlock.FACING).getOpposite()));
        return Livery.WOODS.contains(behind.getSoundType()) ? known.derive().with(TIMBER, behind).build() : known;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        List<BakedQuad> quads = super.getQuads(state, side, random, data, type);
        Reward livery = data.get(Livery.WORN);
        BlockState timber = data.get(TIMBER);
        if (quads.isEmpty() || livery == null && timber == null) {
            return quads;
        }
        String coat = livery == null ? null : livery.id().replace('-', '_');
        TextureAtlasSprite console = livery != null ? Livery.sprite("block/" + coat + "_coque")
            : Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(timber);
        String look = livery != null ? "_" + coat
            : Wood.nearest(timber.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col).suffix();
        TextureAtlasSprite figure = Livery.sprite("block/proue/" + name + look);
        return quads.stream().map(quad -> {
            TextureAtlasSprite sprite = quad.getTintIndex() == CONSOLE ? console : figure;
            return done.computeIfAbsent(new Coat(quad, sprite), one -> Livery.cover(one.quad, one.sprite));
        }).toList();
    }
}
