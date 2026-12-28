package fr.gabinsimond.waterline.mc.client.dress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** L'habillage sur des images fabriquées ici : celles du jeu n'ont rien à faire dans le dépôt. */
class DresserTest {

    private static final int SIDE = 256;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int SLOT = 0xFF8B8B8B;
    private static final int RED = 0xFFFF0000;
    private static Dresser dresser;

    @BeforeAll
    static void sheet() throws IOException {
        try (var in = DresserTest.class.getResourceAsStream(
                "/assets/waterline/textures/gui/habillage.png")) {
            BufferedImage read = ImageIO.read(in);
            assertEquals(Dresser.SHEET, read.getWidth());
            assertEquals(Dresser.SHEET, read.getHeight());
            dresser = new Dresser(read.getRGB(0, 0, SIDE, SIDE, null, 0, SIDE));
        }
    }

    /** Une fenêtre grise de la taille d'un établi, une case, et un repère de couleur. */
    private static int[] window() {
        int[] pixels = new int[SIDE * SIDE];
        for (int y = 0; y < 166; y++) {
            for (int x = 0; x < 176; x++) {
                pixels[y * SIDE + x] = PANEL;
            }
        }
        pixels[50 * SIDE + 50] = SLOT;
        pixels[60 * SIDE + 60] = RED;
        return pixels;
    }

    private static boolean green(int argb) {
        return (argb >> 8 & 255) > (argb >> 16 & 255) && (argb >> 8 & 255) > (argb & 255);
    }

    private static boolean brown(int argb) {
        return (argb >> 16 & 255) > (argb >> 8 & 255) && (argb >> 8 & 255) > (argb & 255);
    }

    @Test
    void greyWindowBecomesClothInAWoodenFrame() {
        int[] pixels = window();
        dresser.dress("container/furnace", pixels, SIDE);
        assertTrue(green(pixels[80 * SIDE + 80]), "le fond est en drap");
        assertTrue(brown(pixels[50 * SIDE + 50]), "la case est en bois");
        assertEquals(Dresser.INK, pixels[80 * SIDE], "le bord est cerné");
        assertTrue(brown(pixels[80 * SIDE + 2]), "le cadre est en bois");
    }

    @Test
    void realColoursAndEmptinessStay() {
        int[] pixels = window();
        dresser.dress("container/furnace", pixels, SIDE);
        assertEquals(RED, pixels[60 * SIDE + 60]);
        assertEquals(0, pixels[200 * SIDE + 200]);
    }

    @Test
    void frameNeverReachesTheSlots() {
        // Les cases du jeu commencent à sept pixels du bord : le drap doit déjà y être.
        int[] pixels = window();
        dresser.dress("container/furnace", pixels, SIDE);
        assertTrue(green(pixels[80 * SIDE + 5]));
        assertTrue(green(pixels[5 * SIDE + 80]));
    }

    @Test
    void everyPanelFitsItsImage() {
        for (String name : new String[] {"container/generic_54", "container/beacon",
            "recipe_book", "advancements/window", "container/creative_inventory/tab_items"}) {
            dresser.dress(name, new int[SIDE * SIDE], SIDE);
        }
        dresser.dress("container/villager2", new int[512 * SIDE], 512);
    }

    @Test
    void theThreeButtonStatesDiffer() {
        int[] pixels = new int[SIDE * SIDE];
        dresser.dress("widgets", pixels, SIDE);
        int off = pixels[(46 + 10) * SIDE + 100];
        int ready = pixels[(66 + 10) * SIDE + 100];
        int lit = pixels[(86 + 10) * SIDE + 100];
        assertNotEquals(off, ready);
        assertNotEquals(ready, lit);
    }

    @Test
    void experienceTurnsToBrassButHeartsStayRed() {
        int[] pixels = new int[SIDE * SIDE];
        pixels[70 * SIDE + 10] = 0xFF80FF20;
        pixels[5 * SIDE + 60] = RED;
        dresser.dress("icons", pixels, SIDE);
        assertFalse(green(pixels[70 * SIDE + 10]));
        assertEquals(RED, pixels[5 * SIDE + 60]);
    }
}
