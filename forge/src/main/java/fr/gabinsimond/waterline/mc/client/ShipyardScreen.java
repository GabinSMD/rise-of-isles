package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.shipyard.Blueprint;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.sail.ShipModel;
import fr.gabinsimond.waterline.mc.net.ShipyardAction;
import fr.gabinsimond.waterline.mc.net.ShipyardAction.Verb;
import fr.gabinsimond.waterline.mc.net.ShipyardView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Le chantier naval : les plans à gauche, le navire choisi à droite, en vrai. Il tourne seul ; on le tourne à la souris et
 * la molette en approche. Le serveur compte et construit, l'écran affiche.
 */
public final class ShipyardScreen extends Screen {

    private static final int WIDTH = 316;
    private static final int HEIGHT = 226;
    private static final int LIST_WIDTH = 116;
    private static final int TOP = 30;
    private static final int ROW = 26;
    /** Les plans visibles à la fois ; la molette fait défiler les autres. */
    private static final int SHOWN = 6;
    private static final int TALL = SHOWN * ROW + 8;
    private static final int SHOW_LEFT = LIST_WIDTH + 5;
    private static final int SHOW_WIDTH = WIDTH - SHOW_LEFT;
    private static final int FOOT = TOP + TALL + 5;
    private static final int BUTTON_WIDTH = 118;
    private static final int FOOT_WIDTH = WIDTH - BUTTON_WIDTH - 5;

    /** Degrés par tick quand personne n'y touche. */
    private static final float DRIFT = 0.6f;

    /** Le bouton change de sens après l'achat : un double clic ne doit pas lancer aussi la construction. En ticks. */
    private static final int REST = 12;

    private ShipyardView view;
    private Blueprint chosen;
    private LookButton act;
    private int rest;
    private int first;
    private int left;
    private int top;
    private ShipModel model;
    private int length;
    private float yaw = 40;
    private float pitch = 18;
    private float zoom = 1;
    private boolean held;

    private ShipyardScreen(ShipyardView view) {
        super(Component.literal("Chantier naval"));
        this.view = view;
        this.chosen = view.rows().stream().filter(row -> !row.owned()).findFirst().orElse(view.rows().get(0)).plan();
        while (view.rows().get(Math.min(first + SHOWN, view.rows().size()) - 1).plan().compareTo(chosen) < 0) {
            first++;
        }
    }

