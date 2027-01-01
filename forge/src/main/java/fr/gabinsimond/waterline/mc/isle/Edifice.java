package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.season.GreatFlag;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/**
 * Un bâtiment monté d'un coup sur une île, marché ou phare : où il peut tenir, comment il se pose, se reteint et se
 * démonte. Sa façade est à l'est sur le plan, et sa toile rouge prend la couleur de l'équipage.
 *
 * @param heart  où se tient celui qui l'habite, ou son milieu
 * @param front  le côté de l'entrée
 * @param box    tout ce qu'il occupe, pieds compris
 * @param blocks ce qu'on a posé
 * @param cloth  parmi eux, la toile aux couleurs de l'équipage
 */
public record Edifice(ResourceKey<Level> dimension, BlockPos heart, Direction front, BoundingBox box, long[] blocks,
                      long[] cloth, String colour) {

    /** Le sol peut descendre d'autant dessous : des pieds le rattrapent. */
    public static final int UNEVEN = 3;

    private static final int CLIENTS = Block.UPDATE_CLIENTS;

    /** Du mât au bâtiment, au moins : on se bat au pied du mât. */
    private static final double FROM_MAST = 9;

    /** Une place pour un bâtiment, tourné comme il faut. */
    public record Site(BlockPos corner, Rotation turn, BoundingBox box) {}

    public boolean covers(Level level, BlockPos pos) {
        return level.dimension() == dimension && box.isInside(pos);
    }

    // ------------------------------------------------------------------ choisir la place

    /**
     * @param at   le premier bloc libre au-dessus du sol, au milieu de la façade
     * @param gaze vers où regarde celui qui le pose : la façade lui fera face
     * @return la place, ou vide si le sol y est trop inégal ou sous l'eau
     */
    public static Optional<Site> site(ServerLevel level, StructureTemplate template, BlockPos at, Direction gaze) {
        Rotation turn = Rotation.NONE;
        for (Rotation one : Rotation.values()) {
            turn = one.rotate(Direction.EAST) == gaze.getOpposite() ? one : turn; // la façade, sur le plan
        }
        Vec3i size = template.getSize(turn);
        int deep = gaze.getAxis() == Direction.Axis.X ? size.getX() : size.getZ();
        BlockPos corner = at.relative(gaze, deep / 2).offset(-(size.getX() / 2), 0, -(size.getZ() / 2));
        Integer floor = floor(level, corner, size);
        if (floor == null || Math.abs(floor - at.getY()) > UNEVEN) {
            return Optional.empty();
        }
        corner = corner.atY(floor);
        return Optional.of(new Site(corner, turn, BoundingBox.fromCorners(corner,
            corner.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))));
    }

    /** Le premier niveau au-dessus du sol le plus haut, ou {@code null} si le sol est trop inégal ou sous l'eau. */
    private static Integer floor(ServerLevel level, BlockPos corner, Vec3i size) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int x = corner.getX(); x < corner.getX() + size.getX(); x++) {
            for (int z = corner.getZ(); z < corner.getZ() + size.getZ(); z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                if (!level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) {
                    return null;
                }
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        return high - low > UNEVEN ? null : high;
    }

    /**
     * Ce qui empêche de bâtir là, ou vide.
     *
     * @param name « Le marché », « Le phare »
     */
    public static Optional<String> refusal(ServerLevel level, Isle isle, BoundingBox box, String name) {
        for (int x : new int[] {box.minX(), box.maxX()}) {
            for (int z : new int[] {box.minZ(), box.maxZ()}) {
                if (!Isles.isleAt(level, new BlockPos(x, box.minY(), z)).filter(isle::equals).isPresent()) {
                    return Optional.of(name + " dépasserait de l'île.");
                }
            }
        }
        BlockPos mast = IsleLedger.of(level.getServer()).mastOf(isle.id()).map(GlobalPos::pos).orElseThrow();
        if (AABB.of(box).distanceToSqr(mast.getCenter()) < FROM_MAST * FROM_MAST) {
            return Optional.of("Trop près du mât : on s'y bat. Éloignez-vous un peu.");
        }
        if (HavenGuard.crowds(level, box)) {
            return Optional.of("Trop près du port. Allez plus loin sur l'île.");
        }
        for (BlockPos pos : inside(box)) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !(state.canBeReplaced() && state.getFluidState().isEmpty())) {
                return Optional.of("La place n'est pas libre : " + state.getBlock().getName().getString() + " en "
                    + pos.toShortString() + ".");
            }
        }
        return Optional.empty();
    }

    private static Iterable<BlockPos> inside(BoundingBox box) {
        return BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    // ------------------------------------------------------------------ monter, teindre, démonter

    /** @param foot ce qui comble les creux du sol sous ses murs */
    public static Edifice raise(ServerLevel level, StructureTemplate template, Site site, String colour, BlockState foot) {
        BoundingBox box = site.box;
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(site.turn).setKeepLiquids(false);
        BlockPos origin = template.getZeroPositionWithTransform(site.corner, Mirror.NONE, site.turn);
        List<Long> blocks = new ArrayList<>();
        List<Long> cloth = new ArrayList<>();
        // Hors du journal des îles : remettre l'île en état ne doit pas effacer le bâtiment.
        BlockPos heart = IsleJournal.unrecorded(() -> {
            for (BlockPos pos : inside(box)) {
                if (!level.getBlockState(pos).isAir()) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), CLIENTS); // une touffe d'herbe
                }
            }
            template.placeInWorld(level, origin, origin, settings, level.getRandom(), CLIENTS);
            BlockPos stands = box.getCenter();
            for (StructureTemplate.StructureBlockInfo mark : template.filterBlocks(origin, settings, Blocks.STRUCTURE_BLOCK)) {
                level.setBlock(mark.pos(), Blocks.AIR.defaultBlockState(), CLIENTS);
                stands = mark.pos();
            }
            for (BlockPos pos : inside(box)) {
                BlockState state = level.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                blocks.add(pos.asLong());
                if (dyes(level, pos, state)) {
                    cloth.add(pos.asLong());
                    dye(level, pos.immutable(), colour);
                }
                for (BlockPos under = pos.below(); pos.getY() == box.minY() && level.getBlockState(under).canBeReplaced()
                        && box.minY() - under.getY() <= UNEVEN; under = under.below()) {
                    level.setBlock(under, foot, CLIENTS);
                    blocks.add(under.asLong());
                }
            }
            return stands;
        });
        // Au tour du serveur, après qu'il les a inscrits : un baril attirerait les villageois, qui viendraient y travailler.
        level.getServer().execute(() -> attract(level, blocks, false));
        Direction front = site.turn.rotate(Direction.EAST);
        BlockPos before = box.getCenter().relative(front, Math.max(box.getXSpan(), box.getZSpan()) / 2 + 2);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, before.getX(), before.getZ());
        for (LivingEntity one : level.getEntitiesOfClass(LivingEntity.class, AABB.of(box))) {
            one.teleportTo(before.getX() + 0.5, ground, before.getZ() + 0.5);
        }
        BoundingBox whole = BoundingBox.encapsulatingPositions(blocks.stream().map(BlockPos::of).toList()).orElse(box);
        return new Edifice(level.dimension(), heart, front, whole, longs(blocks), longs(cloth), colour);
    }

    private static long[] longs(List<Long> all) {
        return all.stream().mapToLong(Long::longValue).toArray();
    }

    /** Sur le plan, la laine et les bannières rouges, et le pavillon uni, prennent la couleur de l'équipage. */
    private static boolean dyes(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(Blocks.RED_WOOL) || state.is(Blocks.RED_WALL_BANNER)
            || level.getBlockEntity(pos) instanceof GreatFlag flag && flag.cloth().startsWith(GreatFlag.PLAIN);
    }

    private static void dye(ServerLevel level, BlockPos pos, String colour) {
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) instanceof GreatFlag flag) {
            flag.dye(colour);
        } else if (state.getBlock() instanceof WallBannerBlock) {
            level.setBlock(pos, block(colour + "_wall_banner").setValue(WallBannerBlock.FACING,
                state.getValue(WallBannerBlock.FACING)), CLIENTS);
        } else {
            level.setBlock(pos, block(colour + "_wool"), CLIENTS);
        }
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.get(new ResourceLocation(id)).defaultBlockState();
    }

    private static void attract(ServerLevel level, List<Long> blocks, boolean open) {
        for (long at : blocks) {
            BlockPos pos = BlockPos.of(at);
            PoiTypes.forState(level.getBlockState(pos)).ifPresent(type -> {
                if (open) {
                    level.getPoiManager().add(pos, type);
                } else {
                    level.getPoiManager().remove(pos);
                }
            });
        }
    }

    /** L'île a changé de main : la toile aussi. */
    public Edifice dyed(ServerLevel level, String due) {
        IsleJournal.unrecorded(() -> {
            for (long at : cloth) {
                dye(level, BlockPos.of(at), due);
            }
            return 0;
        });
        return new Edifice(dimension, heart, front, box, blocks, cloth, due);
    }

    public void raze(ServerLevel level) {
        List<Long> last = new ArrayList<>();
        for (long at : blocks) {
            last.add(0, at);
        }
        attract(level, last, true); // le jeu les rayera en les retirant
        IsleJournal.unrecorded(() -> {
            for (long at : last) {
                // Sans prévenir les voisins : l'enseigne tomberait par terre.
                level.setBlock(BlockPos.of(at), Blocks.AIR.defaultBlockState(),
                    CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
            return 0;
        });
    }

    // ------------------------------------------------------------------ garder

    public CompoundTag save() {
        CompoundTag one = new CompoundTag();
        one.putString("dimension", dimension.location().toString());
        one.putLong("keeper", heart.asLong());
        one.putInt("front", front.get2DDataValue());
        one.putIntArray("box", new int[] {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()});
        one.putLongArray("blocks", blocks);
        one.putLongArray("cloth", cloth);
        one.putString("colour", colour);
        return one;
    }

    public static Edifice load(CompoundTag one) {
        int[] b = one.getIntArray("box");
        return new Edifice(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(one.getString("dimension"))),
            BlockPos.of(one.getLong("keeper")), Direction.from2DDataValue(one.getInt("front")),
            new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]), one.getLongArray("blocks"), one.getLongArray("cloth"),
            one.getString("colour"));
    }
}
