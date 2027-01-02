package fr.gabinsimond.waterline.mc.client.dress;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Choisir une autre couleur ne doit jamais rendre un texte illisible. */
class PaletteTest {

    @AfterEach
    void backToTheFirst() {
        Palette.wear(Tint.GOUDRON);
    }

    private static double light(int argb) {
        double sum = 0;
        double[] weights = {.2126, .7152, .0722};
        for (int i = 0; i < 3; i++) {
            double part = (argb >> 16 - 8 * i & 255) / 255.;
            sum += weights[i] * (part <= .04045 ? part / 12.92 : Math.pow((part + .055) / 1.055, 2.4));
        }
        return sum;
    }

    private static double contrast(int one, int other) {
        double a = light(one) + .05;
        double b = light(other) + .05;
        return Math.max(a, b) / Math.min(a, b);
    }

    /** 4,5 est le seuil des règles d'accessibilité du web pour un texte courant. */
    @ParameterizedTest
    @EnumSource
    void everyTextReadsOnTheCards(Tint tint) {
        Palette.wear(tint);
        // Sous le verre d'une carte, le pire décor : un ciel blanc, assombri à moitié.
        int card = Palette.mix(0xFFB0B0B0, Palette.ground(), 0xE0 / 255f);
        for (int text : new int[] {Palette.SAIL, Palette.mist(), Palette.GOLD, Palette.GREEN, Palette.CORAL,
            Palette.SEA}) {
            assertTrue(contrast(text, card) >= 4.5, Integer.toHexString(text) + " : " + contrast(text, card));
        }
        for (int vivid : new int[] {0xFFFFFF, 0xFFAA00, 0xFFFF55, 0xFF5555, 0xAA0000, 0x55FF55, 0x00AA00, 0x55FFFF, 0x00AAAA,
            0x5555FF, 0x0000AA, 0xAAAAAA}) {
            int text = 0xFF000000 | Palette.message(vivid);
            assertTrue(contrast(text, card) >= 4.5, "message " + Integer.toHexString(vivid));
        }
        assertTrue(contrast(Palette.BARK, Palette.GOLD) >= 4.5);
        assertTrue(contrast(Palette.BARK, Palette.SAIL) >= 4.5);
    }
}
