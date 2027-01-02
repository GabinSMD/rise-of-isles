package fr.gabinsimond.waterline.mc.client.chart;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import fr.gabinsimond.waterline.core.port.WreckSite;
import fr.gabinsimond.waterline.core.world.ChartTile;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.dress.Look;
import fr.gabinsimond.waterline.mc.client.dress.LookButton;
import fr.gabinsimond.waterline.mc.client.dress.Palette;
import fr.gabinsimond.waterline.mc.client.dress.LookButton.Kind;
import fr.gabinsimond.waterline.mc.net.ChartAsk;
import fr.gabinsimond.waterline.mc.net.ChartSheet;
import fr.gabinsimond.waterline.mc.net.ChartView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** La carte des mers : les îles et leurs maîtres, les ports, ses navires, et soi. Le nord est en haut. */
public final class ChartScreen extends Screen {

    private static final ResourceLocation SHEET =
        new ResourceLocation(Waterline.MOD_ID, "textures/gui/carte.png");

    /** Le grand fond, tel qu'il sort d'un carreau. */
    private static final int DEEP = 0xFF10304A;

    /** Blocs par pixel d'interface, du plus près au plus loin. */
    private static final double[] ZOOMS = {1, 1.5, 2, 3, 4, 6, 8, 12, 16};
    private static final int USUAL = 4;
    /** Le monde s'arrête à trente millions de blocs. */
    private static final double EDGE = 29_000_000;

    private static final int NEWS_EVERY = 40;
    private static final int TILES_EVERY = 5;

    /** D'une ouverture à l'autre, on retrouve la carte comme on l'a laissée. */
    private static ChartView view = ChartView.BLANK;
    private static int zoom = USUAL;

    private int left;
    private int top;
    private int right;
    private int bottom;
    private double x;
    private double z;
    private boolean following = true;
    private boolean grabbed;
    private List<ChartSheet.Stranger> unknown = List.of();
    private boolean unrolling;
    private int ticks;
    private final List<ScreenRectangle> plates = new ArrayList<>();
    private Button closer;
    private Button farther;

    public ChartScreen() {
        super(Component.literal("La carte des mers"));
    }

    public static void receive(ChartView fresh) {
        Minecraft minecraft = Minecraft.getInstance();
        view = fresh;
        ChartTable.discovered(fresh.isles().stream().map(isle -> new ChunkPos(isle.x(), isle.z()))
            .collect(Collectors.toSet()));
        if (fresh.open() && !(minecraft.screen instanceof ChartScreen)) {
            minecraft.setScreen(new ChartScreen());
        }
    }

    static void forget() {
        view = ChartView.BLANK;
        zoom = USUAL;
    }

    @Override
    protected void init() {
        left = 10;
        top = 36;
        right = width - 10;
        bottom = height - 26;
        zoom = Math.min(zoom, farthest());
        int y = 9;
        int at = width - 10 - 86;
        addRenderableWidget(new LookButton(at, y, 86, 20, Kind.QUIET, "Me retrouver", () -> following = true));
        closer = addRenderableWidget(new LookButton(at - 24, y, 20, 20, Kind.QUIET, "+",
            () -> zoom(-1, middleX(), middleY())));
        closer.setTooltip(Look.hint("Voir de plus près"));
        farther = addRenderableWidget(new LookButton(at - 48, y, 20, 20, Kind.QUIET, "-",
            () -> zoom(1, middleX(), middleY())));
        farther.setTooltip(Look.hint("Voir de plus loin"));
        steps();
    }

    private void steps() {
        closer.active = zoom > 0;
        farther.active = zoom < farthest();
    }

    /** Sur un très grand écran, tout reculer demanderait plus de carreaux qu'on n'en garde. */
    private int farthest() {
        int steps = ZOOMS.length - 1;
        while (steps > 0 && ((right - left) * ZOOMS[steps] / ChartTile.BLOCKS + 2)
                * ((bottom - top) * ZOOMS[steps] / ChartTile.BLOCKS + 2) > ChartTable.KEPT * 0.8) {
            steps--;
        }
        return steps;
    }

    // ------------------------------------------------------------------ demander au serveur

