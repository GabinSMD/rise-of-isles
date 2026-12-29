package fr.gabinsimond.waterline.core.trade;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Locale;
import java.util.Optional;

/**
 * Les marchandises du comptoir. Chacune n'est produite que par un port : il faut traverser.
 *
 * <p>Chaque port en produit trois, pour qu'un navire ne rentre jamais à vide. Les plus chères
 * rapportent plus, mais leur prix bouge plus vite : une cale mêlée gagne mieux qu'une cale pleine.
 */
public enum Commodity {

    SUCRE("Sucre", Harbour.BRAISE, 12, 0.03),
    FER("Fer", Harbour.BRAISE, 18, 0.03),
    RHUM("Rhum", Harbour.BRAISE, 26, 0.05),
    BOIS("Bois d'œuvre", Harbour.GALET, 14, 0.03),
    ETOFFES("Étoffes", Harbour.GALET, 20, 0.04),
    EPICES("Épices", Harbour.GALET, 32, 0.06);

    private final String title;
    private final Harbour source;
    private final int basePrice;
    private final double slope;

    Commodity(String title, Harbour source, int basePrice, double slope) {
        this.title = title;
        this.source = source;
        this.basePrice = basePrice;
        this.slope = slope;
    }

    public String title() {
        return title;
    }

    /** « de sucre », « d'épices » : ce qui suit « une caisse ». */
    public String of() {
        String name = title.toLowerCase(Locale.FRENCH);
        return ("éèêaeiou".indexOf(name.charAt(0)) >= 0 ? "d'" : "de ") + name;
    }

    /** Le seul port qui en vend, et le seul qui n'en achète pas. */
    public Harbour source() {
        return source;
    }

    /** Doublons la caisse, là où on la produit et quand rien n'a bougé, sans réglage du serveur. */
    public int basePrice() {
        return basePrice;
    }

    /** Ce qu'une caisse de plus ou de moins change au prix : 0,03 pour 3 %. */
    double slope() {
        return slope;
    }

    /** Le nom écrit sur les caisses et dans la sauvegarde. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Commodity> byId(String id) {
        for (Commodity commodity : values()) {
            if (commodity.id().equals(id)) {
                return Optional.of(commodity);
            }
        }
        return Optional.empty();
    }
}
