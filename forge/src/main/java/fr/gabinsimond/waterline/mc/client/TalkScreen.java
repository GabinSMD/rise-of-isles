package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.folk.Speaker;
import fr.gabinsimond.waterline.mc.net.TalkAction;
import fr.gabinsimond.waterline.mc.net.TalkView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

/** Parler à quelqu'un : son visage, ce qu'il dit, et ce qu'on lui répond. Le monde reste visible derrière. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class TalkScreen extends Screen {

    private static final int WIDEST = 372;
    private static final int PORTRAIT = 66;
    private static final int PAD = 12;
    private static final int LINE = 11;
    private static final int LEAST = 68;
    private static final int GAP = 6;
    private static final int BUTTON = 20;

    /** Lettres dites par tick : assez vite pour ne pas attendre, assez lentement pour qu'il parle. */
    private static final int PACE = 4;

    /** Pendant qu'on parle, rien d'autre à l'écran que lui. */
    private static final Set<VanillaGuiOverlay> KEPT = Set.of(VanillaGuiOverlay.VIGNETTE, VanillaGuiOverlay.PORTAL,
        VanillaGuiOverlay.FROSTBITE, VanillaGuiOverlay.HELMET, VanillaGuiOverlay.BOSS_EVENT_PROGRESS);

    private static boolean posing;

    private TalkView view;
    private String name = "";
    private String trade = "";
    private List<String> lines = List.of();
    private int letters;
    private int said;
    private boolean answered;
    private int left;
    private int top;
    private int wide;
    private int tall;

    private TalkScreen(TalkView view) {
        super(Component.literal(view.name()));
        take(view);
    }

    public static void receive(TalkView view) {
        Minecraft minecraft = Minecraft.getInstance();
        TalkScreen open = minecraft.screen instanceof TalkScreen screen ? screen : null;
        if (view.turn() == TalkView.OVER.turn()) {
            if (open != null) {
                minecraft.setScreen(null);
            }
            return;
        }
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.1f, 0.5f));
        if (open == null) {
            minecraft.setScreen(new TalkScreen(view));
        } else {
            open.take(view);
            open.rebuildWidgets();
            open.triggerImmediateNarration(true);
        }
    }

    private void take(TalkView next) {
        view = next;
        answered = false;
        said = 0;
        int comma = next.name().indexOf(", ");
        name = comma < 0 ? next.name() : next.name().substring(0, comma);
        trade = comma < 0 ? "" : next.name().substring(comma + 2);
    }

    /** Vrai pour celui à qui l'on parle : son nom est déjà écrit dans la fenêtre. */
    static boolean facing(Entity one) {
        return Minecraft.getInstance().screen instanceof TalkScreen screen && screen.view.who() == one.getId();
    }

    /** Vrai pendant qu'on dessine le portrait, et non le monde. */
    public static boolean posing() {
        return posing;
    }

    /** Vrai tant qu'il n'a pas fini sa phrase. */
    static boolean speaking(Entity one) {
        return facing(one) && Minecraft.getInstance().screen instanceof TalkScreen screen && screen.said < screen.letters;
    }

    // ------------------------------------------------------------------ poser

    @Override
    protected void init() {
        wide = Math.min(WIDEST, width - 16);
        left = (width - wide) / 2;
        int room = wide - PORTRAIT - 3 * PAD;
        lines = font.getSplitter().splitLines(Look.text(view.text()), room, net.minecraft.network.chat.Style.EMPTY)
            .stream().map(line -> line.getString().stripTrailing()).toList();
        letters = lines.stream().mapToInt(String::length).sum();
        tall = Math.max(LEAST, 34 + lines.size() * LINE + 8);

        List<List<Integer>> rows = new ArrayList<>(List.of(new ArrayList<>()));
        int used = 0;
        for (int i = 0; i < view.choices().size(); i++) {
            int need = span(i) + GAP;
            if (used + need > wide + GAP) {
                rows.add(new ArrayList<>());
                used = 0;
            }
            rows.get(rows.size() - 1).add(i);
            used += need;
        }
        int foot = rows.size() * (BUTTON + 4);
        top = height - 8 - foot - 2 - tall;
        for (int row = 0; row < rows.size(); row++) {
            int x = left + wide + GAP - rows.get(row).stream().mapToInt(i -> span(i) + GAP).sum();
            for (int i : rows.get(row)) {
                TalkView.Choice choice = view.choices().get(i);
                addRenderableWidget(new LookButton(x, top + tall + 6 + row * (BUTTON + 4), span(i), BUTTON,
                    choice.main() ? Kind.MAIN : Kind.LOOSE, choice.words(), () -> answer(i)));
                x += span(i) + GAP;
            }
        }
    }

    private int span(int choice) {
        TalkView.Choice one = view.choices().get(choice);
        return font.width(one.main() ? Look.strong(one.words()) : Look.text(one.words())) + 20;
    }

    private void answer(int choice) {
        if (!answered) {
            answered = true;
            WaterlineNetwork.ask(new TalkAction(view.turn(), choice));
        }
    }

    // ------------------------------------------------------------------ vivre

    @Override
    public void tick() {
        said = Math.min(letters, said + PACE);
        // On s'éloigne, il s'en va, ou l'on se fait frapper : la conversation s'arrête.
        if (minecraft.player.hurtTime > 0 || !(minecraft.level.getEntity(view.who()) instanceof LivingEntity one)
                || !(one instanceof Speaker speaker) || !speaker.hears(minecraft.player)) {
            onClose();
        } else {
            speaker.spokenTo();
        }
    }

    /** Un clic ou la barre d'espace, ailleurs que sur une réponse : il finit sa phrase d'un coup. */
    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return super.mouseClicked(x, y, button) || finish();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE && finish()) {
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private boolean finish() {
        boolean more = said < letters;
        said = letters;
        return more;
    }

    /** Fermé par Échap, ou remplacé par un autre écran : l'habitant reprend ses affaires. */
    @Override
    public void removed() {
        answer(Talk.LEAVE);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public Component getNarrationMessage() {
        return CommonComponents.joinForNarration(title, Component.literal(view.text()));
    }

    // ------------------------------------------------------------------ dessiner

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.card(graphics, left, top, wide, tall);
        portrait(graphics);
        int x = left + PORTRAIT + 2 * PAD;
        Look.title(graphics, Look.clipHead(name, wide - PORTRAIT - 3 * PAD), x, top + 12);
        if (!trade.isEmpty()) {
            int at = x + font.width(Look.head(name)) + 7;
            Look.draw(graphics, Look.text(Look.clip(trade, left + wide - PAD - at)), at, top + 13, Palette.mist());
        }
        int left = said;
        for (int i = 0; i < lines.size() && left > 0; i++) {
            String line = lines.get(i);
            Look.draw(graphics, Look.text(line.substring(0, Math.min(left, line.length()))), x, top + 32 + i * LINE, Look.SAIL);
            left -= line.length();
        }
        super.render(graphics, mouseX, mouseY, partial);
    }

    /** Son buste, tourné vers ce qu'il dit. */
    private void portrait(GuiGraphics graphics) {
        int x = left + PAD - 4;
        int y = top + 6;
        int high = tall - 12;
        graphics.fill(x, y, x + PORTRAIT, y + high, Palette.glass(0x70, Palette.shade()));
        if (!(minecraft.level.getEntity(view.who()) instanceof LivingEntity one)) {
            return;
        }
        float body = one.yBodyRot;
        float bodyOld = one.yBodyRotO;
        float yaw = one.getYRot();
        float pitch = one.getXRot();
        float pitchOld = one.xRotO;
        float head = one.yHeadRot;
        float headOld = one.yHeadRotO;
        one.yBodyRot = one.yBodyRotO = 180 - 24;
        one.yHeadRot = one.yHeadRotO = 180 - 14;
        one.setXRot(0);
        one.xRotO = 0;
        graphics.enableScissor(x, y, x + PORTRAIT, y + high);
        posing = true;
        boolean small = one.getBbHeight() < 1; // une petite bête : en entier, les pattes au bas du cadre
        InventoryScreen.renderEntityInInventory(graphics, x + PORTRAIT / 2, small ? y + high - 8 : y + 122, small ? 50 : 57,
            new Quaternionf().rotateZ((float) Math.PI), null, one);
        posing = false;
        graphics.disableScissor();
        one.yBodyRot = body;
        one.yBodyRotO = bodyOld;
        one.setYRot(yaw);
        one.setXRot(pitch);
        one.xRotO = pitchOld;
        one.yHeadRot = head;
        one.yHeadRotO = headOld;
    }

    @SubscribeEvent
    static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (Minecraft.getInstance().screen instanceof TalkScreen
                && KEPT.stream().noneMatch(one -> one.type() == event.getOverlay())) {
            event.setCanceled(true);
        }
    }
}
