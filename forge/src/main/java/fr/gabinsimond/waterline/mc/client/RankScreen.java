package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.platform.Lighting;
import fr.gabinsimond.waterline.core.season.Career.Page;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Rank;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.client.dress.BoardButton;
import fr.gabinsimond.waterline.mc.client.dress.Dress;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.client.season.Familiars;
import fr.gabinsimond.waterline.mc.net.RankAction;
import fr.gabinsimond.waterline.mc.net.RankAction.Verb;
import fr.gabinsimond.waterline.mc.net.RankView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.season.SeasonFlags;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;

/**
 * Le rang de saison : l'échelle à gauche, ce que donne chaque échelon à droite, essayé pour de vrai.
 * On y relit aussi les saisons passées. Aucune règle ici, le serveur décide.
 */
public final class RankScreen extends Screen {

    private static final int WIDTH = 316;
    private static final int HEIGHT = 204;
    private static final int LIST_LEFT = 14;
    private static final int LIST_WIDTH = 198;
    private static final int SHOW_LEFT = 218;
    private static final int SHOW_WIDTH = 84;
    private static final int TOP = 56;
    private static final int TALL = 114;
    private static final int ROW = 13;
    private static final int BAR_TOP = 43;

    private static final int FADED_INK = 0xFF7A6748;
    private static final int GREEN_INK = 0xFF2F6D2A;

    private RankView view;
    /** La saison montrée, par sa place dans la liste. */
    private int leaf;
    private Reward chosen;
    private ModelPart cloth;
    private int left;
    private int top;

    private RankScreen(RankView view) {
        super(Component.literal("Votre rang"));
        this.view = view;
        this.leaf = view.leaves().size() - 1;
        this.chosen = best();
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
        for (Reward reward : Reward.values()) {
            if (owned(reward)) {
                last = reward;
            } else if (season() == view.season() && reward.rank().isPresent()) {
                return reward;
            }
        }
        return last;
    }

    private boolean worn() {
        return view.worn().filter(new Worn(season(), chosen)::equals).isPresent();
    }

