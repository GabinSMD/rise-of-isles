package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.BoardAction;
import fr.gabinsimond.waterline.mc.net.CounterAction;
import fr.gabinsimond.waterline.mc.net.CounterAction.Verb;
import fr.gabinsimond.waterline.mc.net.CounterView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Le comptoir : le registre des marchandises à gauche, l'étagère des fournitures à droite.
 *
 * <p>Même cadre que le tableau des contrats, et même règle : le serveur compte, l'écran affiche.
 */
public final class CounterScreen extends Screen {

    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/comptoir.png");
    private static final Style TITLE =
        Style.EMPTY.withFont(new ResourceLocation(Waterline.MOD_ID, "title"));

    private static final int WIDTH = 316;
    private static final int HEIGHT = 238;
    private static final int ROW_LEFT = 14;
    private static final int ROW_TOP = 43;
    private static final int ROW_HEIGHT = 23;
    /** Entre ce qu'on achète ici et ce qu'on y vend. */
    private static final int GAP = 22;
    private static final int HEADING = 11;
    private static final int PAGE_WIDTH = 184;
    private static final int BUTTONS = 88;
    private static final int BUTTON_WIDTH = 44;
    private static final int NEWS_TOP = 171;
    private static final int SHELF_LEFT = 204;
    private static final int SHELF_COLUMNS = 3;
    private static final int CELL_WIDTH = 33;
    private static final int CELL_HEIGHT = 31;

    private static final int INK = 0xFF2A180A;
    private static final int FADED_INK = 0xFF5B3B1A;
    private static final int RULE = 0xFF7C5C36;
    private static final int CREAM = 0xFFF1E8D5;
    private static final int GOLD = 0xFFF2C876;
    private static final int RISING = 0xFF2F6B2A;
    private static final int FALLING = 0xFFA8321F;
    private static final int TOO_DEAR = 0xFFA08C72;

    private CounterView view;
    private int left;
    private int top;

    private CounterScreen(CounterView view) {
        super(Component.literal("Comptoir"));
        this.view = view;
    }

