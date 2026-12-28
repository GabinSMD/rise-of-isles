package fr.gabinsimond.waterline.core.world;

import java.util.function.Predicate;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Un carreau de la carte en jeu, assez léger pour voyager. Le serveur le dessine : la graine, qui dirait
 * tout du monde, ne quitte jamais le serveur.
 */
public final class ChartTile {

    /** Côté d'un carreau, en blocs du monde. */
    public static final int BLOCKS = 512;

    /** Côté d'un carreau, en pixels. */
    public static final int PIXELS = 128;

    private static final int CELLS = PIXELS * PIXELS;

    private ChartTile() {}

    /** Le carreau où tombe un bloc. */
    public static int of(double block) {
        return (int) Math.floor(block / BLOCKS);
    }

    /** Dessine et comprime un carreau. Les îles que {@code known} refuse n'ont que leur côte. */
    public static byte[] draw(Archipelago world, int column, int row, Predicate<Isle> known) {
        int[] pixels = Chart.paint(world, PIXELS, column * BLOCKS, row * BLOCKS, BLOCKS, known);
        // Cinq, six et cinq bits par couleur, les octets forts d'abord : moitié moins lourd, à l'œil pareil.
        byte[] raw = new byte[2 * CELLS];
        for (int i = 0; i < CELLS; i++) {
            int rgb = pixels[i];
            raw[i] = (byte) (rgb >> 16 & 0xF8 | rgb >> 13 & 7);
            raw[CELLS + i] = (byte) (rgb >> 5 & 0xE0 | rgb >> 3 & 0x1F);
        }
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            deflater.setInput(raw);
            deflater.finish();
            byte[] room = new byte[raw.length + 64];
            byte[] packed = new byte[deflater.deflate(room)];
            System.arraycopy(room, 0, packed, 0, packed.length);
            return packed;
        } finally {
            deflater.end();
        }
    }

    /**
     * @return les pixels 0xRRGGBB, ligne par ligne
     * @throws IllegalArgumentException si ce n'est pas un carreau entier
     */
    public static int[] open(byte[] packed) {
        byte[] raw = new byte[2 * CELLS];
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(packed);
            if (inflater.inflate(raw) != raw.length) {
                throw new IllegalArgumentException("carreau incomplet");
            }
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("carreau illisible", e);
        } finally {
            inflater.end();
        }
        int[] pixels = new int[CELLS];
        for (int i = 0; i < CELLS; i++) {
            int both = (raw[i] & 255) << 8 | raw[CELLS + i] & 255;
            int r = both >> 11;
            int g = both >> 5 & 63;
            int b = both & 31;
            pixels[i] = (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | b << 3 | b >> 2;
        }
        return pixels;
    }
}
