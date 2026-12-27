package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.BoardAction;
import fr.gabinsimond.waterline.mc.net.BoardView;
import fr.gabinsimond.waterline.mc.net.CounterAction;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Le tableau des contrats : trois feuilles clouées sur un drap vert, dans un cadre de bois.
 *
 * <p>Aucune règle ici. L'écran affiche ce que le serveur a rédigé et lui renvoie les boutons
 * pressés. Les images viennent de {@code scripts/textures_port.py}.
 */
public final class BoardScreen extends Screen {

    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/contrats.png");
    private static final Style TITLE =
        Style.EMPTY.withFont(new ResourceLocation(Waterline.MOD_ID, "title"));

    private static final int TEXTURE_WIDTH = 512;
    private static final int TEXTURE_HEIGHT = 256;
    private static final int WIDTH = 316;
    private static final int HEIGHT = 204;
    private static final int SHEET_WIDTH = 92;
    private static final int SHEET_HEIGHT = 122;
    private static final int SHEET_TOP = 42;

    /** Coin de chaque feuille dans l'image, et son léger décalage au mur. */
    private static final int[][] SHEETS = {{320, 0, 0}, {414, 0, 2}, {320, 124, -1}};

    private static final int INK = 0xFF2A180A;
    private static final int FADED_INK = 0xFF5B3B1A;
    private static final int RULE = 0xFF7C5C36;
    private static final int GREEN_INK = 0xFF2F6D2A;
    private static final int CREAM = 0xFFF1E8D5;
    private static final int GOLD = 0xFFF2C876;

    private BoardView view;
    private int left;
    private int top;

    private BoardScreen(BoardView view) {
        super(Component.literal("Tableau des contrats"));
        this.view = view;
    }

    public static void receive(BoardView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof BoardScreen screen) {
            screen.view = view;
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new BoardScreen(view));
        }
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        ContractKind[] kinds = ContractKind.values();
        for (int i = 0; i < view.sheets().size() && i < kinds.length; i++) {
            BoardView.Sheet sheet = view.sheets().get(i);
            BoardAction.Verb verb = view.engaged()
                ? BoardAction.Verb.DELIVER : BoardAction.Verb.ACCEPT;
            ContractKind kind = kinds[i];
            PlankButton button = new PlankButton(sheetLeft(i) + 5,
                sheetTop(i) + SHEET_HEIGHT - PlankButton.HEIGHT - 5, sheet.button(),
                () -> WaterlineNetwork.ask(new BoardAction(view.board(), verb, kind)));
            button.active = sheet.enabled();
            addRenderableWidget(button);
        }
        if (view.engaged()) {
            addRenderableWidget(new PlankButton(left + WIDTH - 14 - PlankButton.WIDTH, top + 17, "Abandonner",
                () -> WaterlineNetwork.ask(new BoardAction(
                    view.board(), BoardAction.Verb.ABANDON, kinds[0]))));
        }
        addRenderableWidget(new PlankButton(left + WIDTH - 14 - PlankButton.WIDTH, top + 175,
            "Comptoir", () -> WaterlineNetwork.ask(
                new CounterAction(view.board(), CounterAction.Verb.OPEN, 0))));
    }

    private int sheetLeft(int index) {
        return left + 14 + index * (SHEET_WIDTH + 6);
    }

    private int sheetTop(int index) {
        return top + SHEET_TOP + SHEETS[index][2];
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        blit(graphics, left, top, 0, 0, WIDTH, HEIGHT);
        graphics.drawString(font, Component.literal("Tableau des contrats").withStyle(TITLE),
            left + 15, top + 11, GOLD);
        String crowd = view.players() == 1 ? "vous êtes seul en jeu"
            : view.players() + " joueurs en jeu";
        graphics.drawString(font, view.port() + ", " + crowd, left + 15, top + 31, CREAM);
        for (int i = 0; i < view.sheets().size() && i < SHEETS.length; i++) {
            drawSheet(graphics, i, view.sheets().get(i));
        }
        List<FormattedCharSequence> footer =
            font.split(Component.literal(view.footer()), 196);
        for (int i = 0; i < Math.min(2, footer.size()); i++) {
            graphics.drawString(font, footer.get(i), left + 15,
                top + (footer.size() > 1 ? 174 : 179) + i * 10, CREAM);
        }
        super.render(graphics, mouseX, mouseY, partial);
    }

    private void drawSheet(GuiGraphics graphics, int index, BoardView.Sheet sheet) {
        int x = sheetLeft(index);
        int y = sheetTop(index);
        graphics.fill(x + 2, y + 3, x + SHEET_WIDTH + 2, y + SHEET_HEIGHT + 3, 0x5A000000);
        blit(graphics, x, y, SHEETS[index][0], SHEETS[index][1] == 124 ? 124 : 0,
            SHEET_WIDTH, SHEET_HEIGHT);
        graphics.fill(x + 45, y + 2, x + 48, y + 5, 0xFFC08F3C);

        int line = y + 8;
        for (FormattedCharSequence part : clip(sheet.title(), 2)) {
            graphics.drawString(font, part, x + (SHEET_WIDTH - font.width(part)) / 2, line,
                INK, false);
            line += 9;
        }
        graphics.fill(x + 6, y + 28, x + SHEET_WIDTH - 6, y + 29, RULE);
        line = y + 33;
        for (FormattedCharSequence part : clip(sheet.text(), 4)) {
            graphics.drawString(font, part, x + 7, line, FADED_INK, false);
            line += 9;
        }
        graphics.fill(x + 6, y + 71, x + SHEET_WIDTH - 6, y + 72, RULE);
        graphics.drawString(font, sheet.time(), x + 7, y + 76, INK, false);
        graphics.drawString(font, sheet.crew(), x + 7, y + 88, GREEN_INK, false);
        String reward = String.valueOf(sheet.reward());
        graphics.renderItem(new ItemStack(PortRegistry.DOUBLOON.get()),
            x + SHEET_WIDTH - 21, y + 83);
        graphics.drawString(font, reward, x + SHEET_WIDTH - 23 - font.width(reward), y + 88,
            INK, false);
    }

    private List<FormattedCharSequence> clip(String text, int lines) {
        List<FormattedCharSequence> parts = font.split(Component.literal(text), SHEET_WIDTH - 13);
        return parts.subList(0, Math.min(lines, parts.size()));
    }

    private static void blit(GuiGraphics graphics, int x, int y, int u, int v, int w, int h) {
        graphics.blit(TEXTURE, x, y, u, v, w, h, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
