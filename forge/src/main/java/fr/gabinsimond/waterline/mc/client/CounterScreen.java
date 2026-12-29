package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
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
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Le comptoir : le registre des marchandises à gauche, l'étagère des fournitures à droite.
 *
 * <p>Même règle que le tableau des contrats : le serveur compte, l'écran affiche.
 */
public final class CounterScreen extends Screen {

    private static final int WIDTH = 316;
    private static final int HEIGHT = 226;
    private static final int LEDGER_WIDTH = 218;
    private static final int LEDGER_TOP = 30;
    private static final int LEDGER_TALL = 160;
    private static final int ROW_HEIGHT = 19;
    /** Chaque moitié du registre : son intertitre, puis trois marchandises. */
    private static final int HEADING = 18;
    private static final int HALF = HEADING + 3 * ROW_HEIGHT + 1;
    /** Bords droits des deux colonnes de prix. */
    private static final int HERE = 98;
    private static final int ACROSS = 148;
    private static final int BUTTONS = 154;
    private static final int ONE_WIDTH = 16;
    private static final int BULK_WIDTH = 40;
    private static final int SHELF_LEFT = LEDGER_WIDTH + 5;
    private static final int SHELF_WIDTH = WIDTH - SHELF_LEFT;
    private static final int SHELF_COLUMNS = 3;
    private static final int CELL_WIDTH = 28;
    private static final int CELL_HEIGHT = 36;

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
            int x = left + BUTTONS;
            int y = rowTop(i) + 1;
            if (row.sold()) {
                button(x, y, ONE_WIDTH, "1", row.one(), () -> ask(Verb.BUY_ONE, row.goods()));
                button(x + ONE_WIDTH + 2, y, BULK_WIDTH, "8 : " + row.total(), row.bulk(),
                    () -> ask(Verb.BUY_BULK, row.goods()));
            } else if (row.aboard() > 0) {
                button(x, y, ONE_WIDTH + 2 + BULK_WIDTH, row.aboard() + " pour " + row.total(), row.one(),
                    () -> ask(Verb.SELL, row.goods()));
            }
        }
        for (int i = 0; i < view.items().size(); i++) {
            CounterView.Item item = view.items().get(i);
            int index = i;
            Shelf shelf = new Shelf(left + SHELF_LEFT + 5 + i % SHELF_COLUMNS * CELL_WIDTH,
                top + LEDGER_TOP + 9 + i / SHELF_COLUMNS * CELL_HEIGHT, item, () -> ask(Verb.SUPPLY, index));
            shelf.active = item.affordable();
            addRenderableWidget(shelf);
        }
        addRenderableWidget(new LookButton(left + SHELF_LEFT, top + LEDGER_TOP + LEDGER_TALL + 5, SHELF_WIDTH,
            20, Kind.LOOSE, "Contrats", () -> WaterlineNetwork.ask(new BoardAction(view.board(),
                BoardAction.Verb.OPEN, ContractKind.COURRIER))));
    }

    /** Trois marchandises à acheter, un intertitre, trois à vendre. */
    private int rowTop(int row) {
        return top + LEDGER_TOP + 3 + row / 3 * HALF + HEADING + row % 3 * ROW_HEIGHT;
    }

    private void button(int x, int y, int width, String label, boolean active, Runnable action) {
        LookButton button = new LookButton(x, y, width, ROW_HEIGHT - 3, Kind.QUIET, label, action);
        button.active = active;
        addRenderableWidget(button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        Look.title(graphics, view.port(), left + 2, top + 10);
        Look.draw(graphics, Look.text("Comptoir"), left + 9 + font.width(Look.head(view.port())), top + 12,
            Palette.mist());
        Component purse = Look.strong(String.valueOf(view.purse()));
        int purseWidth = font.width(purse) + 32;
        Look.card(graphics, left + WIDTH - purseWidth, top + 3, purseWidth, 22);
        graphics.renderItem(coin(), left + WIDTH - 21, top + 6);
        Look.drawRight(graphics, purse, left + WIDTH - 24, top + 10, Look.GOLD);

        Look.card(graphics, left, top + LEDGER_TOP, LEDGER_WIDTH, LEDGER_TALL);
        heading(graphics, "À charger ici", "Acheter", rowTop(0));
        heading(graphics, "À vendre ici", "Vendre", rowTop(3));
        for (int i = 0; i < view.rows().size(); i++) {
            drawRow(graphics, rowTop(i), view.rows().get(i));
        }
        Look.card(graphics, left + SHELF_LEFT, top + LEDGER_TOP, SHELF_WIDTH, LEDGER_TALL);
        // Sur sa propre carte : dans une petite fenêtre, la barre d'objets passe juste derrière.
        Look.card(graphics, left, top + LEDGER_TOP + LEDGER_TALL + 5, LEDGER_WIDTH, 28);
        int y = top + LEDGER_TOP + LEDGER_TALL + 9;
        // La réponse à un achat passe avant la nouvelle, que sa ligne dorée montre déjà.
        int room = LEDGER_WIDTH - 14;
        boolean brief = font.split(Look.text(view.footer()), room).size() < 2;
        int lines = view.news().isEmpty() || !brief ? 0
            : Look.wrap(graphics, Look.strong(view.news()), left + 10, y, room, 1, Look.GOLD);
        Look.wrap(graphics, Look.text(view.footer()), left + 10, y + lines * 11, room, 2 - lines, Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
        explain(graphics, mouseX, mouseY);
    }

    /** Le nom de la colonne une seule fois, plutôt que sur chaque ligne. */
    private void heading(GuiGraphics graphics, String text, String deed, int y) {
        Look.draw(graphics, Look.strong(text), left + 10, y - 11, Look.SAIL);
        Look.drawRight(graphics, Look.text("Ici"), left + HERE, y - 11, Palette.mist());
        Look.drawRight(graphics, Look.text(view.across()), left + ACROSS, y - 11, Palette.mist());
        Look.draw(graphics, Look.text(deed), left + BUTTONS + 4, y - 11, Palette.mist());
    }

    private void drawRow(GuiGraphics graphics, int y, CounterView.Row row) {
        if (row.news()) {
            graphics.fill(left + 4, y, left + BUTTONS - 3, y + ROW_HEIGHT - 1, Palette.glass(0x2C, Palette.GOLD));
        }
        Component name = Look.text(row.title());
        Look.draw(graphics, name, left + 10, y + 5, Look.SAIL);
        if (row.trend() != 0) {
            Look.draw(graphics, Component.literal(row.trend() > 0 ? "▲" : "▼"), left + 13 + font.width(name),
                y + 5, row.trend() > 0 ? Look.GREEN : Look.CORAL);
        }
        // Le meilleur des deux prix se voit sans compter : c'est celui où vendre.
        boolean better = row.elsewhere() > row.price();
        Look.drawRight(graphics, Look.strong(String.valueOf(row.price())), left + HERE, y + 5,
            better ? Look.SAIL : Look.GOLD);
        Look.drawRight(graphics, Look.strong(String.valueOf(row.elsewhere())), left + ACROSS, y + 5,
            better ? Look.GOLD : Look.SAIL);
        if (!row.sold() && row.aboard() == 0) {
            Look.draw(graphics, Look.text("rien à bord"), left + BUTTONS + 4, y + 5, Palette.faint());
        }
    }

    /** Ce que la ligne n'a pas la place de dire, sous la souris. */
    private void explain(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = 0; i < view.rows().size(); i++) {
            if (mouseX < left || mouseX >= left + BUTTONS || mouseY < rowTop(i) || mouseY >= rowTop(i) + ROW_HEIGHT) {
                continue;
            }
            CounterView.Row row = view.rows().get(i);
            List<Component> lines = new ArrayList<>();
            lines.add(Look.text(row.title() + (row.sold() ? " : acheté " : " : vendu ") + row.price() + " ici, "
                + (row.sold() ? "vendu " : "acheté ") + row.elsewhere() + " à " + view.across()));
            if (row.trend() != 0) {
                lines.add(Look.text(row.trend() > 0 ? "Le cours monte." : "Le cours baisse."));
            }
            if (!row.mood().isEmpty()) {
                lines.add(Look.text(row.mood()));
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
            setTooltip(Look.hint(item.stack().getCount() + " × " + item.stack().getHoverName().getString()
                + (item.price() == 0 ? " : offert" : " : " + item.price() + " doublons")));
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            var font = Minecraft.getInstance().font;
            int x = getX() + (width - 18) / 2;
            Look.slot(graphics, x, getY(), active && isHoveredOrFocused());
            graphics.renderItem(item.stack(), x + 1, getY() + 1);
            graphics.renderItemDecorations(font, item.stack(), x + 1, getY() + 1);
            Look.drawCentered(graphics, Look.strong(item.price() == 0 ? "offert" : String.valueOf(item.price())),
                getX() + width / 2, getY() + 21, active ? Look.GOLD : Palette.faint());
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