    @Override
    public void tick() {
        boolean news = ticks % NEWS_EVERY == 0;
        List<Long> tiles = view.drawn() && ticks % TILES_EVERY == 0
            ? ChartTable.want(inSight(), ChartAsk.MOST) : List.of();
        if (news || !tiles.isEmpty()) {
            WaterlineNetwork.ask(new ChartAsk(news, tiles));
        }
        ticks++;
        unknown = ChartTable.strangers().stream().filter(isle -> view.isles().stream()
            .noneMatch(land -> land.x() == isle.x() && land.z() == isle.z())).toList();
    }

    /** Les carreaux à l'écran, du milieu vers les bords. */
    private List<Long> inSight() {
        List<long[]> seen = new ArrayList<>();
        for (int row = ChartTile.of(blockZ(top)); row <= ChartTile.of(blockZ(bottom)); row++) {
            for (int column = ChartTile.of(blockX(left)); column <= ChartTile.of(blockX(right)); column++) {
                double dx = (column + 0.5) * ChartTile.BLOCKS - x;
                double dz = (row + 0.5) * ChartTile.BLOCKS - z;
                seen.add(new long[] {ChunkPos.asLong(column, row), Math.round(Math.hypot(dx, dz))});
            }
        }
        return seen.stream().sorted(Comparator.comparingLong(tile -> tile[1])).map(tile -> tile[0]).toList();
    }

    // ------------------------------------------------------------------ du monde à l'écran

    private double middleX() {
        return (left + right) / 2.0;
    }

    private double middleY() {
        return (top + bottom) / 2.0;
    }

    private double blockX(double screenX) {
        return x + (screenX - middleX()) * ZOOMS[zoom];
    }

    private double blockZ(double screenY) {
        return z + (screenY - middleY()) * ZOOMS[zoom];
    }

    private double screenX(double blockX) {
        return middleX() + (blockX - x) / ZOOMS[zoom];
    }

    private double screenY(double blockZ) {
        return middleY() + (blockZ - z) / ZOOMS[zoom];
    }

    /** L'œil du joueur, toujours dans le monde : assis à la barre, ses pieds comptent dans le navire. */
    private Optional<Vec3> here() {
        return minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD
            ? Optional.of(minecraft.gameRenderer.getMainCamera().getPosition()) : Optional.empty();
    }

    // ------------------------------------------------------------------ la souris et le clavier

    private void zoom(int steps, double atX, double atY) {
        double blockX = blockX(atX);
        double blockZ = blockZ(atY);
        zoom = Mth.clamp(zoom + steps, 0, farthest());
        if (!following) {
            // Ce qui est sous la souris y reste.
            move(blockX - (atX - middleX()) * ZOOMS[zoom], blockZ - (atY - middleY()) * ZOOMS[zoom]);
        }
        steps();
    }

    private void move(double toX, double toZ) {
        x = Mth.clamp(toX, -EDGE, EDGE);
        z = Mth.clamp(toZ, -EDGE, EDGE);
    }

