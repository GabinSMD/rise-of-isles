package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.net.WelcomeAction;
import fr.gabinsimond.waterline.mc.net.WelcomeView;
import fr.gabinsimond.waterline.mc.net.WelcomeView.Offer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Les règles du serveur. À la première visite, on les accepte ou on repart. */
public final class WelcomeScreen extends Screen {

    private static final int WIDTH = 304;
    private static final int TALLEST = 230;
    private static final int PAPER_TOP = 36;
    private static final int BUTTONS = 32;
    private static final int LINE = 11;
    private static final int NUMBER = 16;

    private WelcomeView view;
    private int left;
    private int top;
    private int height;
    private int scroll;

    private WelcomeScreen(WelcomeView view) {
        super(Component.literal(view.due() ? "Bienvenue à bord" : "Les règles du bord"));
        this.view = view;
    }

    /** Le serveur redit les règles tant qu'elles attendent : ne rien rouvrir si elles sont déjà là. */
    public static void receive(WelcomeView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof WelcomeScreen screen) {
            if (!screen.view.equals(view)) {
                screen.view = view;
                screen.rebuildWidgets();
            }
        } else {
            minecraft.setScreen(new WelcomeScreen(view));
        }
    }

    @Override
    protected void init() {
        height = Math.min(Math.min(TALLEST, super.height - 6), PAPER_TOP + textHeight() + 14 + BUTTONS);
        left = (width - WIDTH) / 2;
        top = (super.height - height) / 2;
        scroll = Mth.clamp(scroll, 0, hidden());
        int y = top + height - 28;
        if (view.due()) {
            addRenderableWidget(new LookButton(left + 14, y, 60, 20, Kind.QUIET, "Quitter", this::leave));
            if (view.guide() == Offer.NONE) {
                addRenderableWidget(new LookButton(left + WIDTH - 104, y, 90, 20, Kind.MAIN, "J'accepte",
                    () -> answer(false)));
                return;
            }
            addRenderableWidget(new LookButton(left + 82, y, 98, 20, Kind.QUIET, "J'accepte, seul",
                () -> answer(false)));
            addRenderableWidget(new LookButton(left + 184, y, 106, 20, Kind.MAIN, "J'accepte, guidé",
                () -> answer(true)));
            return;
        }
        addRenderableWidget(new LookButton(left + 14, y, 60, 20, Kind.QUIET, "Fermer", this::onClose));
        if (view.guide() != Offer.NONE) {
            boolean start = view.guide() == Offer.START;
            addRenderableWidget(new LookButton(left + WIDTH - 120, y, 106, 20, Kind.MAIN,
                start ? "Me guider" : "Ranger le guide", () -> answer(start)));
        }
    }

    private void answer(boolean guided) {
        WaterlineNetwork.ask(new WelcomeAction(view.edition(), guided));
        minecraft.setScreen(null);
    }

    private void leave() {
        minecraft.level.disconnect();
        minecraft.clearLevel();
        minecraft.setScreen(new TitleScreen());
    }

    // ------------------------------------------------------------------ le texte

    private int room() {
        return WIDTH - 32;
    }

    private int textHeight() {
        return write(null, 0, 0);
    }

    private int page() {
        return height - PAPER_TOP - BUTTONS - 14;
    }

    private int hidden() {
        return Math.max(0, textHeight() - page());
    }

    /** Écrit les règles, puis l'avis, et rend la hauteur prise. Sans dessin, ne fait que mesurer. */
    private int write(GuiGraphics graphics, int x, int from) {
        int y = from;
        for (int i = 0; i < view.rules().size(); i++) {
            if (graphics != null) {
                Look.draw(graphics, Look.strong(String.valueOf(i + 1)), x, y, Look.GOLD);
            }
            y = lines(graphics, view.rules().get(i), x + NUMBER, y, room() - NUMBER, Look.SAIL) + 3;
        }
        if (!view.notice().isEmpty()) {
            if (graphics != null) {
                Look.rule(graphics, x, y + 1, room());
            }
            y = lines(graphics, view.notice(), x, y + 6, room(), Palette.mist());
        }
        return y - from;
    }

    private int lines(GuiGraphics graphics, String text, int x, int from, int room, int colour) {
        int y = from;
        for (FormattedCharSequence line : font.split(Look.text(text), room)) {
            if (graphics != null) {
                graphics.drawString(font, line, x, y, colour, false);
            }
            y += LINE;
        }
        return y;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, super.height);
        Look.card(graphics, left, top, WIDTH, height);
        Look.title(graphics, title.getString(), left + 16, top + 14);
        int paper = top + PAPER_TOP;
        graphics.enableScissor(left + 14, paper, left + WIDTH - 14, paper + page() + 2);
        write(graphics, left + 16, paper + 2 - scroll);
        graphics.disableScissor();
        if (hidden() > 0) { // de longues règles : dire qu'il en reste, et où l'on en est
            int track = page();
            int thumb = Math.max(10, track * page() / textHeight());
            int at = paper + (track - thumb) * scroll / hidden();
            graphics.fill(left + WIDTH - 9, at, left + WIDTH - 7, at + thumb, Palette.faint());
        }
        super.render(graphics, mouseX, mouseY, partial);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return slide((int) (-delta * 2 * LINE));
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (hidden() > 0 && (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP)) {
            return slide(key == GLFW.GLFW_KEY_DOWN ? LINE : -LINE);
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private boolean slide(int by) {
        scroll = Mth.clamp(scroll + by, 0, hidden());
        return true;
    }

    @Override
    public Component getNarrationMessage() {
        return CommonComponents.joinForNarration(title, Component.literal(String.join(" ", view.rules())),
            Component.literal(view.notice()));
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !view.due();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
