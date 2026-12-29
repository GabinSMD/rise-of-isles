package fr.gabinsimond.waterline.mc.client.sail;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Une voile d'un seul tenant, tendue sur les blocs qui la composent.
 *
 * <p>Les blocs disent où elle va et quel creux elle a ; ses bords et son fond sont lissés, puis le vent la gonfle.
 * Un bloc arraché laisse un trou, un bloc usé des accrocs. Tout se calcule quand un bloc change ; à chaque image,
 * il ne reste que l'ondulation.
 */
final class Canvas {

    /** Une étoffe après l'autre, pour toutes les voiles en vue : la carte graphique n'est dérangée que trois fois. */
    static final List<RenderType> LAYERS = List.of(RenderType.entityCutout(sheet("voile_claire")),
        RenderType.entityCutout(sheet("voile_noire")), RenderType.entityCutout(sheet("voile_crane")),
        RenderType.entityCutout(sheet("voile_sang")), RenderType.entityCutout(sheet("voile_nuit")),
        RenderType.entityCutout(sheet("voile_fantome")));
    private static final int PAINT = 2;

    /** La toile d'une livrée remplace les autres ; -1 sans livrée. */
    static int cloth(Reward livery) {
        return livery == null ? -1 : switch (livery) {
            case LIVREE_SANG -> 3;
            case LIVREE_NUIT -> 4;
            case LIVREE_FANTOME -> 5;
            default -> -1;
        };
    }

    /** Deux mailles par bloc : assez pour une courbe, assez peu pour une flotte. De loin, une seule. */
    private static final int MESH = 2;

    private static final float FAR = 36;

    /** Le temps de la hisser ou de l'affaler, en millisecondes. */
    private static final float TRAVEL = 2400;
    /** En dessous, il ne pend plus rien. */
    private static final float SHUT = 0.02f;

    /** Le crâne peint, en blocs. */
    private static final float EMBLEM = 5;
    /** Son image, marge vide comprise : une maille déborde toujours un peu du dessin. */
    private static final float SHEET = 8;
    /** Largeur d'une voile assez grande pour le porter. */
    private static final int GRAND = 11;

    final BlockPos origin;
    final BlockPos middle;
    private final boolean alongX;
    private final boolean hoisted;
    private final boolean black;
    private final int columns;
    private final int rows;
    /** Pour chaque nœud : le long de la voile, la hauteur, le creux, et sa liberté de bouger. */
    private final float[][] along;
    private final float[][] height;
    private final float[][] depth;
    private final float[][] free;
    /** Pour chaque maille : l'état de la toile, ou -1 où elle manque. */
    private final int[][] wear;
    /** Pour chaque maille : vrai si la toile y est noire. Un joueur peut mêler les deux. */
    private final boolean[][] dark;
    /** L'image en cours : le creux de chaque nœud, sa pente et son ombre. */
    private final float[][] out;
    private final float[][] slopeU;
    private final float[][] slopeV;
    private final Set<BlockPos> cells;
    /** La manœuvre en cours : d'où elle est partie, zéro repliée, un déployée, et quand. */
    private float from;
    private long since;
    /** Ce qui en pend à cette image. */
    private float open;
    private PoseStack.Pose pose;
    private Vector3f eye;
    private int coat = -1;
    private int step;
    private int light;
    /** De quel côté elle se creuse déjà ; zéro si elle est plate. */
    private final float lean;
    private final boolean emblem;
    private final float centre;
    private final float brow;
    /** Un toit ou un tas de toile, pas une voile : chaque bloc se dessine alors pour lui-même. Vide sinon. */
    private final Map<BlockPos, BlockState> heap;

    private static ResourceLocation sheet(String name) {
        return new ResourceLocation(Waterline.MOD_ID, "textures/entity/recompense/" + name + ".png");
    }

