package fr.gabinsimond.waterline.mc.client.dress;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.jetbrains.annotations.Nullable;

/** La liste des joueurs, tant qu'on tient Tab : une carte, une ligne par marin. */
public final class Muster {

    /** Un joueur et le nom que le jeu lui donne, équipage compris. */
    public record Sailor(PlayerInfo info, Component name) {}

    private static final int TOP = 8;
    private static final int EDGE = 10;
    private static final int HEADING = 24;
    private static final int ROW = 13;
    private static final int GAP = 14;
    private static final int LEAST_WIDTH = 150;
    private static final int FACE = 8;
    private static final int BARS = 11;

    private Muster() {}

    public static void draw(GuiGraphics graphics, int screenWidth, List<Sailor> sailors, @Nullable Component header,
                            @Nullable Component footer, Scoreboard board, @Nullable Objective objective) {
        Font font = Minecraft.getInstance().font;
        int columns = columns(sailors.size());
        int rows = Mth.positiveCeilDiv(sailors.size(), columns);
        int names = 0;
        int scores = 0;
        for (Sailor sailor : sailors) {
            names = Math.max(names, font.width(sailor.name()));
            if (objective != null) {
                scores = Math.max(scores, font.width(score(board, objective, sailor)) + 8);
            }
        }
        int room = (screenWidth - 2 * TOP - 2 * EDGE - (columns - 1) * GAP) / columns;
        int column = Math.min(room, Math.max(FACE + 5 + names + 8 + scores + BARS, columns == 1 ? LEAST_WIDTH : 0));
        int inside = columns * column + (columns - 1) * GAP;
        List<FormattedCharSequence> notes = new ArrayList<>();
        for (Component note : new Component[] {header, footer}) {
            if (note != null) {
                notes.addAll(font.split(note, inside));
            }
        }
        int height = HEADING + rows * ROW + 6 + (notes.isEmpty() ? 0 : notes.size() * 10 + 5);
        int left = (screenWidth - inside) / 2;
        Look.card(graphics, left - EDGE, TOP, inside + 2 * EDGE, height);
        Look.title(graphics, "En mer", left, TOP + 7);
        Look.drawRight(graphics, Look.strong(sailors.size() > 1 ? sailors.size() + " marins" : "1 marin"),
            left + inside, TOP + 9, Look.GOLD);
        int first = TOP + HEADING;
        for (int i = 0; i < sailors.size(); i++) {
            Sailor sailor = sailors.get(i);
            int x = left + i / rows * (column + GAP);
            int y = first + i % rows * ROW;
            if (i % rows > 0) {
                graphics.fill(x, y - 1, x + column, y, Palette.glass(0x14, Palette.SAIL));
            }
            PlayerFaceRenderer.draw(graphics, sailor.info().getSkinLocation(), x, y + 2, FACE);
            int end = x + column - BARS;
            graphics.enableScissor(x, y, end - scores, y + ROW);
            Look.draw(graphics, sailor.name(), x + FACE + 5, y + 2, Look.SAIL);
            graphics.disableScissor();
            if (objective != null) {
                Look.drawRight(graphics, Look.strong(score(board, objective, sailor)), end - 5, y + 2, Look.GOLD);
            }
            bars(graphics, end, y + 2, sailor.info().getLatency());
        }
        int y = first + rows * ROW + 5;
        if (!notes.isEmpty()) {
            Look.rule(graphics, left, y - 2, inside);
        }
        for (FormattedCharSequence note : notes) {
            graphics.drawString(font, note, left + (inside - font.width(note)) / 2, y + 2, Palette.mist(), false);
            y += 10;
        }
    }

    /** Dix marins par colonne, puis vingt quand le serveur se remplit. */
    static int columns(int sailors) {
        return Math.max(1, Mth.positiveCeilDiv(sailors, sailors > 40 ? 20 : 10));
    }

    private static String score(Scoreboard board, Objective objective, Sailor sailor) {
        return String.valueOf(board.getOrCreatePlayerScore(sailor.info().getProfile().getName(), objective).getScore());
    }

    /** Combien de barres sur quatre, selon le temps de réponse en millisecondes. */
    static int strength(int latency) {
        return latency < 0 ? 0 : latency < 150 ? 4 : latency < 300 ? 3 : latency < 600 ? 2 : 1;
    }

    private static void bars(GuiGraphics graphics, int x, int y, int latency) {
        int lit = strength(latency);
        int colour = lit == 4 ? Look.GREEN : lit > 1 ? Look.GOLD : Look.CORAL;
        for (int i = 0; i < 4; i++) {
            graphics.fill(x + i * 3, y + 6 - 2 * i, x + i * 3 + 2, y + 8,
                i < lit ? colour : Palette.glass(0x38, Palette.SAIL));
        }
    }
}
