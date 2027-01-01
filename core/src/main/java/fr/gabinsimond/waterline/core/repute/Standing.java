package fr.gabinsimond.waterline.core.repute;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Optional;

/**
 * Comment la mer appelle un joueur, de l'infâme au héros. Aucun bout de l'échelle n'est une punition : chacun a son
 * port ami et ses ennemis.
 */
public enum Standing {

    TERREUR("Terreur des mers", ", terreur des mers", -100, Harbour.BRAISE),
    FORBAN("Forban", " forban", -59, Harbour.BRAISE),
    LIBRE("Marin libre", "", -19, null),
    CORSAIRE("Corsaire", " corsaire", 20, Harbour.GALET),
    HEROS("Héros de la Marine", ", héros de la Marine", 60, Harbour.GALET);

    private final String title;
    private final String epithet;
    private final int from;
    private final Harbour friend;

    Standing(String title, String epithet, int from, Harbour friend) {
        this.title = title;
        this.epithet = epithet;
        this.from = from;
        this.friend = friend;
    }

    public static Standing of(int score) {
        Standing found = TERREUR;
        for (Standing one : values()) {
            if (score >= one.from) {
                found = one;
            }
        }
        return found;
    }

    public String title() {
        return title;
    }

    /** Ce qui suit son nom : « Morvan, capitaine forban », ou « Morvan, forban » pour qui n'a pas de rang. */
    public String after(String rank) {
        return !rank.isEmpty() ? ", " + rank + epithet
            : epithet.isEmpty() || epithet.startsWith(",") ? epithet : "," + epithet;
    }

    /** La réputation à partir de laquelle on porte ce nom. */
    public int from() {
        return from;
    }

    /** Vrai pour qui la Marine recherche. */
    public boolean wanted() {
        return this == TERREUR || this == FORBAN;
    }

    /** Vrai pour qui la Marine estime. */
    public boolean honoured() {
        return this == CORSAIRE || this == HEROS;
    }

    private int steps() {
        return Math.abs(ordinal() - LIBRE.ordinal());
    }

    /** Le port où l'on est chez soi. */
    public Optional<Harbour> friend() {
        return Optional.ofNullable(friend);
    }

    /**
     * Le geste du port ami, en pour cent. L'autre port ne fait pas payer plus cher.
     *
     * @param step ce qu'il accorde pour un cran, doublé au bout de l'échelle
     */
    public int favour(Harbour port, int step) {
        return port == friend ? Math.min(90, step * steps()) : 0;
    }

    /** Les pirates ne s'en prennent guère aux leurs : la moitié des chances pour un forban, aucune pour une terreur. */
    public int pirates(int chances) {
        return switch (this) {
            case TERREUR -> 0;
            case FORBAN -> chances / 2;
            default -> chances;
        };
    }
}