    /** @param filled vrai où un autre bloc, une vergue ou un mât, prend la place de la toile : elle passe devant */
    Canvas(Map<BlockPos, BlockState> cells, Predicate<BlockPos> filled) {
        this.cells = Set.copyOf(cells.keySet());
        int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        int[] high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        int night = 0;
        for (var one : cells.entrySet()) {
            int[] at = {one.getKey().getX(), one.getKey().getY(), one.getKey().getZ()};
            for (int i = 0; i < 3; i++) {
                low[i] = Math.min(low[i], at[i]);
                high[i] = Math.max(high[i], at[i]);
            }
            night += one.getValue().getValue(SailBlock.BLACK) ? 1 : 0;
        }
        origin = new BlockPos(low[0], low[1], low[2]);
        middle = new BlockPos((low[0] + high[0]) / 2, (low[1] + high[1]) / 2, (low[2] + high[2]) / 2);
        hoisted = cells.values().iterator().next().getValue(SailBlock.HOISTED);
        from = hoisted ? 1 : 0;
        black = night * 2 > cells.size();
        alongX = high[0] - low[0] >= high[2] - low[2];
        int wide = (alongX ? high[0] - low[0] : high[2] - low[2]) + 1;
        int tall = high[1] - low[1] + 1;

        float[][] sum = new float[wide][tall];
        int[][] count = new int[wide][tall];
        int[][] state = new int[wide][tall];
        boolean[][] tint = new boolean[wide][tall];
        for (var one : cells.entrySet()) {
            int u = alongX ? one.getKey().getX() - low[0] : one.getKey().getZ() - low[2];
            int v = one.getKey().getY() - low[1];
            sum[u][v] += (alongX ? one.getKey().getZ() - low[2] : one.getKey().getX() - low[0]) + 0.5f;
            int whole = one.getValue().getValue(SailBlock.INTEGRITY);
            tint[u][v] = one.getValue().getValue(SailBlock.BLACK);
            state[u][v] = count[u][v]++ == 0 ? whole : Math.min(state[u][v], whole);
        }
        int seen = 0;
        for (int[] column : count) {
            for (int here : column) {
                seen += here > 0 ? 1 : 0;
            }
        }
        heap = cells.size() > 2 * seen ? Map.copyOf(cells) : Map.of();
        float[][] hollow = spread(sum, count, wide, tall);
        float[] left = new float[tall];
        float[] right = new float[tall];
        for (int v = 0; v < tall; v++) {
            left[v] = wide;
            for (int u = 0; u < wide; u++) {
                if (count[u][v] > 0) {
                    left[v] = Math.min(left[v], u);
                    right[v] = Math.max(right[v], u + 1);
                }
            }
        }
        float[] foot = new float[wide];
        for (int u = 0; u < wide; u++) {
            while (foot[u] < tall - 1 && count[u][(int) foot[u]] == 0) {
                foot[u]++;
            }
        }
        smooth(left);
        smooth(right);
        smooth(foot);

        columns = wide * MESH;
        rows = tall * MESH;
        along = new float[columns + 1][rows + 1];
        height = new float[columns + 1][rows + 1];
        depth = new float[columns + 1][rows + 1];
        free = new float[columns + 1][rows + 1];
        for (int i = 0; i <= columns; i++) {
            float s = i / (float) columns;
            for (int j = 0; j <= rows; j++) {
                float t = j / (float) rows;
                float y = tall * (1 - t);
                float x = Mth.lerp(s, sample(left, y), sample(right, y));
                y = Mth.lerp(t, tall, sample(foot, x));
                x = Mth.lerp(s, sample(left, y), sample(right, y));
                along[i][j] = x;
                height[i][j] = y;
                depth[i][j] = sample(hollow, x, y);
                // Prise à la vergue en haut, aux écoutes en bas : le milieu et le pied sont libres.
                free[i][j] = Mth.sin((float) Math.PI * s) * Mth.sin((float) Math.PI * (0.08f + 0.72f * t));
            }
        }
        out = new float[columns + 1][rows + 1];
        slopeU = new float[columns + 1][rows + 1];
        slopeV = new float[columns + 1][rows + 1];
        dark = new boolean[columns][rows];
        wear = new int[columns][rows];
        for (int i = 0; i < columns; i++) {
            for (int j = 0; j < rows; j++) {
                int u = Mth.clamp((int) ((along[i][j] + along[i + 1][j + 1]) / 2), 0, wide - 1);
                int v = Mth.clamp((int) ((height[i][j] + height[i + 1][j + 1]) / 2), 0, tall - 1);
                wear[i][j] = count[u][v] > 0 ? wear(state[u][v])
                    : surrounded(count, u, v) && !crossed(filled, u, v, hollow[u][v] - 0.5f)
                        && !crossed(filled, u, v, hollow[u][v] + 0.5f) ? -1 : 0;
                dark[i][j] = count[u][v] > 0 ? tint[u][v] : black;
            }
        }
        float edge = (depth[0][rows / 2] + depth[columns][rows / 2]) / 2;
        float belly = depth[columns / 2][rows / 2] - edge;
        int backed = 0; // un mât juste derrière : elle se gonfle de l'autre côté, sans quoi il la traverserait
        for (BlockPos at : cells.keySet()) {
            BlockPos ahead = alongX ? at.south() : at.east();
            BlockPos behind = alongX ? at.north() : at.west();
            backed += (!cells.containsKey(ahead) && filled.test(ahead) ? 1 : 0)
                - (!cells.containsKey(behind) && filled.test(behind) ? 1 : 0);
        }
        lean = Math.abs(belly) >= 0.4f ? Math.signum(belly) : -Integer.signum(backed);
        emblem = black && wide >= GRAND && tall >= 6;
        centre = (along[0][rows / 2] + along[columns][rows / 2]) / 2;
        brow = height[columns / 2][0] - Math.max(0.6f, (height[columns / 2][0] - height[columns / 2][rows] - EMBLEM) / 2);
    }

