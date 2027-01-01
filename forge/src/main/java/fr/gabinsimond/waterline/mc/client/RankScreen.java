package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.season.Career.Page;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Rank;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.client.sail.ShipModel;
import fr.gabinsimond.waterline.mc.client.season.Showcase;
import fr.gabinsimond.waterline.mc.net.RankAction;
import fr.gabinsimond.waterline.mc.net.RankAction.Verb;
import fr.gabinsimond.waterline.mc.net.RankView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Le rang de saison : l'échelle à gauche, ce que donne chaque échelon à droite, essayé pour de vrai.
 * On y relit aussi les saisons passées. Aucune règle ici, le serveur décide.
 */
public final class RankScreen extends Screen {

    /** Ce que donne une saison ; le reste se gagne ailleurs. */
    private static final List<Reward> PIECES = Stream.of(Reward.values()).filter(Reward::seasonal).toList();
    private static final int WIDTH = 316;
    private static final int LIST_WIDTH = 214;
    private static final int SHOW_LEFT = LIST_WIDTH + 6;
    private static final int SHOW_WIDTH = WIDTH - SHOW_LEFT;
    private static final int TOP = Tabs.BAR + 8;
    private static final int LIST_TOP = TOP + 46;
    private static final int ROW = 11;
    /** Les échelons visibles ; la molette montre les autres. */
    private static final int ROWS = 11;
    private static final int TALL = LIST_TOP - TOP + ROWS * ROW + 6;
    private static final int FOOT = TOP + TALL + 6;
    private static final int HEIGHT = FOOT + 20;
    private static final int BUTTON_WIDTH = SHOW_WIDTH;

    private RankView view;
    /** La saison montrée, par sa place dans la liste. */
    private int leaf;
    private Reward chosen;
    /** Le premier échelon visible. */
    private int first;
    private int left;
    private int top;
    /** Le navire à l'essai, tant qu'on regarde une livrée. */
    private ShipModel model;
    private Reward painted;

    private RankScreen(RankView view) {
        super(Component.literal("Votre rang"));
        this.view = view;
        this.leaf = view.leaves().size() - 1;
        this.chosen = best();
        reveal();
    }

    /** Amène la pièce choisie dans la liste. */
    private void reveal() {
        int at = PIECES.indexOf(chosen);
        first = Math.max(at - ROWS + 1, Math.min(first, at));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double turns) {
        int to = Math.max(0, Math.min(PIECES.size() - ROWS, first - (int) Math.signum(turns)));
        if (to != first) {
            first = to;
            rebuildWidgets();
        }
        return true;
    }