    public static void receive(ShipyardView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof ShipyardScreen screen) {
            screen.view = view;
            screen.rest = REST;
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new ShipyardScreen(view));
        }
    }

    private ShipyardView.Row row() {
        return view.rows().stream().filter(row -> row.plan() == chosen).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ poser

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        for (int i = 0; i < SHOWN && first + i < view.rows().size(); i++) {
            addRenderableWidget(new Plan(view.rows().get(first + i), top + TOP + 4 + i * ROW));
        }
        ShipyardView.Row row = row();
        act = new LookButton(left + WIDTH - BUTTON_WIDTH, top + FOOT, BUTTON_WIDTH, 28, Kind.MAIN,
            row.owned() ? "Construire" : "Acheter le plan", () -> {
                rest = Integer.MAX_VALUE; // jusqu'à la réponse
                act.active = false;
                WaterlineNetwork.ask(new ShipyardAction(row.owned() ? Verb.BUILD : Verb.BUY, chosen));
            });
        act.active = ready();
        addRenderableWidget(act);
    }

    private boolean ready() {
        return rest == 0 && view.purse() >= cost(row());
    }

    private static int cost(ShipyardView.Row row) {
        return row.owned() ? row.labour() : row.price();
    }

    @Override
    public void tick() {
        if (rest > 0 && rest <= REST) {
            rest--;
            act.active = ready();
        }
    }

    /** Un plan de la liste : son nom, ses canons, son prix, ou qu'il est déjà à nous. */
    private final class Plan extends AbstractButton {

        private final ShipyardView.Row row;

        Plan(ShipyardView.Row row, int y) {
            super(left + 4, y, LIST_WIDTH - 8, ROW, Component.literal(row.plan().title() + ", "
                + (row.owned() ? "plan acquis" : row.price() + " doublons")));
            this.row = row;
        }

        @Override
        public void onPress() {
            chosen = row.plan();
            zoom = 1;
            drop();
            view = new ShipyardView(view.port(), view.purse(), view.rows(), "", false);
            ShipyardScreen.this.rebuildWidgets();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            if (row.plan() == chosen) {
                graphics.fill(getX(), getY(), getX() + width, getY() + height, Palette.glass(0x34, Palette.GOLD));
            } else if (isHoveredOrFocused()) {
                graphics.fill(getX(), getY(), getX() + width, getY() + height, Palette.glass(0x1C, Palette.SAIL));
            }
            int x = getX() + 8;
            Look.draw(graphics, Look.strong(row.plan().title()), x, getY() + 4, Look.SAIL);
            Look.draw(graphics, Look.text(row.owned() ? "Plan acquis" : row.price() + " doublons"), x, getY() + 15,
                row.owned() ? Look.GREEN : view.purse() >= row.price() ? Look.GOLD : Palette.mist());
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    // ------------------------------------------------------------------ tourner

    private boolean overShip(double x, double y) {
        return x >= left + SHOW_LEFT && x < left + WIDTH && y >= top + TOP && y < top + TOP + TALL;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        held = button == 0 && overShip(x, y);
        return super.mouseClicked(x, y, button) || held;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        held = false;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!held) {
            return super.mouseDragged(x, y, button, dx, dy);
        }
        yaw += (float) dx;
        pitch = Mth.clamp(pitch + (float) dy * 0.5f, -20, 85);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double notches) {
        if (x >= left && x < left + LIST_WIDTH && y >= top + TOP && y < top + TOP + TALL) {
            int before = first;
            first = Mth.clamp(first - (int) Math.signum(notches), 0, Math.max(0, view.rows().size() - SHOWN));
            if (first != before) {
                rebuildWidgets();
            }
            return true;
        }
        if (!overShip(x, y)) {
            return super.mouseScrolled(x, y, notches);
        }
        zoom = Mth.clamp(zoom * (float) Math.pow(1.15, notches), 0.8f, 5);
        return true;
    }

    // ------------------------------------------------------------------ dessiner

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        if (!held) {
            yaw += DRIFT * minecraft.getDeltaFrameTime();
        }
        Look.dusk(graphics, width, height);
        Look.title(graphics, "Chantier naval", left + 2, top + 10);
        Look.draw(graphics, Look.text(view.port()), left + 9 + font.width(Look.head("Chantier naval")), top + 12,
            Palette.mist());
        Component purse = Look.strong(String.valueOf(view.purse()));
        int purseWidth = font.width(purse) + 32;
        Look.card(graphics, left + WIDTH - purseWidth, top + 3, purseWidth, 22);
        graphics.renderItem(new ItemStack(PortRegistry.DOUBLOON.get()), left + WIDTH - 21, top + 6);
        Look.drawRight(graphics, purse, left + WIDTH - 24, top + 10, Look.GOLD);

        Look.card(graphics, left, top + TOP, LIST_WIDTH, TALL);
        Look.card(graphics, left + SHOW_LEFT, top + TOP, SHOW_WIDTH, TALL);
        Look.card(graphics, left, top + FOOT, FOOT_WIDTH, 28);
        Look.wrap(graphics, Look.text(view.footer().isEmpty() ? advice() : view.footer()), left + 10, top + FOOT + 4,
            FOOT_WIDTH - 14, 2, view.footer().isEmpty() ? Palette.mist() : Look.SAIL);
        super.render(graphics, mouseX, mouseY, partial);
        if (view.rows().size() > SHOWN) {
            int bar = TALL * SHOWN / view.rows().size();
            int down = (TALL - bar) * first / (view.rows().size() - SHOWN);
            graphics.fill(left + LIST_WIDTH - 2, top + TOP + down, left + LIST_WIDTH, top + TOP + down + bar, Look.GOLD);
        }

        if (model == null) {
            build();
        }
        graphics.enableScissor(left + SHOW_LEFT, top + TOP, left + WIDTH, top + TOP + TALL);
        model.draw(graphics, left + SHOW_LEFT, top + TOP + 14, SHOW_WIDTH, TALL - 14, yaw, pitch, zoom);
        graphics.disableScissor();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 800); // devant la maquette, même agrandie
        Look.draw(graphics, Look.text((chosen.guns() == 0 ? "Sans canon" : chosen.guns() + " canons") + ", "
            + chosen.hands() + ", " + length + " blocs"), left + SHOW_LEFT + 10, top + TOP + 9, Look.SAIL);
        graphics.pose().popPose();
    }

    /** Bâtit la maquette d'après le plan du mod : ses blocs ne passent pas par le réseau. */
    private void build() {
        Map<BlockPos, BlockState> cells = Map.of();
        String path = "/data/" + Waterline.MOD_ID + "/structures/" + chosen.structure() + ".nbt";
        try (InputStream in = ShipyardScreen.class.getResourceAsStream(path)) {
            if (in != null) {
                cells = ShipModel.read(NbtIo.readCompressed(in));
            }
        } catch (IOException e) {
            Waterline.LOGGER.error("chantier : le plan « {} » est illisible", chosen.id(), e);
        }
        length = 1 + cells.keySet().stream().mapToInt(BlockPos::getZ).max().orElse(0)
            - cells.keySet().stream().mapToInt(BlockPos::getZ).min().orElse(0);
        model = ShipModel.of(cells, null);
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

    private String advice() {
        ShipyardView.Row row = row();
        int missing = cost(row) - view.purse();
        if (missing > 0) {
            return (row.owned() ? "Construire coûte " + row.labour() : "Le plan coûte " + row.price())
                + " doublons. Il vous en manque " + missing + ".";
        }
        return row.owned() ? "Construire coûte " + row.labour() + " doublons. Le navire vous attend à l'ancre."
            : chosen.pitch() + " Puis " + row.labour() + " à chaque construction.";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
