package fr.gabinsimond.waterline.mc.client;

import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Dress;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.net.ContractAction;
import fr.gabinsimond.waterline.mc.net.ContractAction.Verb;
import fr.gabinsimond.waterline.mc.net.ContractView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Le contrat en cours : la feuille à gauche, le cap à suivre à droite.
 *
 * <p>Le serveur rédige. Seul le cap se calcule ici, pour suivre le navire pendant qu'on lit.
 */
public final class ContractScreen extends Screen {

    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/journal.png");

    private static final int WIDTH = 316;
    private static final int HEIGHT = 204;
    private static final int SHEET_LEFT = 14;
    private static final int SHEET_WIDTH = 172;
    private static final int COMPASS_LEFT = 192;
    private static final int COMPASS_WIDTH = 110;
    private static final int TOP = 42;
    private static final int TALL = 126;
    private static final int ROSE = 66;
    private static final int CRATE = 16;

    private static final int FADED_INK = 0xFF5B3B1A;
    private static final int RULE = 0xFF7C5C36;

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
        Tabs.above(left, top, Tabs.CONTRACT, this::addRenderableWidget);
        if (view.kind().isEmpty()) {
            return;
        }
        int second = left + WIDTH - 14 - PlankButton.WIDTH;
        PlankButton deliver = new PlankButton(second - PlankButton.WIDTH - 4, top + 176, "Livrer",
            () -> WaterlineNetwork.ask(new ContractAction(Verb.DELIVER)));
        deliver.active = view.ready();
        addRenderableWidget(deliver);
        addRenderableWidget(new PlankButton(second, top + 176, sure ? "Vraiment ?" : "Abandonner",
            this::abandon));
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
        renderBackground(graphics);
        Dress.panel(graphics, left, top, WIDTH, HEIGHT);
        graphics.drawString(font, title.copy().withStyle(Dress.TITLE), left + 15, top + 10,
            Dress.GOLD);
        graphics.drawString(font, switch (view.honoured()) {
            case 0 -> "Aucun contrat honoré pour l'instant";
            case 1 -> "Un contrat honoré";
            default -> view.honoured() + " contrats honorés";
        }, left + 15, top + 29, Dress.CREAM);
        sheet(graphics, left + SHEET_LEFT, top + TOP);
        heading(graphics, left + COMPASS_LEFT, top + TOP);
        int room = view.kind().isEmpty() ? WIDTH - 30 : 112;
        String footer = sure ? "Les marchandises seront perdues." : view.footer();
        var lines = font.split(Component.literal(footer), room);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), left + 15, top + 175 + i * 10, Dress.CREAM);
        }
        super.render(graphics, mouseX, mouseY, partial);
    }

    // ------------------------------------------------------------------ la feuille

    private void sheet(GuiGraphics graphics, int x, int y) {
        Dress.paper(graphics, x, y, SHEET_WIDTH, TALL);
        graphics.drawString(font, view.title(), x + (SHEET_WIDTH - font.width(view.title())) / 2,
            y + 8, Dress.INK, false);
        graphics.fill(x + 8, y + 20, x + SHEET_WIDTH - 8, y + 21, RULE);
        var text = font.split(Component.literal(view.text()), SHEET_WIDTH - 18);
        for (int i = 0; i < Math.min(5, text.size()); i++) {
            graphics.drawString(font, text.get(i), x + 9, y + 27 + i * 10, FADED_INK, false);
        }
        if (view.kind().isEmpty()) {
            return;
        }
        ItemStack goods = new ItemStack(view.kind().get() == ContractKind.COURRIER
            ? PortRegistry.LETTER.get() : PortRegistry.CRATE_ITEM.get());
        int row = Math.min(view.quantity(), 10);
        int step = Math.min(CRATE + 2, (SHEET_WIDTH - 18 - CRATE) / Math.max(1, row - 1));
        for (int i = 0; i < row; i++) {
            int at = x + 9 + i * step;
            graphics.renderItem(goods, at, y + 80);
            if (i >= view.delivered()) { // pas encore livrée : à demi effacée
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(at, y + 80, at + CRATE, y + 80 + CRATE, 0x90E6D4A8);
                graphics.pose().popPose();
            }
        }
        graphics.fill(x + 8, y + 102, x + SHEET_WIDTH - 8, y + 103, RULE);
        graphics.drawString(font, "Livré : " + view.delivered() + " sur " + view.quantity(), x + 9,
            y + 110, Dress.INK, false);
        String reward = String.valueOf(view.reward());
        graphics.renderItem(new ItemStack(PortRegistry.DOUBLOON.get()), x + SHEET_WIDTH - 25,
            y + 105);
        graphics.drawString(font, reward, x + SHEET_WIDTH - 28 - font.width(reward), y + 110,
            Dress.INK, false);
    }

    // ------------------------------------------------------------------ le cap

    private void heading(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + COMPASS_WIDTH, y + TALL, Dress.DARK_CLOTH);
        graphics.fill(x, y, x + COMPASS_WIDTH, y + 1, 0xFF0A1710);
        int middle = x + COMPASS_WIDTH / 2;
        int rose = y + 6;
        graphics.blit(TEXTURE, middle - ROSE / 2, rose, 0, 0, ROSE, ROSE, 256, 128);
        ContractView.Target target = view.target().orElse(null);
        if (target == null) {
            graphics.drawCenteredString(font, "Aucun port", middle, y + 77, Dress.GOLD);
            graphics.drawCenteredString(font, "dans ce monde", middle, y + 89, Dress.CREAM);
            return;
        }
        double dx = target.x() + 0.5 - minecraft.player.getX();
        double dz = target.z() + 0.5 - minecraft.player.getZ();
        boolean there = Math.hypot(dx, dz) < THERE;
        if (!there) {
            graphics.pose().pushPose();
            graphics.pose().translate(middle, rose + ROSE / 2f, 0);
            graphics.pose().mulPose(Axis.ZP.rotationDegrees((float) Math.toDegrees(Math.atan2(dx, -dz))));
            graphics.pose().translate(-4.5, -25.5, 0);
            graphics.blit(TEXTURE, 0, 0, 70, 0, 9, 51, 256, 128);
            graphics.pose().popPose();
        }
        graphics.drawCenteredString(font, target.name(), middle, y + 77, Dress.GOLD);
        var lines = font.split(Component.literal(there ? "Vous y êtes."
            : WreckSite.direction((int) Math.round(dx), (int) Math.round(dz))), COMPASS_WIDTH - 8);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawCenteredString(font, lines.get(i), middle, y + 89 + i * 10, Dress.CREAM);
        }
        graphics.drawCenteredString(font, target.x() + ", " + target.z(), middle, y + 113,
            Dress.PALE);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
