package fr.gabinsimond.waterline.core.crew;

import fr.gabinsimond.waterline.core.folk.Garb;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Les métiers d'un marin engagé : à chacun le sien, pour que choisir ses hommes soit déjà une tactique. */
public enum Duty {
    TIMONIER("timonier", "timonière", 25, Garb.CORSAIRE,
        "Donnez-moi un cap ou un port : je vous y mène."),
    GABIER("gabier", "gabière", 15, Garb.MATELOT,
        "Je hisse, j'affale, et je recouds avec de la laine."),
    CANONNIER("canonnier", "canonnière", 30, Garb.PIRATE,
        "Fournissez poudre et boulets, je charge et je tire."),
    CHARPENTIER("charpentier", "charpentière", 20, Garb.CHARPENTIER,
        "Avec des planches, je bouche les trous. Et je pompe."),
    SABREUR("sabreur", "sabreuse", 25, Garb.PIRATE,
        "Je défends le pont, et je saute à l'abordage avec vous.");

    private final String man;
    private final String woman;
    private final int fee;
    private final Garb garb;
    private final String pitch;

    Duty(String man, String woman, int fee, Garb garb, String pitch) {
        this.man = man;
        this.woman = woman;
        this.fee = fee;
        this.garb = garb;
        this.pitch = pitch;
    }

    public String title(boolean female) {
        return female ? woman : man;
    }

    /** La prime d'engagement, en doublons, avant le réglage du serveur. */
    public int fee() {
        return fee;
    }

    public Garb garb() {
        return garb;
    }

    /** Ce qu'il dit savoir faire. */
    public String pitch() {
        return pitch;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Duty> byId(String id) {
        return Arrays.stream(values()).filter(one -> one.id().equalsIgnoreCase(id)).findFirst();
    }

    /**
     * Combien de marins engagés travaillent, selon les joueurs de l'équipage présents en mer : ils remplacent les
     * compagnons qui manquent, ils ne s'y ajoutent pas.
     *
     * @param most    marins au plus pour un joueur seul
     * @param players joueurs de cet équipage connectés, lui compris
     */
    public static int working(int most, int players) {
        return Math.max(0, most - Math.max(0, players - 1));
    }
}
