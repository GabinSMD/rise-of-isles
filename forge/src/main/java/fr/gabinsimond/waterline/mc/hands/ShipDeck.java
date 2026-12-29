package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.DeckWalk;
import fr.gabinsimond.waterline.core.crew.DeckWalk.Cell;
import fr.gabinsimond.waterline.mc.block.AnchorBlock;
import fr.gabinsimond.waterline.mc.block.HelmBlock;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.block.YardBlock;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlock;
import fr.gabinsimond.waterline.mc.gunnery.PumpBlock;
import fr.gabinsimond.waterline.mc.ship.ShipBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/** Un navire vu par son équipage : où sont la barre, les pièces, les vergues, et par où l'on passe. */
final class ShipDeck implements DeckWalk.Deck {

    final ServerLevel level;
    final LoadedServerShip ship;
    final long drawn;
    /** La barre, ou {@code null}. */
    BlockPos helm;
    Direction ahead = Direction.NORTH;
    BlockPos anchor;
    final List<BlockPos> guns = new ArrayList<>();
    final List<BlockPos> pumps = new ArrayList<>();
    /** Une vergue par voile, et non chacun de ses blocs. */
    final List<BlockPos> yards = new ArrayList<>();
    /** Les toiles à recoudre. */
    final List<BlockPos> torn = new ArrayList<>();
    private final BlockPos middle;

    private ShipDeck(ServerLevel level, LoadedServerShip ship, AABBic box) {
        this.level = level;
        this.ship = ship;
        drawn = level.getGameTime();
        middle = new BlockPos(Math.floorDiv(box.minX() + box.maxX(), 2), Math.floorDiv(box.minY() + box.maxY(), 2),
            Math.floorDiv(box.minZ() + box.maxZ(), 2));
    }

    /** Lit le navire, ou rend {@code null} s'il n'est pas encore lisible. */
    static ShipDeck survey(ServerLevel level, LoadedServerShip ship) {
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return null;
        }
        ShipDeck deck = new ShipDeck(level, ship, box);
        List<BlockPos> spars = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = ShipBlocks.at(level, pos);
            if (state.isAir()) {
                continue;
            }
            if (state.getBlock() instanceof HelmBlock && deck.helm == null) {
                deck.helm = pos.immutable();
                deck.ahead = HelmBlock.ahead(state);
            } else if (state.getBlock() instanceof AnchorBlock && deck.anchor == null) {
                deck.anchor = pos.immutable();
            } else if (state.getBlock() instanceof CannonBlock) {
                deck.guns.add(pos.immutable());
            } else if (state.getBlock() instanceof PumpBlock) {
                deck.pumps.add(pos.immutable());
            } else if (state.is(WaterlineBlocks.YARD.get())) {
                spars.add(pos.immutable());
            } else if (state.is(WaterlineBlocks.SAIL.get()) && state.getValue(SailBlock.INTEGRITY) < 4) {
                deck.torn.add(pos.immutable());
            }
        }
        while (!spars.isEmpty()) {
            BlockPos first = spars.get(0);
            List<BlockPos> whole = YardBlock.whole(level, first, level.getBlockState(first).getValue(YardBlock.AXIS));
            spars.removeAll(whole);
            whole.stream().filter(yard -> level.getBlockState(yard.below()).is(WaterlineBlocks.SAIL.get()))
                .findFirst().ifPresent(deck.yards::add);
        }
        return deck;
    }

    // ------------------------------------------------------------------ marcher

    static Cell cell(BlockPos pos) {
        return new Cell(pos.getX(), pos.getY(), pos.getZ());
    }

    static BlockPos block(Cell cell) {
        return new BlockPos(cell.x(), cell.y(), cell.z());
    }

    private static boolean hatch(BlockState state) {
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock
            || state.getBlock() instanceof FenceGateBlock;
    }

    private VoxelShape shape(Cell at) {
        BlockPos pos = block(at);
        return ShipBlocks.at(level, pos).getCollisionShape(level, pos);
    }

    /** L'équipage sait ouvrir une porte et une écoutille. */
    @Override
    public boolean open(Cell at) {
        VoxelShape shape = shape(at);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.2 || hatch(ShipBlocks.at(level, block(at)));
    }

    /** Une voile n'est pas un plancher, une rambarde non plus. */
    @Override
    public boolean floor(Cell at) {
        BlockState state = ShipBlocks.at(level, block(at));
        VoxelShape shape = shape(at);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) <= 1 && !state.is(WaterlineBlocks.SAIL.get())
            && !(state.getBlock() instanceof DoorBlock);
    }

    @Override
    public boolean climbable(Cell at) {
        BlockState state = ShipBlocks.at(level, block(at));
        return state.is(BlockTags.CLIMBABLE) || !state.getFluidState().isEmpty()
            || state.getBlock() instanceof TrapDoorBlock && ShipBlocks.at(level, block(at).below()).is(BlockTags.CLIMBABLE);
    }

    /** La hauteur exacte des pieds dans cette case : sur une dalle, un peu plus bas. */
    double height(Cell at) {
        VoxelShape under = shape(new Cell(at.x(), at.y() - 1, at.z()));
        VoxelShape here = shape(at);
        if (!here.isEmpty() && here.max(Direction.Axis.Y) <= 0.2) {
            return at.y() + here.max(Direction.Axis.Y);
        }
        return under.isEmpty() ? at.y() : at.y() - 1 + Math.min(1, under.max(Direction.Axis.Y));
    }

    /** Une case où se tenir près de là, sur le pont plutôt qu'en l'air ou dans la cale, et que personne n'occupe. */
    Cell footing(BlockPos near, List<Cell> taken) {
        DeckWalk.Deck free = new DeckWalk.Deck() {
            @Override
            public boolean open(Cell at) {
                return ShipDeck.this.open(at) && !taken.contains(at);
            }

            @Override
            public boolean floor(Cell at) {
                return ShipDeck.this.floor(at);
            }

            @Override
            public boolean climbable(Cell at) {
                return false;
            }
        };
        for (int reach : new int[] {1, 3, 7}) {
            Cell found = DeckWalk.footing(free, cell(near), reach);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    BlockPos middle() {
        return helm == null ? middle : new BlockPos(middle.getX(), helm.getY(), middle.getZ());
    }

    // ------------------------------------------------------------------ la cale

    private List<Container> holds() {
        List<Container> found = new ArrayList<>();
        ship.getActiveChunksSet().forEach((x, z) -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk != null) {
                for (BlockEntity holder : chunk.getBlockEntities().values()) {
                    if (holder instanceof Container chest) {
                        found.add(chest);
                    }
                }
            }
        });
        return found;
    }

    int count(Predicate<ItemStack> wanted) {
        int count = 0;
        for (Container chest : holds()) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                count += wanted.test(chest.getItem(slot)) ? chest.getItem(slot).getCount() : 0;
            }
        }
        return count;
    }

    /** Prend un de ces objets dans les coffres du bord, ou rend faux. */
    boolean take(Predicate<ItemStack> wanted) {
        for (Container chest : holds()) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                if (!chest.getItem(slot).isEmpty() && wanted.test(chest.getItem(slot))) {
                    chest.removeItem(slot, 1);
                    chest.setChanged();
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ blessures

    Map<BlockPos, BlockState> wounds() {
        return HandsLedger.of(level.getServer()).woundsOf(ship.getId());
    }
}