    public static void receive(RankView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof RankScreen screen) {
            boolean turned = view.season() != screen.view.season();
            int shown = screen.season();
            screen.view = view;
            screen.leaf = view.leaves().size() - 1;
            for (int i = 0; i < view.leaves().size() && !turned; i++) {
                if (view.leaves().get(i).season() == shown) {
                    screen.leaf = i;
                }
            }
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new RankScreen(view));
        }
    }

    private Page page() {
        return view.leaves().get(leaf).page();
    }

    private int season() {
        return view.leaves().get(leaf).season();
    }

    private boolean owned(Reward reward) {
        return reward.earned(page().best(), page().king());
    }

    /** Ce qu'on vise : la prochaine pièce de la saison en cours, ou la plus belle d'une saison finie. */
    private Reward best() {
        Reward last = Reward.PAVILLON;
        for (Reward reward : PIECES) {
            if (owned(reward)) {
                last = reward;
            } else if (season() == view.season() && reward.rank().isPresent()) {
                return reward;
            }
        }
        return last;
    }

    private boolean taken() {
        return page().taken().contains(chosen);
    }

    private boolean worn() {
        return view.worn().contains(new Worn(season(), chosen));
    }

    // ------------------------------------------------------------------ boutons

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        Tabs.bar(left + WIDTH / 2, top, Tabs.RANK, this::addRenderableWidget);
        for (int row = 0; row < ROWS; row++) {
            addRenderableWidget(new Rung(PIECES.get(first + row), row));
        }
        if (view.leaves().size() > 1) {
            turn(left + LIST_WIDTH - 41, "‹", -1);
            turn(left + LIST_WIDTH - 24, "›", 1);
        }
        LookButton act = new LookButton(left + SHOW_LEFT, top + FOOT, BUTTON_WIDTH, 20, Kind.MAIN,
            switch (chosen.kind()) {
                case FLAG -> "Prendre";
                case ITEM -> taken() ? "Déjà pris" : "Prendre";
                case LIVERY -> worn() ? "Retirer" : "Habiller";
                default -> worn() ? "Ranger" : "Porter";
            },
            () -> WaterlineNetwork.ask(new RankAction(chosen.kind() == Reward.Kind.FLAG || chosen.kind() == Reward.Kind.ITEM ? Verb.TAKE
                : worn() ? Verb.STOW : Verb.WEAR, season(), chosen)));
        act.active = owned(chosen) && !taken();
        addRenderableWidget(act);
        if (chosen.kind() == Reward.Kind.LIVERY) {
            addRenderableWidget(new LookButton(left + SHOW_LEFT + SHOW_WIDTH / 2 - 34, top + TOP + TALL - 21, 68, 15, Kind.QUIET,
                "En grand", () -> minecraft.setScreen(new ShipScreen(this, chosen))));
        }
    }

    private void turn(int x, String label, int step) {
        LookButton button = new LookButton(x, top + TOP + 9, 15, 15, Kind.QUIET, label, () -> {
            leaf += step;
            chosen = best();
            reveal();
            rebuildWidgets();
        });
        button.active = leaf + step >= 0 && leaf + step < view.leaves().size();
        addRenderableWidget(button);
    }

    /** Un échelon : son rang, ce qu'il donne, et s'il est atteint. Cliquer le montre à droite. */
    private final class Rung extends AbstractButton {

        private final Reward reward;

        Rung(Reward reward, int row) {
            super(left + 6, top + LIST_TOP + row * ROW, LIST_WIDTH - 14, ROW,
                Component.literal(name(reward) + " : " + reward.title()));
            this.reward = reward;
        }

        @Override
        public void onPress() {
            chosen = reward;
            RankScreen.this.rebuildWidgets();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            boolean won = owned(reward);
            if (reward == chosen) {
                graphics.fill(getX(), getY(), getX() + width, getY() + height, Palette.glass(0x34, Palette.GOLD));
            } else if (isHoveredOrFocused()) {
                graphics.fill(getX(), getY(), getX() + width, getY() + height, Palette.glass(0x1C, Palette.SAIL));
            }
            int y = getY() + 2;
            Look.draw(graphics, Look.text(name(reward)), getX() + 6, y, won ? Palette.mist() : Palette.faint());
            Look.draw(graphics, Look.text(reward.title()), getX() + 66, y, won ? Look.SAIL : Palette.faint());
            if (won) {
                Look.draw(graphics, Component.literal("✔"), getX() + width - 14, y, Look.GREEN);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    private static String name(Reward reward) {
        return reward.rank().map(Rank::title).orElse("Roi");
    }

    // ------------------------------------------------------------------ dessiner

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        Tabs.backdrop(graphics, left + WIDTH / 2, top);
        Look.card(graphics, left, top + TOP, LIST_WIDTH, TALL);
        Look.card(graphics, left + SHOW_LEFT, top + TOP, SHOW_WIDTH, TALL);
        Page page = page();
        Rank rank = page.best();
        Rank next = rank.next();
        Look.title(graphics, rank.title(), left + 12, top + TOP + 12);
        Look.draw(graphics, Look.text("Saison " + season()), left + 19 + font.width(Look.head(rank.title())),
            top + TOP + 14, Palette.mist());
        int right = left + LIST_WIDTH - (view.leaves().size() > 1 ? 46 : 12);
        Look.drawRight(graphics, Look.strong(page.experience() + (rank == next ? "" : " / " + next.needs())), right,
            top + TOP + 14, Look.GOLD);
        bar(graphics, page.experience(), rank, next);
        int rail = left + LIST_WIDTH - 6;
        int tall = ROWS * ROW;
        graphics.fill(rail, top + LIST_TOP, rail + 2, top + LIST_TOP + tall, Palette.glass(0x20, Palette.SAIL));
        graphics.fill(rail, top + LIST_TOP + tall * first / PIECES.size(), rail + 2,
            top + LIST_TOP + tall * (first + ROWS) / PIECES.size(), Palette.glass(0x70, Palette.SAIL));
        String words = view.footer().isEmpty() ? advice(rank, next) : view.footer();
        Look.footer(graphics, words, left, top + FOOT, LIST_WIDTH, Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
        if (chosen.kind() == Reward.Kind.LIVERY) {
            ship(graphics);
            return;
        }
        Showcase.draw(graphics, left + SHOW_LEFT, top + TOP, SHOW_WIDTH, TALL, new Worn(season(), chosen));
    }

    private void ship(GuiGraphics graphics) {
        if (painted != chosen) {
            drop();
            model = ShipModel.of(chosen);
            painted = chosen;
        }
        model.draw(graphics, left + SHOW_LEFT + 4, top + TOP + 4, SHOW_WIDTH - 8, TALL - 28,
            25 + 20 * (float) Math.sin(Util.getMillis() / 2500.0), 14, 1.2f);
    }

    private void drop() {
        if (model != null) {
            model.close();
        }
        model = null;
        painted = null;
    }

    @Override
    public void removed() {
        drop();
    }

    private void bar(GuiGraphics graphics, int experience, Rank rank, Rank next) {
        int x = left + 12;
        int y = top + TOP + 32;
        int size = LIST_WIDTH - 24;
        float done = rank == next ? 1 : Math.max(0, Math.min(1,
            (experience - rank.needs()) / (float) (next.needs() - rank.needs())));
        graphics.fill(x, y, x + size, y + 4, Palette.glass(0x30, Palette.SAIL));
        graphics.fill(x, y, x + Math.round(size * done), y + 4, Look.GOLD);
    }

    private String advice(Rank rank, Rank next) {
        if (chosen == Reward.PAVILLON_ROI && !owned(chosen)) {
            return "À tout l'équipage qui finit la saison en tête.";
        }
        if (season() != view.season()) {
            return "Une saison finie : ses pièces ne se gagnent plus.";
        }
        if (!owned(chosen)) {
            int left = chosen.rank().map(Rank::needs).orElse(0) - page().experience();
            return "Encore " + left + " d'expérience. Variez : se répéter rapporte moins.";
        }
        if (chosen.kind() == Reward.Kind.ITEM) {
            return taken() ? "Déjà remis. Cet objet se porte, s'échange, se vend, et se perd."
                : "Un objet, remis une seule fois : il s'échange, se vend, et se perd.";
        }
        return rank == next ? "Plus rien au-dessus de vous." : "Contrats, commerce, trésors, combats : tout compte.";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
