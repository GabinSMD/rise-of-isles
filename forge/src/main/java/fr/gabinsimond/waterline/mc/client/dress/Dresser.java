package fr.gabinsimond.waterline.mc.client.dress;

import java.util.Arrays;
import java.util.Map;

/**
 * Rhabille une image d'interface du jeu aux couleurs de {@link Look}.
 *
 * <p>Les images de Minecraft ne peuvent pas être copiées dans ce dépôt, même recolorées. On part donc
 * de celles que le joueur a déjà, au chargement : le gris du jeu est toujours fait des mêmes teintes, et
 * chacune a un rôle (fond, case, ombre, reflet). Tout ce qui a une vraie couleur reste tel quel.
 *
 * <p>Aucune classe de Minecraft ici : des tableaux de pixels ARGB, pour que cela se teste seul.
 */
final class Dresser {

    /** Les coins arrondis, en marches d'un pixel du jeu : de combien rentre chaque ligne. */
    static final int[] SMALL = {2, 1};
    static final int[] LARGE = {3, 1, 1};

    /** Un bouton éteint, prêt, sous la souris : le verre de {@link LookButton}, déjà mélangé. */
    private static int[] buttons() {
        return new int[] {Palette.glass(0xD8, Palette.deep()), Palette.glass(0xE8, Palette.edge()),
            Palette.glass(0xF0, Palette.rim())};
    }

    /** Un panneau : son coin et sa taille dans l'image. */
    record Panel(int x, int y, int width, int height) {

