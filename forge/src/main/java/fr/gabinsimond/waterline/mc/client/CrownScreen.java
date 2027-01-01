package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.net.CrownView;
import fr.gabinsimond.waterline.mc.net.IsleAction;
import fr.gabinsimond.waterline.mc.net.IsleAction.Verb;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * La couronne des mers : la carte des îles, le classement, et l'île où l'on se tient.
 *
 * <p>Le serveur compte et rédige, l'écran affiche.
 */
public final class CrownScreen extends Screen {

    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/couronne.png");
    private static final int WIDTH = 316;
    private static final int HEIGHT = 224;
    private static final int TOP = Tabs.BAR + 8;
    private static final int TALL = 171;
    private static final int FOOT = TOP + TALL + 5;
    private static final int MAP_WIDTH = 130;
    private static final int MAP = 118;
    private static final int MAP_LEFT = 6;
    private static final int MAP_TOP = TOP + 6;
    private static final int RIGHT = MAP_WIDTH + 6;
    private static final int LIST_WIDTH = WIDTH - RIGHT;
    private static final int LIST_TALL = 89;
    private static final int PANEL_TOP = TOP + LIST_TALL + 5;
    private static final int PANEL_TALL = TALL - LIST_TALL - 5;
    private static final int ROW = 13;
    private static final int ROWS_TOP = TOP + 23;
    private static final int ROWS = 5;
    private static final int BUTTON_WIDTH = 88;

    private CrownView view;
    /** Vrai quand la feuille montre les rois passés au lieu des îles tenues. */
    private boolean hall;
    /** Le premier roi affiché : la molette fait défiler les autres. */
    private int first;
    private int left;
    private int top;

    private CrownScreen(CrownView view) {
        super(Component.literal("La couronne des mers"));
        this.view = view;
        this.hall = view.hall();
    }

