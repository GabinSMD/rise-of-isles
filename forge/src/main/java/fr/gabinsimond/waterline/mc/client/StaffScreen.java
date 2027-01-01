package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.client.dress.Orders;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.Tabs;
import fr.gabinsimond.waterline.mc.net.StaffAction;
import fr.gabinsimond.waterline.mc.net.StaffAction.Verb;
import fr.gabinsimond.waterline.mc.net.StaffView;
import fr.gabinsimond.waterline.mc.net.StaffView.Tab;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.staff.Dial;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Le panel de l'équipe : joueurs, signalements et registre pour tous, serveur et réglages pour les admins.
 * Aucun droit ne se décide ici, le serveur les revoit à chaque bouton.
 */
public final class StaffScreen extends Screen {

    private static final int WIDTH = 316;
    private static final int HEIGHT = 220;
    private static final int TOP = Tabs.BAR + 8;
    private static final int TALL = 166;
    private static final int FOOT = TOP + TALL + 6;

    private static final int LIST = 104;
    private static final int CARD = LIST + 6;
    private static final int CARD_WIDTH = WIDTH - CARD;
    private static final int ROW = 14;
    private static final int ROWS = 9;
    private static final int REPORT = 31;
    private static final int REPORT_ROWS = 5;
    private static final int GAUGES = 128;
    private static final int LINE = 12;
    private static final int LINES = 12;
    private static final int PAST = 3;

    /** Les chiffres bougent seuls : l'écran les redemande. En ticks. */
    private static final int REFRESH = 40;
    /** Le temps de lire une réponse, en ticks. */
    private static final int READING = 120;

