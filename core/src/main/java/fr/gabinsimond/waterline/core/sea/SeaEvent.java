package fr.gabinsimond.waterline.core.sea;

import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** Ce que la mer peut réserver à qui navigue. */
public enum SeaEvent {

    PIRATE("pirate"),
    CONVOI("convoi"),
    TEMPETE("tempete"),
    TRESOR("tresor"),
    KRAKEN("kraken"),
    SERPENT("serpent"),
    NOYES("noyes"),
    /** Les suivants sont pour tout le serveur : annoncés à tous, avec un lieu où se retrouver. */
    EPAVE("epave"),
    CARGAISON("cargaison"),
    RESCAPE("rescape"),
    FOIRE("foire"),
    COURSE("course"),
    FANTOME("fantome"),
    GALION("galion");

    private final String id;

    SeaEvent(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** Vrai pour un rendez-vous donné à tout le serveur, faux pour ce qui arrive autour d'un navire. */
    public boolean shared() {
        return ordinal() >= EPAVE.ordinal();
    }

    /** Tire au sort selon les chances de chacun ; vide si toutes sont nulles. */
    public static Optional<SeaEvent> draw(Map<SeaEvent, Integer> odds, RandomGenerator dice) {
        int total = odds.values().stream().mapToInt(Integer::intValue).sum();
        if (total <= 0) {
            return Optional.empty();
        }
        int ticket = dice.nextInt(total);
        for (SeaEvent event : values()) {
            ticket -= odds.getOrDefault(event, 0);
            if (ticket < 0) {
                return Optional.of(event);
            }
        }
        throw new IllegalStateException("chances négatives : " + odds);
    }
}
