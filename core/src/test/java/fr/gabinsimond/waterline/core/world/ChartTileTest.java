package fr.gabinsimond.waterline.core.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ChartTileTest {

    private final Archipelago world = new Archipelago(2017);
    private final Isle braise = world.isle(Harbour.BRAISE);
    private final int column = ChartTile.of(braise.x());
    private final int row = ChartTile.of(braise.z());

    @Test
    void aTileCrossesTheNetworkAlmostUnchanged() {
        int[] drawn = Chart.paint(world, ChartTile.PIXELS, column * ChartTile.BLOCKS,
            row * ChartTile.BLOCKS, ChartTile.BLOCKS);
        byte[] packed = ChartTile.draw(world, column, row, isle -> true);
        int[] opened = ChartTile.open(packed);
        assertEquals(drawn.length, opened.length);
        for (int i = 0; i < drawn.length; i++) {
            for (int shift : new int[] {16, 8, 0}) {
                assertTrue(Math.abs((drawn[i] >> shift & 255) - (opened[i] >> shift & 255)) < 8);
            }
        }
        assertTrue(packed.length < 20_000, packed.length + " octets");
    }

    /** Une île inconnue ne laisse voir que sa côte : ni relief, ni climat, ni volcan. */
    @Test
    void anUnknownIsleShowsOnlyItsShore() {
        int[] known = Chart.paint(world, 128, braise.x() - 256, braise.z() - 256, 512, isle -> true);
        int[] unknown = Chart.paint(world, 128, braise.x() - 256, braise.z() - 256, 512, isle -> false);
        int middle = 64 * 128 + 64;
        assertTrue(known[middle] != Chart.BLANK);
        assertEquals(Chart.BLANK, unknown[middle]);
        long blank = Arrays.stream(unknown).filter(pixel -> pixel == Chart.BLANK).count();
        assertTrue(blank > 5000, blank + " pixels de parchemin");
        for (int i = 0; i < known.length; i++) {
            assertTrue(unknown[i] == Chart.BLANK || unknown[i] == known[i]);
        }
    }

    /** Un lac de cratère ou un lagon dirait déjà ce qu'est l'île. */
    @Test
    void anUnknownLakeOrLagoonStaysHidden() {
        for (IsleKind kind : new IsleKind[] {IsleKind.ATOLL, IsleKind.CALDEIRA, IsleKind.VOLCAN}) {
            Isle isle = world.isles(0, 0, 30_000).stream().filter(one -> one.kind() == kind).findFirst().orElseThrow();
            int size = isle.radius() / 4;
            int[] middle = Chart.paint(world, size, isle.x() - size / 2, isle.z() - size / 2, size, one -> false);
            assertTrue(Arrays.stream(middle).allMatch(pixel -> pixel == Chart.BLANK), isle.title());
        }
    }

    @Test
    void neighbouringTilesMeet() {
        int[] wide = Chart.paint(world, 256, column * 512, row * 512, 1024);
        int[] east = Chart.paint(world, 128, (column + 1) * 512, row * 512, 512);
        assertArrayEquals(Arrays.copyOfRange(wide, 128, 256), Arrays.copyOf(east, 128));
        assertEquals(-1, ChartTile.of(-1));
        assertEquals(0, ChartTile.of(511.9));
    }

    @Test
    void aBrokenTileIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> ChartTile.open(new byte[] {1, 2, 3}));
        assertThrows(IllegalArgumentException.class, () -> ChartTile.open(new byte[0]));
    }
}
