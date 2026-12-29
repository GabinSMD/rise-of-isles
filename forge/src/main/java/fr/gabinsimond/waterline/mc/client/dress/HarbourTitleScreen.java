package fr.gabinsimond.waterline.mc.client.dress;

import com.mojang.logging.LogUtils;
import fr.gabinsimond.waterline.mc.Waterline;
import java.net.UnknownHostException;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.client.gui.ModListScreen;
import org.slf4j.Logger;

/**
 * L'accueil du jeu, aux couleurs du launcher et du site : la flotte au soir, et un bouton qui mène
 * droit au serveur.
 *
 * <p>Hérite de l'accueil du jeu pour que Minecraft et les autres mods le reconnaissent, mais n'en
 * reprend ni la mise en page ni les boutons.
 */
final class HarbourTitleScreen extends TitleScreen {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String SITE = "https://riseofisles.gabin-simond.fr/";
    private static final String SERVER_NAME = "Rise of Isles";
    private static final String NOTICE = "NOT AN OFFICIAL MINECRAFT SERVICE. NOT APPROVED BY OR "
        + "ASSOCIATED WITH MOJANG OR MICROSOFT.";
    private static final ResourceLocation LOGO =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/titre.png");

    private static final int COLUMN = 176;
    private static final int GAP = 4;
    private static final int LOGO_WIDTH = 218;
    private static final int LOGO_HEIGHT = 52;

    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private ServerData home;
    private volatile boolean answered;
    private boolean asked;
    private int left;
    private int top;

    @Override
    protected void init() {
        minecraft.setConnectedToRealms(false);
        left = Math.max(16, width / 14);
        top = Math.max(8, (height - 218) / 2);
        if (!asked) {
            asked = true;
            home = home();
            ask();
        }

        Tooltip barred = minecraft.allowsMultiplayer() ? null
            : Tooltip.create(Component.translatable("title.multiplayer.disabled"));
        int y = top + 78;
        LookButton sail = new LookButton(left, y, COLUMN, 32, LookButton.Kind.MAIN, "Prendre la mer", this::sail);
        sail.active = barred == null;
        sail.setTooltip(barred);
        addRenderableWidget(sail);

        y += 32 + GAP;
        half(0, y, "Jouer seul", () -> new SelectWorldScreen(this));
        Button others = half(1, y, "Multijoueur", this::servers);
        others.active = barred == null;
        others.setTooltip(barred);
        y += 20 + GAP;
        half(0, y, "Options", () -> new OptionsScreen(this, minecraft.options));
        half(1, y, "Mods", () -> new ModListScreen(this));
        y += 20 + GAP;
        half(0, y, "Site", () -> new ConfirmLinkScreen(yes -> {
            if (yes) {
                Util.getPlatform().openUri(SITE);
            }
            minecraft.setScreen(this);
        }, SITE, true));
        addRenderableWidget(new LookButton(left + COLUMN / 2 + GAP / 2, y, COLUMN / 2 - GAP / 2, 20,
            LookButton.Kind.LOOSE, "Quitter", minecraft::stop));

        int copyright = font.width(COPYRIGHT_TEXT);
        addRenderableWidget(new PlainTextButton(width - copyright - 4, height - 11, copyright, 10,
            COPYRIGHT_TEXT, b -> minecraft.setScreen(new CreditsAndAttributionScreen(this)), font));
    }

    private Button half(int column, int y, String label, Supplier<Screen> next) {
        int width = COLUMN / 2 - GAP / 2;
        return addRenderableWidget(new LookButton(left + column * (width + GAP), y, width, 20,
            LookButton.Kind.LOOSE, label, () -> minecraft.setScreen(next.get())));
    }

    // ------------------------------------------------------------------ le serveur

    /** Le serveur que le launcher a inscrit dans la liste du jeu, ou rien si on hésite. */
    private ServerData home() {
        ServerList servers = new ServerList(minecraft);
        servers.load();
        for (int i = 0; i < servers.size(); i++) {
            if (servers.get(i).name.contains(SERVER_NAME)) {
                return servers.get(i);
            }
        }
        return servers.size() == 1 ? servers.get(0) : null;
    }

    private Screen servers() {
        return minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this)
            : new SafetyScreen(this);
    }

    /** Sans la mise en garde du jeu sur les serveurs tiers : elle est écrite en bas de cet écran. */
    private void sail() {
        if (home == null) {
            minecraft.setScreen(servers());
        } else {
            ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(home.ip), home,
                false);
        }
    }

    /** Hors du fil du jeu : trouver l'adresse peut prendre plusieurs secondes. */
    private void ask() {
        if (home == null || !minecraft.allowsMultiplayer()) {
            return;
        }
        Util.ioPool().execute(() -> {
            try {
                pinger.pingServer(home, () -> {});
                answered = true;
            } catch (UnknownHostException absent) {
                LOGGER.debug("Serveur introuvable depuis l'accueil", absent);
            }
        });
    }

    private String atSea() {
        if (!answered || home.players == null) {
            return "";
        }
        int online = home.players.online();
        return online == 0 ? "Serveur ouvert, la mer est à vous"
            : online == 1 ? "1 joueur en mer" : online + " joueurs en mer";
    }

    @Override
    public void tick() {
        pinger.tick();
    }

    @Override
    public void removed() {
        pinger.removeAll();
    }

    // ------------------------------------------------------------------ dessin

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Dress.sea(graphics, width, height);
        shade(graphics);
        Dress.blend();
        graphics.blit(LOGO, left - 2, top + 4, LOGO_WIDTH, LOGO_HEIGHT, 0, 0, LOGO_WIDTH * 2,
            LOGO_HEIGHT * 2, 512, 128);
        String status = atSea();
        if (status.isEmpty()) {
            graphics.drawString(font, "Un équipage, un navire, un archipel", left, top + 62, Look.SAIL);
        } else {
            graphics.fill(left, top + 63, left + 5, top + 68, Look.GREEN);
            graphics.drawString(font, status, left + 10, top + 62, Look.SAIL);
        }
        foot(graphics);
        for (var widget : renderables) {
            widget.render(graphics, mouseX, mouseY, partial);
        }
    }

    /** De l'ombre à gauche et en bas, pour que l'on lise sans cacher le navire. */
    private void shade(GuiGraphics graphics) {
        int reach = Math.min(width, left + COLUMN + 130);
        for (int x = 0; x < reach; x += 2) {
            float share = 1 - x / (float) reach;
            graphics.fill(x, 0, x + 2, height, Palette.glass((int) (210 * share), Palette.night()));
        }
        graphics.fillGradient(0, height - 40, width, height, Palette.glass(0x00, Palette.night()),
            Palette.glass(0xC0, Palette.night()));
    }

    private void foot(GuiGraphics graphics) {
        List<FormattedCharSequence> lines = font.split(Component.literal(NOTICE), width - 230);
        int y = height - 1 - lines.size() * 10;
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, 4, y, Look.SAIL);
            y += 10;
        }
        String version = "Minecraft " + SharedConstants.getCurrentVersion().getName();
        graphics.drawString(font, version, width - font.width(version) - 4, height - 21, Look.SAIL);
    }
}
