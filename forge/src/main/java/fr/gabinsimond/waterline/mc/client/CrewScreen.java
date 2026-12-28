package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.BoardButton;
import fr.gabinsimond.waterline.mc.client.dress.Dress;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.net.CrewAction;
import fr.gabinsimond.waterline.mc.net.CrewAction.Verb;
import fr.gabinsimond.waterline.mc.net.CrewView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

/**
 * L'équipage : ses marins, son pavillon, ses îles et ce qu'elles rapportent. Sans équipage, de quoi
 * en fonder un ou répondre à une invitation. Aucune règle ici, le serveur décide.
 */
public final class CrewScreen extends Screen {

    private static final ResourceLocation TEXTURE =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/journal.png");

    private static final int WIDTH = 316;
    private static final int HEIGHT = 204;
    private static final int LIST_LEFT = 14;
    private static final int LIST_WIDTH = 160;
    private static final int SIDE_LEFT = 180;
    private static final int SIDE_WIDTH = 122;
    private static final int TOP = 42;
    private static final int TALL = 126;
    private static final int ROW = 13;
    private static final int ISLES = 5;
    private static final int INVITATIONS = 6;

    private static final int FADED_INK = 0xFF7A6748;
    private static final int RULE = 0xFF7C5C36;
    private static final int GREEN_INK = 0xFF2F6D2A;
    private static final int BAD = 0xFFF08F6A;

    private CrewView view;
    private boolean inviting;
    /** Le marin qu'un premier clic a désigné, ou soi-même pour quitter : le second le débarque. */
    private UUID doomed;
    private String typed = "";
    private EditBox field;
    private int left;
    private int top;

    private CrewScreen(CrewView view) {
        super(Component.literal("Votre équipage"));
        this.view = view;
    }

