package fr.gabinsimond.waterline.mc.client.dress;

import java.util.Map;

/**
 * Rhabille une image d'interface du jeu : drap vert, bois clair, cases de cale, laiton.
 *
 * <p>Les images de Minecraft ne peuvent pas être copiées dans ce dépôt, même recolorées. On part donc
 * de celles que le joueur a déjà, au chargement : le gris du jeu est toujours fait des mêmes teintes, et
 * chacune a un rôle (fond, case, ombre, reflet). Tout ce qui a une vraie couleur reste tel quel.
 *
 * <p>Aucune classe de Minecraft ici : des tableaux de pixels ARGB, pour que cela se teste seul.
 */
final class Dresser {

    /** Côté, en pixels, de la planche de matières {@code habillage.png}. */
    static final int SHEET = 256;

    static final int INK = 0xFF1A1008;
    private static final int DARK_CLOTH = 0xFF10271D;
    private static final int SEAM = 0xFF0C1A13;

    /** Les gris du jeu, et le bois qui les remplace, du plus sombre au plus clair. */
    private static final int[][] WOOD = {
        {0, 0x1A1008}, {44, 0x3A2614}, {117, 0x8F6238}, {198, 0xC99A60}, {255, 0xF2D79A}};

    /** Un panneau : son coin et sa taille dans l'image. */
    record Panel(int x, int y, int width, int height) {

        boolean holds(int px, int py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    /** Les curseurs de défilement : du bois, sinon ils se perdent sur le drap. */
    private static final Map<String, Panel> KNOBS = Map.of(
        "container/creative_inventory/tabs", new Panel(232, 0, 24, 15),
        "container/loom", new Panel(232, 0, 24, 15),
        "container/stonecutter", new Panel(176, 0, 24, 15),
        "container/villager2", new Panel(0, 199, 12, 27));

    /** Les panneaux qui n'ont pas la taille courante des coffres et des établis. */
    private static final Map<String, Panel> PANELS = Map.of(
        "container/generic_54", new Panel(0, 0, 176, 222),
        "container/hopper", new Panel(0, 0, 176, 133),
        "container/shulker_box", new Panel(0, 0, 176, 167),
        "container/beacon", new Panel(0, 0, 230, 219),
        "container/villager2", new Panel(0, 0, 276, 166),
        "recipe_book", new Panel(1, 1, 147, 166),
        "advancements/window", new Panel(0, 0, 252, 140),
        "demo_background", new Panel(0, 0, 248, 166));
    private static final Panel USUAL = new Panel(0, 0, 176, 166);
    private static final Panel CREATIVE = new Panel(0, 0, 195, 136);

    private final int[] sheet;

    /** @param sheet les pixels ARGB de {@code habillage.png} */
    Dresser(int[] sheet) {
        this.sheet = sheet;
    }

    /**
     * @param name   chemin sous {@code textures/gui/}, sans extension
     * @param pixels pixels ARGB de l'image du jeu, modifiés sur place
     */
    void dress(String name, int[] pixels, int width) {
        switch (name) {
            case "widgets" -> widgets(pixels, width);
            case "icons" -> brass(pixels, width);
            // Le jeu assombrit lui-même le premier, pas le second.
            case "options_background" -> hull(pixels, width, 1);
            case "light_dirt_background" -> hull(pixels, width, 0.3f);
            case "slider", "checkbox", "recipe_button", "accessibility", "report_button" ->
                wood(pixels, 0, pixels.length, 1);
            // Déjà brun, mais très sombre : trois fois plus clair, il tombe dans le bois.
            case "tab_button" -> wood(pixels, 0, pixels.length, 3);
            default -> container(name, pixels, width);
        }
    }

    // ------------------------------------------------------------------ coffres, fours, inventaires

    private void container(String name, int[] pixels, int width) {
        int hollow = name.equals("recipe_book") ? DARK_CLOTH : INK;
        Panel knob = KNOBS.get(name);
        for (int i = 0; i < pixels.length; i++) {
            if (knob != null && knob.holds(i % width, i / width)) {
                wood(pixels, i, i + 1, 1);
                continue;
            }
            pixels[i] = fabric(pixels[i], i % width, i / width, hollow);
        }
        Panel panel = panel(name);
        if (panel != null) {
            frame(pixels, width, panel);
        }
        if (name.equals("container/inventory")) {
            porthole(pixels, width, 26, 8, 49, 70);
        } else if (name.equals("container/creative_inventory/tab_inventory")) {
            porthole(pixels, width, 73, 6, 32, 43);
        }
    }

    static Panel panel(String name) {
        if (name.startsWith("container/creative_inventory/tab_")) {
            return CREATIVE;
        }
        return switch (name) {
            case "container/creative_inventory/tabs", "container/stats_icons",
                "container/gamemode_switcher", "advancements/tabs", "advancements/widgets", "toasts",
                "social_interactions" -> null;
            default -> PANELS.getOrDefault(name, USUAL);
        };
    }

    private int fabric(int argb, int x, int y, int hollow) {
        int alpha = argb >>> 24;
        int r = argb >> 16 & 255;
        int g = argb >> 8 & 255;
        int b = argb & 255;
        if (alpha == 0) {
            return argb;
        }
        if (hovered(r, g, b)) {
            return alpha << 24 | plank(Math.min(255, r + 60));
        }
        if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 6 || alpha < 255) {
            return argb;
        }
        return switch (r) {
            case 0xC6 -> tile(64, 110, x, y);
            case 0x8B -> tile(192, 110, x, y);
            case 0x37 -> hollow;
            case 0x00 -> INK;
            case 0x55 -> 0xFF3A2814;
            case 0x20, 0x21 -> DARK_CLOTH;
            case 0xDE -> 0xFFE6D4A8;
            case 0xFF -> 0xFFB98D55;
            default -> 0xFF000000 | plank(r);
        };
    }

