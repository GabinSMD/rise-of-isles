package fr.gabinsimond.waterline.mc.client.dress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LookFontsTest {

    private static final String FOLDER = "/assets/waterline/font/";
    private static final String FRENCH = "ÀÂÇÉÈÊËÎÏÔŒÙÛÜàâæçéèêëîïôœùûüÿ«»’“”…–·×°€0123456789";

    @ParameterizedTest
    @ValueSource(strings = {"hanken_grotesk", "hanken_grotesk_bold", "grenze_gotisch"})
    void writesFrench(String file) throws Exception {
        try (InputStream in = getClass().getResourceAsStream(FOLDER + file + ".ttf")) {
            assertEquals(-1, Font.createFont(Font.TRUETYPE_FONT, in).canDisplayUpTo(FRENCH));
        }
    }

    /** Une échelle sans sa police afficherait des carrés. */
    @ParameterizedTest
    @ValueSource(strings = {"text", "strong", "head"})
    void hasOneFontPerScale(String family) throws Exception {
        for (int scale = 1; scale <= 8; scale++) {
            try (InputStream in = getClass().getResourceAsStream(FOLDER + family + "_" + scale + ".json")) {
                String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(json.contains("\"oversample\": " + scale + ".0"), json);
            }
        }
    }
}