    private boolean overMap(double mouseX, double mouseY) {
        return mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!overMap(mouseX, mouseY) || delta == 0) {
            return false;
        }
        zoom(delta > 0 ? -1 : 1, mouseX, mouseY);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        grabbed = button == 0 && overMap(mouseX, mouseY);
        return grabbed || super.mouseClicked(mouseX, mouseY, button);
    }

    /** Prise sur la mer, la carte suit la souris même hors du cadre. */
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button != 0 || !grabbed) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        following = false;
        move(x - dragX * ZOOMS[zoom], z - dragY * ZOOMS[zoom]);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (ChartKey.KEY.matches(key, scan)) {
            onClose();
            return true;
        }
        int dx = key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_LEFT ? -1 : 0;
        int dz = key == GLFW.GLFW_KEY_DOWN ? 1 : key == GLFW.GLFW_KEY_UP ? -1 : 0;
        if (dx != 0 || dz != 0) {
            following = false;
            move(x + 40 * dx * ZOOMS[zoom], z + 40 * dz * ZOOMS[zoom]);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    // ------------------------------------------------------------------ dessiner

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        if (following) {
            // Dans une autre dimension, on regarde le port d'où l'on est parti.
            Vec3 eye = here().orElseGet(() -> view.ports().isEmpty() ? Vec3.ZERO
                : new Vec3(view.ports().get(0).x(), 0, view.ports().get(0).z()));
            move(eye.x, eye.z);
        }
        Look.dusk(graphics, width, height);
        Look.card(graphics, 3, 3, width - 6, height - 6);
        Look.title(graphics, "La carte des mers", 13, 14);
        graphics.enableScissor(left, top, right, bottom);
        sea(graphics);
        lines(graphics);
        reaches(graphics);
        marks(graphics);
        rose(graphics);
        graphics.disableScissor();
        footer(graphics);
        super.render(graphics, mouseX, mouseY, partial);
        if (overMap(mouseX, mouseY)) {
            List<Component> words = describe(mouseX, mouseY);
            if (!words.isEmpty()) {
                graphics.renderComponentTooltip(font, words, mouseX, mouseY);
            }
        }
    }

    private void sea(GuiGraphics graphics) {
        graphics.fill(left, top, right, bottom, DEEP);
        unrolling = false;
        if (!view.drawn()) {
            return;
        }
        // En pixels de l'écran, pour que deux carreaux voisins se touchent sans fil entre eux.
        float scale = (float) minecraft.getWindow().getGuiScale();
        graphics.pose().pushPose();
        graphics.pose().scale(1 / scale, 1 / scale, 1);
        for (int row = ChartTile.of(blockZ(top)); row <= ChartTile.of(blockZ(bottom)); row++) {
            for (int column = ChartTile.of(blockX(left)); column <= ChartTile.of(blockX(right)); column++) {
                unrolling |= !ChartTable.draw(graphics, column, row,
                    (int) Math.round(screenX((double) column * ChartTile.BLOCKS) * scale),
                    (int) Math.round(screenY((double) row * ChartTile.BLOCKS) * scale),
                    (int) Math.round(screenX((column + 1.0) * ChartTile.BLOCKS) * scale),
                    (int) Math.round(screenY((row + 1.0) * ChartTile.BLOCKS) * scale));
            }
        }
        graphics.pose().popPose();
    }

    /** Un trait tous les mille blocs. */
    private void lines(GuiGraphics graphics) {
        for (double at = Math.ceil(blockX(left) / 1000) * 1000; at < blockX(right); at += 1000) {
            int line = (int) Math.round(screenX(at));
            graphics.fill(line, top, line + 1, bottom, 0x14FFFFFF);
        }
        for (double at = Math.ceil(blockZ(top) / 1000) * 1000; at < blockZ(bottom); at += 1000) {
            int line = (int) Math.round(screenY(at));
            graphics.fill(left, line, right, line + 1, 0x14FFFFFF);
        }
    }

    /** Jusqu'où voit chaque phare : un cercle de points, d'or s'il parle à ce joueur, de corail s'il l'espionne. */
    private void reaches(GuiGraphics graphics) {
        for (ChartView.Light light : view.lights()) {
            double radius = light.range() / ZOOMS[zoom];
            int dots = (int) Math.min(400, radius * 2 * Math.PI / 7);
            for (int dot = 0; dot < dots; dot++) {
                double angle = dot * 2 * Math.PI / dots;
                int px = (int) Math.round(screenX(light.x()) + Math.cos(angle) * radius);
                int py = (int) Math.round(screenY(light.z()) + Math.sin(angle) * radius);
                if (overMap(px, py)) {
                    graphics.fill(px, py, px + 2, py + 1, light.tells() ? 0x90F6D48A : 0x90E0664A);
                }
            }
        }
    }

    /** Un navire tel qu'un phare l'a vu : il pâlit avec le temps, et dit depuis combien de temps. */
    private void passed(GuiGraphics graphics, ChartView.Report seen) {
        double px = screenX(seen.x());
        double py = screenY(seen.z());
        float left = Mth.clamp(1.15f - (float) seen.age() / Math.max(1, seen.fade()), 0.3f, 1);
        int argb = seen.flag().isEmpty() ? 0xFF9DB6CC : seen.colour();
        RenderSystem.enableBlend();
        graphics.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, left);
        turned(graphics, px, py, seen.heading(), 16, 0, 11, 19);
        graphics.setColor(1, 1, 1, 1);
        Component age = Look.text(since(seen.age()));
        int wide = font.width(age) + 6;
        int x = (int) Math.round(px) - wide / 2;
        int under = (int) Math.round(py) + 11;
        // Sous le navire, ou au-dessus si un nom y est déjà.
        int y = plates.stream().anyMatch(plate -> plate.overlaps(new ScreenRectangle(x, under, wide, 12))) ? under - 34 : under;
        plates.add(new ScreenRectangle(x, y, wide, 12));
        Look.tag(graphics, x, y, wide, 12);
        Look.drawCentered(graphics, age, x + wide / 2, y + 2, Look.SAIL);
    }

    private static String since(int seconds) {
        return seconds < 60 ? seconds + " s" : seconds / 60 + " min";
    }

    private void marks(GuiGraphics graphics) {
        plates.clear();
        plates.add(new ScreenRectangle(right - 80, bottom - 68, 80, 68)); // la rose et l'échelle
        view.zones().forEach(zone -> search(graphics, zone));
        // Le premier nom posé garde sa place : les ports, puis les îles tenues, puis les plus proches.
        for (ChartView.Port port : view.ports()) {
            int px = (int) Math.round(screenX(port.x()));
            int py = (int) Math.round(screenY(port.z()));
            graphics.blit(SHEET, px - 6, py - 7, 0, 0, 13, 15, 128, 64);
            plates.add(new ScreenRectangle(px - 6, py - 7, 13, 15));
        }
        for (ChartView.Port port : view.ports()) {
            plate(graphics, port.name(), "", screenX(port.x()), 0xFF7FD0C0, screenY(port.z()) + 10,
                screenY(port.z()) - 22);
        }
        for (ChartSheet.Stranger isle : unknown) {
            Look.drawCentered(graphics, Look.strong("?"), (int) Math.round(screenX(isle.x())),
                (int) Math.round(screenY(isle.z())) - 4, Look.BARK);
        }
        for (ChartView.Land isle : view.isles().stream()
                .sorted(Comparator.comparing(isle -> isle.crew().isEmpty())).toList()) {
            double px = screenX(isle.x());
            double py = screenY(isle.z());
            if (!isle.crew().isEmpty()) {
                pennant(graphics, (int) Math.round(px), (int) Math.round(py), isle);
            }
            if (isle.market()) {
                graphics.pose().pushPose();
                graphics.pose().translate(px - 14, py - 5, 0);
                graphics.pose().scale(0.75f, 0.75f, 1);
                graphics.renderItem(new ItemStack(PortRegistry.DOUBLOON.get()), 0, 0);
                graphics.pose().popPose();
            }
            // Sous l'île, sinon au-dessus, sinon sous son pavillon : un port occupe souvent une des places.
            double shore = Math.max(10, isle.radius() * 1.2 / ZOOMS[zoom]);
            plate(graphics, isle.name(), isle.crew(), px, isle.crew().isEmpty() ? Look.GOLD : isle.colour(),
                py + shore, py - shore - (isle.crew().isEmpty() ? 14 : 24), py + 6);
        }
        for (ChartView.Light light : view.lights()) {
            if (!light.port()) {
                float fire = light.range() > 0 ? 1 : 0.45f;
                graphics.setColor(fire, fire, fire, 1);
                graphics.blit(SHEET, (int) Math.round(screenX(light.x())) - 4, (int) Math.round(screenY(light.z())) - 12,
                    0, 18, 9, 14, 128, 64);
                graphics.setColor(1, 1, 1, 1);
            }
        }
        view.reports().forEach(seen -> passed(graphics, seen));
        for (ChartView.Vessel ship : view.ships()) {
            turned(graphics, screenX(ship.x()), screenY(ship.z()), Math.max(0, ship.heading()), 16, 0, 11, 19);
        }
        for (ChartView.Sight sight : view.sights()) {
            if (sight.treasure()) {
                cross(graphics, screenX(sight.x()), screenY(sight.z()));
            } else {
                // Le même navire, à l'encre rouge ou brune : on ne le prend pas pour le sien.
                graphics.setColor(sight.hostile() ? 0.85f : 0.75f, sight.hostile() ? 0.2f : 0.55f, 0.2f, 1);
                turned(graphics, screenX(sight.x()), screenY(sight.z()), sight.heading(), 16, 0, 11, 19);
                graphics.setColor(1, 1, 1, 1);
            }
        }
        // À bord, ou presque, le navire dit déjà où l'on est : la flèche le cacherait.
        here().filter(eye -> view.ships().stream().noneMatch(ship -> Math.hypot(screenX(ship.x()) - screenX(eye.x),
                screenY(ship.z()) - screenY(eye.z)) < 8))
            .ifPresent(eye -> turned(graphics, screenX(eye.x), screenY(eye.z), gaze(), 32, 0, 11, 13));
    }

    /** Un cercle à fouiller, ou une croix d'or une fois trouvé. Hors du cadre, une flèche au bord dit où regarder. */
    private void search(GuiGraphics graphics, ChartView.Zone zone) {
        double px = screenX(zone.x());
        double py = screenY(zone.z());
        double reach = Math.max(9, zone.radius() / ZOOMS[zoom]);
        double edgeX = Mth.clamp(px, left + 14, right - 14);
        double edgeY = Mth.clamp(py, top + 14, bottom - 14);
        int half = font.width(Look.strong(zone.name())) / 2 + 8;
        double within = Mth.clamp(px, left + half, right - half);
        if (Math.hypot(px - edgeX, py - edgeY) > reach) {
            toward(graphics, edgeX, edgeY, (float) Math.toDegrees(Math.atan2(px - edgeX, edgeY - py)));
            plate(graphics, zone.name(), "", within, Look.GOLD, edgeY + 12, edgeY - 28);
            return;
        }
        ring(graphics, px, py, reach);
        if (zone.radius() == 0) {
            mark(graphics, px, py, Look.GOLD);
        }
        plate(graphics, zone.name(), "", within, Look.GOLD, py + reach + 4, py - reach - 19, py + 6, py - 7);
    }

    /** Une pointe d'or, pour qu'on ne la prenne pas pour la flèche rouge du joueur. */
    private static void toward(GuiGraphics graphics, double px, double py, float degrees) {
        graphics.pose().pushPose();
        graphics.pose().translate(px, py, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
        for (int row = 0; row < 11; row++) {
            graphics.fill(-row / 2 - 2, row - 7, row / 2 + 2, row - 5, Look.BARK);
        }
        for (int row = 0; row < 9; row++) {
            graphics.fill(-row / 2 - 1, row - 5, row / 2 + 1, row - 4, Look.GOLD);
        }
        graphics.pose().popPose();
    }

    /** Une encre claire, et un bord en tirets qui tourne lentement. Ligne par ligne : l'interface ne sait pas courber. */
    private void ring(GuiGraphics graphics, double px, double py, double reach) {
        int least = (int) Math.max(top, Math.floor(py - reach));
        int most = (int) Math.min(bottom, Math.ceil(py + reach));
        for (int y = least; y < most; y++) {
            double half = Math.sqrt(Math.max(0, reach * reach - (y + 0.5 - py) * (y + 0.5 - py)));
            graphics.fill((int) Math.round(px - half), y, (int) Math.round(px + half), y + 1, 0x38F2C14E);
        }
        double spin = System.currentTimeMillis() % 60_000 / 60_000.0 * 2 * Math.PI;
        int dashes = Math.max(8, (int) (2 * Math.PI * reach / 12));
        for (int dash = 0; dash < dashes; dash++) {
            for (int dot = 0; dot < 7; dot++) {
                double angle = spin + (dash + dot / 11.0) * 2 * Math.PI / dashes;
                int x = (int) Math.round(px + reach * Math.cos(angle));
                int y = (int) Math.round(py + reach * Math.sin(angle));
                graphics.fill(x - 1, y - 1, x + 1, y + 1, 0xFFF2C14E);
            }
        }
    }

    /** Une croix de trois pixels de large, à l'encre rouge. */
    private static void cross(GuiGraphics graphics, double px, double py) {
        mark(graphics, px, py, 0xFFC03A2B);
    }

    private static void mark(GuiGraphics graphics, double px, double py, int ink) {
        graphics.pose().pushPose();
        graphics.pose().translate(px, py, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(45));
        graphics.fill(-7, -2, 7, 2, Look.BARK);
        graphics.fill(-2, -7, 2, 7, Look.BARK);
        graphics.fill(-6, -1, 6, 1, ink);
        graphics.fill(-1, -6, 1, 6, ink);
        graphics.pose().popPose();
    }

    /** Vers où l'on regarde. Assis sur un navire, l'angle du joueur compte dans le navire : pas ce vecteur. */
    private float gaze() {
        Vector3f look = minecraft.gameRenderer.getMainCamera().getLookVector();
        return (float) Math.toDegrees(Math.atan2(look.x, -look.z));
    }

    /** Le pavillon de qui tient l'île ; deux sabres clignotent devant pendant un siège. */
    private void pennant(GuiGraphics graphics, int px, int py, ChartView.Land isle) {
        int argb = isle.colour();
        graphics.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, 1);
        graphics.blit(SHEET, px - 1, py - 14, 112, 0, 13, 17, 128, 64);
        graphics.setColor(1, 1, 1, 1);
        graphics.blit(SHEET, px - 1, py - 14, 96, 0, 13, 17, 128, 64);
        if (isle.contested() && System.currentTimeMillis() / 500 % 2 == 0) {
            graphics.blit(SHEET, px - 14, py - 9, 80, 16, 11, 11, 128, 64);
        }
    }

    /**
     * Un nom sur son étiquette sombre, à la première de ces hauteurs où il tient dans le cadre sans en
     * couvrir un autre. Sinon il se tait : la souris le dira.
     */
    private void plate(GuiGraphics graphics, String name, String crew, double middle, int rule, double... tops) {
        int wide = Math.max(font.width(Look.strong(name)), font.width(Look.text(crew))) + 12;
        int tall = crew.isEmpty() ? 14 : 26;
        int px = (int) Math.round(middle) - wide / 2;
        for (double y : tops) {
            int py = (int) Math.round(y);
            ScreenRectangle place = new ScreenRectangle(px, py, wide, tall + 1);
            if (px > right || px + wide < left || py < top || py + tall >= bottom
                    || plates.stream().anyMatch(other -> other.intersection(place) != null)) {
                continue;
            }
            plates.add(place);
            Look.tag(graphics, px, py, wide, tall);
            graphics.fill(px + 2, py + tall - 1, px + wide - 2, py + tall, rule);
            Look.drawCentered(graphics, Look.strong(name), px + wide / 2, py + 3, Look.SAIL);
            if (!crew.isEmpty()) {
                Look.drawCentered(graphics, Look.text(crew), px + wide / 2, py + 14, Palette.mist());
            }
            return;
        }
    }

    /** Une image qui pointe vers le haut, tournée dans le sens des aiguilles d'une montre. */
    private static void turned(GuiGraphics graphics, double px, double py, float degrees,
                               int u, int v, int wide, int tall) {
        graphics.pose().pushPose();
        graphics.pose().translate(px, py, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
        graphics.pose().translate(-wide / 2f, -tall / 2f, 0);
        graphics.blit(SHEET, 0, 0, u, v, wide, tall, 128, 64);
        graphics.pose().popPose();
    }

    /** La rose des vents et l'échelle, dans le coin sud-est. */
    private void rose(GuiGraphics graphics) {
        graphics.blit(SHEET, right - 39, bottom - 56, 48, 0, 31, 31, 128, 64);
        Look.drawCentered(graphics, Look.strong("N"), right - 23, bottom - 66, Look.SAIL);
        int blocks = ZOOMS[zoom] < 3 ? 100 : ZOOMS[zoom] < 8 ? 250 : 1000;
        int length = (int) Math.round(blocks / ZOOMS[zoom]);
        String words = blocks == 1000 ? "1 000 blocs" : blocks + " blocs";
        int wide = Math.max(length, font.width(Look.text(words))) + 10;
        Look.tag(graphics, right - 3 - wide, bottom - 23, wide, 20);
        Look.drawRight(graphics, Look.text(words), right - 8, bottom - 19, Look.SAIL);
        graphics.fill(right - 8 - length, bottom - 7, right - 8, bottom - 5, Look.GOLD);
    }

    private void footer(GuiGraphics graphics) {
        String words = unrolling ? "On déroule la carte…"
            : "Molette : zoom. « ? » : terre à découvrir. Cercle : ce que voit un phare.";
        Look.draw(graphics, Look.text(Look.clip(words, right - left - 6)), left + 3, bottom + 8, Palette.mist());
    }

    // ------------------------------------------------------------------ sous la souris

    private List<Component> describe(int mouseX, int mouseY) {
        for (ChartView.Vessel ship : view.ships()) {
            if (near(mouseX, mouseY, ship.x(), ship.z(), 9)) {
                return words("Votre navire", ship.x(), ship.z());
            }
        }
        for (ChartView.Sight sight : view.sights()) {
            if (near(mouseX, mouseY, sight.x(), sight.z(), 9)) {
                return words(sight.name(), sight.x(), sight.z(), sight.treasure()
                    ? line("Creusez sous la croix de terre", Look.SAIL)
                    : sight.hostile() ? line("Pirate", Look.CORAL) : line("Marchand", Look.SAIL));
            }
        }
        for (ChartView.Report seen : view.reports()) {
            if (near(mouseX, mouseY, seen.x(), seen.z(), 9)) {
                List<Component> more = new ArrayList<>();
                more.add(line(seen.flag().isEmpty() ? "Pavillon non reconnu" : "Pavillon : " + seen.flag(), Look.SAIL));
                more.add(line("Il était là il y a " + since(seen.age()), Look.CORAL));
                more.add(line("Vu par " + seen.light(), Look.SAIL));
                if (seen.ours()) {
                    more.add(line("C'est un des vôtres : les autres le voient aussi", Look.SAIL));
                }
                return words(seen.what(), seen.x(), seen.z(), more.toArray(Component[]::new));
            }
        }
        for (ChartView.Light light : view.lights()) {
            if (!light.port() && Math.abs(mouseX - screenX(light.x())) <= 5
                    && Math.abs(mouseY - screenY(light.z()) + 5) <= 8) {
                return words(Character.toUpperCase(light.title().charAt(0)) + light.title().substring(1), light.x(), light.z(),
                    line(light.open() ? "Public : tout le monde lit ce qu'il voit"
                        : light.crew().isEmpty() ? "Éteint : l'île est libre"
                        : light.tells() ? "À votre équipage" : "À " + light.crew(), Look.SAIL),
                    line(light.range() > 0 ? "Voit un grand navire à " + light.range() + " blocs" : "Éteint pour l'instant",
                        light.tells() ? Look.SAIL : Look.CORAL));
            }
        }
        for (ChartView.Zone zone : view.zones()) {
            if (near(mouseX, mouseY, zone.x(), zone.z(), Math.max(9, zone.radius() / ZOOMS[zoom]))) {
                return words(zone.name(), zone.x(), zone.z(), line(zone.clue(), Look.SAIL),
                    line("Encore " + zone.minutes() + " min", Palette.mist()));
            }
        }
        for (ChartView.Port port : view.ports()) {
            if (near(mouseX, mouseY, port.x(), port.z(), 9)) {
                return words(port.name(), port.x(), port.z(), line("Port, ouvert à tous", Look.SAIL));
            }
        }
        for (ChartView.Land isle : view.isles()) {
            if (near(mouseX, mouseY, isle.x(), isle.z(), Math.max(10, isle.radius() / ZOOMS[zoom]))) {
                Component held = isle.crew().isEmpty() ? line("Libre, à prendre", Look.SAIL)
                    : line("Tenue par " + isle.crew(), Look.SAIL);
                List<Component> more = new ArrayList<>(List.of(held));
                if (isle.market()) {
                    more.add(line("Marché ouvert à tous", Look.GOLD));
                }
                if (isle.contested()) {
                    more.add(line("On se bat pour elle", Look.CORAL));
                }
                return words(isle.name(), isle.x(), isle.z(), more.toArray(Component[]::new));
            }
        }
        for (ChartSheet.Stranger isle : unknown) {
            if (near(mouseX, mouseY, isle.x(), isle.z(), Math.max(8, isle.radius() / ZOOMS[zoom]))) {
                return words("Terre inconnue", isle.x(), isle.z(),
                    line("Approchez pour la découvrir", Look.SAIL));
            }
        }
        return List.of();
    }

    private boolean near(int mouseX, int mouseY, int blockX, int blockZ, double reach) {
        return Math.hypot(mouseX - screenX(blockX), mouseY - screenY(blockZ)) <= reach;
    }

    private List<Component> words(String name, int toX, int toZ, Component... more) {
        List<Component> lines = new ArrayList<>();
        lines.add(line(name, Look.GOLD));
        lines.addAll(List.of(more));
        here().ifPresent(eye -> lines.add(line(
            WreckSite.direction((int) (toX - eye.x), (int) (toZ - eye.z)), Palette.mist())));
        return lines;
    }

    private static Component line(String text, int argb) {
        return Look.text(text).withStyle(style -> style.withColor(argb & 0xFFFFFF));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
