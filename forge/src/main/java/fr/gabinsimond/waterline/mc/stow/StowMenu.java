package fr.gabinsimond.waterline.mc.stow;

import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Le contenu d'un coffre de bord. Côté joueur, c'est l'écran de coffre du jeu ; les règles ne sont qu'ici, sur le serveur.
 */
final class StowMenu extends AbstractContainerMenu {

    /** Les rangées du plus grand coffre de marin. */
    static final int LOCKER_ROWS = 3;

    private final StowEntity at;
    private final int chest;
    /** Les premières places, où l'on peut ranger. Aux suivantes, on ne peut que reprendre. */
    private final int usable;
    private final Predicate<ItemStack> fits;
    private final BooleanSupplier open;

    private StowMenu(MenuType<?> type, int id, Inventory bag, StowEntity at, Container chest, int rows, int usableRows,
                     Predicate<ItemStack> fits, BooleanSupplier open) {
        super(type, id);
        this.at = at;
        this.chest = rows * 9;
        this.usable = usableRows * 9;
        this.fits = fits;
        this.open = open;
        for (int slot = 0; slot < this.chest; slot++) {
            addSlot(new Slot(chest, slot, 0, 0) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return getContainerSlot() < usable && fits.test(stack);
                }
            });
        }
        for (int slot = 0; slot < 36; slot++) {
            addSlot(new Slot(bag, (slot + 9) % 36, 0, 0)); // le sac, puis la ceinture
        }
    }

    static void openChest(ServerPlayer player, CrewChest chest) {
        show(player, chest, "Coffre d'équipage", (id, bag, who) -> new StowMenu(MenuType.GENERIC_9x6, id, bag, chest, chest,
            CrewChest.ROWS, CrewChest.ROWS, StowMenu::stows, () -> true));
    }

    static void openLocker(ServerPlayer player, Locker locker) {
        Container things = LockerLedger.of(player.server).of(player.getUUID());
        int usable = StowSettings.rows(CrewLedger.of(player.server).roster().roleOf(player.getUUID()));
        // Rangé quand on avait plus de place : on le montre, pour qu'il puisse être repris.
        int rows = usable;
        for (int slot = usable * 9; slot < things.getContainerSize(); slot++) {
            rows = things.getItem(slot).isEmpty() ? rows : slot / 9 + 1;
        }
        int shown = rows;
        MenuType<?> type = shown == 1 ? MenuType.GENERIC_9x1 : shown == 2 ? MenuType.GENERIC_9x2 : MenuType.GENERIC_9x3;
        show(player, locker, "Votre coffre", (id, bag, who) -> new StowMenu(type, id, bag, locker, things, shown, usable,
            stack -> stows(stack) && stack.getItem().canFitInsideContainerItems()
                && !Stowage.underFire(player.serverLevel(), locker.getBlockPos()),
            () -> Stowage.reaching(player, locker.getBlockPos()).allowed()));
    }

    private static void show(ServerPlayer player, StowEntity at, String title,
                             net.minecraft.world.inventory.MenuConstructor menu) {
        if (player.openMenu(new SimpleMenuProvider(menu, Component.literal(title))).isPresent()) {
            at.watch(player);
        }
    }

    /** Une caisse pèse dans la cale et se vole : rangée au coffre, elle ne ferait plus ni l'un ni l'autre. */
    private static boolean stows(ItemStack stack) {
        return !stack.is(PortRegistry.CRATE_ITEM.get());
    }

    StowEntity at() {
        return at;
    }

    @Override
    public boolean stillValid(Player player) {
        return at.reaches(player) && open.getAsBoolean();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        // Minecraft complète une pile entamée sans demander mayPlace : on le demande ici.
        if (index < chest ? !moveItemStackTo(stack, chest, slots.size(), true)
                : !fits.test(stack) || !moveItemStackTo(stack, 0, usable, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return before;
    }
}