    /** Quatre planches et un cordage à chaque coin. Rien du jeu ne commence à moins de six pixels du bord. */
    private void frame(int[] pixels, int width, Panel panel) {
        for (int y = 0; y < panel.height; y++) {
            for (int x = 0; x < panel.width; x++) {
                int fromSide = Math.min(x, panel.width - 1 - x);
                int fromEnd = Math.min(y, panel.height - 1 - y);
                int depth = Math.min(fromSide, fromEnd);
                int at = (panel.y + y) * width + panel.x + x;
                if (fromSide < 7 && fromEnd < 7) {
                    boolean rope = fromSide >= 1 && fromSide <= 5 && fromEnd >= 1 && fromEnd <= 5;
                    pixels[at] = rope ? tile(64, 174, fromSide - 1, fromEnd - 1) : INK;
                } else if (depth == 0) {
                    pixels[at] = INK;
                } else if (depth <= 3) {
                    int colour = fromEnd <= fromSide ? tile(128, 110, x, y) : tile(128, 110, y, x);
                    pixels[at] = scale(colour, depth == 1 ? 1.15f : depth == 3 ? 0.75f : 1f);
                } else if (depth == 4) {
                    pixels[at] = SEAM;
                }
            }
        }
    }

    /** Derrière le personnage, un ciel du soir au-dessus de la mer, au lieu d'un trou noir. */
    private static void porthole(int[] pixels, int width, int left, int top, int w, int h) {
        int horizon = h * 2 / 3;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int colour;
                if (y < horizon) {
                    int band = y * 8 / horizon;
                    colour = mix(0x1D3447, 0xC98A5C, band / 7f);
                } else {
                    boolean glint = y % 3 == 0 && (x / 3 * 31 + y * 17) % 7 == 0;
                    colour = glint ? 0x8E7258 : mix(0x2C4A5A, 0x122430, (y - horizon) / (float) (h - horizon));
                }
                pixels[(top + y) * width + left + x] = 0xFF000000 | colour;
            }
        }
    }

    // ------------------------------------------------------------------ boutons, barres et fonds

    private void widgets(int[] pixels, int width) {
        copy(pixels, width, 0, 60, 182, 22, 0, 0);
        copy(pixels, width, 0, 82, 24, 24, 0, 22);
        copy(pixels, width, 24, 83, 22, 22, 24, 23);
        copy(pixels, width, 24, 83, 22, 22, 60, 23);
        copy(pixels, width, 0, 0, 200, 60, 0, 46);
        wood(pixels, 106 * width, 206 * width, 1);
    }

    /** La barre d'expérience, de laiton plutôt que verte. */
    private static void brass(int[] pixels, int width) {
        for (int y = 64; y < 74; y++) {
            for (int x = 0; x < 182; x++) {
                int argb = pixels[y * width + x];
                int g = argb >> 8 & 255;
                if (g > (argb >> 16 & 255) && g > (argb & 255)) {
                    pixels[y * width + x] = argb & 0xFF000000 | g << 16 | g * 3 / 4 << 8 | g / 3;
                }
            }
        }
    }

    private void hull(int[] pixels, int width, float light) {
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = scale(tile(72, 174, i % width % 16, i / width % 16), light);
        }
    }

    /** Les gris deviennent du bois ; les vraies couleurs ne changent pas, sauf si on éclaircit. */
    private static void wood(int[] pixels, int from, int to, int brighter) {
        for (int i = from; i < Math.min(to, pixels.length); i++) {
            int argb = pixels[i];
            int r = argb >> 16 & 255;
            int g = argb >> 8 & 255;
            int b = argb & 255;
            boolean grey = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 12;
            if (argb >>> 24 != 0 && hovered(r, g, b)) {
                pixels[i] = argb & 0xFF000000 | plank(Math.min(255, r + 60));
            } else if (argb >>> 24 != 0 && (grey || brighter > 1)) {
                pixels[i] = argb & 0xFF000000 | plank(Math.min(255, (r + g + b) / 3 * brighter));
            }
        }
    }

    /** Le bleu pâle dont le jeu marque ce que la souris survole. */
    private static boolean hovered(int r, int g, int b) {
        return Math.abs(r - g) <= 12 && b - r >= 25 && b - r <= 75 && r > 50;
    }

    private void copy(int[] pixels, int width, int fromX, int fromY, int w, int h, int toX, int toY) {
        for (int y = 0; y < h; y++) {
            System.arraycopy(sheet, (fromY + y) * SHEET + fromX, pixels, (toY + y) * width + toX, w);
        }
    }

    // ------------------------------------------------------------------ couleurs

    private int tile(int left, int top, int x, int y) {
        return sheet[(top + y % 64) * SHEET + left + x % 64];
    }

    static int plank(int grey) {
        for (int i = 1; i < WOOD.length; i++) {
            if (grey <= WOOD[i][0]) {
                return mix(WOOD[i - 1][1], WOOD[i][1],
                    (grey - WOOD[i - 1][0]) / (float) (WOOD[i][0] - WOOD[i - 1][0]));
            }
        }
        return WOOD[WOOD.length - 1][1];
    }

    private static int mix(int from, int to, float share) {
        int colour = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = from >> shift & 255;
            int b = to >> shift & 255;
            colour |= Math.round(a + (b - a) * share) << shift;
        }
        return colour;
    }

    private static int scale(int argb, float by) {
        int colour = argb & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            colour |= Math.min(255, Math.round((argb >> shift & 255) * by)) << shift;
        }
        return colour;
    }
}