    public static void receive(CrownView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof CrownScreen screen) {
            screen.view = view;
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new CrownScreen(view));
        }
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        Tabs.bar(left + WIDTH / 2, top, Tabs.CROWN, this::addRenderableWidget);
        addRenderableWidget(new Heading(left + RIGHT + 5, "Îles tenues", false));
        addRenderableWidget(new Heading(left + RIGHT + LIST_WIDTH / 2 + 1, "Palmarès", true));
        if (!view.atMast()) {
            return;
        }
        int second = left + WIDTH - BUTTON_WIDTH;
        if (view.held()) {
            order(left, MAP_WIDTH / 2 - 2, "Marché", true, Verb.MARKET);
            order(left + MAP_WIDTH / 2 + 2, MAP_WIDTH / 2 - 2, "Phare", true, Verb.LIGHT);
            order(left + RIGHT, BUTTON_WIDTH, "Toucher : " + view.yield(), view.yield() > 0, Verb.COLLECT);
            order(second, BUTTON_WIDTH, "Livrer : " + view.owed(), view.owed() > 0, Verb.SUPPLY);
        } else {
            order(second, BUTTON_WIDTH, "Hisser", true, Verb.HOIST);
        }
    }

    private void order(int x, int wide, String label, boolean active, Verb verb) {
        LookButton button = new LookButton(x, top + FOOT, wide, 20, Kind.MAIN, label,
            () -> WaterlineNetwork.ask(new IsleAction(verb)));
        button.active = active;
        if (verb == Verb.HOIST) {
            button.setTooltip(Look.hint("Île libre : elle est à vous. Île tenue : le blocus commence."));
        }
        if (verb == Verb.MARKET) {
            button.setTooltip(Look.hint("De quoi monter un marché, contre des doublons. On y vient acheter et vendre."));
        }
        if (verb == Verb.LIGHT) {
            button.setTooltip(Look.hint("De quoi monter un phare, contre des doublons. Lui montre à votre équipage, sur la carte, les navires passés au large."));
        }
        addRenderableWidget(button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        Tabs.backdrop(graphics, left + WIDTH / 2, top);
        Look.card(graphics, left, top + TOP, MAP_WIDTH, TALL);
        Look.card(graphics, left + RIGHT, top + TOP, LIST_WIDTH, LIST_TALL);
        Look.card(graphics, left + RIGHT, top + PANEL_TOP, LIST_WIDTH, PANEL_TALL);
        Look.draw(graphics, Look.strong(Look.clip(view.season(), MAP_WIDTH - 16)), left + 8, seasonTop(),
            Look.GOLD);
        if (hall) {
            reigns(graphics);
        } else {
            ranking(graphics);
        }
        panel(graphics);
        Look.wrap(graphics, Look.text(view.footer()), left + 8, seasonTop() + 13, MAP_WIDTH - 14, 2, Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
        map(graphics, mouseX, mouseY);
        hints(graphics, mouseX, mouseY);
    }

    private int seasonTop() {
        return top + MAP_TOP + MAP + 7;
    }

    /** Un titre de la liste : cliquer dessus la tourne. */
    private final class Heading extends AbstractButton {

        private final boolean past;

        Heading(int x, String label, boolean past) {
            super(x, top + TOP + 4, LIST_WIDTH / 2 - 6, 15, Component.literal(label));
            this.past = past;
        }

        @Override
        public void onPress() {
            hall = past;
            first = 0;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            boolean current = hall == past;
            if (current) {
                Look.tab(graphics, getX(), getY(), width, height);
            }
            Look.drawCentered(graphics, Look.strong(getMessage().getString()), getX() + width / 2, getY() + 4,
                current ? Look.BARK : isHoveredOrFocused() ? Look.SAIL : Palette.mist());
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    // ------------------------------------------------------------------ carte

    /** Les îles tiennent toujours dans le cadre, qu'elles soient à cent blocs ou à dix mille. */
    private void map(GuiGraphics graphics, int mouseX, int mouseY) {
        water(graphics, left + MAP_LEFT, top + MAP_TOP);
        if (view.isles().isEmpty()) {
            Look.drawCentered(graphics, Look.text("Aucune île"), left + MAP_LEFT + MAP / 2,
                top + MAP_TOP + MAP / 2 - 4, Look.SAIL);
            return;
        }
        int minX = view.isles().stream().mapToInt(CrownView.Dot::x).min().getAsInt();
        int maxX = view.isles().stream().mapToInt(CrownView.Dot::x).max().getAsInt();
        int minZ = view.isles().stream().mapToInt(CrownView.Dot::z).min().getAsInt();
        int maxZ = view.isles().stream().mapToInt(CrownView.Dot::z).max().getAsInt();
        double span = Math.max(1, Math.max(maxX - minX, maxZ - minZ));
        int room = MAP - 30;
        CrownView.Dot hovered = null;
        for (CrownView.Dot dot : view.isles()) {
            int x = left + MAP_LEFT + MAP / 2
                + (int) Math.round((dot.x() - (minX + maxX) / 2.0) / span * room);
            int y = top + MAP_TOP + MAP / 2
                + (int) Math.round((dot.z() - (minZ + maxZ) / 2.0) / span * room);
            tinted(graphics, x - 11, y - 8, 320, 0, 22, 17, dot.colour());
            graphics.blit(TEXTURE, x - 11, y - 8, 320, 20, 22, 17, 512, 256);
            tinted(graphics, x, y - 9, 344, 0, 8, 6, dot.colour());
            if (dot.contested() && System.currentTimeMillis() / 500 % 2 == 0) {
                graphics.blit(TEXTURE, x - 4, y - 3, 344, 20, 9, 9, 512, 256);
            }
            if (dot.here()) {
                corners(graphics, x - 13, y - 11, 26, 22);
            }
            if (Math.abs(mouseX - x) <= 11 && Math.abs(mouseY - y) <= 9) {
                hovered = dot;
            }
        }
        if (hovered != null) {
            graphics.renderTooltip(font, Look.text(hovered.name()), mouseX, mouseY);
        }
    }

    private static void water(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + MAP, y + MAP, 0xFF10304A);
        for (int line = MAP / 4; line < MAP - 4; line += MAP / 4 + 1) {
            graphics.fill(x + line, y, x + line + 1, y + MAP, 0x12FFFFFF);
            graphics.fill(x, y + line, x + MAP, y + line + 1, 0x12FFFFFF);
        }
    }

    private static void tinted(GuiGraphics graphics, int x, int y, int u, int v, int w, int h,
                               int argb) {
        graphics.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f,
            (argb & 255) / 255f, 1f);
        graphics.blit(TEXTURE, x, y, u, v, w, h, 512, 256);
        graphics.setColor(1f, 1f, 1f, 1f);
    }

    private static void corners(GuiGraphics graphics, int x, int y, int w, int h) {
        for (int cx : new int[] {x, x + w - 4}) {
            graphics.fill(cx, y, cx + 4, y + 1, 0xFFFFFFFF);
            graphics.fill(cx, y + h - 1, cx + 4, y + h, 0xFFFFFFFF);
        }
        for (int cy : new int[] {y, y + h - 4}) {
            graphics.fill(x, cy, x + 1, cy + 4, 0xFFFFFFFF);
            graphics.fill(x + w - 1, cy, x + w, cy + 4, 0xFFFFFFFF);
        }
    }

    // ------------------------------------------------------------------ classement et panneau

    private void ranking(GuiGraphics graphics) {
        int right = left + WIDTH - 10;
        if (view.ranks().isEmpty()) {
            Look.draw(graphics, Look.text("Aucun pavillon hissé."), left + RIGHT + 10, top + ROWS_TOP + 3,
                Palette.mist());
        }
        for (int i = 0; i < Math.min(ROWS, view.ranks().size()); i++) {
            CrownView.Rank rank = view.ranks().get(i);
            Component count = Look.strong(String.valueOf(rank.isles()));
            int line = crew(graphics, i, rank.crew(), rank.colour(), LIST_WIDTH - 62);
            Look.drawRight(graphics, count, right, line, Look.GOLD);
            if (i == 0) {
                graphics.blit(TEXTURE, right - font.width(count) - 15, line - 1, 356, 0, 11, 8, 512, 256);
            }
        }
    }

    private void reigns(GuiGraphics graphics) {
        if (view.reigns().isEmpty()) {
            Look.draw(graphics, Look.text("Aucun roi pour l'instant."), left + RIGHT + 10, top + ROWS_TOP + 3,
                Palette.mist());
        }
        first = Math.max(0, Math.min(first, view.reigns().size() - ROWS));
        for (int i = 0; i < Math.min(ROWS, view.reigns().size() - first); i++) {
            CrownView.Reign reign = view.reigns().get(first + i);
            Component season = Look.text("Saison " + reign.season());
            int line = crew(graphics, i, reign.crew(), reign.colour(), LIST_WIDTH - 40 - font.width(season));
            Look.drawRight(graphics, season, left + WIDTH - 10, line, Palette.mist());
        }
    }

    /** La couleur et le nom d'un équipage. Rend la hauteur de sa ligne. */
    private int crew(GuiGraphics graphics, int row, String name, int colour, int room) {
        int x = left + RIGHT + 10;
        int line = top + ROWS_TOP + row * ROW;
        graphics.fill(x, line, x + 8, line + 8, colour);
        Look.draw(graphics, Look.text(Look.clip(name, room)), x + 14, line, Look.SAIL);
        return line;
    }

    /** Ce que la souris révèle : la date de fin de la saison, et le détail d'un règne. */
    private void hints(GuiGraphics graphics, int mouseX, int mouseY) {
        if (mouseX >= left + 8 && mouseX < left + MAP_WIDTH
                && mouseY >= seasonTop() - 2 && mouseY < seasonTop() + 10) {
            graphics.renderTooltip(font, Look.text(view.ending()), mouseX, mouseY);
        }
        int row = Math.floorDiv(mouseY - (top + ROWS_TOP - 3), ROW);
        if (!hall || row < 0 || row >= ROWS || first + row >= view.reigns().size()
                || mouseX < left + RIGHT || mouseX >= left + WIDTH) {
            return;
        }
        CrownView.Reign reign = view.reigns().get(first + row);
        List<Component> lines = new ArrayList<>();
        lines.add(Look.text(reign.crew()).withStyle(ChatFormatting.GOLD));
        lines.add(Look.text(reign.isles() + (reign.isles() > 1 ? " îles" : " île")
            + (reign.day().isEmpty() ? "" : ", le " + reign.day())));
        // Huit noms sur une ligne sortiraient de l'écran : deux par ligne.
        String[] sailors = reign.sailors().isEmpty() ? new String[0] : reign.sailors().split(", ");
        for (int i = 0; i < sailors.length; i += 2) {
            lines.add(Look.text(sailors[i] + (i + 1 < sailors.length ? ", " + sailors[i + 1] : ""))
                .withStyle(ChatFormatting.GRAY));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        first -= (int) Math.signum(delta); // borné à l'affichage
        return true;
    }

    private void panel(GuiGraphics graphics) {
        int x = left + RIGHT + 10;
        int right = left + WIDTH - 10;
        int y = top + PANEL_TOP;
        Look.draw(graphics, Look.strong(Look.clip(view.panel(), LIST_WIDTH - 24)), x, y + 9, Look.GOLD);
        for (int i = 0; i < Math.min(4, view.lines().size()); i++) {
            CrownView.Line line = view.lines().get(i);
            int at = y + 23 + i * 12;
            int tone = line.tone() > 0 ? Look.GREEN : line.tone() < 0 ? Look.CORAL : Look.SAIL;
            Component label = Look.text(line.label());
            Look.draw(graphics, label, x, at, line.value().isEmpty() ? tone : Palette.mist());
            Look.drawRight(graphics, Look.text(Look.clip(line.value(), right - x - 6 - font.width(label))), right, at,
                tone);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
