package fr.gabinsimond.waterline.mc.client.dress;

import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.network.chat.Component;

/** Le menu pause : la partie en haut (contrat, couronne, équipage), le jeu en dessous. */
final class AnchorScreen extends PauseScreen {

    private static final int WIDTH = 236;
    private static final int HEIGHT = 194;
    private static final int MARGIN = 16;
    private static final int GAP = 4;
    private static final int ROW = 24;

    private int left;
    private int top;

    AnchorScreen() {
        super(true);
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        int inside = WIDTH - 2 * MARGIN;
        addRenderableWidget(new PlaqueButton(left + MARGIN, top + 45, inside, 28, "Reprendre",
            b -> resume()));

        int y = top + 78;
        order(0, 3, y, "Contrat", "contrat", "Votre contrat en cours et le cap à suivre");
        order(1, 3, y, "Couronne", "couronne", "La carte des îles et qui les tient");
        order(2, 3, y, "Équipage", "equipage", "Votre équipage et vos compagnons");
        y += ROW + 5;
        open(0, y, "Progrès", () -> new AdvancementsScreen(minecraft.player.connection.getAdvancements()));
        open(1, y, "Statistiques", () -> new StatsScreen(this, minecraft.player.getStats()));
        y += ROW;
        open(0, y, "Options", () -> new OptionsScreen(this, minecraft.options));
        if (minecraft.hasSingleplayerServer() && !minecraft.getSingleplayerServer().isPublished()) {
            open(1, y, "Ouvrir en LAN", () -> new ShareToLanScreen(this));
        } else {
            open(1, y, "Joueurs", SocialInteractionsScreen::new);
        }
        y += ROW;
        addRenderableWidget(Button.builder(
                Component.literal(minecraft.isLocalServer() ? "Sauvegarder et quitter" : "Quitter le serveur"),
                button -> {
                    button.active = false;
                    minecraft.getReportingContext().draftReportHandled(minecraft, this, this::leave, true);
                })
            .bounds(left + MARGIN, y, inside, 20).build());
    }

    private void resume() {
        minecraft.setScreen(null);
        minecraft.mouseHandler.grabMouse();
    }

    private Button place(int column, int columns, int y, String label, Runnable action) {
        int size = (WIDTH - 2 * MARGIN - (columns - 1) * GAP) / columns;
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
            .bounds(left + MARGIN + column * (size + GAP), y, size, 20).build());
    }

    private void open(int column, int y, String label, Supplier<Screen> next) {
        place(column, 2, y, label, () -> minecraft.setScreen(next.get()));
    }

    private void order(int column, int columns, int y, String label, String command, String help) {
        Button button = place(column, columns, y, label, () -> Orders.give(command));
        button.active = Orders.known(command);
        button.setTooltip(Tooltip.create(Component.literal(help)));
    }

    private void leave() {
        boolean local = minecraft.isLocalServer();
        minecraft.level.disconnect();
        if (local) {
            minecraft.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
        } else {
            minecraft.clearLevel();
        }
        minecraft.setScreen(new TitleScreen());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        Dress.panel(graphics, left, top, WIDTH, HEIGHT);
        graphics.drawString(font, Component.literal("À l'ancre").withStyle(Dress.TITLE),
            left + MARGIN, top + 13, Dress.GOLD);
        graphics.drawString(font, where(), left + MARGIN, top + 31, Dress.CREAM);
        for (var widget : renderables) {
            widget.render(graphics, mouseX, mouseY, partial);
        }
    }

    private String where() {
        if (minecraft.hasSingleplayerServer() && !minecraft.getSingleplayerServer().isPublished()) {
            return "Partie seul, le temps est arrêté";
        }
        int aboard = minecraft.player.connection.getOnlinePlayers().size();
        return aboard <= 1 ? "Vous êtes seul en mer" : aboard + " joueurs en mer, le temps continue";
    }
}
