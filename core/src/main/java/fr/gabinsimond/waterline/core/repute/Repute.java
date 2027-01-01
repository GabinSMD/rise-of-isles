package fr.gabinsimond.waterline.core.repute;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * La réputation d'un joueur : un nombre, et les derniers actes qui l'expliquent. Le temps seul ne l'efface pas, et ne la
 * réclame pas non plus : personne ne perd son nom pour s'être absenté.
 */
public final class Repute {

    public static final int MOST = 100;
    /** Les petits gestes ne mènent pas plus loin. */
    static final int PETTY = 40;
    /** Combien d'actes on raconte. */
    static final int TOLD = 6;
    /** La même victime ne compte qu'une fois dans ce temps : deux amis ne se font pas un nom à tour de rôle. */
    private static final long SAME_VICTIM = Duration.ofHours(20).toMillis();

    /** @param change ce qu'il a coûté ou rapporté */
    public record Line(Act act, int change, long at) {}

    private int score;
    private final List<Line> lines = new ArrayList<>();
    private final Map<Act, Long> last = new EnumMap<>(Act.class);
    private final Map<UUID, Long> victims = new HashMap<>();

    public int score() {
        return score;
    }

    public Standing standing() {
        return Standing.of(score);
    }

    /** Du plus récent au plus ancien. */
    public List<Line> lines() {
        return List.copyOf(lines);
    }

    /**
     * Compte un acte.
     *
     * @param pace le rythme du serveur, en pour cent
     * @return ce qui a changé ; zéro si l'acte ne compte pas cette fois
     */
    public int act(Act act, int pace, long now) {
        if (last.containsKey(act) && now - last.get(act) < act.pause()) {
            return 0;
        }
        int step = Math.max(1, Math.abs(act.weight()) * pace / 100);
        int room = Math.max(0, (act.petty() ? PETTY : MOST) - (act.weight() < 0 ? -score : score));
        int change = Integer.signum(act.weight()) * Math.min(step, room);
        if (change == 0) {
            return 0;
        }
        if (act.pause() > 0) {
            last.put(act, now);
        }
        move(act, change, now);
        return change;
    }

    /** Comme {@link #act}, contre un autre joueur. */
    public int against(UUID victim, Act act, int pace, long now) {
        victims.values().removeIf(at -> now - at >= SAME_VICTIM);
        if (victims.containsKey(victim)) {
            return 0;
        }
        victims.put(victim, now);
        return act(act, pace, now);
    }

    /** Ce qu'il faut racheter pour redevenir un marin libre sans tache. */
    public int debt() {
        return standing().wanted() ? -score : 0;
    }

    public void set(Act why, int wanted, long now) {
        int change = Math.max(-MOST, Math.min(MOST, wanted)) - score;
        if (change != 0) {
            move(why, change, now);
        }
    }

    private void move(Act act, int change, long now) {
        score += change;
        lines.add(0, new Line(act, change, now));
        while (lines.size() > TOLD) {
            lines.remove(lines.size() - 1);
        }
    }

    /**
     * Ce que vaut d'avoir fait tomber un autre joueur, ou d'avoir coulé son navire.
     *
     * @param started vrai si la victime avait frappé la première
     * @param war     vrai si leurs équipages se disputent une île
     */
    public static Optional<Act> judge(Standing winner, Standing victim, boolean started, boolean war) {
        if (war) {
            return Optional.empty();
        }
        if (victim.wanted()) {
            // Entre hors-la-loi, c'est un règlement de comptes : personne n'applaudit.
            return winner.wanted() ? Optional.empty() : Optional.of(Act.HORS_LA_LOI);
        }
        return started ? Optional.empty() : Optional.of(Act.INNOCENT);
    }

    // ------------------------------------------------------------------ sauvegarde

    public Map<Act, Long> last() {
        return Map.copyOf(last);
    }

    public Map<UUID, Long> victims() {
        return Map.copyOf(victims);
    }

    public void restore(int kept, List<Line> told, Map<Act, Long> pauses, Map<UUID, Long> fallen) {
        score = Math.max(-MOST, Math.min(MOST, kept));
        lines.clear();
        lines.addAll(told);
        last.clear();
        last.putAll(pauses);
        victims.clear();
        victims.putAll(fallen);
    }
}