    /** Neuve, usée ou déchirée : le rang de l'image, de haut en bas. */
    private static int wear(int integrity) {
        return integrity == 4 ? 0 : integrity >= 2 ? 1 : 2;
    }

    private boolean crossed(Predicate<BlockPos> filled, int u, int v, float d) {
        int deep = Mth.floor(d);
        return filled.test(alongX ? origin.offset(u, v, deep) : origin.offset(deep, v, u));
    }

    /** Vrai si de la toile l'entoure encore : c'est donc un trou, pas un bord. */
    private static boolean surrounded(int[][] count, int u, int v) {
        boolean before = false;
        boolean after = false;
        boolean below = false;
        boolean above = false;
        for (int i = 0; i < count.length; i++) {
            before |= i < u && count[i][v] > 0;
            after |= i > u && count[i][v] > 0;
        }
        for (int j = 0; j < count[u].length; j++) {
            below |= j < v && count[u][j] > 0;
            above |= j > v && count[u][j] > 0;
        }
        return before && after && below && above;
    }

    // ------------------------------------------------------------------ lisser

    /** Le creux partout, même où il n'y a pas de bloc : de proche en proche, puis adouci. */
    private static float[][] spread(float[][] sum, int[][] count, int wide, int tall) {
        float[][] known = new float[wide][tall];
        boolean[][] sure = new boolean[wide][tall];
        for (int u = 0; u < wide; u++) {
            for (int v = 0; v < tall; v++) {
                sure[u][v] = count[u][v] > 0;
                known[u][v] = sure[u][v] ? sum[u][v] / count[u][v] : 0;
            }
        }
        for (int pass = 0; pass < wide + tall + 3; pass++) {
            float[][] next = new float[wide][tall];
            boolean[][] reached = new boolean[wide][tall];
            boolean full = true;
            for (int u = 0; u < wide; u++) {
                for (int v = 0; v < tall; v++) {
                    float total = 0;
                    float weight = 0;
                    for (int a = -1; a <= 1; a++) {
                        for (int b = -1; b <= 1; b++) {
                            int x = u + a;
                            int y = v + b;
                            if (x >= 0 && y >= 0 && x < wide && y < tall && sure[x][y]) {
                                float share = (2 - Math.abs(a)) * (2 - Math.abs(b));
                                total += known[x][y] * share;
                                weight += share;
                            }
                        }
                    }
                    reached[u][v] = weight > 0;
                    full &= sure[u][v];
                    next[u][v] = weight > 0 ? total / weight : 0;
                }
            }
            known = next;
            sure = reached;
            if (full && pass > 1) {
                break;
            }
        }
        return known;
    }

