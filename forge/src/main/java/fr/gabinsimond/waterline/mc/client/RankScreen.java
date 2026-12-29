package fr.gabinsimond.waterline.mc.client;

import com.mojang.blaze3d.platform.Lighting;
import fr.gabinsimond.waterline.core.season.Career.Page;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Rank;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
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
    private static final int LIST_WIDTH = 214;
    private static final int SHOW_LEFT = LIST_WIDTH + 6;
    private static final int SHOW_WIDTH = WIDTH - SHOW_LEFT;
    private static final int TOP = Tabs.BAR + 8;
    private static final int LIST_TOP = TOP + 46;
    private static final int ROW = 14;
    /** La liste des pièces donne sa hauteur à l'écran. */
    private static final int TALL = LIST_TOP - TOP + Reward.values().length * ROW + 6;
    private static final int FOOT = TOP + TALL + 6;
    private static final int HEIGHT = FOOT + 20;
    private static final int BUTTON_WIDTH = SHOW_WIDTH;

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
        Tabs.bar(left + WIDTH / 2, top, Tabs.RANK, this::addRenderableWidget);
        for (Reward reward : Reward.values()) {
            addRenderableWidget(new Rung(reward));
        }
        if (view.leaves().size() > 1) {
            turn(left + LIST_WIDTH - 41, "‹", -1);
            turn(left + LIST_WIDTH - 24, "›", 1);
        }
        LookButton act = new LookButton(left + SHOW_LEFT, top + FOOT, BUTTON_WIDTH, 20, Kind.MAIN,
            chosen.kind() == Reward.Kind.FLAG ? "Prendre" : worn() ? "Ranger" : "Porter",
            () -> WaterlineNetwork.ask(new RankAction(chosen.kind() == Reward.Kind.FLAG ? Verb.TAKE
                : worn() ? Verb.STOW : Verb.WEAR, season(), chosen)));
        act.active = owned(chosen);
        addRenderableWidget(act);
    }

    private void turn(int x, String label, int step) {
        LookButton button = new LookButton(x, top + TOP + 9, 15, 15, Kind.QUIET, label, () -> {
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
            super(left + 6, top + LIST_TOP + reward.ordinal() * ROW, LIST_WIDTH - 12, ROW,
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
            int y = getY() + 3;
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
        String words = view.footer().isEmpty() ? advice(rank, next) : view.footer();
        int lines = font.split(Look.text(words), SHOW_LEFT - 8).size();
        Look.wrap(graphics, Look.text(words), left + 4, top + FOOT + (lines > 1 ? 1 : 6), SHOW_LEFT - 8, 2,
            Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
        if (chosen.kind() == Reward.Kind.FLAG) {
            flag(graphics);
        } else {
            companion(graphics);
        }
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
        return rank == next ? "Plus rien au-dessus de vous." : "Contrats, commerce, trésors, combats : tout compte.";
    }

    /** L'étoffe seule, en grand, dans une petite brise. */
    private void flag(GuiGraphics graphics) {
        var pose = graphics.pose();
        Lighting.setupForFlatItems();
        pose.pushPose();
        pose.translate(left + SHOW_LEFT + SHOW_WIDTH / 2f, top + TOP + 20, 100);
        pose.scale(46, 46, 46);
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
            left + SHOW_LEFT + SHOW_WIDTH / 2 + 20, top + TOP + 222, 96,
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
