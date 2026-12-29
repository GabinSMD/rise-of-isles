package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.net.ContractAction;
import fr.gabinsimond.waterline.mc.net.ContractAction.Verb;
import fr.gabinsimond.waterline.mc.net.ContractView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Le contrat en cours : ce qu'il reste à livrer à gauche, le cap à suivre à droite.
 *
 * <p>Le serveur rédige. Seul le cap se calcule ici, pour suivre le navire pendant qu'on lit.
 */
public final class ContractScreen extends Screen {

    private static final int WIDTH = 316;
    private static final int HEIGHT = 190;
    private static final int SHEET_WIDTH = 200;
    private static final int COMPASS_WIDTH = WIDTH - SHEET_WIDTH - 6;
    private static final int TOP = Tabs.BAR + 8;
    private static final int TALL = 134;
    private static final int BUTTON_WIDTH = 72;
    private static final int COMPASS = 64;

    /** Plus près, un cap ne veut plus rien dire. */
    private static final double THERE = 8;

    private ContractView view;
    private boolean sure;
    private int left;
    private int top;

    private ContractScreen(ContractView view) {
        super(Component.literal("Votre contrat"));
        this.view = view;
    }

    public static void receive(ContractView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof ContractScreen screen) {
            screen.view = view;
            screen.sure = false;
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new ContractScreen(view));
        }
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        Tabs.bar(left + WIDTH / 2, top, Tabs.CONTRACT, this::addRenderableWidget);
        if (view.kind().isEmpty()) {
            return;
        }
        int y = top + TOP + TALL + 6;
        LookButton deliver = new LookButton(left + WIDTH - BUTTON_WIDTH, y, BUTTON_WIDTH, 20, Kind.MAIN,
            "Livrer", () -> WaterlineNetwork.ask(new ContractAction(Verb.DELIVER)));
        deliver.active = view.ready();
        addRenderableWidget(deliver);
        addRenderableWidget(new LookButton(left + WIDTH - 2 * BUTTON_WIDTH - 4, y, BUTTON_WIDTH, 20,
            Kind.LOOSE, sure ? "Vraiment ?" : "Abandonner", this::abandon));
    }

    /** Les marchandises disparaissent avec le contrat : on le demande deux fois. */
    private void abandon() {
        if (sure) {
            WaterlineNetwork.ask(new ContractAction(Verb.ABANDON));
        } else {
            sure = true;
            rebuildWidgets();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        Tabs.backdrop(graphics, left + WIDTH / 2, top);
        sheet(graphics, left, top + TOP);
        heading(graphics, left + SHEET_WIDTH + 6, top + TOP);
        int room = view.kind().isEmpty() ? WIDTH - 8 : WIDTH - 2 * BUTTON_WIDTH - 16;
        Look.wrap(graphics, Look.text(sure ? "Les marchandises seront perdues." : view.footer()),
            left + 4, top + TOP + TALL + 12, room, 2, sure ? Look.CORAL : Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
    }

    // ------------------------------------------------------------------ le contrat

    private void sheet(GuiGraphics graphics, int x, int y) {
        Look.card(graphics, x, y, SHEET_WIDTH, TALL);
        Look.title(graphics, view.title(), x + 12, y + 14);
        Look.wrap(graphics, Look.text(view.text()), x + 12, y + 35, SHEET_WIDTH - 24, 3, Palette.mist());
        if (view.kind().isEmpty()) {
            if (view.honoured() > 0) {
                Look.draw(graphics, Look.text(view.honoured() == 1 ? "Un contrat honoré"
                    : view.honoured() + " contrats honorés"), x + 12, y + 114, Look.GOLD);
            }
            return;
        }
        ItemStack goods = new ItemStack(view.kind().get() == ContractKind.COURRIER
            ? PortRegistry.LETTER.get() : PortRegistry.CRATE_ITEM.get());
        int row = Math.min(view.quantity(), 9);
        for (int i = 0; i < row; i++) {
            int at = x + 12 + i * 19;
            boolean done = i < view.delivered();
            Look.slot(graphics, at, y + 76, done);
            graphics.renderItem(goods, at + 1, y + 77);
            if (!done) { // pas encore livrée : à demi effacée
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(at + 1, y + 77, at + 17, y + 93, Palette.glass(0x90, Palette.ground()));
                graphics.pose().popPose();
            }
        }
        Look.rule(graphics, x + 12, y + 104, SHEET_WIDTH - 24);
        Look.draw(graphics, Look.text(view.delivered() + " sur " + view.quantity()), x + 12, y + 114,
            Look.SAIL);
        graphics.renderItem(new ItemStack(PortRegistry.DOUBLOON.get()), x + SHEET_WIDTH - 28, y + 110);
        Look.drawRight(graphics, Look.strong(String.valueOf(view.reward())), x + SHEET_WIDTH - 31, y + 114,
            Look.GOLD);
    }

    // ------------------------------------------------------------------ le cap

    private void heading(GuiGraphics graphics, int x, int y) {
        Look.card(graphics, x, y, COMPASS_WIDTH, TALL);
        int middle = x + COMPASS_WIDTH / 2;
        ContractView.Target target = view.target().orElse(null);
        if (target == null) {
            compass(graphics, middle, y + 8, 0);
            Look.drawCentered(graphics, Look.strong("Aucun port"), middle, y + 82, Look.GOLD);
            Look.drawCentered(graphics, Look.text("dans ce monde"), middle, y + 94, Look.SAIL);
            return;
        }
        double dx = target.x() + 0.5 - minecraft.player.getX();
        double dz = target.z() + 0.5 - minecraft.player.getZ();
        boolean there = Math.hypot(dx, dz) < THERE;
        compass(graphics, middle, y + 8, there ? 0
            : Math.toDegrees(Math.atan2(dx, -dz)) - minecraft.player.getYRot() - 180);
        Look.drawCentered(graphics, Look.strong(target.name()), middle, y + 80, Look.GOLD);
        var lines = font.split(Look.text(there ? "Vous y êtes."
            : WreckSite.direction((int) Math.round(dx), (int) Math.round(dz))), COMPASS_WIDTH - 10);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), middle - font.width(lines.get(i)) / 2, y + 93 + i * 11,
                Look.SAIL, false);
        }
        Look.drawCentered(graphics, Look.text(target.x() + ", " + target.z()), middle, y + 116, Palette.mist());
    }

    /**
     * La boussole du jeu, en grand : l'aiguille vers le haut, c'est droit devant soi.
     *
     * @param degrees l'angle du but, dans le sens des aiguilles d'une montre
     */
    private void compass(GuiGraphics graphics, int middle, int y, double degrees) {
        int needle = Math.floorMod((int) Math.round(degrees * 32 / 360) + 16, 32);
        var sprite = minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(
            new ResourceLocation(String.format(Locale.ROOT, "item/compass_%02d", needle)));
        graphics.blit(middle - COMPASS / 2, y, 0, COMPASS, COMPASS, sprite);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
