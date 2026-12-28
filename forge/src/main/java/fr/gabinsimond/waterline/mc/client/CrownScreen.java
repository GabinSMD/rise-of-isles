package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.net.CrownView;
import fr.gabinsimond.waterline.mc.net.IsleAction;
import fr.gabinsimond.waterline.mc.net.IsleAction.Verb;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/**
 * La couronne des mers : la carte des îles, le classement, et l'île où l'on se tient.
 *
 * <p>Même cadre que les écrans du port. Le serveur compte et rédige, l'écran affiche.
 */
public final class CrownScreen extends Screen {

    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/couronne.png");
    private static final Style TITLE =
        Style.EMPTY.withFont(new ResourceLocation(Waterline.MOD_ID, "title"));

    private static final int WIDTH = 316;
    private static final int HEIGHT = 204;
    private static final int MAP = 118;
    private static final int MAP_LEFT = 14;
    private static final int MAP_TOP = 42;
    private static final int RIGHT = 137;
    private static final int PAPER_TOP = 13;
    private static final int PAPER_WIDTH = 166;
    private static final int PANEL_TOP = 100;
    private static final int ROWS = 5;

    private static final int INK = 0xFF2A180A;
    private static final int RULE = 0xFF7C5C36;
    private static final int CREAM = 0xFFF1E8D5;
    private static final int GOLD = 0xFFF2C876;
    private static final int PALE = 0xFF9DB3A6;
    private static final int GOOD = 0xFF8FD17F;
    private static final int BAD = 0xFFF08F6A;

    private CrownView view;
    private int left;
    private int top;

    private CrownScreen(CrownView view) {
        super(Component.literal("La couronne des mers"));
        this.view = view;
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
        Tabs.above(left, top, Tabs.CROWN, this::addRenderableWidget);
        if (!view.atMast()) {
            return;
        }
        int second = left + RIGHT + PAPER_WIDTH - PlankButton.WIDTH;
        if (view.held()) {
            plank(left + RIGHT, "Toucher : " + view.yield(), view.yield() > 0, Verb.COLLECT);
            plank(second, "Livrer : " + view.owed(), view.owed() > 0, Verb.SUPPLY);
        } else {
            plank(second, "Hisser", true, Verb.HOIST);
        }
    }

    private void plank(int x, String label, boolean active, Verb verb) {
        PlankButton button = new PlankButton(x, top + 176, label,
            () -> WaterlineNetwork.ask(new IsleAction(verb)));
        button.active = active;
        if (verb == Verb.HOIST) {
            button.setTooltip(Tooltip.create(Component.literal(
                "Île libre : elle est à vous. Île tenue : le blocus commence.")));
        }
        addRenderableWidget(button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        graphics.blit(TEXTURE, left, top, 0, 0, WIDTH, HEIGHT, 512, 256);
        graphics.drawString(font, Component.literal("La couronne").withStyle(TITLE),
            left + 15, top + 10, GOLD);
        graphics.drawString(font, view.season(), left + 15, top + 29, CREAM);
        ranking(graphics);
        panel(graphics);
        List<FormattedCharSequence> footer = font.split(Component.literal(view.footer()),
            MAP + 2);
        for (int i = 0; i < Math.min(3, footer.size()); i++) {
            graphics.drawString(font, footer.get(i), left + MAP_LEFT, top + 164 + i * 10, CREAM);
        }
        super.render(graphics, mouseX, mouseY, partial);
        map(graphics, mouseX, mouseY);
    }

    // ------------------------------------------------------------------ carte

    /** Les îles tiennent toujours dans le cadre, qu'elles soient à cent blocs ou à dix mille. */
    private void map(GuiGraphics graphics, int mouseX, int mouseY) {
        if (view.isles().isEmpty()) {
            graphics.drawCenteredString(font, "Aucune île", left + MAP_LEFT + MAP / 2,
                top + MAP_TOP + MAP / 2 - 4, CREAM);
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
            graphics.renderTooltip(font, Component.literal(hovered.name()), mouseX, mouseY);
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
        int x = left + RIGHT;
        int y = top + PAPER_TOP;
        String title = "Îles tenues";
        graphics.drawString(font, title, x + (PAPER_WIDTH - font.width(title)) / 2, y + 6, INK,
            false);
        graphics.fill(x + 7, y + 16, x + PAPER_WIDTH - 7, y + 17, RULE);
        if (view.ranks().isEmpty()) {
            graphics.drawString(font, "Aucun pavillon hissé.", x + 8, y + 24, INK, false);
        }
        for (int i = 0; i < Math.min(ROWS, view.ranks().size()); i++) {
            CrownView.Rank rank = view.ranks().get(i);
            int line = y + 21 + i * 12;
            graphics.fill(x + 8, line, x + 17, line + 8, INK);
            graphics.fill(x + 9, line + 1, x + 16, line + 7, rank.colour());
            graphics.drawString(font, font.plainSubstrByWidth(rank.crew(), 105), x + 22, line, INK,
                false);
            String count = String.valueOf(rank.isles());
            graphics.drawString(font, count, x + PAPER_WIDTH - 9 - font.width(count), line, INK,
                false);
            if (i == 0) {
                graphics.blit(TEXTURE, x + PAPER_WIDTH - 34, line - 1, 356, 0, 11, 8, 512, 256);
            }
        }
    }

    private void panel(GuiGraphics graphics) {
        int x = left + RIGHT;
        int y = top + PANEL_TOP;
        graphics.drawString(font, font.plainSubstrByWidth(view.panel(), PAPER_WIDTH - 14), x + 7,
            y + 6, GOLD);
        for (int i = 0; i < Math.min(4, view.lines().size()); i++) {
            CrownView.Line line = view.lines().get(i);
            int at = y + 21 + i * 12;
            int tone = line.tone() > 0 ? GOOD : line.tone() < 0 ? BAD : CREAM;
            graphics.drawString(font, line.label(), x + 7, at,
                line.value().isEmpty() ? tone : PALE);
            String value = font.plainSubstrByWidth(line.value(),
                PAPER_WIDTH - 20 - font.width(line.label()));
            graphics.drawString(font, value, x + PAPER_WIDTH - 7 - font.width(value), at, tone);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