    private static void smooth(float[] line) {
        for (int pass = 0; pass < 2; pass++) {
            float[] was = line.clone();
            for (int i = 1; i < line.length - 1; i++) {
                line[i] = (was[i - 1] + 2 * was[i] + was[i + 1]) / 4;
            }
        }
    }

    private static float sample(float[] line, float at) {
        float x = Mth.clamp(at - 0.5f, 0, line.length - 1);
        int i = Math.min((int) x, Math.max(0, line.length - 2));
        return line.length == 1 ? line[0] : Mth.lerp(x - i, line[i], line[i + 1]);
    }

    private static float sample(float[][] field, float x, float y) {
        float at = Mth.clamp(x - 0.5f, 0, field.length - 1);
        int i = Math.min((int) at, Math.max(0, field.length - 2));
        return field.length == 1 ? sample(field[0], y)
            : Mth.lerp(at - i, sample(field[i], y), sample(field[i + 1], y));
    }

    // ------------------------------------------------------------------ dessiner

    Set<BlockPos> cells() {
        return cells;
    }

    boolean hoisted() {
        return hoisted;
    }

    /** Déployée à combien, à cet instant. Elle part et arrive en douceur. */
    private float openness() {
        float done = Mth.clamp((Util.getMillis() - since) / TRAVEL, 0, 1);
        return Mth.lerp(done * done * (3 - 2 * done), from, hoisted ? 1 : 0);
    }

    /** Reprend la manœuvre là où en était la voile qu'elle remplace, au lieu de sauter d'un état à l'autre. */
    void follow(List<Canvas> before) {
        Canvas old = null;
        int most = 0;
        for (Canvas one : before) {
            int shared = 0;
            for (BlockPos at : cells) {
                shared += one.cells.contains(at) ? 1 : 0;
            }
            if (shared > most) {
                most = shared;
                old = one;
            }
        }
        if (old != null) {
            boolean same = old.hoisted == hoisted;
            from = same ? old.from : old.openness();
            since = same ? old.since : Util.getMillis();
        }
    }

    /** La hauteur d'un nœud : la toile se ramasse vers la vergue. */
    private float high(int i, int j) {
        return height[i][0] + (height[i][j] - height[i][0]) * open;
    }

    /**
     * La tend au vent pour l'image qui vient.
     *
     * @param pose  posée sur {@link #origin}
     * @param windX où va le vent apparent, dans le repère des blocs, et sa force de zéro à un
     * @param flap  ce qu'elle claque, de zéro à un en pleine tempête
     * @param coat  l'étoffe d'une livrée, ou -1
     * @param from  l'œil, avant {@code pose}
     */
    void trim(PoseStack.Pose pose, BlockAndTintGetter level, float time, float windX, float windZ, float flap, int coat,
              Vector3f from) {
        this.coat = coat;
        this.pose = pose;
        light = LevelRenderer.getLightColor(level, middle);
        open = openness();
        if (open <= SHUT || !heap.isEmpty()) {
            return;
        }
        float push = alongX ? windZ : windX;
        float side = lean != 0 ? lean : push < 0 ? -1 : 1;
        float swell = open * side * (0.2f + 0.8f * Math.min(1.3f, Math.abs(push))) * Math.min(1.5f, columns / (float) MESH * 0.12f);
        eye = new Matrix4f(pose.pose()).invertAffine().transformPosition(new Vector3f(from));
        step = eye.distance(middle.getX() - origin.getX(), middle.getY() - origin.getY(),
            middle.getZ() - origin.getZ()) > FAR ? MESH : 1;
        float phase = Math.floorMod(origin.asLong(), 61);
        float gather = 0.22f * Mth.sqrt(1 - open); // à demi serrée, elle fait des plis
        for (int i = 0; i <= columns; i += step) {
            for (int j = 0; j <= rows; j += step) {
                float x = along[i][j];
                float y = height[i][j];
                out[i][j] = depth[i][j] + (j == 0 ? 0 : (j / step) % 2 == 0 ? gather : -gather) + free[i][j] * (swell
                    + 0.10f * Mth.sin(x * 0.8f + y * 0.5f - time * 0.13f + phase)
                    + 0.05f * Mth.sin(x * 1.7f - y * 0.9f - time * 0.21f + phase)
                    + flap * 0.14f * Mth.sin(x * 1.3f + y * 0.9f - time * 0.95f + phase));
            }
        }
        for (int i = 0; i <= columns; i += step) {
            for (int j = 0; j <= rows; j += step) {
                int before = Math.max(0, i - step);
                int after = Math.min(columns, i + step);
                int up = Math.max(0, j - step);
                int down = Math.min(rows, j + step);
                slopeU[i][j] = (out[after][j] - out[before][j]) / Math.max(0.2f, along[after][j] - along[before][j]);
                slopeV[i][j] = (out[i][up] - out[i][down]) / Math.max(0.2f, high(i, up) - high(i, down));
            }
        }
    }

