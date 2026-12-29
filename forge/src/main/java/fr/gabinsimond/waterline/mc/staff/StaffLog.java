package fr.gabinsimond.waterline.mc.staff;

import com.google.gson.JsonObject;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le registre : tout ce que l'équipe a fait, en jeu ou depuis le panel du site. Il est dans la sauvegarde du
 * monde, et la capitainerie tient le même.
 */
public final class StaffLog extends SavedData {

    private static final String FILE = "waterline_registre";
    /** Au-delà, les plus vieilles lignes se perdent ici. La capitainerie, elle, les garde. */
    static final int MOST = 1000;

    /**
     * Une action.
     *
     * @param kind   le même mot que dans le registre du site
     * @param target le joueur visé, ou vide
     * @param extra  ce qui la précise : une durée, un texte, un réglage ; ou vide
     * @param reason la raison écrite, ou vide
     */
    public record Line(String id, long when, String kind, String by, String target, String extra, String reason) {

        static Line of(String kind, String by, String target, String extra, String reason) {
            return new Line(UUID.randomUUID().toString(), System.currentTimeMillis(), kind, by, target, extra, reason);
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", id);
            tag.putLong("when", when);
            tag.putString("kind", kind);
            tag.putString("by", by);
            tag.putString("target", target);
            tag.putString("extra", extra);
            tag.putString("reason", reason);
            return tag;
        }

        static Line load(CompoundTag tag) {
            return new Line(tag.getString("id"), tag.getLong("when"), tag.getString("kind"), tag.getString("by"),
                tag.getString("target"), tag.getString("extra"), tag.getString("reason"));
        }

        JsonObject json() {
            JsonObject json = new JsonObject();
            json.addProperty("id", id);
            json.addProperty("quand", when);
            json.addProperty("genre", kind);
            json.addProperty("par", by);
            put(json, "joueur", target);
            put(json, kind.equals("muet") ? "duree" : "texte", extra);
            put(json, "raison", reason);
            return json;
        }

        private static void put(JsonObject json, String field, String value) {
            if (!value.isEmpty()) {
                json.addProperty(field, value);
            }
        }

        /** « a rendu Rival muet (1h) : insultes ». */
        public String say() {
            String done = switch (kind) {
                case "annonce" -> "a annoncé : " + extra;
                case "avertir" -> "a averti " + target;
                case "muet" -> "a rendu " + target + " muet (" + extra + ")";
                case "parole" -> "a rendu la parole à " + target;
                case "expulser" -> "a expulsé " + target;
                case "bannir" -> "a banni " + target;
                case "gracier" -> "a gracié " + target;
                case "inviter" -> "a invité " + target;
                case "retirer" -> "a désinvité " + target;
                case "regler" -> "a réglé un signalement de " + target;
                case "aller" -> "a rejoint " + (target.isEmpty() ? extra : target);
                case "amener" -> "a amené " + target + " à lui";
                case "observer" -> "observe " + target;
                case "evenement" -> "a lancé " + extra + (target.isEmpty() ? "" : " près de " + target);
                case "meteo", "heure", "reglage" -> "a réglé " + extra;
                case "sauvegarder" -> "a sauvegardé le monde";
                default -> kind + " " + target + " " + extra;
            };
            return done + (reason.isEmpty() ? "" : " : " + reason);
        }
    }

    private final Deque<Line> lines = new ArrayDeque<>();

    private static StaffLog of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(StaffLog::load, StaffLog::new, FILE);
    }

    /** Une action faite en jeu. Elle part aussi au registre du site. */
    public static void note(MinecraftServer server, String kind, String by, String target, String extra,
                            String reason) {
        share(server, Line.of(kind, by, target, extra, reason), null);
    }

    /** Un signalement réglé en jeu : le site ferme le même. */
    static void settled(MinecraftServer server, String by, String target, String report) {
        share(server, Line.of("regler", by, target, "", ""), report);
    }

    private static void share(MinecraftServer server, Line line, String report) {
        of(server).write(line);
        JsonObject json = line.json();
        if (report != null) {
            json.addProperty("signalement", report);
        }
        HarbourLink.act(json);
    }

    /** Un ordre venu du site : son registre le connaît déjà. */
    public static void received(MinecraftServer server, String kind, String by, String target, String extra,
                                String reason) {
        of(server).write(Line.of(kind, by, target, extra, reason));
    }

    static List<Line> latest(MinecraftServer server, int most) {
        return of(server).latest(most);
    }

    void write(Line line) {
        if (lines.size() == MOST) {
            lines.removeFirst();
        }
        lines.addLast(line);
        setDirty();
    }

    /** Les dernières lignes, la plus récente d'abord. */
    List<Line> latest(int most) {
        List<Line> found = new ArrayList<>();
        for (var all = lines.descendingIterator(); all.hasNext() && found.size() < most; ) {
            found.add(all.next());
        }
        return found;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag all = new ListTag();
        lines.forEach(line -> all.add(line.save()));
        tag.put("lines", all);
        return tag;
    }

    static StaffLog load(CompoundTag tag) {
        StaffLog log = new StaffLog();
        tag.getList("lines", Tag.TAG_COMPOUND).forEach(one -> log.lines.addLast(Line.load((CompoundTag) one)));
        return log;
    }
}