    public static void receive(CounterView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof CounterScreen screen) {
            screen.view = view;
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new CounterScreen(view));
        }
    }

    private void ask(Verb verb, int index) {
        WaterlineNetwork.ask(new CounterAction(view.board(), verb, index));
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        for (int i = 0; i < view.rows().size(); i++) {
            CounterView.Row row = view.rows().get(i);
            int x = left + ROW_LEFT + BUTTONS;
            int y = rowTop(i) + 3;
            if (row.sold()) {
                plank(x, y, BUTTON_WIDTH, "1 : " + row.price(), row.one(),
                    () -> ask(Verb.BUY_ONE, row.goods()));
                plank(x + BUTTON_WIDTH + 2, y, BUTTON_WIDTH, "8 : " + row.total(), row.bulk(),
                    () -> ask(Verb.BUY_BULK, row.goods()));
            } else {
                plank(x, y, 2 * BUTTON_WIDTH + 2, row.aboard() == 0 ? "Payé " + row.price()
                    : "Vendre " + row.aboard() + " : " + row.total(), row.one(),
                    () -> ask(Verb.SELL, row.goods()));
            }
        }
        for (int i = 0; i < view.items().size(); i++) {
            CounterView.Item item = view.items().get(i);
            int index = i;
            Shelf shelf = new Shelf(left + SHELF_LEFT + i % SHELF_COLUMNS * CELL_WIDTH,
                top + ROW_TOP + i / SHELF_COLUMNS * CELL_HEIGHT, item, () -> ask(Verb.SUPPLY, index));
            shelf.active = item.affordable();
            addRenderableWidget(shelf);
        }
        plank(left + WIDTH - 14 - PlankButton.WIDTH, top + 212, PlankButton.WIDTH, "Contrats", true,
            () -> WaterlineNetwork.ask(new BoardAction(view.board(), BoardAction.Verb.OPEN,
                ContractKind.COURRIER)));
    }

    /** Trois marchandises à acheter, un intertitre, trois à vendre. */
    private int rowTop(int row) {
        return top + ROW_TOP + HEADING + row * ROW_HEIGHT + (row >= 3 ? GAP - HEADING : 0);
    }

    private void plank(int x, int y, int width, String label, boolean active, Runnable action) {
        PlankButton button = new PlankButton(x, y, width, label, action);
        button.active = active;
        addRenderableWidget(button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        graphics.blit(TEXTURE, left, top, 0, 0, WIDTH, HEIGHT, 512, 256);
        graphics.drawString(font, Component.literal("Comptoir").withStyle(TITLE),
            left + 15, top + 11, GOLD);
        graphics.drawString(font, view.port(), left + 15, top + 31, CREAM);
        String purse = String.valueOf(view.purse());
        graphics.renderItem(coin(), left + WIDTH - 32, top + 15);
        graphics.drawString(font, purse, left + WIDTH - 36 - font.width(purse), top + 20, GOLD);

        for (int i = 0; i < view.rows().size(); i++) {
            drawRow(graphics, left + ROW_LEFT, rowTop(i), view.rows().get(i));
        }
        heading(graphics, "À charger ici, la caisse", rowTop(0));
        heading(graphics, "À vendre ici", rowTop(3));
        List<FormattedCharSequence> news = font.split(Component.literal(view.news()), 93);
        for (int i = 0; i < Math.min(4, news.size()); i++) {
            graphics.drawString(font, news.get(i), left + SHELF_LEFT + 4, top + NEWS_TOP + 2 + i * 9, INK, false);
        }
        List<FormattedCharSequence> footer = font.split(Component.literal(view.footer()), 196);
        for (int i = 0; i < Math.min(2, footer.size()); i++) {
            graphics.drawString(font, footer.get(i), left + 15,
                top + (footer.size() > 1 ? 209 : 214) + i * 10, CREAM);
        }
        super.render(graphics, mouseX, mouseY, partial);
        explain(graphics, mouseX, mouseY);
    }

    private void heading(GuiGraphics graphics, String text, int y) {
        graphics.drawString(font, text, left + ROW_LEFT + 7, y - 8, FADED_INK, false);
        graphics.fill(left + ROW_LEFT + 6, y + 1, left + ROW_LEFT + PAGE_WIDTH - 6, y + 2, RULE);
    }

    private void drawRow(GuiGraphics graphics, int x, int y, CounterView.Row row) {
        if (row.news()) {
            graphics.fill(x + 4, y + 2, x + BUTTONS - 2, y + ROW_HEIGHT - 1, 0x50F2A83A);
        }
        graphics.drawString(font, row.title(), x + 7, y + 3, INK, false);
        if (row.trend() != 0) {
            graphics.drawString(font, row.trend() > 0 ? "▲" : "▼", x + 10 + font.width(row.title()), y + 3,
                row.trend() > 0 ? RISING : FALLING, false);
        }
        graphics.drawString(font, "En face : " + row.elsewhere(), x + 7, y + 13, FADED_INK, false);
    }

    /** Ce que la ligne n'a pas la place de dire, sous la souris. */
    private void explain(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = 0; i < view.rows().size(); i++) {
            int x = left + ROW_LEFT;
            if (mouseX < x || mouseX >= x + BUTTONS || mouseY < rowTop(i) || mouseY >= rowTop(i) + ROW_HEIGHT) {
                continue;
            }
            CounterView.Row row = view.rows().get(i);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(row.title() + (row.sold() ? " : acheté " : " : vendu ") + row.price() + " ici, "
                + (row.sold() ? "vendu " : "acheté ") + row.elsewhere() + " à " + view.across()));
            if (row.trend() != 0) {
                lines.add(Component.literal(row.trend() > 0 ? "Le cours monte." : "Le cours baisse."));
            }
            if (!row.mood().isEmpty()) {
                lines.add(Component.literal(row.mood()));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    private static ItemStack coin() {
        return new ItemStack(PortRegistry.DOUBLOON.get());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Une case de l'étagère : l'objet, son prix, et son nom sous la souris. */
    private static final class Shelf extends AbstractButton {

        private final CounterView.Item item;
        private final Runnable action;

        Shelf(int x, int y, CounterView.Item item, Runnable action) {
            super(x, y, CELL_WIDTH, CELL_HEIGHT, item.stack().getHoverName());
            this.item = item;
            this.action = action;
            setTooltip(Tooltip.create(Component.literal(item.stack().getCount() + " × ")
                .append(item.stack().getHoverName())
                .append(item.price() == 0 ? " : offert"
                    : " : " + item.price() + " doublons")));
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            var font = Minecraft.getInstance().font;
            if (active && isHoveredOrFocused()) {
                graphics.fill(getX() + 2, getY() + 2, getX() + width - 2, getY() + height - 3,
                    0x40F2C876);
            }
            graphics.renderItem(item.stack(), getX() + 9, getY() + 2);
            graphics.renderItemDecorations(font, item.stack(), getX() + 9, getY() + 2);
            graphics.drawCenteredString(font, String.valueOf(item.price()),
                getX() + width / 2 + 1, getY() + 20, active ? GOLD : TOO_DEAR);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