        boolean holds(int px, int py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    /** Les curseurs de défilement : plus clairs, sinon ils se perdent sur le fond. */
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

    /**
     * @param name   chemin sous {@code textures/gui/}, sans extension
     * @param pixels pixels ARGB de l'image du jeu, modifiés sur place
     */
    static void dress(String name, int[] pixels, int width) {
        switch (name) {
            case "widgets" -> widgets(pixels, width);
            case "icons" -> brass(pixels, width);
            case "toasts" -> toasts(pixels, width);
            // Le jeu assombrit lui-même le premier, huit fois ; pas le second.
            case "options_background" -> Arrays.fill(pixels, eightfold(Palette.hollow()));
            case "light_dirt_background" -> Arrays.fill(pixels, Palette.hollow());
            case "slider", "checkbox", "recipe_button", "accessibility", "report_button" ->
                tones(pixels, 0, pixels.length, 1);
            // Déjà brun, mais très sombre : trois fois plus clair, il rejoint les autres.
            case "tab_button" -> tones(pixels, 0, pixels.length, 3);
            default -> container(name, pixels, width);
        }
    }

    // ------------------------------------------------------------------ coffres, fours, inventaires

    private static void container(String name, int[] pixels, int width) {
        Panel knob = KNOBS.get(name);
        for (int i = 0; i < pixels.length; i++) {
            if (knob != null && knob.holds(i % width, i / width)) {
                tones(pixels, i, i + 1, 1);
                continue;
            }
            pixels[i] = glass(pixels[i]);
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

    private static int glass(int argb) {
        int alpha = argb >>> 24;
        int r = argb >> 16 & 255;
        int g = argb >> 8 & 255;
        int b = argb & 255;
        if (alpha == 0) {
            return argb;
        }
        if (hovered(r, g, b)) {
            return alpha << 24 | Palette.tone(Math.min(255, r + 60));
        }
        if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 6 || alpha < 255) {
            return argb;
        }
        return switch (r) {
            case 0xC6 -> Palette.deep();
            case 0x8B -> Palette.hollow();
            case 0x37, 0x00 -> Palette.shade();
            case 0x55 -> 0xFF000000 | Palette.ground();
            case 0x20, 0x21 -> 0xFF000000 | Palette.ground();
            case 0xFF -> Palette.edge();
            default -> 0xFF000000 | Palette.tone(r);
        };
    }

    /** Le relief gris du bord disparaît : une carte unie, un liseré en haut, des coins en marches d'un pixel. */
    private static void frame(int[] pixels, int width, Panel panel) {
        for (int y = 0; y < panel.height; y++) {
            for (int x = 0; x < panel.width; x++) {
                int fromSide = Math.min(x, panel.width - 1 - x);
                int fromEnd = Math.min(y, panel.height - 1 - y);
                int at = (panel.y + y) * width + panel.x + x;
                if (fromEnd < LARGE.length && fromSide < LARGE[fromEnd]) {
                    pixels[at] = 0;
                } else if (y == 0) {
                    pixels[at] = Palette.edge();
                } else if (Math.min(fromSide, fromEnd) <= 3) {
                    pixels[at] = Palette.deep();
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
                    colour = Palette.mix(0x1D3447, 0xC98A5C, band / 7f);
                } else {
                    boolean glint = y % 3 == 0 && (x / 3 * 31 + y * 17) % 7 == 0;
                    colour = glint ? 0x8E7258 : Palette.mix(0x2C4A5A, 0x122430, (y - horizon) / (float) (h - horizon));
                }
                pixels[(top + y) * width + left + x] = 0xFF000000 | colour;
            }
        }
    }

    // ------------------------------------------------------------------ boutons, barres et fonds

    private static void widgets(int[] pixels, int width) {
        pill(pixels, width, 0, 0, 182, 22, Palette.glass(0xC8, Palette.ground()));
        for (int i = 0; i < 9; i++) {
            slot(pixels, width, 2 + 20 * i, 2);
        }
        clear(pixels, width, 0, 22, 82, 24);
        pill(pixels, width, 0, 22, 24, 22, Palette.GOLD);
        clear(pixels, width, 2, 24, 20, 18);
        for (int x : new int[] {24, 60}) { // la seconde main, à gauche ou à droite
            pill(pixels, width, x, 23, 22, 22, Palette.glass(0xC8, Palette.ground()));
            slot(pixels, width, x + 2, 25);
        }
        for (int state = 0; state < 3; state++) {
            pill(pixels, width, 0, 46 + 20 * state, 200, 20, buttons()[state]);
        }
        tones(pixels, 106 * width, 206 * width, 1);
    }

    private static void slot(int[] pixels, int width, int left, int top) {
        for (int y = 0; y < 18; y++) {
            for (int x = 0; x < 18; x++) {
                boolean dark = x == 0 || y == 0;
                pixels[(top + y) * width + left + x] = dark ? Palette.glass(0xE0, Palette.shade())
                    : x == 17 || y == 17 ? Palette.glass(0xD0, Palette.edge()) : Palette.glass(0xD0, Palette.hollow());
            }
        }
    }

    private static void clear(int[] pixels, int width, int left, int top, int w, int h) {
        for (int y = top; y < top + h; y++) {
            Arrays.fill(pixels, y * width + left, y * width + left + w, 0);
        }
    }

    private static void pill(int[] pixels, int width, int left, int top, int w, int h, int colour) {
        clear(pixels, width, left, top, w, h);
        for (int y = 0; y < h; y++) {
            int fromEnd = Math.min(y, h - 1 - y);
            int in = fromEnd < SMALL.length ? SMALL[fromEnd] : 0;
            int row = (top + y) * width + left;
            Arrays.fill(pixels, row + in, row + w - in, colour);
        }
    }

    /** Les bulles du coin : quatre fonds de 160 sur 32, dont deux clairs, deviennent la même carte. */
    private static void toasts(int[] pixels, int width) {
        tones(pixels, 0, pixels.length, 1);
        for (int y = 0; y < 128; y += 32) {
            pill(pixels, width, 0, y, 160, 32, Palette.glass(0xF0, Palette.ground()));
            Arrays.fill(pixels, y * width + 2, y * width + 158, Palette.edge());
        }
    }

    /** La barre d'expérience, dorée plutôt que verte. */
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

    /** Les gris deviennent les nôtres ; les vraies couleurs ne changent pas, sauf si on éclaircit. */
    private static void tones(int[] pixels, int from, int to, int brighter) {
        for (int i = from; i < Math.min(to, pixels.length); i++) {
            int argb = pixels[i];
            int r = argb >> 16 & 255;
            int g = argb >> 8 & 255;
            int b = argb & 255;
            boolean grey = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 12;
            if (argb >>> 24 != 0 && hovered(r, g, b)) {
                pixels[i] = argb & 0xFF000000 | Palette.tone(Math.min(255, r + 60));
            } else if (argb >>> 24 != 0 && (grey || brighter > 1)) {
                pixels[i] = argb & 0xFF000000 | Palette.tone(Math.min(255, (r + g + b) / 3 * brighter));
            }
        }
    }

    /** Le bleu pâle dont le jeu marque ce que la souris survole. */
    private static boolean hovered(int r, int g, int b) {
        return Math.abs(r - g) <= 12 && b - r >= 25 && b - r <= 75 && r > 50;
    }

    // ------------------------------------------------------------------ couleurs

    private static int eightfold(int argb) {
        int colour = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            colour = colour << 8 | Math.min(255, (argb >> shift & 255) * 8);
        }
        return colour;
    }
}