    // ------------------------------------------------------------------ boutons

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        cloth = minecraft.getEntityModels().bakeLayer(ModelLayers.BANNER).getChild("flag");
        Tabs.above(left, top, Tabs.RANK, this::addRenderableWidget);
        for (Reward reward : Reward.values()) {
            addRenderableWidget(new Rung(reward));
        }
        if (view.leaves().size() > 1) {
            turn(left + WIDTH - 46, "‹", -1);
            turn(left + WIDTH - 30, "›", 1);
        }
        PlankButton act = new PlankButton(left + WIDTH - 14 - PlankButton.WIDTH, top + 176,
            chosen.kind() == Reward.Kind.FLAG ? "Prendre" : worn() ? "Ranger" : "Porter",
            () -> WaterlineNetwork.ask(new RankAction(chosen.kind() == Reward.Kind.FLAG ? Verb.TAKE
                : worn() ? Verb.STOW : Verb.WEAR, season(), chosen)));
        act.active = owned(chosen);
        addRenderableWidget(act);
    }

    private void turn(int x, String label, int step) {
        BoardButton button = new BoardButton(x, top + 11, 14, 14, label, () -> {
            leaf += step;
            chosen = best();
            rebuildWidgets();
        });
        button.active = leaf + step >= 0 && leaf + step < view.leaves().size();
        addRenderableWidget(button);
    }

    /** Un échelon : son rang, ce qu'il donne, et s'il est atteint. Cliquer le montre à droite. */
    private final class Rung extends AbstractButton {

        private final Reward reward;

        Rung(Reward reward) {
            super(left + LIST_LEFT + 4, top + TOP + 5 + reward.ordinal() * ROW, LIST_WIDTH - 8, ROW,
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
                graphics.fill(getX(), getY(), getX() + width, getY() + height, 0x40805020);
            } else if (isHoveredOrFocused()) {
                graphics.fill(getX(), getY(), getX() + width, getY() + height, 0x20805020);
            }
            int y = getY() + 3;
            graphics.drawString(font, name(reward), getX() + 4, y, won ? Dress.INK : FADED_INK, false);
            graphics.drawString(font, reward.title(), getX() + 62, y, won ? GREEN_INK : FADED_INK, false);
            if (won) {
                graphics.drawString(font, "✔", getX() + width - 11, y, GREEN_INK, false);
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
        renderBackground(graphics);
        Dress.panel(graphics, left, top, WIDTH, HEIGHT);
        graphics.drawString(font, title.copy().withStyle(Dress.TITLE), left + 15, top + 10, Dress.GOLD);
        Page page = page();
        Rank rank = page.best();
        Rank next = rank.next();
        graphics.drawString(font, "Saison " + season() + " : " + rank.title(), left + 15, top + 29, Dress.CREAM);
        String count = page.experience() + (rank == next ? "" : " / " + next.needs());
        graphics.drawString(font, count, left + WIDTH - 15 - font.width(count), top + 31, Dress.PALE);
        bar(graphics, page.experience(), rank, next);
        Dress.paper(graphics, left + LIST_LEFT, top + TOP, LIST_WIDTH, TALL);
        graphics.fill(left + SHOW_LEFT, top + TOP, left + SHOW_LEFT + SHOW_WIDTH, top + TOP + TALL, Dress.DARK_CLOTH);
        graphics.fill(left + SHOW_LEFT, top + TOP, left + SHOW_LEFT + SHOW_WIDTH, top + TOP + 1, 0xFF0A1710);
        var lines = font.split(Component.literal(view.footer().isEmpty() ? advice(rank, next) : view.footer()),
            WIDTH - 34 - PlankButton.WIDTH);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), left + 15, top + 175 + i * 10, Dress.CREAM);
        }
        super.render(graphics, mouseX, mouseY, partial);
        if (chosen.kind() == Reward.Kind.FLAG) {
            flag(graphics);
        } else {
            companion(graphics);
        }
    }

    private void bar(GuiGraphics graphics, int experience, Rank rank, Rank next) {
        int x = left + 14;
        int y = top + BAR_TOP;
        int size = WIDTH - 28;
        graphics.fill(x, y, x + size, y + 7, 0xFF0A1710);
        float done = rank == next ? 1 : Math.max(0, Math.min(1,
            (experience - rank.needs()) / (float) (next.needs() - rank.needs())));
        int filled = Math.round((size - 2) * done);
        graphics.fill(x + 1, y + 1, x + 1 + filled, y + 6, Dress.BRASS);
        graphics.fill(x + 1, y + 1, x + 1 + filled, y + 2, Dress.GOLD);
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
        return rank == next ? "Plus rien au-dessus de vous." : "Contrats, commerce, trésors, combats : tout compte.";
    }

    /** L'étoffe seule, en grand, dans une petite brise. */
    private void flag(GuiGraphics graphics) {
        var pose = graphics.pose();
        Lighting.setupForFlatItems();
        pose.pushPose();
        pose.translate(left + SHOW_LEFT + SHOW_WIDTH / 2f, top + TOP + 9, 100);
        pose.scale(38, 38, 38);
        cloth.setPos(0, 0, 0);
        cloth.xRot = 0.03f * (float) Math.sin(Util.getMillis() / 700.0);
        cloth.y = 0;
        BannerRenderer.renderPatterns(pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT,
            OverlayTexture.NO_OVERLAY, cloth, ModelBakery.BANNER_BASE, true, SeasonFlags.drawing(season(), chosen));
        pose.popPose();
        graphics.flush();
        Lighting.setupFor3DItems();
    }

    /** Le joueur lui-même, tourné vers l'épaule où son perroquet se pose. */
    private void companion(GuiGraphics graphics) {
        var player = minecraft.player;
        float body = player.yBodyRot;
        float bodyBefore = player.yBodyRotO;
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        float head = player.yHeadRot;
        float headBefore = player.yHeadRotO;
        float turned = 180 + 24 + 8 * (float) Math.sin(Util.getMillis() / 1900.0);
        player.yBodyRot = turned;
        player.yBodyRotO = turned;
        player.setYRot(turned);
        player.setXRot(0);
        player.yHeadRot = turned;
        player.yHeadRotO = turned;
        graphics.enableScissor(left + SHOW_LEFT, top + TOP, left + SHOW_LEFT + SHOW_WIDTH, top + TOP + TALL);
        Familiars.trying(new Worn(season(), chosen), () -> InventoryScreen.renderEntityInInventory(graphics,
            left + SHOW_LEFT + SHOW_WIDTH / 2 + 20, top + TOP + 190, 84,
            new Quaternionf().rotateZ((float) Math.PI), null, player));
        graphics.disableScissor();
        player.yBodyRot = body;
        player.yBodyRotO = bodyBefore;
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yHeadRot = head;
        player.yHeadRotO = headBefore;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