    void draw(int layer, VertexConsumer sink) {
        if (!heap.isEmpty()) {
            heap.forEach((at, state) -> {
                if (layer == plain(state.getValue(SailBlock.BLACK))) {
                    bale(sink, at, wear(state.getValue(SailBlock.INTEGRITY)));
                }
            });
            return;
        }
        if (open < 1 && layer == plain(black)) {
            roll(sink, Mth.sqrt(1 - open));
        }
        if (open <= SHUT) {
            return;
        }
        if (layer == PAINT && (!emblem || coat >= 0)) {
            return;
        }
        for (int i = 0; i < columns; i += step) {
            for (int j = 0; j < rows; j += step) {
                if (layer == PAINT ? (wear[i][j] == 0 || wear[i][j] == 1) && dark[i][j] && painted(i, j) && painted(i + step, j + step)
                        : wear[i][j] >= 0 && layer == plain(dark[i][j])) {
                    face(sink, i, j, layer == PAINT ? step * 0.03f : 0);
                }
            }
        }
    }

    private int plain(boolean night) {
        return coat >= 0 ? coat : night ? 1 : 0;
    }

    private boolean painted(int i, int j) {
        return Math.abs(along[i][j] - centre) <= EMBLEM / 2 + 1 && height[i][j] <= brow + 1
            && height[i][j] >= brow - EMBLEM - 1;
    }

    /** Une maille, du seul côté que l'on voit. */
    private void face(VertexConsumer sink, int i, int j, float lift) {
        float seenU = (alongX ? eye.x : eye.z) - along[i][j];
        float seenD = (alongX ? eye.z : eye.x) - out[i][j];
        boolean back = seenD - slopeU[i][j] * seenU - slopeV[i][j] * (eye.y - high(i, j)) < 0;
        int near = back != alongX ? i : i + step;
        int far = back != alongX ? i + step : i;
        point(sink, near, j, i, j, lift, back);
        point(sink, near, j + step, i, j, lift, back);
        point(sink, far, j + step, i, j, lift, back);
        point(sink, far, j, i, j, lift, back);
    }

    private void point(VertexConsumer sink, int i, int j, int cellI, int cellJ, float lift, boolean back) {
        float side = back ? -1 : 1;
        float size = Mth.sqrt(slopeU[i][j] * slopeU[i][j] + slopeV[i][j] * slopeV[i][j] + 1);
        float nu = -slopeU[i][j] / size * side;
        float nv = -slopeV[i][j] / size * side;
        float nd = side / size;
        float shade = Mth.clamp(0.9f + 0.25f * nv + 0.12f * nu, 0.6f, 1);
        float x = along[i][j];
        float y = height[i][j];
        float hung = high(i, j);
        float d = out[i][j] + lift * side;
        float u;
        float v;
        if (lift == 0) {
            // Le motif couvre quatre blocs. Chaque maille reste dans un seul : l'image ne se répète pas d'elle-même.
            float baseU = Mth.floor(Math.min(along[cellI][cellJ], along[cellI][cellJ + 1]) / 4) * 4;
            float baseV = Mth.floor((rows / (float) MESH - Math.max(height[cellI][cellJ], height[cellI + 1][cellJ])) / 4) * 4;
            u = Mth.clamp((x - baseU) / 4, 0, 1);
            v = (wear[cellI][cellJ] + Mth.clamp((rows / (float) MESH - y - baseV) / 4, 0, 0.999f)) / 3;
        } else {
            u = (x - centre) / SHEET + 0.5f;
            v = (brow - y + (SHEET - EMBLEM) / 2) / SHEET;
        }
        sink.vertex(pose.pose(), alongX ? x : d, hung, alongX ? d : x).color(shade, shade, shade, 1).uv(u, v)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
            .normal(pose.normal(), alongX ? nu : nd, nv, alongX ? nd : nu).endVertex();
    }

