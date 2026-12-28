package fr.gabinsimond.waterline.mc.client.dress;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Met nos écrans à la place de l'accueil et de la pause, et complète l'inventaire. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
final class DressedScreens {

    private DressedScreens() {}

    /** Seulement les écrans du jeu lui-même : celui d'un autre mod reste le sien. */
    @SubscribeEvent
    static void opening(ScreenEvent.Opening event) {
        Class<?> asked = event.getNewScreen() == null ? null : event.getNewScreen().getClass();
        if (asked == TitleScreen.class && !Minecraft.getInstance().isDemo()) {
            event.setNewScreen(new HarbourTitleScreen());
        } else if (asked == PauseScreen.class
            && event.getNewScreen().getTitle().equals(Component.translatable("menu.game"))) {
            event.setNewScreen(new AnchorScreen()); // sans le menu (F3 + Échap), le titre est « menu.paused »
        }
    }

    @SubscribeEvent
    static void inventory(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof InventoryScreen screen) {
            for (Tabs tab : Tabs.values()) {
                event.addListener(new Tab(screen, tab));
            }
        }
    }

    /** La bourse, dans le coin que l'inventaire laisse vide sous l'établi. */
    @SubscribeEvent
    static void purse(ContainerScreenEvent.Render.Foreground event) {
        if (!(event.getContainerScreen() instanceof InventoryScreen)) {
            return;
        }
        var font = Minecraft.getInstance().font;
        var doubloon = PortRegistry.DOUBLOON.get();
        String count = String.valueOf(Minecraft.getInstance().player.getInventory().countItem(doubloon));
        GuiGraphics graphics = event.getGuiGraphics();
        graphics.renderItem(new ItemStack(doubloon), 152, 61);
        graphics.drawString(font, count, 150 - font.width(count), 66, Dress.GOLD);
    }

    @SubscribeEvent
    static void tooltip(RenderTooltipEvent.Color event) {
        event.setBackground(0xF4 << 24 | Dress.DARK_CLOTH & 0xFFFFFF);
        event.setBorderStart(Dress.BRASS);
        event.setBorderEnd(0xFF7C5C36);
    }

    /** Un onglet au-dessus de l'inventaire. Il suit le panneau quand le livre de recettes le pousse. */
    private static final class Tab extends BoardButton {

        private final InventoryScreen screen;
        private final int offset;

        Tab(InventoryScreen screen, Tabs tab) {
            super(0, 0, tab.width, Tabs.HEIGHT, tab.label, () -> Orders.give(tab.command));
            this.screen = screen;
            this.offset = tab.offset(Tabs.GAP);
            active = Orders.known(tab.command);
            setTooltip(Tooltip.create(Component.literal(tab.help)));
            follow();
        }

        private void follow() {
            setPosition(Tabs.start(screen.getGuiLeft(), screen.getXSize()) + offset,
                screen.getGuiTop() - Tabs.HEIGHT - 1);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            follow();
            super.render(graphics, mouseX, mouseY, partial);
        }
    }
}
