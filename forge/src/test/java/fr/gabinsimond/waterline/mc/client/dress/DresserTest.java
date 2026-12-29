package fr.gabinsimond.waterline.mc.client.dress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** L'habillage sur des images fabriquées ici : celles du jeu n'ont rien à faire dans le dépôt. */
class DresserTest {

    private static final int SIDE = 256;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int SLOT = 0xFF8B8B8B;
    private static final int RED = 0xFFFF0000;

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

    private static int light(int argb) {
        return (argb >> 16 & 255) + (argb >> 8 & 255) + (argb & 255);
    }

    @Test
    void greyWindowBecomesADarkCardWithRoundedCorners() {
        int[] pixels = window();
        Dresser.dress("container/furnace", pixels, SIDE);
        int ground = pixels[80 * SIDE + 80];
        assertEquals(Palette.deep(), ground, "le fond est à nos couleurs");
        assertTrue(light(pixels[50 * SIDE + 50]) < light(ground), "la case est creuse");
        assertTrue(light(pixels[80]) > light(ground), "le haut prend la lumière");
        assertEquals(0, pixels[0], "le coin est arrondi");
        assertEquals(ground, pixels[80 * SIDE + 2], "plus de relief gris au bord");
    }

    @Test
    void hotbarSlotsSitWhereTheGameDrawsItsItems() {
        int[] pixels = new int[SIDE * SIDE];
        Dresser.dress("widgets", pixels, SIDE);
        for (int slot = 0; slot < 9; slot++) {
            assertEquals(pixels[10 * SIDE + 10], pixels[10 * SIDE + 10 + 20 * slot]);
        }
        assertEquals(0, pixels[33 * SIDE + 11], "la case choisie n'est qu'un contour");
    }

    @Test
    void realColoursAndEmptinessStay() {
        int[] pixels = window();
        Dresser.dress("container/furnace", pixels, SIDE);
        assertEquals(RED, pixels[60 * SIDE + 60]);
        assertEquals(0, pixels[200 * SIDE + 200]);
    }

    @Test
    void frameNeverReachesTheSlots() {
        // Les cases du jeu commencent à sept pixels du bord.
        int[] pixels = window();
        Dresser.dress("container/furnace", pixels, SIDE);
        assertEquals(Palette.deep(), pixels[80 * SIDE + 5]);
        assertEquals(Palette.deep(), pixels[5 * SIDE + 80]);
    }

    @Test
    void everyPanelFitsItsImage() {
        for (String name : new String[] {"container/generic_54", "container/beacon",
            "recipe_book", "advancements/window", "container/creative_inventory/tab_items"}) {
            Dresser.dress(name, new int[SIDE * SIDE], SIDE);
        }
        Dresser.dress("container/villager2", new int[512 * SIDE], 512);
    }

    @Test
    void theThreeButtonStatesDiffer() {
        int[] pixels = new int[SIDE * SIDE];
        Dresser.dress("widgets", pixels, SIDE);
        int off = pixels[(46 + 10) * SIDE + 100];
        int ready = pixels[(66 + 10) * SIDE + 100];
        int lit = pixels[(86 + 10) * SIDE + 100];
        assertNotEquals(off, ready);
        assertNotEquals(ready, lit);
    }

    @Test
    void experienceTurnsToGoldButHeartsStayRed() {
        int[] pixels = new int[SIDE * SIDE];
        pixels[70 * SIDE + 10] = 0xFF80FF20;
        pixels[5 * SIDE + 60] = RED;
        Dresser.dress("icons", pixels, SIDE);
        assertFalse(green(pixels[70 * SIDE + 10]));
        assertEquals(RED, pixels[5 * SIDE + 60]);
    }
}
