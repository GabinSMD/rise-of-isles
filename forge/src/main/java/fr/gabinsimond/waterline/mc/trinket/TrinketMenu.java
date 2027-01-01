package fr.gabinsimond.waterline.mc.trinket;

import fr.gabinsimond.waterline.core.trinket.Place;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Les emplacements de la parure, autour du personnage, et le sac à côté. */
public final class TrinketMenu extends AbstractContainerMenu {

    public static final int PLACES = Place.values().length;

    /** Les deux colonnes de chaque côté du personnage, et le sac. Mesures prises dans l'écran. */
    public static final int LEFT = 8;
    public static final int RIGHT = 101;
    public static final int FIRST = 42;
    public static final int STEP = 34;
    public static final int BAG_X = 144;
    public static final int BAG_Y = 108;

    /** Chez le joueur : le serveur remplira les cases. */
    TrinketMenu(int id, Inventory bag) {
        this(id, bag, new SimpleContainer(PLACES));
    }

    TrinketMenu(int id, Inventory bag, Container box) {
        super(TrinketRegistry.MENU.get(), id);
        for (Place place : Place.values()) {
            int i = place.ordinal();
            addSlot(new PlaceSlot(box, place, i < PLACES / 2 ? LEFT : RIGHT, FIRST + i % (PLACES / 2) * STEP));
        }
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(bag, 9 + i, BAG_X + i % 9 * 18, BAG_Y + i / 9 * 18));
        }
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(bag, i, BAG_X + i * 18, BAG_Y + 58));
        }
    }

    /** N'accepte que ce qui se porte là. */
    public static final class PlaceSlot extends Slot {

        private final Place place;

        private PlaceSlot(Container box, Place place, int x, int y) {
            super(box, place.ordinal(), x, y);
            this.place = place;
        }

        public Place place() {
            return place;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.getItem() instanceof TrinketItem one && one.trinket().place() == place;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        boolean moved = index < PLACES ? moveItemStackTo(stack, PLACES, slots.size(), false)
            : moveItemStackTo(stack, 0, PLACES, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive();
    }
}
