package fr.gabinsimond.waterline.mc.port;

import fr.gabinsimond.waterline.core.port.Contract;
import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.ItemHandlerHelper;
import org.joml.primitives.AABBdc;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** Marquer, remettre, compter et reprendre marchandises et doublons. */
public final class Goods {

    static final String CONTRACT = "Contrat";
    static final String MARK = "Marque";
    static final String CARGO = "Marchandise";

    /**
     * Un navire est « à quai » quand son bord est à cette distance du tableau, en blocs : partout le long
     * du ponton, et au bout.
     */
    public static final double DOCKSIDE = 40.0;

    private Goods() {}

    static ItemStack stack(Contract contract, int count) {
        boolean letters = contract.kind() == ContractKind.COURRIER;
        ItemStack stack = new ItemStack(
            letters ? PortRegistry.LETTER.get() : PortRegistry.CRATE_ITEM.get(), count);
        CompoundTag tag = new CompoundTag();
        tag.putInt(CONTRACT, contract.id());
        tag.putString(MARK, mark(contract));
        if (letters) {
            stack.setTag(tag);
        } else {
            // Minecraft recopie lui-même cette étiquette dans le bloc posé.
            stack.addTagElement(BlockItem.BLOCK_ENTITY_TAG, tag);
        }
        return stack;
    }

    /** Des caisses à revendre. Elles sont à qui les a : c'est ce qui les rend bonnes à voler. */
    public static ItemStack cargo(Commodity commodity, int count) {
        ItemStack stack = new ItemStack(PortRegistry.CRATE_ITEM.get(), count);
        CompoundTag tag = new CompoundTag();
        tag.putString(CARGO, commodity.id());
        tag.putString(MARK, commodity.title() + " de " + commodity.source().title());
        stack.addTagElement(BlockItem.BLOCK_ENTITY_TAG, tag);
        return stack;
    }

    static String mark(Contract contract) {
        return contract.kind() == ContractKind.EPAVE
            ? "Repêchée pour " + contract.to().title()
            : "De " + contract.from().title() + " à " + contract.to().title();
    }

    private static CompoundTag label(ItemStack stack) {
        CompoundTag tag = stack.is(PortRegistry.LETTER.get())
            ? stack.getTag() : BlockItem.getBlockEntityData(stack);
        return tag == null ? new CompoundTag() : tag;
    }

    static String markOf(ItemStack stack) {
        return label(stack).getString(MARK);
    }

    /** Vrai pour ce qui n'appartient pas à qui le porte : la cargaison ou le courrier d'un contrat. */
    public static boolean entrusted(ItemStack stack) {
        return (stack.is(PortRegistry.LETTER.get()) || stack.is(PortRegistry.CRATE_ITEM.get()))
            && label(stack).contains(CONTRACT);
    }

    /** Ce que contient une caisse, en clair. */
    public static String inside(ItemStack crate) {
        String mark = markOf(crate);
        return mark.isEmpty() ? "Caisse vide" : mark;
    }

    private static boolean belongs(ItemStack stack, Contract contract) {
        return (stack.is(PortRegistry.LETTER.get()) || stack.is(PortRegistry.CRATE_ITEM.get()))
            && label(stack).getInt(CONTRACT) == contract.id();
    }

    public static void give(ServerPlayer player, ItemStack stack) {
        // Par piles entières : un objet au-delà de sa pile maximale se perdrait à la sauvegarde.
        while (!stack.isEmpty()) {
            ItemHandlerHelper.giveItemToPlayer(player, stack.split(stack.getMaxStackSize()));
        }
    }

    public static void pay(ServerPlayer player, int doubloons) {
        Item coin = PortRegistry.DOUBLOON.get();
        give(player, new ItemStack(coin, doubloons));
    }

    /** Les doublons que le joueur porte sur lui. */
    public static int purse(ServerPlayer player) {
        return player.getInventory().countItem(PortRegistry.DOUBLOON.get());
    }

