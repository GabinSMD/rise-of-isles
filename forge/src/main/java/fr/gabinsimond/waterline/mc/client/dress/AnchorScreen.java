package fr.gabinsimond.waterline.mc.client.dress;

import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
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
import net.minecraft.world.item.ItemStack;

/** Le menu pause : la partie en haut (les cinq écrans de jeu), le jeu en dessous. */
final class AnchorScreen extends PauseScreen {

    private static final int WIDTH = 256;
    private static final int HEIGHT = 200;
    private static final int GAP = 4;
    private static final int TILE = 40;

    private int left;
    private int top;

    AnchorScreen() {
        super(true);
    }

    @Override
    protected void init() {
        left = Math.max(16, width / 14);
        top = (height - HEIGHT) / 2;
        addRenderableWidget(new LookButton(left, top + 46, WIDTH, 28, LookButton.Kind.MAIN, "Reprendre",
            this::resume));

        for (Tint tint : Tint.values()) {
            addRenderableWidget(new TintButton(tints() + tint.ordinal() * (TintButton.SIZE + GAP), top + 8, tint));
        }

        int y = top + 82;
        for (Tabs tab : Tabs.values()) {
            order(tab, y);
        }
        y += TILE + 12;
        open(0, y, "Options", () -> new OptionsScreen(this, minecraft.options));
        if (minecraft.hasSingleplayerServer() && !minecraft.getSingleplayerServer().isPublished()) {
            open(1, y, "Ouvrir en LAN", () -> new ShareToLanScreen(this));
        } else {
            open(1, y, "Joueurs", SocialInteractionsScreen::new);
        }
        y += 18 + GAP;
        open(0, y, "Progrès", () -> new AdvancementsScreen(minecraft.player.connection.getAdvancements()));
        open(1, y, "Statistiques", () -> new StatsScreen(this, minecraft.player.getStats()));
        y += 18 + GAP;
        LookButton[] quit = new LookButton[1];
        quit[0] = new LookButton(left, y, WIDTH, 18, LookButton.Kind.LOOSE,
            minecraft.isLocalServer() ? "Sauvegarder et quitter" : "Quitter le serveur", () -> {
                quit[0].active = false;
                minecraft.getReportingContext().draftReportHandled(minecraft, this, this::leave, true);
            });
        addRenderableWidget(quit[0]);
        if (Orders.known("panel")) { // le serveur ne l'annonce qu'à l'équipe
            LookButton panel = new LookButton(left, y + 18 + GAP, WIDTH, 18, LookButton.Kind.LOOSE, "Panel de l'équipe",
                () -> Orders.give("panel"));
            panel.setTooltip(Look.hint("Les joueurs, les signalements et le registre. Touche K."));
            addRenderableWidget(panel);
        }
    }

    private int tints() {
        return left + WIDTH + GAP - Tint.values().length * (TintButton.SIZE + GAP);
    }

    private void resume() {
        minecraft.setScreen(null);
        minecraft.mouseHandler.grabMouse();
    }

    private void open(int column, int y, String label, Supplier<Screen> next) {
        int size = (WIDTH - GAP) / 2;
        addRenderableWidget(new LookButton(left + column * (size + GAP), y, size, 18,
            LookButton.Kind.LOOSE, label, () -> minecraft.setScreen(next.get())));
    }

    private void order(Tabs tab, int y) {
        int count = Tabs.values().length;
        int from = tab.ordinal() * (WIDTH + GAP) / count;
        int to = (tab.ordinal() + 1) * (WIDTH + GAP) / count - GAP;
        LookButton button = new LookButton(left + from, y, to - from, TILE, LookButton.Kind.LOOSE,
            tab.label, new ItemStack(tab.icon.get()), () -> Orders.give(tab.command));
        button.active = Orders.known(tab.command);
        button.setTooltip(Look.hint(tab.help));
        addRenderableWidget(button);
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
        Look.duskFromLeft(graphics, width, height, left + WIDTH + 130);
        Look.title(graphics, "À l'ancre", left, top + 10);
        Look.drawRight(graphics, Look.text("Couleur"), tints() - 6, top + 11, Palette.mist());
        graphics.fill(left, top + 32, left + 4, top + 36, Look.GREEN);
        Look.draw(graphics, Look.text(where()), left + 9, top + 30, Look.SAIL);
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
