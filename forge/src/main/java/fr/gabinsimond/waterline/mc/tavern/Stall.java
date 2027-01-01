package fr.gabinsimond.waterline.mc.tavern;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Un étal : la fenêtre d'un coffre de Minecraft, dont on ne prend rien et où chaque objet est un bouton. Le serveur
 * décide seul, et le client n'a rien à apprendre.
 */
public final class Stall {

    private static final int WIDTH = 9;
    private static final double REACH = 6;

    private final Map<Integer, Consumer<ServerPlayer>> gestures = new HashMap<>();
    private String title = "";
    private final int rows;
    private final SimpleContainer shelf;
    private BiConsumer<ServerPlayer, Integer> pick = (player, slot) -> {};

    Stall() {
        this(3);
    }

    /** @param rows trois rangées, ou six */
    public Stall(int rows) {
        this.rows = rows;
        shelf = new SimpleContainer(WIDTH * rows);
    }

    /** Ce que fait un clic sur un objet de son propre sac : le geste reçoit sa place dans l'inventaire. */
    public void onPick(BiConsumer<ServerPlayer, Integer> gesture) {
        pick = gesture;
    }

    /** @param slot de gauche à droite puis de haut en bas, à partir de 0 */
    public void put(int slot, ItemStack stack, Consumer<ServerPlayer> gesture) {
        shelf.setItem(slot, stack);
        gestures.put(slot, gesture);
    }

    /** Un objet à regarder : son nom en or, et des lignes grises dessous. */
    public static ItemStack label(ItemStack stack, String name, List<String> lines) {
        stack.setHoverName(Component.literal(name).withStyle(style -> style.withColor(ChatFormatting.GOLD)
            .withItalic(false)));
        ListTag lore = new ListTag();
        for (String line : lines) {
            lore.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(line)
                .withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false)))));
        }
        stack.getOrCreateTagElement("display").put("Lore", lore);
        return stack;
    }

    /** Un étal déjà ouvert sous ce titre se regarnit sur place : la souris du joueur ne saute pas. */
    public void show(ServerPlayer player, String title) {
        if (player.containerMenu instanceof Menu open && open.stall().title.equals(title)
                && open.stall().rows == rows) {
            Stall old = open.stall();
            old.gestures.clear();
            old.gestures.putAll(gestures);
            old.pick = pick;
            for (int slot = 0; slot < shelf.getContainerSize(); slot++) {
                old.shelf.setItem(slot, shelf.getItem(slot));
            }
            return;
        }
        this.title = title;
        player.openMenu(new SimpleMenuProvider((id, bag, who) -> new Menu(id, bag), Component.literal(title)));
    }

    private final class Menu extends ChestMenu {

        private final Vec3 counter;

        Menu(int id, Inventory bag) {
            super(rows == 6 ? MenuType.GENERIC_9x6 : MenuType.GENERIC_9x3, id, bag, shelf, rows);
            counter = bag.player.position();
        }

        private Stall stall() {
            return Stall.this;
        }

        /** On ne traite pas de loin : s'éloigner ferme l'étal. */
        @Override
        public boolean stillValid(Player player) {
            return player.isAlive() && player.position().distanceToSqr(counter) < REACH * REACH;
        }

        /** Rien ne bouge jamais : ni l'étal, ni le sac tant que l'étal est ouvert. */
        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            sendAllDataToRemote();
            Consumer<ServerPlayer> gesture = gestures.get(slot);
            if (type == ClickType.PICKUP && gesture != null && player instanceof ServerPlayer sailor) {
                gesture.accept(sailor);
            } else if (type == ClickType.PICKUP && slot >= WIDTH * rows && slot < slots.size()
                    && player instanceof ServerPlayer sailor) {
                pick.accept(sailor, slots.get(slot).getContainerSlot());
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }
    }
}
