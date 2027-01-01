package fr.gabinsimond.waterline.core.tally;

import fr.gabinsimond.waterline.core.season.Deed;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Ce qu'un joueur a vécu depuis son arrivée : ses exploits, son temps en jeu, sa route en mer. Rien ici ne donne
 * d'avantage ni ne repart de zéro : c'est ce que son compte raconte.
 */
public final class Tally {

    /** Le temps et la route ne se disent que par pas de dix minutes : sinon la fiche changerait sans arrêt. */
    static final int TELLING = 600;

    private final Map<Deed, Integer> deeds = new EnumMap<>(Deed.class);
    private long seconds;
    private double sailed;
    private int lost;
    private long toldSeconds;
    private double toldSailed;

    /** Du temps passé en jeu, et la route faite pendant ce temps sur un navire, en blocs. */
    public void pass(int time, double way) {
        seconds += time;
        sailed += way;
        if (seconds - toldSeconds >= TELLING) {
            settle();
        }
    }

    public void did(Deed deed) {
        deeds.merge(deed, 1, Integer::sum);
        settle();
    }

    /** L'un de ses navires a sombré. */
    public void lose() {
        lost++;
        settle();
    }

    /** Le temps et la route se disent tels qu'ils sont maintenant : il s'en va, ou sa fiche change de toute façon. */
    public void settle() {
        toldSeconds = seconds;
        toldSailed = sailed;
    }

    public Map<Deed, Integer> deeds() {
        return Collections.unmodifiableMap(deeds);
    }

    public int lost() {
        return lost;
    }

    public long seconds() {
        return seconds;
    }

    public double sailed() {
        return sailed;
    }

    /** Le temps en jeu à raconter, en minutes. */
    public long toldMinutes() {
        return toldSeconds / 60;
    }

    /** La route à raconter, en blocs. */
    public long toldWay() {
        return Math.round(toldSailed);
    }

    public static Tally of(Map<Deed, Integer> deeds, long seconds, double sailed, int lost) {
        Tally tally = new Tally();
        tally.deeds.putAll(deeds);
        tally.seconds = seconds;
        tally.sailed = sailed;
        tally.lost = lost;
        tally.settle();
        return tally;
    }
}
