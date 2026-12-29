package fr.gabinsimond.waterline.core.world.grove;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** Un arbre ou un rocher en cases, autour de son pied : {@code y} vaut 0 juste au-dessus du sol. */
public final class Plant {

    /** Minecraft ne laisse écrire que dans les tronçons voisins de celui qu'il plante. */
    public static final int REACH = 15;

    public record Cell(int x, int y, int z) {}

    private final Map<Cell, Part> cells = new LinkedHashMap<>();
    private final Random random;

    Plant(Random random) {
        this.random = random;
    }

    public Map<Cell, Part> cells() {
        return cells;
    }

    /** Le bois passe avant les feuilles ; ce qui dépasse la portée est perdu. */
    void put(int x, int y, int z, Part part) {
        if (Math.abs(x) > REACH || Math.abs(z) > REACH) {
            return;
        }
        Cell cell = new Cell(x, y, z);
        if (part.trunk() || part == Part.FEUILLES && cells.get(cell) == Part.OMBRE) {
            cells.put(cell, part);
        } else {
            cells.putIfAbsent(cell, part);
        }
    }

    private static int round(double value) {
        return (int) Math.floor(value + 0.5);
    }

    /** Une branche droite, son fil dans le sens où elle va. */
    void limb(double x, double y, double z, double toX, double toY, double toZ) {
        double dx = toX - x;
        double dy = toY - y;
        double dz = toZ - z;
        Part part = Math.abs(dy) >= Math.max(Math.abs(dx), Math.abs(dz)) ? Part.TRONC_Y
            : Math.abs(dx) >= Math.abs(dz) ? Part.TRONC_X : Part.TRONC_Z;
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dy), Math.max(Math.abs(dx), Math.abs(dz)))));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            put(round(x + dx * t), round(y + dy * t), round(z + dz * t), part);
        }
    }

    /**
     * Un tronc qui se penche de plus en plus.
     *
     * @return le décalage de sa cime, en x puis en z
     */
    double[] lean(int height, double angle, double reach, double power) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        int beforeX = 0;
        int beforeZ = 0;
        for (int y = 0; y <= height; y++) {
            double off = reach * Math.pow((double) y / height, power);
            int x = round(cos * off);
            int z = round(sin * off);
            if (x != beforeX || z != beforeZ) {
                put(beforeX, y, beforeZ, Part.TRONC_Y); // le coude reste d'un seul tenant
                put(x, y, beforeZ, Part.TRONC_Y);
            }
            put(x, y, z, Part.TRONC_Y);
            beforeX = x;
            beforeZ = z;
        }
        return new double[] {cos * reach, sin * reach};
    }

    /** Un tronc épais, un peu plus large au pied. */
    void bole(int height, double foot, double top) {
        for (int y = 0; y <= height; y++) {
            double radius = top + (foot - top) * Math.pow(1 - (double) y / height, 2);
            int wide = (int) Math.ceil(radius);
            for (int x = -wide; x <= wide; x++) {
                for (int z = -wide; z <= wide; z++) {
                    if (x * x + z * z <= radius * radius) {
                        put(x, y, z, y == 0 ? Part.ECORCE : Part.TRONC_Y);
                    }
                }
            }
        }
    }

    /** Des contreforts qui s'éloignent du pied en s'abaissant. */
    void buttresses(int count, int length, double tall, double turn) {
        for (int i = 0; i < count; i++) {
            double angle = turn + i * 2 * Math.PI / count;
            for (double d = 1; d <= length; d += 0.5) {
                int x = round(Math.cos(angle) * d);
                int z = round(Math.sin(angle) * d);
                int top = round(tall * Math.pow(1 - d / (length + 1), 1.4));
                for (int y = 0; y <= top; y++) {
                    put(x, y, z, Part.ECORCE);
                }
            }
        }
    }

    /**
     * Une branche qui part à plat puis se redresse. Épaisse, elle s'affine en route.
     *
     * @return son bout, en x, y, z
     */
    double[] bough(double x, double y, double z, double way, double length, double rise, double thick) {
        double bend = (random.nextDouble() - 0.5) * 0.7;
        int steps = Math.max(2, (int) Math.ceil(length + Math.abs(rise)) * 2);
        double beforeX = x;
        double beforeY = y;
        double beforeZ = z;
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            double angle = way + bend * t;
            double toX = x + Math.cos(angle) * length * t;
            double toY = y + rise * Math.pow(t, 1.6);
            double toZ = z + Math.sin(angle) * length * t;
            limb(beforeX, beforeY, beforeZ, toX, toY, toZ);
            if (t < thick) {
                limb(beforeX, beforeY - 1, beforeZ, toX, toY - 1, toZ);
            }
            beforeX = toX;
            beforeY = toY;
            beforeZ = toZ;
        }
        return new double[] {beforeX, beforeY, beforeZ};
    }

    /** Des racines qui rampent autour du pied et s'abaissent vers la terre. */
    void roots(int count, double foot, double length, double tall) {
        double first = random.nextDouble() * 2 * Math.PI;
        for (int i = 0; i < count; i++) {
            double angle = first + (i + random.nextDouble() * 0.5) * 2 * Math.PI / count;
            double bend = (random.nextDouble() - 0.5) * 0.16;
            double far = length * (0.6 + 0.6 * random.nextDouble());
            double x = Math.cos(angle) * foot;
            double z = Math.sin(angle) * foot;
            for (double d = 0; d <= far; d += 0.5) {
                int top = round(tall * Math.pow(1 - d / (far + 0.5), 2.6) - 0.3);
                for (int y = 0; y <= Math.max(0, top); y++) {
                    put(round(x), y, round(z), Part.ECORCE);
                }
                x += Math.cos(angle) * 0.5;
                z += Math.sin(angle) * 0.5;
                angle += bend;
            }
        }
    }

    /**
     * Un nuage de feuilles : bombé dessus, creux dessous, avec des bosses. Plusieurs côte à côte laissent passer le jour.
     */
    void cloud(double cx, double cy, double cz, double wide, double tall) {
        dome(cx, cy, cz, wide, tall);
        int bumps = (int) Math.round(wide);
        double first = random.nextDouble() * 2 * Math.PI;
        for (int i = 0; i < bumps; i++) {
            double angle = first + i * 2 * Math.PI / bumps;
            double off = wide * (0.55 + 0.25 * random.nextDouble());
            double size = 0.4 + 0.22 * random.nextDouble();
            dome(cx + Math.cos(angle) * off, cy + tall * (0.7 * random.nextDouble() - 0.35), cz + Math.sin(angle) * off,
                wide * size, Math.max(1, tall * size * 1.3));
            // Un rameau dans chaque bosse : sans lui, ses feuilles seraient trop loin du bois et tomberaient.
            if (wide > 2.2) {
                double y = tall < 1.6 ? cy - 0.6 : cy; // sous une galette, le bois ne doit pas percer
                limb(cx, y, cz, cx + Math.cos(angle) * off * 0.75, y, cz + Math.sin(angle) * off * 0.75);
            }
        }
        limb(cx, cy - 0.6, cz, cx, cy, cz);
    }

    private void dome(double cx, double cy, double cz, double wide, double tall) {
        double under = Math.max(0.6, tall * 0.45);
        for (int x = (int) Math.ceil(cx - wide); x <= cx + wide; x++) {
            for (int z = (int) Math.ceil(cz - wide); z <= cz + wide; z++) {
                double away = ((x - cx) * (x - cx) + (z - cz) * (z - cz)) / (wide * wide);
                for (int y = (int) Math.ceil(cy - under); y <= cy + tall; y++) {
                    double high = (y - cy) / (y > cy ? tall : under);
                    double out = away + high * high;
                    // Le dessous se creuse sous le milieu : on y voit les branches.
                    boolean hollow = y < cy && away < 0.3 && wide > 2.4;
                    if (out <= 1 && !hollow && (out < 0.7 || random.nextInt(4) > 0)) {
                        put(x, y, z, y < cy - 0.3 ? Part.OMBRE : Part.FEUILLES);
                    }
                }
            }
        }
    }

    /** Une boule de feuilles, au bord un peu mité. */
    void foliage(double cx, double cy, double cz, double wide, double tall) {
        blob(cx, cy, cz, wide, tall, 0.72, Part.FEUILLES);
    }

    void blob(double cx, double cy, double cz, double wide, double tall, double kept, Part part) {
        for (int x = (int) Math.ceil(cx - wide); x <= cx + wide; x++) {
            for (int y = (int) Math.ceil(cy - tall); y <= cy + tall; y++) {
                for (int z = (int) Math.ceil(cz - wide); z <= cz + wide; z++) {
                    double out = ((x - cx) * (x - cx) + (z - cz) * (z - cz)) / (wide * wide)
                        + (y - cy) * (y - cy) / (tall * tall);
                    if (out <= 1 && (out < 0.62 || random.nextDouble() < kept)) {
                        put(x, y, z, part);
                    }
                }
            }
        }
    }

    /** Une palme : elle monte un peu, puis retombe. */
    void frond(double cx, int cy, double cz, double angle, int length, double droop) {
        int x = round(cx);
        int y = cy;
        int z = round(cz);
        int left = 6; // plus loin du bois, la feuille tomberait
        for (int i = 1; i <= length; i++) {
            int nextX = round(cx + Math.cos(angle) * i);
            int nextZ = round(cz + Math.sin(angle) * i);
            int nextY = cy + round(0.8 * i - droop * i * i);
            // Une case à la fois, sinon une feuille en biais se croit loin du bois et tombe.
            while (x != nextX || z != nextZ || y != nextY) {
                if (left-- == 0) {
                    return;
                }
                if (y < nextY) {
                    y++;
                } else if (x != nextX && (Math.abs(nextX - x) >= Math.abs(nextZ - z) || z == nextZ)) {
                    x += Integer.signum(nextX - x);
                } else if (z != nextZ) {
                    z += Integer.signum(nextZ - z);
                } else {
                    y--;
                }
                put(x, y, z, Part.FEUILLES);
            }
        }
    }

    /** Un rideau de feuilles qui pend du bord d'une couronne. */
    void curtain(double cx, double cy, double cz, double wide, int strands, int longest) {
        for (int i = 0; i < strands; i++) {
            double angle = 2 * Math.PI * (i + random.nextDouble() * 0.6) / strands;
            double off = wide * (0.78 + 0.2 * random.nextDouble());
            int length = 2 + random.nextInt(longest - 1);
            for (int down = 0; down <= length; down++) {
                int y = round(cy) - down;
                if (y > 0) {
                    put(round(cx + Math.cos(angle) * off), y, round(cz + Math.sin(angle) * off), Part.FEUILLES);
                }
            }
        }
    }
}
