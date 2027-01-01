package fr.gabinsimond.waterline.core.trinket;

import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/**
 * Un accessoire de pirate : un vrai objet, qui se porte, s'échange et se perd. De la décoration, jamais un avantage.
 *
 * <p>Les uns se fabriquent, les autres se trouvent dans un trésor ou s'achètent au marché noir.
 */
public enum Trinket {

    CACHE_OEIL("Cache-œil", Place.FACE, 0, "L'autre œil suffit pour viser"),
    FOULARD("Foulard de matelot", Place.HEAD, 0, "Contre le soleil et le sel"),
    COLLIER_DE_DENTS("Collier de dents", Place.NECK, 0, "Le requin n'était pas d'accord"),
    CROCHET("Crochet", Place.HAND, 0, "Pratique pour les cordages, moins pour saluer"),
    JAMBE_DE_BOIS("Jambe de bois", Place.LEG, 0, "On vous entend venir de loin"),
    BOULET_AU_PIED("Boulet au pied", Place.LEG, 0, "Souvenir d'un séjour à Fort-Galet"),
    TRICORNE("Vieux tricorne", Place.HEAD, 120, "Il a connu trois capitaines"),
    MONOCLE("Monocle", Place.FACE, 140, "Pour lire les petites lignes d'un contrat"),
    ANNEAU_D_OR("Anneau d'or", Place.EAR, 80, "De quoi payer son enterrement"),
    EPAULETTE("Épaulette d'officier", Place.SHOULDER, 150, "Prise à un officier qui n'en avait plus besoin"),
    PISTOLETS("Paire de pistolets", Place.BELT, 160, "La poudre est mouillée depuis longtemps"),
    LANTERNE("Lanterne de ceinture", Place.BELT, 100, "Une petite lueur dans le dos");

    private final String title;
    private final Place place;
    private final int price;
    private final String words;

    Trinket(String title, Place place, int price, String words) {
        this.title = title;
        this.place = place;
        this.price = price;
        this.words = words;
    }

    /** Son nom d'objet, de modèle et d'image. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String title() {
        return title;
    }

    public Place place() {
        return place;
    }

    public String words() {
        return words;
    }

    /** Vrai s'il ne se fabrique pas. */
    public boolean rare() {
        return price > 0;
    }

    /** Ce qu'en demande le receleur, en doublons. */
    public int price() {
        return price;
    }

    public static List<Trinket> rarities() {
        return Stream.of(values()).filter(Trinket::rare).toList();
    }

    /** Celui qui dort dans un trésor. */
    public static Trinket found(RandomGenerator dice) {
        List<Trinket> rare = rarities();
        return rare.get(dice.nextInt(rare.size()));
    }
}
