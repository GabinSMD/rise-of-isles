package fr.gabinsimond.waterline.mc.client.dress;

/**
 * Les couleurs de toutes nos interfaces, et de celles du jeu que nous repeignons.
 *
 * <p>Le joueur choisit le fond ({@link Tint}) : les creux, les bords et les textes discrets s'en déduisent.
 * L'or et la toile ne changent pas. Aucune classe de Minecraft ici, pour que cela se teste seul.
 */
public final class Palette {

    /** La toile des voiles : tous les textes. */
    public static final int SAIL = 0xFFF6ECD9;
    /** Ce qui compte : prix, récompenses, bouton principal. */
    public static final int GOLD = 0xFFF2BE5C;
    /** Le même, sous la souris, puis en rebord de bouton. */
    static final int GLOW = 0xFFFFD88A;
    static final int BRASS = 0xFFB07F2C;
    /** Le texte sur l'or et sur la toile. */
    public static final int BARK = 0xFF24160A;
    public static final int GREEN = 0xFF8FDC78;
    public static final int CORAL = 0xFFFF9A6B;
    public static final int SEA = 0xFF8CC4F2;

    /** Notre ton pour chacun des 256 gris du jeu. */
    private static final int[] TONES = new int[256];

    private static Tint worn;
    private static int shade;
    private static int night;
    private static int hollow;
    private static int deep;
    private static int edge;
    private static int rim;
    private static int stone;
    private static int faint;
    private static int mist;

    static {
        wear(Tint.GOUDRON);
    }

    private Palette() {}

    static void wear(Tint tint) {
        worn = tint;
        shade = dim(.42f);
        night = dim(.55f);
        hollow = dim(.66f);
        deep = lift(.03f);
        edge = lift(.15f);
        rim = lift(.24f);
        stone = lift(.39f);
        faint = lift(.48f);
        mist = lift(.74f);
        ramp(0, shade, 44, deep);
        ramp(44, deep, 117, edge);
        ramp(117, edge, 198, stone);
        ramp(198, stone, 255, SAIL);
    }

    private static void ramp(int from, int dark, int to, int light) {
        for (int grey = from; grey <= to; grey++) {
            TONES[grey] = mix(dark, light, (grey - from) / (float) (to - from)) & 0xFFFFFF;
        }
    }

    /** Ce que devient un gris du jeu, sans transparence. */
    static int tone(int grey) {
        return TONES[grey];
    }

    static Tint worn() {
        return worn;
    }

    /** Le fond des cartes, puis ce qui s'en déduit, du plus sombre au plus clair. */
    public static int ground() {
        return worn.ground;
    }

    public static int shade() {
        return shade;
    }

    static int night() {
        return night;
    }

    public static int hollow() {
        return hollow;
    }

    static int deep() {
        return deep;
    }

    public static int edge() {
        return edge;
    }

    public static int rim() {
        return rim;
    }

    public static int stone() {
        return stone;
    }

    public static int faint() {
        return faint;
    }

    public static int mist() {
        return mist;
    }

    /**
     * Les couleurs que le jeu donne aux messages, trop vives pour nos cartes : chacune a la sienne chez nous. Le violet des
     * objets rares reste, comme toute couleur choisie au ton près.
     */
    static int message(int rgb) {
        return switch (rgb) {
            case 0xFFFFFF -> SAIL & 0xFFFFFF;
            case 0xFFAA00 -> GOLD & 0xFFFFFF;
            case 0xFFFF55 -> GLOW & 0xFFFFFF;
            case 0xFF5555, 0xAA0000 -> CORAL & 0xFFFFFF;
            case 0x55FF55, 0x00AA00 -> GREEN & 0xFFFFFF;
            case 0x55FFFF, 0x00AAAA, 0x5555FF, 0x0000AA -> SEA & 0xFFFFFF;
            case 0xAAAAAA -> mist & 0xFFFFFF;
            case 0x555555 -> faint & 0xFFFFFF;
            default -> rgb;
        };
    }

    /** Cette couleur, plus ou moins transparente. */
    public static int glass(int alpha, int colour) {
        return alpha << 24 | colour & 0xFFFFFF;
    }

    private static int dim(float share) {
        return mix(0, worn.ground, share);
    }

    private static int lift(float share) {
        return mix(worn.ground, SAIL, share);
    }

    /** Une couleur opaque entre deux autres. */
    static int mix(int from, int to, float share) {
        int colour = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 255;
            int b = to >> shift & 255;
            colour = colour << 8 | Math.round(a + (b - a) * share);
        }
        return colour;
    }
}
