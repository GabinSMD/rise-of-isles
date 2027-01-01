package fr.gabinsimond.waterline.core.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Écrit la carte sur le disque : {@code carte.png} avec les noms, {@code fond.png} sans rien
 * par-dessus, et {@code iles.json} pour placer noms et pavillons soi-même.
 *
 * <pre>./gradlew :core:carte --args="graine dossier"</pre>
 */
public final class ChartPrinter {

    private static final int CELLS = 1800;
    private static final int ZOOM = 1;
    private static final int SIZE = CELLS * ZOOM;
    private static final Color INK = new Color(0x0D1B26);
    private static final Color GOLD = new Color(0xF6D48A);

    private ChartPrinter() {}

    public static void main(String[] args) throws IOException {
        System.setProperty("java.awt.headless", "true");
        if (args.length != 2) {
            System.err.println("usage : carte <graine> <dossier>");
            System.exit(2);
        }
        print(new Archipelago(seed(args[0])), Path.of(args[1]));
        System.out.println("Carte écrite dans " + args[1]);
    }

    /** Comme Minecraft : un nombre est la graine, un mot en donne une. */
    static long seed(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return text.hashCode();
        }
    }

    public static void print(Archipelago world, Path folder) throws IOException {
        Files.createDirectories(folder);
        BufferedImage plain = new BufferedImage(CELLS, CELLS, BufferedImage.TYPE_INT_RGB);
        plain.setRGB(0, 0, CELLS, CELLS, Chart.paint(world, CELLS), 0, CELLS);
        ImageIO.write(plain, "png", folder.resolve("fond.png").toFile());

        BufferedImage chart = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = chart.createGraphics();
        g.drawImage(plain, 0, 0, SIZE, SIZE, null);
        dress(g, world);
        g.dispose();
        ImageIO.write(chart, "png", folder.resolve("carte.png").toFile());
        Files.writeString(folder.resolve("iles.json"), Chart.json(world));
    }

    private static int pixel(Archipelago world, double block) {
        return (int) Math.round((block + world.chartRadius()) * SIZE / (2.0 * world.chartRadius()));
    }

    private static void dress(Graphics2D g, Archipelago world) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
            RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(255, 255, 255, 18));
        int edge = world.chartRadius() / 1000 * 1000;
        for (int line = -edge; line <= edge; line += 1000) {
            g.fillRect(pixel(world, line), 0, 2, SIZE);
            g.fillRect(0, pixel(world, line), SIZE, 2);
        }
        Font title = font();
        g.setFont(title.deriveFont(34f));
        FontMetrics metrics = g.getFontMetrics();
        for (Isle isle : world.isles()) {
            String name = isle.title();
            int width = metrics.stringWidth(name) + 24;
            int left = Math.max(8, Math.min(SIZE - width - 8, pixel(world, isle.x()) - width / 2));
            int top = Math.min(SIZE - 56, pixel(world, isle.z() + isle.radius() * 1.25));
            g.setColor(new Color(13, 27, 38, 215));
            g.fillRect(left, top, width, 44);
            g.setColor(new Color(0xC8963C));
            g.fillRect(left, top + 44, width, 3);
            g.setColor(GOLD);
            g.drawString(name, left + 12, top + 33);
        }
        for (Isle isle : world.isles()) {
            int x = pixel(world, isle.port().x());
            int z = pixel(world, isle.port().z());
            g.setColor(INK);
            g.fillRect(x - 7, z - 7, 14, 14);
            g.setColor(GOLD);
            g.fillRect(x - 5, z - 5, 10, 10);
        }
        compass(g, world, title);
        g.setColor(INK);
        g.setStroke(new BasicStroke(16));
        g.drawRect(0, 0, SIZE, SIZE);
        g.setColor(new Color(0xC8963C));
        g.setStroke(new BasicStroke(3));
        g.drawRect(10, 10, SIZE - 20, SIZE - 20);
    }

    /** La rose des vents et l'échelle, dans le coin sud-est. */
    private static void compass(Graphics2D g, Archipelago world, Font title) {
        int x = SIZE - 130;
        int z = SIZE - 170;
        g.setColor(GOLD);
        g.fillPolygon(new int[] {x, x + 9, x, x - 9}, new int[] {z - 62, z, z + 62, z}, 4);
        g.fillPolygon(new int[] {x - 62, x, x + 62, x}, new int[] {z, z - 9, z, z + 9}, 4);
        g.setFont(title.deriveFont(34f));
        g.drawString("N", x - g.getFontMetrics().stringWidth("N") / 2, z - 70);
        int length = 1000 * SIZE / (2 * world.chartRadius());
        g.fillRect(SIZE - 40 - length, SIZE - 44, length, 5);
        g.setFont(title.deriveFont(28f));
        g.drawString("1 000 blocs", SIZE - 40 - length, SIZE - 54);
    }

    private static Font font() {
        try (InputStream in = ChartPrinter.class.getResourceAsStream(
                "/assets/waterline/font/grenze_gotisch.ttf")) {
            if (in != null) {
                return Font.createFont(Font.TRUETYPE_FONT, in);
            }
        } catch (IOException | FontFormatException e) {
            // La carte reste lisible dans une autre police.
        }
        return new Font(Font.SERIF, Font.BOLD, 34);
    }
}
