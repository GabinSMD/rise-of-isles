package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.crew.Role;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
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
    private static final int HEIGHT = 220;
    private static final int LIST_WIDTH = 188;
    private static final int SIDE_LEFT = LIST_WIDTH + 6;
    private static final int SIDE_WIDTH = WIDTH - SIDE_LEFT;
    private static final int TOP = Tabs.BAR + 8;
    private static final int TALL = 166;
    private static final int FOOT = TOP + TALL + 6;
    private static final int BUTTON_WIDTH = 72;
    private static final int LIST_TOP = TOP + 46;
    private static final int ROW = 14;
    /** Le bouton qui dit le rôle d'un marin, et le change. */
    private static final int RANK = 64;
    private static final int ISLES = 7;
    private static final int INVITATIONS = 7;

    private CrewView view;
    private boolean inviting;
    /** Montre les marins engagés au lieu des joueurs. */
    private boolean hired;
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
            screen.hired &= !view.hands().isEmpty();
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new CrewScreen(view));
        }
    }

    private boolean alone() {
        return view.name().isEmpty();
    }

    private Role role() {
        return view.sailors().stream().filter(one -> one.id().equals(me())).map(CrewView.Sailor::role).findFirst()
            .orElse(Role.MATELOT);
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
        Tabs.bar(left + WIDTH / 2, top, Tabs.CREW, this::addRenderableWidget);
        if (!view.hands().isEmpty()) {
            addRenderableWidget(new LookButton(left + WIDTH - buttons() * (BUTTON_WIDTH + 4) + 4, top + FOOT, BUTTON_WIDTH, 20,
                Kind.LOOSE, hired ? "Retour" : "Marins", () -> {
                    hired = !hired;
                    inviting = false;
                    doomed = null;
                    rebuildWidgets();
                }));
        }
        if (hired) {
            for (int i = 0; i < view.hands().size(); i++) {
                UUID hand = view.hands().get(i).id();
                boolean marked = hand.equals(doomed);
                gesture(2 * i, marked ? "Débarquer ?" : "×", marked ? 62 : 13, true,
                    () -> twice(hand, CrewAction.about(Verb.DISCHARGE, hand)));
            }
        }
        if (alone()) {
            if (!hired) {
                founding();
            }
            return;
        }
        if (view.captain()) {
            addRenderableWidget(new LookButton(left + WIDTH - 2 * BUTTON_WIDTH - 4, top + FOOT, BUTTON_WIDTH, 20,
                Kind.LOOSE, inviting ? "Retour" : "Inviter", () -> {
                    inviting = !inviting;
                    hired = false;
                    doomed = null;
                    rebuildWidgets();
                }));
        }
        addRenderableWidget(new LookButton(left + WIDTH - BUTTON_WIDTH, top + FOOT, BUTTON_WIDTH, 20, Kind.LOOSE,
            me().equals(doomed) ? "Vraiment ?" : "Quitter", () -> twice(me(), CrewAction.leave())));
        if (hired) {
            return;
        }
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
                gesture(i, marked ? "Débarquer ?" : "×", marked ? 62 : 13, true,
                    () -> twice(sailor, CrewAction.about(Verb.EXPEL, sailor)));
                if (!marked) {
                    boolean mate = view.sailors().get(i).role() == Role.QUARTIER_MAITRE;
                    LookButton rank = new LookButton(left + LIST_WIDTH - 9 - 13 - 3 - RANK, row(i) - 3, RANK, 13, Kind.QUIET,
                        view.sailors().get(i).role().title(), () -> WaterlineNetwork.ask(CrewAction.about(Verb.APPOINT, sailor)));
                    rank.setTooltip(Look.hint(mate ? "Le remettre matelot."
                        : "Le nommer quartier-maître : il pose les coffres d'équipage, et le sien est plus grand."));
                    addRenderableWidget(rank);
                }
            }
        }
    }

    private void founding() {
        field = new EditBox(font, left + 12, top + TOP + 100, LIST_WIDTH - 24, 18,
            Component.literal("Nom de l'équipage"));
        field.setMaxLength(CrewAction.LONGEST);
        field.setValue(typed);
        field.setHint(Component.literal("Son nom"));
        addRenderableWidget(field);
        LookButton found = new LookButton(left + 12, top + TOP + 126, LIST_WIDTH - 24, 24, Kind.MAIN, "Fonder",
            this::found);
        found.active = !typed.isBlank();
        addRenderableWidget(found);
        field.setResponder(text -> {
            typed = text;
            found.active = !text.isBlank();
        });
        setInitialFocus(field);
        for (int i = 0; i < Math.min(INVITATIONS, view.invitations().size()); i++) {
            String crew = view.invitations().get(i);
            LookButton join = new LookButton(left + SIDE_LEFT + 7, top + TOP + 25 + i * 19, SIDE_WIDTH - 14, 16,
                Kind.QUIET, crew, () -> WaterlineNetwork.ask(CrewAction.named(Verb.JOIN, crew)));
            addRenderableWidget(join);
        }
    }

    private void found() {
        WaterlineNetwork.ask(CrewAction.named(Verb.FOUND, typed.strip()));
    }

    /** Un geste au bout d'une ligne de la liste. */
    private void gesture(int row, String label, int size, boolean active, Runnable action) {
        LookButton button = new LookButton(left + LIST_WIDTH - 9 - size, row(row) - 3, size, 13, Kind.QUIET, label,
            action);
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
        return top + LIST_TOP + index * ROW;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        Tabs.backdrop(graphics, left + WIDTH / 2, top);
        Look.card(graphics, left, top + TOP, LIST_WIDTH, TALL);
        Look.card(graphics, left + SIDE_LEFT, top + TOP, SIDE_WIDTH, TALL);
        flag(graphics, left + 12, top + TOP + 10);
        Look.title(graphics, Look.clipHead(alone() ? "Sans pavillon" : view.name(), LIST_WIDTH - 66), left + 56,
            top + TOP + 13);
        Look.draw(graphics, Look.text(alone() ? "Vous naviguez seul" : strength()), left + 56, top + TOP + 30,
            Palette.mist());
        if (hired) {
            hands(graphics);
        }
        if (alone()) {
            invitation(graphics);
        } else {
            if (hired) {
                // déjà dessinés
            } else if (inviting) {
                guests(graphics);
            } else {
                sailors(graphics);
            }
            isles(graphics);
        }
        int room = buttons() == 0 ? WIDTH : WIDTH - buttons() * (BUTTON_WIDTH + 4) - 2;
        Look.footer(graphics, footer(), left, top + FOOT, room,
            doomed == null ? Palette.mist() : Look.CORAL);
        super.render(graphics, mouseX, mouseY, partial);
    }

    /** Les boutons du bas. */
    private int buttons() {
        return (alone() ? 0 : view.captain() ? 2 : 1) + (view.hands().isEmpty() ? 0 : 1);
    }

    private String strength() {
        int online = (int) view.sailors().stream().filter(CrewView.Sailor::online).count();
        int all = view.sailors().size();
        return (all == 1 ? "Un marin" : all + " marins") + " sur " + view.most() + ", " + online
            + " en mer";
    }

    private String footer() {
        if (doomed != null && hired) {
            return "Cliquez encore : il ne reviendra pas.";
        }
        if (doomed != null) {
            return me().equals(doomed) && view.sailors().size() == 1
                ? "L'équipage sera dissous, ses îles libérées." : "Cliquez encore pour confirmer.";
        }
        if (!view.footer().isEmpty()) {
            return view.footer();
        }
        if (hired) {
            return "À bord, la touche des ordres leur parle.";
        }
        return alone() && !view.invitations().isEmpty()
                ? "Cliquez sur un équipage qui vous invite pour le rejoindre."
            : alone() ? "Un équipage partage ses navires et tient des îles."
            : view.captain() ? "Vous êtes le capitaine." : "Vous êtes à bord comme " + role().title() + ".";
    }

    /** Le pavillon aux couleurs de l'équipage, le même qu'à ses mâts. */
    private void flag(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 3, y + 27, Palette.shade());
        graphics.fill(x + 1, y, x + 2, y + 27, Look.GOLD);
        int colour = view.colour();
        graphics.setColor((colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f,
            (colour & 255) / 255f, 1);
        graphics.blit(TEXTURE, x + 3, y, 84, 0, 34, 28, 256, 128);
        graphics.setColor(1, 1, 1, 1);
        if (!alone()) {
            graphics.blit(TEXTURE, x + 13, y + 6, 130, 6, 13, 14, 256, 128);
        }
    }

    private void sailors(GuiGraphics graphics) {
        for (int i = 0; i < view.sailors().size(); i++) {
            CrewView.Sailor sailor = view.sailors().get(i);
            boolean titled = sailor.role() != Role.MATELOT;
            person(graphics, i, sailor.id(), sailor.name(), sailor.online(), view.captain() && i > 0 ? 66 : titled ? 70 : 88);
            if (titled && (i == 0 || !view.captain())) {
                Look.drawRight(graphics, Look.text(sailor.role().title()), left + LIST_WIDTH - 11, row(i), Look.GOLD);
            }
        }
    }

    /** Deux lignes par marin : qui il est, et ce qu'il fait. */
    private void hands(GuiGraphics graphics) {
        for (int i = 0; i < view.hands().size(); i++) {
            var hand = view.hands().get(i);
            int y = row(2 * i);
            Look.draw(graphics, Look.text(Look.clip(hand.name(), hand.id().equals(doomed) ? 100 : 148)), left + 13, y, Look.SAIL);
            Look.draw(graphics, Look.text(Look.clip(hand.trade() + ", " + hand.doing(), LIST_WIDTH - 24)), left + 13, y + 11,
                Palette.mist());
        }
    }

    private void guests(GuiGraphics graphics) {
        if (view.guests().isEmpty()) {
            Look.wrap(graphics, Look.text("Personne à inviter pour l'instant."), left + 12, row(0),
                LIST_WIDTH - 24, 2, Palette.mist());
        }
        for (int i = 0; i < view.guests().size(); i++) {
            person(graphics, i, view.guests().get(i).id(), view.guests().get(i).name(), true, 88);
        }
    }

    private void person(GuiGraphics graphics, int index, UUID id, String name, boolean online, int room) {
        int x = left + 13;
        int y = row(index);
        PlayerInfo known = minecraft.getConnection().getPlayerInfo(id);
        PlayerFaceRenderer.draw(graphics, known != null ? known.getSkinLocation()
            : DefaultPlayerSkin.getDefaultSkin(id), x, y - 1, 10);
        if (!online) {
            graphics.fill(x, y - 1, x + 10, y + 9, Palette.glass(0xA0, Palette.ground()));
        }
        Look.draw(graphics, Look.text(Look.clip(name, room)), x + 16, y, online ? Look.SAIL : Palette.faint());
    }

    private void isles(GuiGraphics graphics) {
        int x = left + SIDE_LEFT + 10;
        int right = left + WIDTH - 10;
        int y = top + TOP + 10;
        List<CrewView.Holding> isles = view.isles();
        Look.draw(graphics, Look.strong("Îles tenues"), x, y, Look.SAIL);
        Look.drawRight(graphics, Look.strong(String.valueOf(isles.size())), right, y, Look.GOLD);
        if (isles.isEmpty()) {
            Look.wrap(graphics, Look.text("Hissez votre pavillon au mât d'une île."), x, y + 15, SIDE_WIDTH - 20, 3,
                Palette.mist());
        }
        int shown = isles.size() > ISLES ? ISLES - 1 : isles.size();
        for (int i = 0; i < shown; i++) {
            CrewView.Holding isle = isles.get(i);
            int line = y + 15 + i * 12;
            Component gain = Look.strong(isle.yield() > 0 ? String.valueOf(isle.yield()) : "");
            Look.draw(graphics, Look.text(Look.clip(isle.isle(), right - x - 6 - font.width(gain))), x, line,
                isle.contested() ? Look.CORAL : Look.SAIL);
            Look.drawRight(graphics, gain, right, line, Look.SAIL);
        }
        if (shown < isles.size()) {
            Look.draw(graphics, Look.text("et " + (isles.size() - shown) + " autres"), x, y + 15 + shown * 12,
                Palette.mist());
        }
        int sums = top + TOP + TALL - 44;
        Look.rule(graphics, x, sums - 6, right - x);
        int owed = isles.stream().mapToInt(CrewView.Holding::owed).sum();
        sum(graphics, x, right, sums, "Votre bourse", view.purse(), Look.GOLD);
        sum(graphics, x, right, sums + 13, "À toucher",
            isles.stream().mapToInt(CrewView.Holding::yield).sum(), Look.SAIL);
        sum(graphics, x, right, sums + 26, "Caisses à livrer", owed, owed > 0 ? Look.CORAL : Look.SAIL);
    }

    private void sum(GuiGraphics graphics, int x, int right, int y, String label, int count, int colour) {
        Look.draw(graphics, Look.text(label), x, y, Palette.mist());
        Look.drawRight(graphics, Look.strong(String.valueOf(count)), right, y, colour);
    }

    private void invitation(GuiGraphics graphics) {
        if (!hired) {
            Look.wrap(graphics, Look.text("Hissez vos couleurs sur les îles, partagez vos navires, et invitez jusqu'à "
            + (view.most() - 1) + " marins."), left + 12, row(0) + 6, LIST_WIDTH - 24, 4, Palette.mist());
        }
        int x = left + SIDE_LEFT + 10;
        Look.draw(graphics, Look.strong("Invitations"), x, top + TOP + 10, Look.SAIL);
        if (view.invitations().isEmpty()) {
            Look.wrap(graphics, Look.text("Aucune. Un capitaine peut vous inviter depuis cet écran."), x,
                top + TOP + 25, SIDE_WIDTH - 20, 5, Palette.mist());
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