    private static final String[] LENGTHS = {"10m", "1h", "1j", "7j", "toujours"};
    private static final String[] LENGTH_NAMES = {"10 min", "1 h", "1 j", "7 j", "Toujours"};
    private static final String[] EVENT_NAMES = {"Pirate", "Convoi", "Tempête", "Trésor", "Kraken", "Serpent", "Noyés",
        "Épave", "Cargaison", "Naufragé", "Foire", "Course", "Fantôme", "Galion"};
    private static final DateTimeFormatter WHEN =
        DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault());

    private StaffView view;
    /** Le joueur dont la fiche est ouverte, ou vide. */
    private String chosen = "";
    /** La sanction qu'on est en train d'écrire, ou {@code null}. */
    private Verb sentence;
    private int length = 1;
    private String reason = "";
    private String search = "";
    private String announcement = "";
    /** Près de qui lancer un événement. */
    private String near;
    private int scroll;
    private String message = "";
    private boolean refused;
    private int messageLeft;
    private int age;
    private EditBox field;
    private int left;
    private int top;

    private StaffScreen(StaffView view) {
        super(Component.literal("Panel de l'équipe"));
        this.view = view;
        this.near = Minecraft.getInstance().getUser().getName();
    }

    public static void receive(StaffView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof StaffScreen screen) {
            screen.update(view);
        } else if (view.open()) {
            minecraft.setScreen(new StaffScreen(view));
        }
    }

    private void update(StaffView next) {
        boolean answer = !next.message().isEmpty();
        view = next;
        if (answer) {
            message = next.message();
            refused = !next.done();
            messageLeft = READING;
            if (next.done()) {
                sentence = null;
                reason = "";
                announcement = "";
            }
        }
        if (!chosen.isEmpty() && next.tab() == Tab.PLAYERS && next.card().isEmpty()) {
            message = "Aucun joueur ne s'appelle " + chosen + ".";
            refused = true;
            messageLeft = READING;
            chosen = "";
        }
        // Une simple mise à jour n'interrompt pas celui qui écrit.
        if (answer || field == null || !field.isFocused()) {
            rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------ demander

    private void ask(Verb verb, String target, String extra, String text, int value) {
        WaterlineNetwork.ask(new StaffAction(verb, view.tab(), target, extra, text, value));
        age = 0;
    }

    private void about(Verb verb) {
        ask(verb, chosen, "", "", 0);
    }

    private void go(Tab tab) {
        sentence = null;
        scroll = 0;
        WaterlineNetwork.ask(new StaffAction(Verb.LOOK, tab, tab == Tab.PLAYERS ? chosen : "", "", "", 0));
    }

    private void choose(String name) {
        chosen = name;
        sentence = null;
        reason = "";
        WaterlineNetwork.ask(new StaffAction(Verb.LOOK, Tab.PLAYERS, name, "", "", 0));
    }

    @Override
    public void tick() {
        if (field != null) {
            field.tick();
        }
        if (messageLeft > 0) {
            messageLeft--;
        }
        if (++age >= REFRESH && view.tab() != Tab.DIALS) {
            ask(Verb.LOOK, view.tab() == Tab.PLAYERS ? chosen : "", "", "", 0);
        }
    }

    // ------------------------------------------------------------------ boutons

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        field = null;
        int x = left + WIDTH / 2 - bar() / 2 + 2;
        for (Tab tab : Tab.values()) {
            if (shown(tab)) {
                LookButton button = new LookButton(x, top + 2, tabWidth(tab), Tabs.BAR - 4, Kind.TAB, name(tab), () -> go(tab));
                addRenderableWidget(tab == view.tab() ? button.chosen() : button);
                x += tabWidth(tab);
            }
        }
        if (view.watching()) {
            addRenderableWidget(new LookButton(left + WIDTH - 72, top + FOOT, 72, 20, Kind.MAIN, "Revenir",
                () -> about(Verb.RETURN)));
        }
        switch (view.tab()) {
            case PLAYERS -> {
                players();
                if (sentence != null) {
                    sentenceForm();
                } else {
                    view.card().ifPresent(this::gestures);
                }
            }
            case REPORTS -> reports();
            case SERVER -> server();
            case DIALS -> dials();
            case LOG -> { }
        }
    }

    private boolean shown(Tab tab) {
        return view.admin() || tab != Tab.SERVER && tab != Tab.DIALS;
    }

    private String name(Tab tab) {
        return switch (tab) {
            case PLAYERS -> "Joueurs";
            case REPORTS -> "Signalements" + (view.waiting() > 0 ? " " + view.waiting() : "");
            case SERVER -> "Serveur";
            case DIALS -> "Réglages";
            case LOG -> "Registre";
        };
    }

    private int tabWidth(Tab tab) {
        return font.width(Look.strong(name(tab))) + 14;
    }

    private int bar() {
        int size = 4;
        for (Tab tab : Tab.values()) {
            size += shown(tab) ? tabWidth(tab) : 0;
        }
        return size;
    }

    private LookButton button(int x, int y, int size, int tall, Kind kind, String label, Runnable action) {
        return addRenderableWidget(new LookButton(left + x, top + TOP + y, size, tall, kind, label, action));
    }

    private EditBox write(int x, int y, int size, int most, String hint, String before) {
        field = new EditBox(font, left + x, top + TOP + y, size, 16, Component.literal(hint));
        field.setMaxLength(most);
        field.setValue(before);
        field.setHint(Component.literal(hint));
        return addRenderableWidget(field);
    }

    private List<StaffView.Sailor> found() {
        String asked = search.toLowerCase(Locale.ROOT);
        return view.sailors().stream().filter(one -> one.name().toLowerCase(Locale.ROOT).contains(asked)).toList();
    }

    private void players() {
        if (sentence == null) { // un seul champ à la fois
            write(8, 8, LIST - 16, StaffAction.NAME, "Pseudo", search).setResponder(typed -> {
                search = typed;
                scroll = 0;
            });
        }
    }

    private void gestures(StaffView.Card card) {
        boolean here = card.online();
        boolean me = card.id().equals(minecraft.player.getUUID());
        gesture(0, 0, "Aller", here && !me, "Vous téléporte près de lui", () -> about(Verb.GO));
        gesture(1, 0, "Amener", here && !me && !view.watching(), "Le téléporte près de vous", () -> about(Verb.BRING));
        gesture(2, 0, "Observer", here && !me, "Vous rend invisible près de lui. « Revenir » vous ramène", () -> {
            about(Verb.WATCH);
            onClose();
        });
        boolean free = !card.guarded();
        gesture(0, 1, "Avertir", free, "Il lira la raison en grand", () -> judge(Verb.WARN));
        gesture(1, 1, card.muted() ? "Parole" : "Muet", free, card.muted() ? "Lui rend la parole"
            : "Ni chat, ni messages, ni panneaux, ni vocal", () -> {
                if (card.muted()) {
                    about(Verb.UNMUTE);
                } else {
                    judge(Verb.MUTE);
                }
            });
        // GriefLogger, s'il est installé : il répond dans le chat.
        gesture(2, 1, "Ses blocs", Orders.known("grieflogger"), "Ce qu'il a cassé, posé et pris depuis un jour", () ->
            Orders.give("grieflogger lookup user." + card.name() + " time.1d"));
        gesture(0, 2, "Expulser", free && here, "Il pourra revenir tout de suite", () -> judge(Verb.KICK));
        gesture(1, 2, card.banned() ? "Gracier" : "Bannir", free, card.banned() ? "Il pourra revenir"
            : "Il ne pourra plus entrer", () -> {
                if (card.banned()) {
                    about(Verb.PARDON);
                } else {
                    judge(Verb.BAN);
                }
            });
    }

    private void gesture(int column, int row, String label, boolean active, String help, Runnable action) {
        LookButton button = button(CARD + 10 + column * 63, 64 + row * 18, 60, 15, Kind.QUIET, label, action);
        button.active = active;
        button.setTooltip(Look.hint(help));
    }

    private void judge(Verb verb) {
        sentence = verb;
        reason = "";
        rebuildWidgets();
    }

    private void sentenceForm() {
        int x = CARD + 10;
        int room = CARD_WIDTH - 20;
        if (sentence == Verb.MUTE) {
            for (int i = 0; i < LENGTHS.length; i++) {
                int picked = i;
                LookButton one = button(i == 0 ? x : x + 6 + i * 32, 32, i == 0 ? 36 : i == 4 ? room - 134 : 30, 15, Kind.TAB, LENGTH_NAMES[i], () -> {
                    length = picked;
                    rebuildWidgets();
                });
                if (i == length) {
                    one.chosen();
                }
            }
        }
        LookButton[] yes = new LookButton[1];
        write(x, 68, room, StaffAction.TEXT, sentence == Verb.WARN ? "Obligatoire" : "Facultative", reason)
            .setResponder(typed -> {
                reason = typed;
                yes[0].active = ready();
            });
        yes[0] = button(x, 94, room, 26, Kind.MAIN, title(sentence), this::pronounce);
        yes[0].active = ready();
        button(x, 126, room, 16, Kind.QUIET, "Annuler", () -> judge(null));
        setInitialFocus(field);
    }

    private static String title(Verb verb) {
        return switch (verb) {
            case WARN -> "Avertir";
            case MUTE -> "Rendre muet";
            case KICK -> "Expulser";
            default -> "Bannir";
        };
    }

    private boolean ready() {
        return sentence != Verb.WARN || !reason.isBlank();
    }

    private void pronounce() {
        if (ready()) {
            ask(sentence, chosen, sentence == Verb.MUTE ? LENGTHS[length] : "", reason.strip(), 0);
        }
    }

    private void reports() {
        scroll = Mth.clamp(scroll, 0, Math.max(0, view.reports().size() - REPORT_ROWS));
        for (int i = 0; i < Math.min(REPORT_ROWS, view.reports().size() - scroll); i++) {
            StaffView.Report report = view.reports().get(i + scroll);
            int y = 13 + i * REPORT;
            button(WIDTH - 130, y, 36, 15, Kind.QUIET, "Fiche", () -> choose(report.name()));
            button(WIDTH - 91, y, 36, 15, Kind.QUIET, "Aller", () -> ask(Verb.VISIT, "", report.id(), "", 0))
                .setTooltip(Look.hint("Là où c'est arrivé : " + report.place()));
            button(WIDTH - 52, y, 42, 15, Kind.QUIET, "Réglé", () -> ask(Verb.SETTLE, "", report.id(), "", 0));
        }
    }

    private void server() {
        String[] skies = {"Beau", "Pluie", "Orage"};
        for (int i = 0; i < skies.length; i++) {
            int sky = i;
            button(10 + i * 37, 105, 34, 15, Kind.QUIET, skies[i], () -> ask(Verb.WEATHER, "", "", "", sky));
        }
        button(10, 123, 52, 15, Kind.QUIET, "Jour", () -> ask(Verb.TIME, "", "", "", 1000));
        button(66, 123, 52, 15, Kind.QUIET, "Nuit", () -> ask(Verb.TIME, "", "", "", 13_000));
        button(10, 142, 108, 15, Kind.QUIET, "Sauvegarder", () -> ask(Verb.SAVE, "", "", "", 0));

        int x = GAUGES + 16;
        int room = WIDTH - x - 10;
        LookButton[] say = new LookButton[1];
        write(x, 23, room, StaffAction.TEXT, "Dite à tous les joueurs", announcement).setResponder(typed -> {
            announcement = typed;
            say[0].active = !typed.isBlank();
        });
        say[0] = button(x, 43, room, 20, Kind.MAIN, "Annoncer", this::announce);
        say[0].active = !announcement.isBlank();

        List<String> names = view.sailors().stream().map(StaffView.Sailor::name).toList();
        if (!names.contains(near)) {
            near = minecraft.player.getGameProfile().getName();
        }
        button(x + 72, 74, room - 72, 15, Kind.QUIET, near, () -> {
            near = names.isEmpty() ? near : names.get((names.indexOf(near) + 1) % names.size());
            rebuildWidgets();
        }).setTooltip(Look.hint("Cliquez pour changer de joueur. Il doit être au large"));
        SeaEvent[] events = SeaEvent.values();
        for (int i = 0; i <= events.length; i++) {
            int size = (room - 6) / 3;
            boolean calm = i == events.length;
            String id = calm ? "" : events[i].id();
            button(x + i % 3 * (size + 3), 96 + i / 3 * 18, size, 15, Kind.QUIET, calm ? "Calmer" : EVENT_NAMES[i],
                () -> ask(calm ? Verb.CALM : Verb.EVENT, calm ? "" : near, id, "", 0));
        }
    }

    private void announce() {
        if (!announcement.isBlank()) {
            ask(Verb.ANNOUNCE, "", "", announcement.strip(), 0);
        }
    }

    private void dials() {
        for (Dial dial : Dial.values()) {
            int now = view.dials().get(dial.ordinal());
            int y = 9 + dial.ordinal() * 19;
            if (dial.toggle) {
                LookButton button = button(WIDTH - 66, y, 56, 15, Kind.TAB, dial.say(now), () -> turn(dial, 1 - now));
                if (now == 1) {
                    button.chosen().active = true;
                }
            } else {
                button(WIDTH - 66, y, 15, 15, Kind.QUIET, "-", () -> turn(dial, now - step()));
                button(WIDTH - 25, y, 15, 15, Kind.QUIET, "+", () -> turn(dial, now + step()));
            }
        }
    }

    private static int step() {
        return hasShiftDown() ? 5 : 1;
    }

    private void turn(Dial dial, int value) {
        ask(Verb.SET, "", dial.name(), "", value);
    }

    // ------------------------------------------------------------------ souris et clavier

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (view.tab() == Tab.PLAYERS && button == 0 && x >= left + 4 && x < left + LIST - 4) {
            int row = Mth.floor((y - (top + TOP + 29)) / ROW);
            List<StaffView.Sailor> found = found();
            if (row >= 0 && row < ROWS && row + scroll < found.size()) {
                choose(found.get(row + scroll).name());
                return true;
            }
        }
        boolean taken = super.mouseClicked(x, y, button);
        if (sentence != null && field != null) {
            // Minecraft rend le focus au bouton pressé, déjà disparu : les premières lettres de la raison se perdraient.
            setFocused(field);
        }
        return taken;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double turns) {
        int most = switch (view.tab()) {
            case PLAYERS -> found().size() - ROWS;
            case REPORTS -> view.reports().size() - REPORT_ROWS;
            case LOG -> view.log().size() - LINES;
            default -> 0;
        };
        scroll = Mth.clamp(scroll - (int) Math.signum(turns) * (view.tab() == Tab.LOG ? 3 : 1), 0, Math.max(0, most));
        if (view.tab() == Tab.REPORTS) {
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (field != null && field.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            if (sentence != null) {
                pronounce();
            } else if (view.tab() == Tab.SERVER) {
                announce();
            } else if (!search.isBlank()) {
                // Un seul présent répond à ces lettres : c'est lui. Sinon, un absent, par son pseudo entier.
                choose(found().size() == 1 ? found().get(0).name() : search.strip());
            }
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    // ------------------------------------------------------------------ dessin

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Look.dusk(graphics, width, height);
        Look.card(graphics, left + WIDTH / 2 - bar() / 2, top, bar(), Tabs.BAR);
        switch (view.tab()) {
            case PLAYERS -> {
                Look.card(graphics, left, top + TOP, LIST, TALL);
                Look.card(graphics, left + CARD, top + TOP, CARD_WIDTH, TALL);
                drawSailors(graphics, mouseX, mouseY);
                drawCard(graphics, mouseX, mouseY);
            }
            case REPORTS -> {
                Look.card(graphics, left, top + TOP, WIDTH, TALL);
                drawReports(graphics, mouseX, mouseY);
            }
            case SERVER -> {
                Look.card(graphics, left, top + TOP, GAUGES, TALL);
                Look.card(graphics, left + GAUGES + 6, top + TOP, WIDTH - GAUGES - 6, TALL);
                view.machine().ifPresent(machine -> drawMachine(graphics, machine));
            }
            case DIALS -> {
                Look.card(graphics, left, top + TOP, WIDTH, TALL);
                drawDials(graphics);
            }
            case LOG -> {
                Look.card(graphics, left, top + TOP, WIDTH, TALL);
                if (view.log().isEmpty()) {
                    Look.draw(graphics, Look.text("Rien pour l'instant."), left + 10, top + TOP + 10, Palette.mist());
                }
                lines(graphics, view.log(), scroll, LINES, left + 10, top + TOP + 11, WIDTH - 20, mouseX, mouseY);
            }
        }
        boolean fresh = messageLeft > 0;
        Look.footer(graphics, fresh ? message : help(), left, top + FOOT, view.watching() ? WIDTH - 76 : WIDTH,
            fresh && refused ? Look.CORAL : fresh ? Look.SAIL : Palette.mist());
        super.render(graphics, mouseX, mouseY, partial);
    }

    private String help() {
        if (view.watching()) {
            return "Vous observez. Personne ne vous voit.";
        }
        if (sentence != null) {
            return "Inscrit à son dossier et au registre.";
        }
        return switch (view.tab()) {
            case PLAYERS -> "Un absent : écrivez son pseudo entier, puis Entrée.";
            case REPORTS -> "Réglé ici, réglé aussi sur le site.";
            case SERVER -> "Chaque bouton s'inscrit au registre.";
            case DIALS -> "Changé tout de suite. Maj + clic : de 5 en 5.";
            case LOG -> "Les actions de l'équipe, d'ici et du site.";
        };
    }

    private void drawSailors(GuiGraphics graphics, int mouseX, int mouseY) {
        List<StaffView.Sailor> found = found();
        scroll = Mth.clamp(scroll, 0, Math.max(0, found.size() - ROWS));
        for (int i = 0; i < Math.min(ROWS, found.size() - scroll); i++) {
            StaffView.Sailor sailor = found.get(i + scroll);
            int y = top + TOP + 29 + i * ROW;
            boolean lit = sailor.name().equalsIgnoreCase(chosen);
            boolean over = mouseX >= left + 4 && mouseX < left + LIST - 4 && mouseY >= y && mouseY < y + ROW;
            if (lit || over) {
                graphics.fill(left + 4, y, left + LIST - 4, y + ROW, Palette.glass(lit ? 0x38 : 0x1C, Look.SAIL));
            }
            face(graphics, sailor.id(), left + 9, y + 3);
            Look.draw(graphics, Look.text(Look.clip(sailor.name(), LIST - 38)), left + 21, y + 3, Look.SAIL);
            if (sailor.reported() || sailor.muted()) {
                graphics.fill(left + LIST - 12, y + 5, left + LIST - 8, y + 9, sailor.reported() ? Look.CORAL : Look.GOLD);
            }
        }
        if (found.isEmpty()) {
            Look.draw(graphics, Look.text("Personne ici"), left + 10, top + TOP + 32, Palette.mist());
        }
    }

    private void face(GuiGraphics graphics, UUID player, int x, int y) {
        PlayerInfo info = minecraft.player.connection.getPlayerInfo(player);
        PlayerFaceRenderer.draw(graphics, info == null ? DefaultPlayerSkin.getDefaultSkin(player) : info.getSkinLocation(),
            x, y, 8);
    }

    private void drawCard(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = left + CARD + 10;
        int y = top + TOP;
        int room = CARD_WIDTH - 20;
        if (view.card().isEmpty()) {
            Look.title(graphics, view.sailors().size() > 1 ? view.sailors().size() + " en mer" : "Vous êtes seul en mer", x, y + 12);
            Look.wrap(graphics, Look.text("Choisissez un joueur pour voir sa fiche."), x, y + 30, room, 3, Palette.mist());
            return;
        }
        StaffView.Card card = view.card().get();
        if (sentence != null) {
            Look.title(graphics, Look.clipHead(card.name(), room), x, y + 12);
            Look.draw(graphics, Look.text("Raison, montrée au joueur"), x, y + 56, Palette.mist());
            return;
        }
        String state = !card.trouble().isEmpty() ? card.trouble() : card.online() ? "En mer" : "Absent";
        int colour = !card.trouble().isEmpty() ? Look.CORAL : card.online() ? Look.GREEN : Palette.mist();
        Look.title(graphics, Look.clipHead(card.name(), room - font.width(Look.text(state)) - 6), x, y + 11);
        Look.drawRight(graphics, Look.text(state), x + room, y + 13, colour);
        for (int i = 0; i < card.facts().size(); i++) {
            Look.draw(graphics, Look.text(Look.clip(card.facts().get(i), room)), x, y + 28 + i * 11, Palette.mist());
        }
        Look.rule(graphics, x, y + 121, room);
        if (card.past().isEmpty()) {
            Look.draw(graphics, Look.text("Rien à son dossier."), x, y + 128, Palette.mist());
        }
        lines(graphics, card.past(), 0, PAST, x, y + 128, room, mouseX, mouseY);
    }

    /** Des lignes datées. Une phrase coupée se lit en entier sous la souris. */
    private void lines(GuiGraphics graphics, List<StaffView.Line> all, int from, int most, int x, int y, int room,
                       int mouseX, int mouseY) {
        int start = font.width(Look.text("00/00 00:00")) + 6;
        for (int i = 0; i < Math.min(most, all.size() - from); i++) {
            StaffView.Line line = all.get(from + i);
            int at = y + i * LINE;
            Look.draw(graphics, Look.text(WHEN.format(Instant.ofEpochMilli(line.when()))), x, at, Palette.faint());
            clipped(graphics, line.text(), x + start, at, room - start, Look.SAIL, mouseX, mouseY);
        }
    }

    private void clipped(GuiGraphics graphics, String text, int x, int y, int room, int colour, int mouseX, int mouseY) {
        String shown = Look.clip(text, room);
        if (shown.length() < text.length()) {
            shown = Look.clip(text, room - 6).stripTrailing() + "…";
        }
        Look.draw(graphics, Look.text(shown), x, y, colour);
        if (!shown.equals(text) && mouseX >= x && mouseX < x + room && mouseY >= y - 1 && mouseY < y + LINE - 1) {
            setTooltipForNextRenderPass(Look.hint(text), DefaultTooltipPositioner.INSTANCE, true);
        }
    }

    private void drawReports(GuiGraphics graphics, int mouseX, int mouseY) {
        if (view.reports().isEmpty()) {
            Look.title(graphics, "Rien à régler", left + 10, top + TOP + 12);
            Look.draw(graphics, Look.text("Un joueur signale avec /signaler."), left + 10, top + TOP + 30, Palette.mist());
        }
        for (int i = 0; i < Math.min(REPORT_ROWS, view.reports().size() - scroll); i++) {
            StaffView.Report report = view.reports().get(i + scroll);
            int y = top + TOP + 10 + i * REPORT;
            int name = font.width(Look.strong(report.name())) + 6;
            Look.draw(graphics, Look.strong(report.name()), left + 10, y, Look.SAIL);
            clipped(graphics, report.reason(), left + 10 + name, y, WIDTH - 146 - name, Look.CORAL, mouseX, mouseY);
            Look.draw(graphics, Look.text("par " + report.by() + ", " + ago(report.when())), left + 10, y + 11,
                Palette.mist());
            if (i > 0) {
                Look.rule(graphics, left + 10, y - 6, WIDTH - 20);
            }
        }
    }

    private static String ago(long when) {
        long minutes = Math.max(0, System.currentTimeMillis() - when) / 60_000;
        return minutes < 1 ? "à l'instant" : minutes < 60 ? "il y a " + minutes + " min"
            : minutes < 1440 ? "il y a " + minutes / 60 + " h" : "le " + WHEN.format(Instant.ofEpochMilli(when));
    }

    private void drawMachine(GuiGraphics graphics, StaffView.Machine machine) {
        gauge(graphics, 0, "Fluidité", number(machine.tps()) + " / 20", machine.tps() < 18 ? Look.CORAL : Look.GREEN);
        gauge(graphics, 1, "Un tour", number(machine.load()) + " ms", machine.load() > 40 ? Look.CORAL : Look.SAIL);
        gauge(graphics, 2, "Joueurs", machine.sailors() + " / " + machine.places(), Look.SAIL);
        gauge(graphics, 3, "Navires", String.valueOf(machine.ships()), Look.SAIL);
        gauge(graphics, 4, "Créatures", String.valueOf(machine.creatures()), Look.SAIL);
        gauge(graphics, 5, "Mémoire", number(machine.memory() / 1024f) + " / " + number(machine.most() / 1024f) + " Go",
            Look.SAIL);
        long hours = machine.minutes() / 60;
        gauge(graphics, 6, "Allumé depuis", hours >= 48 ? hours / 24 + " jours" : hours > 0 ? hours + " h"
            : machine.minutes() + " min", Look.SAIL);
        int x = left + GAUGES + 16;
        Look.draw(graphics, Look.strong("Annonce"), x, top + TOP + 10, Look.SAIL);
        Look.draw(graphics, Look.strong("Lancer près de"), x, top + TOP + 78, Look.SAIL);
    }

    private void gauge(GuiGraphics graphics, int row, String label, String value, int colour) {
        int y = top + TOP + 10 + row * 13;
        Look.draw(graphics, Look.text(label), left + 10, y, Palette.mist());
        Look.drawRight(graphics, Look.strong(value), left + GAUGES - 10, y, colour);
    }

    private static String number(float value) {
        return String.format(Locale.FRANCE, "%.1f", value);
    }

    private void drawDials(GuiGraphics graphics) {
        for (Dial dial : Dial.values()) {
            int y = top + TOP + 13 + dial.ordinal() * 19;
            Look.draw(graphics, Look.text(dial.label), left + 10, y, Look.SAIL);
            if (!dial.toggle) {
                Look.drawCentered(graphics, Look.strong(dial.say(view.dials().get(dial.ordinal()))), left + WIDTH - 38, y,
                    Look.GOLD);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
