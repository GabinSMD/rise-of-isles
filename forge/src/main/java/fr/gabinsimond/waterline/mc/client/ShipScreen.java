package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.sail.ShipModel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.apache.commons.lang3.StringUtils;

/** Son navire en grand, tourné à la souris, sous chaque livrée. On n'y change rien : c'est pour choisir. */
final class ShipScreen extends Screen {

    private static final int FOOT = 34;

    private final Screen before;
    private Reward livery;
    private ShipModel model;
    private float turn = 35;
    private float tilt = 14;
    private float zoom = 1;
    private boolean held;

    ShipScreen(Screen before, Reward livery) {
        super(Component.literal("Votre navire"));
        this.before = before;
        this.livery = livery;
    }

    @Override
    protected void init() {
        List<Reward> all = new ArrayList<>();
        all.add(null);
        for (Reward one : Reward.values()) {
            if (one.kind() == Reward.Kind.LIVERY) {
                all.add(one);
            }
        }
        int wide = Math.min(92, (width - 16) / (all.size() + 1));
        int x = (width - wide * (all.size() + 1)) / 2;
        for (Reward one : all) {
            LookButton button = new LookButton(x + 2, height - FOOT + 7, wide - 4, 20, Kind.LOOSE,
                one == null ? "Son bois" : StringUtils.capitalize(one.title().replace("Livrée ", "")), () -> {
                    livery = one;
                    drop();
                    rebuildWidgets();
                });
            button.active = one != livery;
            addRenderableWidget(button);
            x += wide;
        }
        addRenderableWidget(new LookButton(x + 2, height - FOOT + 7, wide - 4, 20, Kind.MAIN, "Retour", this::onClose));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        if (model == null) {
            model = ShipModel.of(livery);
        }
        if (!held) {
            turn += minecraft.getDeltaFrameTime() * 0.4f;
        }
        model.draw(graphics, 0, 24, width, height - FOOT - 24, turn, tilt, zoom);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 800); // devant la maquette, même agrandie
        Look.title(graphics, livery == null ? "Son bois" : livery.title(), 12, 10);
        Look.drawRight(graphics, Look.text("Glissez pour tourner, molette pour approcher"), width - 12, 12, Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
        graphics.pose().popPose();
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double byX, double byY) {
        held = true;
        turn += (float) byX * 0.7f;
        tilt = Mth.clamp(tilt + (float) byY * 0.5f, -20, 85);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double by) {
        zoom = Mth.clamp(zoom * (float) Math.pow(1.15, by), 0.6f, 4);
        return true;
    }

    private void drop() {
        if (model != null) {
            model.close();
            model = null;
        }
    }

    @Override
    public void removed() {
        drop();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(before);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
