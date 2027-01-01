package fr.gabinsimond.waterline.core.season;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Ce qu'un joueur a gagné, saison par saison. Rien ne s'efface : une nouvelle saison ouvre une
 * nouvelle page, et les pièces des anciennes restent à lui.
 */
public final class Career {

    /** Sur combien de faits récents on regarde si l'on se répète. */
    static final int MEMORY = 5;

    /** Ce que perd un fait, en pour cent, pour chaque fait semblable parmi les récents. */
    static final int WEARY = 15;
    static final int LEAST = 40;

    /** Après une nuit, tout est neuf. */
    private static final long FRESH = Duration.ofHours(20).toMillis();

    /**
     * @param best  le plus haut rang atteint : changer les barèmes plus tard ne reprend rien à personne
     * @param taken les objets déjà remis : perdus, ils ne se redonnent pas
     */
    public record Page(int experience, Rank best, boolean king, Set<Reward> taken) {

        static final Page BLANK = new Page(0, Rank.MOUSSE, false, Set.of());

        public Page {
            taken = Set.copyOf(taken);
        }
    }

    public record Memory(Deed deed, long at) {}

    /** Ce qu'on porte : quelle pièce, de quelle saison. */
    public record Worn(int season, Reward reward) {}

    private final SortedMap<Integer, Page> pages = new TreeMap<>();
    private final List<Memory> recent = new ArrayList<>();
    private long lastDaily;
    private final Map<Reward.Kind, Worn> worn = new EnumMap<>(Reward.Kind.class);

    public Page page(int season) {
        return pages.getOrDefault(season, Page.BLANK);
    }

    public SortedMap<Integer, Page> pages() {
        return Collections.unmodifiableSortedMap(pages);
    }

    /**
     * Compte un fait.
     *
     * @param worth ce qu'il vaut quand on ne se répète pas
     * @return l'expérience gagnée ; zéro si ce fait ne compte plus aujourd'hui
     */
    public int earn(int season, Deed deed, int worth, long now) {
        if (worth <= 0 || deed.daily() && lastDaily != 0 && now - lastDaily < FRESH) {
            return 0;
        }
        recent.removeIf(one -> now - one.at() >= FRESH);
        int same = (int) recent.stream().filter(one -> one.deed() == deed).count();
        int gain = Math.max(1, worth * Math.max(LEAST, 100 - WEARY * same) / 100);
        recent.add(new Memory(deed, now));
        while (recent.size() > MEMORY) {
            recent.remove(0);
        }
        if (deed.daily()) {
            lastDaily = now;
        }
        add(season, gain);
        return gain;
    }

    /** Ajoute sans rien compter d'autre. */
    public void add(int season, int experience) {
        Page page = page(season);
        int total = (int) Math.min(1_000_000L, (long) page.experience() + experience);
        Rank rank = Rank.of(total);
        pages.put(season, new Page(total, rank.compareTo(page.best()) > 0 ? rank : page.best(), page.king(),
            page.taken()));
    }

    public void king(int season, boolean king) {
        Page page = page(season);
        pages.put(season, new Page(page.experience(), page.best(), king, page.taken()));
        worn.values().removeIf(one -> !owns(one.season(), one.reward()));
    }

    public boolean owns(int season, Reward reward) {
        Page page = page(season);
        return reward.earned(page.best(), page.king());
    }

    /** Remet un objet gagné. Faux s'il ne l'est pas, ou s'il a déjà été remis. */
    public boolean take(int season, Reward reward) {
        Page page = page(season);
        if (reward.kind() != Reward.Kind.ITEM || !owns(season, reward) || page.taken().contains(reward)) {
            return false;
        }
        Set<Reward> taken = new HashSet<>(page.taken());
        taken.add(reward);
        pages.put(season, new Page(page.experience(), page.best(), page.king(), taken));
        return true;
    }

    // ------------------------------------------------------------------ porter

    /** Ce qu'il porte, une pièce au plus de chaque sorte. */
    public List<Worn> worn() {
        return List.copyOf(worn.values());
    }

    /** Porte une pièce gagnée, à la place de celle de même sorte. Faux si elle ne l'est pas. */
    public boolean wear(int season, Reward reward) {
        if (!reward.kind().worn() || !owns(season, reward)) {
            return false;
        }
        worn.put(reward.kind(), new Worn(season, reward));
        return true;
    }

    public void stow(Reward.Kind kind) {
        worn.remove(kind);
    }

    // ------------------------------------------------------------------ sauvegarde

    public List<Memory> recent() {
        return List.copyOf(recent);
    }

    public long lastDaily() {
        return lastDaily;
    }

    public void restore(int season, Page page) {
        pages.put(season, page);
    }

    public void restore(List<Memory> memories, long daily) {
        recent.clear();
        recent.addAll(memories);
        lastDaily = daily;
    }
}