    public static void receive(CrewView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof CrewScreen screen) {
            screen.view = view;
            screen.doomed = null;
            screen.inviting &= view.captain();
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new CrewScreen(view));
        }
    }

    private boolean alone() {
        return view.name().isEmpty();
    }

    private UUID me() {
        return minecraft.player.getUUID();
    }

    // ------------------------------------------------------------------ boutons

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        field = null;
        Tabs.above(left, top, Tabs.CREW, this::addRenderableWidget);
        if (alone()) {
            founding();
            return;
        }
        int second = left + WIDTH - 14 - PlankButton.WIDTH;
        if (view.captain()) {
            addRenderableWidget(new PlankButton(second - PlankButton.WIDTH - 4, top + 176,
                inviting ? "Retour" : "Inviter", () -> {
                    inviting = !inviting;
                    doomed = null;
                    rebuildWidgets();
                }));
        }
        addRenderableWidget(new PlankButton(second, top + 176,
            me().equals(doomed) ? "Vraiment ?" : "Quitter", () -> twice(me(), CrewAction.leave())));
        if (inviting) {
            for (int i = 0; i < view.guests().size(); i++) {
                CrewView.Guest guest = view.guests().get(i);
                gesture(i, guest.invited() ? "Invité" : "Inviter", 46, !guest.invited(),
                    () -> WaterlineNetwork.ask(CrewAction.about(Verb.INVITE, guest.id())));
            }
        } else if (view.captain()) {
            for (int i = 1; i < view.sailors().size(); i++) {
                UUID sailor = view.sailors().get(i).id();
                boolean marked = sailor.equals(doomed);
                gesture(i, marked ? "Débarquer ?" : "×", marked ? 66 : 12, true,
                    () -> twice(sailor, CrewAction.about(Verb.EXPEL, sailor)));
            }
        }
    }

    private void founding() {
        field = new EditBox(font, left + LIST_LEFT + 10, top + TOP + 82, LIST_WIDTH - 20, 16,
            Component.literal("Nom de l'équipage"));
        field.setMaxLength(CrewAction.LONGEST);
        field.setValue(typed);
        field.setHint(Component.literal("Son nom"));
        addRenderableWidget(field);
        PlankButton found = new PlankButton(left + LIST_LEFT + (LIST_WIDTH - PlankButton.WIDTH) / 2,
            top + TOP + 104, "Fonder", this::found);
        found.active = !typed.isBlank();
        addRenderableWidget(found);
        field.setResponder(text -> {
            typed = text;
            found.active = !text.isBlank();
        });
        setInitialFocus(field);
        for (int i = 0; i < Math.min(INVITATIONS, view.invitations().size()); i++) {
            String crew = view.invitations().get(i);
            BoardButton join = new BoardButton(left + SIDE_LEFT + 6, top + TOP + 20 + i * 17,
                SIDE_WIDTH - 12, 14, crew,
                () -> WaterlineNetwork.ask(CrewAction.named(Verb.JOIN, crew)));
            addRenderableWidget(join);
        }
    }

    private void found() {
        WaterlineNetwork.ask(CrewAction.named(Verb.FOUND, typed.strip()));
    }

    /** Un geste au bout d'une ligne de la liste. */
    private void gesture(int row, String label, int size, boolean active, Runnable action) {
        BoardButton button = new BoardButton(left + LIST_LEFT + LIST_WIDTH - 7 - size,
            row(row) - 2, size, 12, label, action);
        button.active = active;
        addRenderableWidget(button);
    }

    /** Débarquer ou partir ne se rattrape que par une invitation : on le demande deux fois. */
    private void twice(UUID sailor, CrewAction action) {
        if (sailor.equals(doomed)) {
            WaterlineNetwork.ask(action);
        } else {
            doomed = sailor;
            rebuildWidgets();
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (field != null && field.isFocused() && !typed.isBlank()
                && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            found();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void tick() {
        if (field != null) {
            field.tick();
        }
    }

    // ------------------------------------------------------------------ dessin

    private int row(int index) {
        return top + TOP + 21 + index * ROW;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        Dress.panel(graphics, left, top, WIDTH, HEIGHT);
        flag(graphics, left + 16, top + 11);
        String name = alone() ? "Sans pavillon" : view.name();
        graphics.drawString(font, Component.literal(name).withStyle(Dress.TITLE), left + 58,
            top + 10, Dress.GOLD);
        graphics.drawString(font, alone() ? "Vous naviguez seul" : strength(), left + 58, top + 29,
            Dress.CREAM);
        Dress.paper(graphics, left + LIST_LEFT, top + TOP, LIST_WIDTH, TALL);
        graphics.fill(left + SIDE_LEFT, top + TOP, left + SIDE_LEFT + SIDE_WIDTH, top + TOP + TALL,
            Dress.DARK_CLOTH);
        graphics.fill(left + SIDE_LEFT, top + TOP, left + SIDE_LEFT + SIDE_WIDTH, top + TOP + 1,
            0xFF0A1710);
        if (alone()) {
            invitation(graphics);
        } else {
            if (inviting) {
                guests(graphics);
            } else {
                sailors(graphics);
            }
            isles(graphics);
        }
        int room = alone() ? WIDTH - 30 : view.captain() ? 112 : 198;
        var lines = font.split(Component.literal(footer()), room);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), left + 15, top + 175 + i * 10, Dress.CREAM);
        }
        super.render(graphics, mouseX, mouseY, partial);
    }

    private String strength() {
        int online = (int) view.sailors().stream().filter(CrewView.Sailor::online).count();
        int all = view.sailors().size();
        return (all == 1 ? "Un marin" : all + " marins") + " sur " + view.most() + ", " + online
            + " en mer";
    }

    private String footer() {
        if (doomed != null) {
            return me().equals(doomed) && view.sailors().size() == 1
                ? "L'équipage sera dissous, ses îles libérées." : "Cliquez encore pour confirmer.";
        }
        if (!view.footer().isEmpty()) {
            return view.footer();
        }
        return alone() && !view.invitations().isEmpty()
                ? "Cliquez sur un équipage qui vous invite pour le rejoindre."
            : alone() ? "Un équipage partage ses navires et tient des îles."
            : view.captain() ? "Vous êtes le capitaine." : "Vous êtes à bord comme marin.";
    }

    /** Le pavillon aux couleurs de l'équipage, le même qu'à ses mâts. */
    private void flag(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 3, y + 27, Dress.INK);
        graphics.fill(x + 1, y, x + 2, y + 27, Dress.BRASS);
        int colour = view.colour();
        graphics.setColor((colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f,
            (colour & 255) / 255f, 1);
        graphics.blit(TEXTURE, x + 3, y, 84, 0, 34, 28, 256, 128);
        graphics.setColor(1, 1, 1, 1);
        if (!alone()) {
            graphics.blit(TEXTURE, x + 13, y + 6, 130, 6, 13, 14, 256, 128);
        }
    }

    private void heading(GuiGraphics graphics, String text) {
        int x = left + LIST_LEFT;
        graphics.drawString(font, text, x + (LIST_WIDTH - font.width(text)) / 2, top + TOP + 6,
            Dress.INK, false);
        graphics.fill(x + 7, top + TOP + 16, x + LIST_WIDTH - 7, top + TOP + 17, RULE);
    }

    private void sailors(GuiGraphics graphics) {
        heading(graphics, "À bord");
        for (int i = 0; i < view.sailors().size(); i++) {
            CrewView.Sailor sailor = view.sailors().get(i);
            person(graphics, i, sailor.id(), sailor.name(), sailor.online());
            if (i == 0) {
                String rank = "capitaine";
                graphics.drawString(font, rank,
                    left + LIST_LEFT + LIST_WIDTH - 8 - font.width(rank), row(0), GREEN_INK, false);
            }
        }
    }

    private void guests(GuiGraphics graphics) {
        heading(graphics, "Marins sans équipage");
        if (view.guests().isEmpty()) {
            paragraph(graphics, "Personne à inviter pour l'instant.", row(0) + 2);
        }
        for (int i = 0; i < view.guests().size(); i++) {
            person(graphics, i, view.guests().get(i).id(), view.guests().get(i).name(), true);
        }
    }

    private void person(GuiGraphics graphics, int index, UUID id, String name, boolean online) {
        int x = left + LIST_LEFT + 8;
        int y = row(index);
        PlayerInfo known = minecraft.getConnection().getPlayerInfo(id);
        graphics.fill(x - 1, y - 2, x + 11, y + 10, Dress.INK);
        PlayerFaceRenderer.draw(graphics, known != null ? known.getSkinLocation()
            : DefaultPlayerSkin.getDefaultSkin(id), x, y - 1, 10);
        if (!online) {
            graphics.fill(x, y - 1, x + 10, y + 9, 0xA0E6D4A8);
        }
        graphics.drawString(font, font.plainSubstrByWidth(name, 78), x + 15, y,
            online ? Dress.INK : FADED_INK, false);
    }

    private void isles(GuiGraphics graphics) {
        int x = left + SIDE_LEFT + 7;
        int right = left + SIDE_LEFT + SIDE_WIDTH - 7;
        int y = top + TOP + 6;
        List<CrewView.Holding> isles = view.isles();
        graphics.drawString(font, "Îles tenues", x, y, Dress.GOLD);
        value(graphics, String.valueOf(isles.size()), right, y, Dress.GOLD);
        if (isles.isEmpty()) {
            var lines = font.split(Component.literal("Hissez votre pavillon au mât d'une île."),
                SIDE_WIDTH - 14);
            for (int i = 0; i < lines.size(); i++) {
                graphics.drawString(font, lines.get(i), x, y + 14 + i * 10, Dress.CREAM);
            }
        }
        int shown = isles.size() > ISLES ? ISLES - 1 : isles.size();
        for (int i = 0; i < shown; i++) {
            CrewView.Holding isle = isles.get(i);
            int line = y + 14 + i * 11;
            String gain = isle.yield() > 0 ? String.valueOf(isle.yield()) : "";
            graphics.drawString(font, font.plainSubstrByWidth(isle.isle(),
                right - x - 6 - font.width(gain)), x, line, isle.contested() ? BAD : Dress.CREAM);
            value(graphics, gain, right, line, Dress.CREAM);
        }
        if (shown < isles.size()) {
            graphics.drawString(font, "et " + (isles.size() - shown) + " autres", x,
                y + 14 + shown * 11, Dress.PALE);
        }
        int sums = top + TOP + TALL - 40;
        graphics.fill(x, sums - 5, right, sums - 4, 0xFF2C5A45);
        int owed = isles.stream().mapToInt(CrewView.Holding::owed).sum();
        sum(graphics, x, right, sums, "Votre bourse", view.purse(), Dress.GOLD);
        sum(graphics, x, right, sums + 12, "À toucher",
            isles.stream().mapToInt(CrewView.Holding::yield).sum(), Dress.CREAM);
        sum(graphics, x, right, sums + 24, "Caisses à livrer", owed, owed > 0 ? BAD : Dress.CREAM);
    }

    private void sum(GuiGraphics graphics, int x, int right, int y, String label, int count,
                     int colour) {
        graphics.drawString(font, label, x, y, Dress.PALE);
        value(graphics, String.valueOf(count), right, y, colour);
    }

    private void value(GuiGraphics graphics, String text, int right, int y, int colour) {
        graphics.drawString(font, text, right - font.width(text), y, colour);
    }

    private void invitation(GuiGraphics graphics) {
        heading(graphics, "Fonder un équipage");
        paragraph(graphics, "Hissez vos couleurs sur les îles, partagez vos navires, et invitez "
            + "jusqu'à " + (view.most() - 1) + " marins.", row(0) + 2);
        int x = left + SIDE_LEFT + 7;
        graphics.drawString(font, "Invitations", x, top + TOP + 6, Dress.GOLD);
        if (view.invitations().isEmpty()) {
            var lines = font.split(Component.literal("Aucune. Un capitaine peut vous inviter "
                + "depuis cet écran."), SIDE_WIDTH - 14);
            for (int i = 0; i < lines.size(); i++) {
                graphics.drawString(font, lines.get(i), x, top + TOP + 20 + i * 10, Dress.CREAM);
            }
        }
    }

    private void paragraph(GuiGraphics graphics, String text, int y) {
        var lines = font.split(Component.literal(text), LIST_WIDTH - 20);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), left + LIST_LEFT + 10, y + i * 10, 0xFF5B3B1A,
                false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
