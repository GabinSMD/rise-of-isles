package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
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
    private static final int PAPER_TOP = 32;
    private static final int BUTTONS = 32;
    private static final int LINE = 10;
    private static final int FADED_INK = 0xFF5B3B1A;
    private static final int RULE = 0xFF7C5C36;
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
        int y = top + height - 27;
        if (view.due()) {
            addRenderableWidget(new PlankButton(left + 14, y, 60, "Quitter", this::leave));
            if (view.guide() == Offer.NONE) {
                addRenderableWidget(new PlankButton(left + WIDTH - 104, y, 90, "J'accepte",
                    () -> answer(false)));
                return;
            }
            addRenderableWidget(new PlankButton(left + 82, y, 98, "J'accepte, seul",
                () -> answer(false)));
            addRenderableWidget(new PlankButton(left + 184, y, 106, "J'accepte, guidé",
                () -> answer(true)));
            return;
        }
        addRenderableWidget(new PlankButton(left + 14, y, 60, "Fermer", this::onClose));
        if (view.guide() != Offer.NONE) {
            boolean start = view.guide() == Offer.START;
            addRenderableWidget(new PlankButton(left + WIDTH - 120, y, 106,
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
        return WIDTH - 28 - 16;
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
                graphics.drawString(font, String.valueOf(i + 1), x, y, RULE, false);
            }
            y = lines(graphics, view.rules().get(i), x + NUMBER, y, room() - NUMBER, Dress.INK) + 3;
        }
        if (!view.notice().isEmpty()) {
            if (graphics != null) {
                graphics.fill(x, y + 1, x + room(), y + 2, RULE);
            }
            y = lines(graphics, view.notice(), x, y + 6, room(), FADED_INK);
        }
        return y - from;
    }

    private int lines(GuiGraphics graphics, String text, int x, int from, int room, int colour) {
        int y = from;
        for (FormattedCharSequence line : font.split(Component.literal(text), room)) {
            if (graphics != null) {
                graphics.drawString(font, line, x, y, colour, false);
            }
            y += LINE;
        }
        return y;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        Dress.panel(graphics, left, top, WIDTH, height);
        graphics.drawString(font, title.copy().withStyle(Dress.TITLE), left + 15, top + 12, Dress.GOLD);
        int paper = top + PAPER_TOP;
        Dress.paper(graphics, left + 14, paper - 4, WIDTH - 28, page() + 12);
        graphics.enableScissor(left + 14, paper, left + WIDTH - 14, paper + page() + 2);
        write(graphics, left + 22, paper + 2 - scroll);
        graphics.disableScissor();
        if (hidden() > 0) { // de longues règles : dire qu'il en reste, et où l'on en est
            int track = page();
            int thumb = Math.max(10, track * page() / textHeight());
            int at = paper + (track - thumb) * scroll / hidden();
            graphics.fill(left + WIDTH - 19, at, left + WIDTH - 17, at + thumb, RULE);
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
