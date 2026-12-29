package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.repute.Repute;
import fr.gabinsimond.waterline.core.repute.Standing;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Orders;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.net.ReputeView;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * La réputation : où l'on se tient entre l'infâme et le héros, ce qui y a mené, et ce que cela change. Aucune règle ici,
 * le serveur décide.
 */
public final class ReputeScreen extends Screen {

    private static final int WIDTH = 316;
    private static final int TOP = Tabs.BAR + 8;
    private static final int GAUGE = 62;
    private static final int UNDER = TOP + GAUGE + 6;
    private static final int TALL = 92;
    private static final int HALF = (WIDTH - 6) / 2;
    private static final int FOOT = UNDER + TALL + 6;
    private static final int HEIGHT = FOOT + 20;
    private static final int BUTTON_WIDTH = 104;

    private ReputeView view;
    private int left;
    private int top;

    private ReputeScreen(ReputeView view) {
        super(Component.literal("Votre réputation"));
        this.view = view;
    }

    public static void receive(ReputeView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof ReputeScreen screen) {
            screen.view = view;
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new ReputeScreen(view));
        }
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        Tabs.bar(left + WIDTH / 2, top, Tabs.REPUTE, this::addRenderableWidget);
        if (view.price() > 0) {
            LookButton pardon = new LookButton(left + WIDTH - BUTTON_WIDTH, top + FOOT, BUTTON_WIDTH, 20, Kind.MAIN,
                "Grâce : " + view.price() + " doublons", () -> Orders.ask("reputation grace"));
            pardon.active = view.ready();
            addRenderableWidget(pardon);
        }
    }

    // ------------------------------------------------------------------ dessiner

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        Tabs.backdrop(graphics, left + WIDTH / 2, top);
        gauge(graphics, left, top + TOP);
        past(graphics, left, top + UNDER);
        world(graphics, left + HALF + 6, top + UNDER);
        Look.footer(graphics, view.footer().isEmpty() ? advice() : view.footer(), left, top + FOOT,
            view.price() > 0 ? WIDTH - BUTTON_WIDTH - 6 : WIDTH, Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
    }

    private static int opaque(Standing standing) {
        return 0xFF000000 | Reputation.colour(standing);
    }

    /** L'échelle entière, cinq noms côte à côte, et un repère où l'on est. */
    private void gauge(GuiGraphics graphics, int x, int y) {
        Standing standing = Standing.of(view.score());
        Look.card(graphics, x, y, WIDTH, GAUGE);
        Look.title(graphics, standing.title(), x + 12, y + 11);
        Look.drawRight(graphics, Look.strong((view.score() > 0 ? "+" : "") + view.score()), x + WIDTH - 12, y + 13,
            standing == Standing.LIBRE ? Look.GOLD : opaque(standing));
        int start = x + 12;
        int size = WIDTH - 24;
        int bar = y + 36;
        for (Standing one : Standing.values()) {
            int next = one == Standing.HEROS ? Repute.MOST : Standing.values()[one.ordinal() + 1].from();
            int from = start + (one.from() + Repute.MOST) * size / (2 * Repute.MOST);
            int to = start + (next + Repute.MOST) * size / (2 * Repute.MOST) - (one == Standing.HEROS ? 0 : 1);
            int strength = one == standing ? 0xFF : 0x60;
            graphics.fill(from, bar, to, bar + 5, Palette.glass(strength, Reputation.colour(one)));
        }
        int here = start + (view.score() + Repute.MOST) * size / (2 * Repute.MOST);
        graphics.fill(here - 1, bar - 3, here + 2, bar + 8, Look.SAIL);
        Look.draw(graphics, Look.text(Standing.TERREUR.title()), start, y + 47, Palette.mist());
        Look.drawRight(graphics, Look.text(Standing.HEROS.title()), start + size, y + 47, Palette.mist());
    }

    private void past(GuiGraphics graphics, int x, int y) {
        Look.card(graphics, x, y, HALF, TALL);
        Look.draw(graphics, Look.strong("Vos derniers actes"), x + 10, y + 9, Look.GOLD);
        if (view.lines().isEmpty()) {
            Look.wrap(graphics, Look.text("Aucun pour l'instant. La mer ne vous connaît pas encore."), x + 10, y + 25,
                HALF - 20, 4, Palette.mist());
        }
        int row = y + 25;
        for (ReputeView.Line line : view.lines()) {
            Look.draw(graphics, Look.text(Look.clip(line.title(), HALF - 74)), x + 10, row, Look.SAIL);
            Look.drawRight(graphics, Look.text(since(line.minutes())), x + HALF - 32, row, Palette.faint());
            Look.drawRight(graphics, Look.strong((line.change() > 0 ? "+" : "") + line.change()), x + HALF - 10, row,
                line.change() > 0 ? Look.GREEN : Look.CORAL);
            row += 11;
        }
    }

    private static String since(int minutes) {
        return minutes < 1 ? "là" : minutes < 60 ? minutes + " min" : minutes < 48 * 60 ? minutes / 60 + " h"
            : minutes / (24 * 60) + " j";
    }

    /** Ce que ce nom change, tel que le jeu le fait vraiment. */
    private void world(GuiGraphics graphics, int x, int y) {
        Look.card(graphics, x, y, HALF, TALL);
        Look.draw(graphics, Look.strong("Ce que ça change"), x + 10, y + 9, Look.GOLD);
        int row = y + 25;
        for (String line : effects()) {
            graphics.fill(x + 10, row + 3, x + 12, row + 5, Look.GOLD);
            row += 11 * Look.wrap(graphics, Look.text(line), x + 17, row, HALF - 26, 2, Look.SAIL) + 1;
        }
    }

    private List<String> effects() {
        Standing standing = Standing.of(view.score());
        List<String> lines = new ArrayList<>();
        for (Harbour port : Harbour.values()) {
            int favour = standing.favour(port, view.favour());
            if (favour > 0) {
                lines.add(port.title() + " vous fait " + favour + " % sur tout.");
            }
        }
        switch (standing) {
            case TERREUR -> lines.add("Les pirates vous laissent passer.");
            case FORBAN -> lines.add("Les pirates vous attaquent deux fois moins.");
            case LIBRE -> lines.add("Rien : aucun port ne vous préfère.");
            default -> {}
        }
        if (standing.wanted()) {
            lines.add("Vous vaincre est un exploit.");
        } else {
            lines.add("Qui vous attaque y perd son nom.");
        }
        if (standing != Standing.LIBRE) {
            lines.add("Ce nom suit le vôtre partout.");
        }
        return lines;
    }

    private String advice() {
        return view.price() > 0 ? view.ready() ? "La grâce efface votre ardoise." : "La grâce s'achète à Fort-Galet."
            : "Piller fait un forban. Vaincre des pirates et honorer ses contrats fait un corsaire.";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
