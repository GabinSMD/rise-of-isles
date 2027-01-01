package fr.gabinsimond.waterline.mc.client.trinket;

import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.trinket.TrinketMenu;
import fr.gabinsimond.waterline.mc.trinket.TrinketMenu.PlaceSlot;
import fr.gabinsimond.waterline.mc.trinket.TrinketRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** La parure : le personnage au milieu de ses huit emplacements, le sac à droite. */
public final class TrinketScreen extends AbstractContainerScreen<TrinketMenu> {

    private static final int WIDTH = 316;
    private static final int TOP = Tabs.BAR + 8;
    private static final int TALL = 162;
    private static final int FIGURE = 125;
    private static final int BAG = FIGURE + 6;
    private static final int FOOT = TOP + TALL + 6;

    TrinketScreen(TrinketMenu menu, Inventory bag, Component title) {
        super(menu, bag, title);
        imageWidth = WIDTH;
        imageHeight = FOOT + 20;
    }

    @Override
    protected void init() {
        super.init();
        Tabs.bar(leftPos + WIDTH / 2, topPos, Tabs.TRINKETS, this::addRenderableWidget);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        super.render(graphics, mouseX, mouseY, partial);
        if (hoveredSlot instanceof PlaceSlot slot && !slot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Look.text(slot.place().title()), mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        Tabs.backdrop(graphics, x + WIDTH / 2, y);
        Look.card(graphics, x, y + TOP, FIGURE, TALL);
        Look.card(graphics, x + BAG, y + TOP, WIDTH - BAG, TALL);
        Look.title(graphics, "Parure", x + BAG + 12, y + TOP + 12);
        Look.wrap(graphics, Look.text("Pour l'allure seulement, rien ne change au combat. "
            + "Comme le reste du sac, ces objets tombent si vous mourez."), x + BAG + 12, y + TOP + 30,
            WIDTH - BAG - 22, 4, Palette.mist());
        Look.footer(graphics, "Les tenues et manteaux de votre rang, eux, ne se perdent jamais.", x, y + FOOT, WIDTH,
            Palette.mist());
        for (Slot slot : menu.slots) {
            boolean lit = slot instanceof PlaceSlot && slot.mayPlace(menu.getCarried());
            Look.slot(graphics, x + slot.x - 1, y + slot.y - 1, lit);
            if (slot instanceof PlaceSlot place && !slot.hasItem()) {
                ghost(graphics, place, x + slot.x, y + slot.y);
            }
        }
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + FIGURE / 2, y + TOP + TALL - 18, 62,
            x + FIGURE / 2f - mouseX, y + TOP + 46 - mouseY, minecraft.player);
    }

    /** Dans une case vide, l'ombre de ce qui s'y porte. */
    private static void ghost(GuiGraphics graphics, PlaceSlot slot, int x, int y) {
        for (Trinket one : Trinket.values()) {
            if (one.place() == slot.place()) {
                graphics.renderFakeItem(new ItemStack(TrinketRegistry.item(one)), x, y);
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(x, y, x + 16, y + 16, Palette.glass(0xC4, Palette.ground()));
                graphics.pose().popPose();
                return;
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    /** Un onglet remplace cet écran sans le fermer : le serveur doit l'apprendre, sinon il le croit toujours ouvert. */
    @Override
    public void removed() {
        super.removed();
        if (minecraft.player != null && minecraft.player.containerMenu == menu) {
            minecraft.player.connection.send(new ServerboundContainerClosePacket(menu.containerId));
            minecraft.player.containerMenu = minecraft.player.inventoryMenu;
        }
    }
}