    /** Prend la somme, ou ne prend rien et rend faux s'il en manque. */
    public static boolean charge(ServerPlayer player, int doubloons) {
        if (purse(player) < doubloons) {
            return false;
        }
        int left = doubloons;
        Inventory bag = player.getInventory();
        for (int slot = 0; slot < bag.getContainerSize() && left > 0; slot++) {
            if (bag.getItem(slot).is(PortRegistry.DOUBLOON.get())) {
                left -= bag.removeItem(slot, left).getCount();
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ dans le sac

    static int carried(ServerPlayer player, Contract contract) {
        int found = 0;
        Inventory bag = player.getInventory();
        for (int slot = 0; slot < bag.getContainerSize(); slot++) {
            ItemStack stack = bag.getItem(slot);
            found += belongs(stack, contract) ? stack.getCount() : 0;
        }
        return found;
    }

    /** Reprend jusqu'à {@code limit} marchandises dans le sac, et dit combien. */
    static int takeCarried(ServerPlayer player, Contract contract, int limit) {
        int taken = 0;
        Inventory bag = player.getInventory();
        for (int slot = 0; slot < bag.getContainerSize() && taken < limit; slot++) {
            ItemStack stack = bag.getItem(slot);
            if (belongs(stack, contract)) {
                taken += bag.removeItem(slot, limit - taken).getCount();
            }
        }
        return taken;
    }

    private static Commodity cargoIn(ItemStack stack) {
        return stack.is(PortRegistry.CRATE_ITEM.get())
            ? Commodity.byId(label(stack).getString(CARGO)).orElse(null) : null;
    }

    /** Les caisses à revendre que ce joueur porte sur lui. */
    public static Map<Commodity, Integer> cargoCarried(ServerPlayer player) {
        Map<Commodity, Integer> held = new EnumMap<>(Commodity.class);
        Inventory bag = player.getInventory();
        for (int slot = 0; slot < bag.getContainerSize(); slot++) {
            Commodity goods = cargoIn(bag.getItem(slot));
            if (goods != null) {
                held.merge(goods, bag.getItem(slot).getCount(), Integer::sum);
            }
        }
        return held;
    }

    /** Reprend jusqu'à {@code limit} de ces caisses dans le sac, et dit combien. */
    public static int takeCargo(ServerPlayer player, Commodity goods, int limit) {
        int taken = 0;
        Inventory bag = player.getInventory();
        for (int slot = 0; slot < bag.getContainerSize() && taken < limit; slot++) {
            if (cargoIn(bag.getItem(slot)) == goods) {
                taken += bag.removeItem(slot, limit - taken).getCount();
            }
        }
        return taken;
    }

    // ------------------------------------------------------------------ à bord

    /** Les caisses de ce contrat posées sur un navire à quai. */
    static List<BlockPos> aboard(ServerLevel level, BlockPos board, Contract contract) {
        return aboard(level, board, ship -> true, crate -> crate.contract() == contract.id());
    }

    /**
     * Les caisses à revendre posées sur les navires à quai de ce joueur ou de son équipage. Sans
     * cette condition, n'importe qui au tableau vendrait la cale du voisin.
     */
    public static List<BlockPos> cargoAboard(ServerPlayer player, BlockPos board,
                                             Commodity commodity) {
        CrewLedger crews = CrewLedger.of(player.server);
        return aboard(player.serverLevel(), board,
            ship -> crews.mayUse(ship.getId(), player.getUUID()),
            crate -> crate.cargo().equals(commodity.id()));
    }

    /** Toute caisse à revendre posée sur un navire de cet équipage et qui répond à la condition. */
    public static List<BlockPos> cargoOn(ServerPlayer player, Predicate<LoadedServerShip> where) {
        return cargoOn(player, where, cargo -> !cargo.isEmpty());
    }

    /** La même chose pour une seule marchandise. */
    public static List<BlockPos> cargoOn(ServerPlayer player, Predicate<LoadedServerShip> where, Commodity goods) {
        return cargoOn(player, where, goods.id()::equals);
    }

    private static List<BlockPos> cargoOn(ServerPlayer player, Predicate<LoadedServerShip> where,
                                          Predicate<String> goods) {
        CrewLedger crews = CrewLedger.of(player.server);
        return aboard(player.serverLevel(),
            ship -> where.test(ship) && crews.masterOf(ship.getId())
                .filter(master -> crews.roster().together(master, player.getUUID())).isPresent(),
            crate -> goods.test(crate.cargo()));
    }

    private static List<BlockPos> aboard(ServerLevel level, BlockPos board,
                                         Predicate<LoadedServerShip> mine,
                                         Predicate<CrateBlockEntity> wanted) {
        return aboard(level, ship -> distance(ship.getWorldAABB(), board) <= DOCKSIDE
            && mine.test(ship), wanted);
    }

    private static List<BlockPos> aboard(ServerLevel level, Predicate<LoadedServerShip> mine,
                                         Predicate<CrateBlockEntity> wanted) {
        List<BlockPos> crates = new ArrayList<>();
        String dimension = VSGameUtilsKt.getDimensionId(level);
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            AABBic box = ship.getShipAABB();
            if (box == null || !dimension.equals(ship.getChunkClaimDimension())
                    || !mine.test(ship)) {
                continue;
            }
            // Par tronçon plutôt que bloc par bloc : un grand navire en compte des centaines
            // de milliers, et seules les caisses ont un contenu à lire.
            for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
                for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                    for (BlockEntity holder : level.getChunk(cx, cz).getBlockEntities().values()) {
                        if (holder instanceof CrateBlockEntity crate
                                && wanted.test(crate)) {
                            crates.add(crate.getBlockPos().immutable());
                        }
                    }
                }
            }
        }
        return crates;
    }

    static int takeAboard(ServerLevel level, BlockPos board, Contract contract, int limit) {
        List<BlockPos> crates = aboard(level, board, contract);
        int taken = Math.min(limit, crates.size());
        unload(level, crates.subList(0, taken));
        return taken;
    }

    public static void unload(ServerLevel level, List<BlockPos> crates) {
        for (BlockPos pos : crates) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** Du bord de la coque au tableau. Nul si le tableau est dans la boîte du navire. */
    public static double distance(AABBdc hull, BlockPos at) {
        double x = at.getX() + 0.5;
        double y = at.getY() + 0.5;
        double z = at.getZ() + 0.5;
        double dx = Math.max(Math.max(hull.minX() - x, 0.0), x - hull.maxX());
        double dy = Math.max(Math.max(hull.minY() - y, 0.0), y - hull.maxY());
        double dz = Math.max(Math.max(hull.minZ() - z, 0.0), z - hull.maxZ());
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
