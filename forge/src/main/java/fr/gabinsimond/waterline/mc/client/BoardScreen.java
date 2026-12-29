package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.port.ContractKind;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.net.BoardAction;
import fr.gabinsimond.waterline.mc.net.BoardView;
import fr.gabinsimond.waterline.mc.net.CounterAction;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Le tableau des contrats : trois cartes côte à côte, une par contrat.
 *
 * <p>Aucune règle ici. L'écran affiche ce que le serveur a rédigé et lui renvoie les boutons
 * pressés.
 */
public final class BoardScreen extends Screen {

    private static final int WIDTH = 316;
    private static final int HEIGHT = 208;
    private static final int GAP = 5;
    private static final int SHEET_WIDTH = (WIDTH - 2 * GAP) / 3;
    private static final int SHEET_HEIGHT = 144;
    private static final int SHEET_TOP = 30;
    private static final int FOOT = SHEET_TOP + SHEET_HEIGHT + GAP;
    private static final int COUNTER_WIDTH = 93;
    private static final int ABANDON_WIDTH = 72;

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
            // Doré seulement quand il y a de quoi livrer : trois boutons dorés n'en montreraient aucun.
            LookButton button = new LookButton(sheetLeft(i) + 7, top + SHEET_TOP + SHEET_HEIGHT - 27,
                SHEET_WIDTH - 14, 20, view.engaged() && sheet.enabled() ? Kind.MAIN : Kind.QUIET,
                sheet.button(), () -> WaterlineNetwork.ask(new BoardAction(view.board(), verb, kind)));
            button.active = sheet.enabled();
            addRenderableWidget(button);
        }
        if (view.engaged()) {
            addRenderableWidget(new LookButton(left + WIDTH - COUNTER_WIDTH - 4 - ABANDON_WIDTH, top + FOOT,
                ABANDON_WIDTH, 20, Kind.LOOSE, "Abandonner", () -> WaterlineNetwork.ask(new BoardAction(
                    view.board(), BoardAction.Verb.ABANDON, kinds[0]))));
        }
        addRenderableWidget(new LookButton(left + WIDTH - COUNTER_WIDTH, top + FOOT, COUNTER_WIDTH, 20,
            Kind.LOOSE, "Comptoir", () -> WaterlineNetwork.ask(
                new CounterAction(view.board(), CounterAction.Verb.OPEN, 0))));
    }

    private int sheetLeft(int index) {
        return left + index * (SHEET_WIDTH + GAP);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        Look.title(graphics, view.port(), left + 2, top + 10);
        Look.draw(graphics, Look.text("Contrats"), left + 9 + font.width(Look.head(view.port())), top + 12,
            Palette.mist());
        Look.drawRight(graphics, Look.text(view.players() == 1 ? "Vous êtes seul en jeu"
            : view.players() + " joueurs en jeu"), left + WIDTH - 2, top + 12, Palette.mist());
        for (int i = 0; i < view.sheets().size() && i < 3; i++) {
            drawSheet(graphics, sheetLeft(i), top + SHEET_TOP, view.sheets().get(i));
        }
        int room = WIDTH - COUNTER_WIDTH - GAP - (view.engaged() ? ABANDON_WIDTH + 4 : 0);
        Look.card(graphics, left, top + FOOT, room, 28);
        Look.wrap(graphics, Look.text(view.footer()), left + 9, top + FOOT + 4, room - 14, 2, Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
    }

    private void drawSheet(GuiGraphics graphics, int x, int y, BoardView.Sheet sheet) {
        Look.card(graphics, x, y, SHEET_WIDTH, SHEET_HEIGHT);
        int room = SHEET_WIDTH - 18;
        int lines = Look.wrap(graphics, Look.strong(sheet.title()), x + 9, y + 10, room, 2, Look.SAIL);
        Look.wrap(graphics, Look.text(sheet.text()), x + 9, y + 13 + lines * 11, room, 4, Palette.mist());
        Look.rule(graphics, x + 9, y + 84, room);
        Look.draw(graphics, Look.text(sheet.time()), x + 9, y + 90, Look.SAIL);
        Look.draw(graphics, Look.text(sheet.crew()), x + 9, y + 102, Look.GREEN);
        graphics.renderItem(new ItemStack(PortRegistry.DOUBLOON.get()), x + SHEET_WIDTH - 24, y + 98);
        Look.drawRight(graphics, Look.strong(String.valueOf(sheet.reward())), x + SHEET_WIDTH - 27, y + 102,
            Look.GOLD);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