    /** Un bloc de toile, seulement par où il se voit. Repliée, la toile n'est qu'un rouleau en haut du bloc. */
    private void bale(VertexConsumer sink, BlockPos at, int worn) {
        float in = hoisted ? 0 : 0.38f;
        float low = hoisted ? 0 : 0.75f;
        for (Direction way : Direction.values()) {
            if (hoisted && heap.containsKey(at.relative(way))) {
                continue;
            }
            Vec3i n = way.getNormal();
            Vec3i a = way.getAxis() == Direction.Axis.Y ? Direction.EAST.getNormal() : Direction.UP.getNormal();
            Vec3i b = n.cross(a);
            float shade = way == Direction.DOWN ? 0.7f : way.getAxis() == Direction.Axis.Y ? 1 : 0.9f;
            for (int k = 0; k < 4; k++) {
                int s = k == 1 || k == 2 ? 1 : -1;
                int t = k > 1 ? 1 : -1;
                float x = 0.5f + (n.getX() + s * a.getX() + t * b.getX()) * 0.5f;
                float y = 0.5f + (n.getY() + s * a.getY() + t * b.getY()) * 0.5f;
                float z = 0.5f + (n.getZ() + s * a.getZ() + t * b.getZ()) * 0.5f;
                sink.vertex(pose.pose(), at.getX() - origin.getX() + x, at.getY() - origin.getY() + Math.max(low, y),
                        at.getZ() - origin.getZ() + Mth.clamp(z, in, 1 - in)).color(shade, shade, shade, 1)
                    .uv((s + 1) / 8f + 0.02f, (worn + (t + 1) / 8f + 0.02f) / 3).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light).normal(pose.normal(), n.getX(), n.getY(), n.getZ()).endVertex();
            }
        }
    }

    /** Repliée : un seul boudin de toile serré sous la vergue. */
    private void roll(VertexConsumer cloth, float full) {
        float top = height[0][0] - 0.3f;
        for (int i = 0; i < columns; i++) {
            for (int k = 0; k < 8; k++) {
                int near = alongX ? i + 1 : i;
                int far = alongX ? i : i + 1;
                ring(cloth, near, k, top, full);
                ring(cloth, far, k, top, full);
                ring(cloth, far, k + 1, top, full);
                ring(cloth, near, k + 1, top, full);
            }
        }
    }

    private void ring(VertexConsumer sink, int i, int k, float top, float full) {
        boolean end = i == 0 || i == columns;
        float thick = full * (end ? 0.06f : i % 3 == 0 ? 0.21f : 0.31f); // serré par un raban tous les trois nœuds
        float angle = k * Mth.PI / 4;
        float ny = Mth.cos(angle);
        float nd = Mth.sin(angle);
        float x = along[i][0];
        float y = top + ny * thick * 0.9f;
        float d = depth[i][0] + nd * thick;
        float shade = i % 3 == 0 ? 0.72f : 0.95f;
        sink.vertex(pose.pose(), alongX ? x : d, y, alongX ? d : x).color(shade, shade, shade, 1)
            .uv((i % 8) / 8f, k / 8f / 3).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
            .normal(pose.normal(), alongX ? 0 : nd, ny, alongX ? nd : 0).endVertex();
    }
}
