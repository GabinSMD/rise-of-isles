package fr.gabinsimond.waterline.core.trade;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Optional;

/**
 * Les trois marchandises du comptoir. Chacune n'est produite que par un port : il faut traverser.
 *
 * <p>Port-Braise en produit deux et Fort-Galet une, pour qu'un navire ne rentre jamais à vide.
 */
public enum Commodity {

    SUCRE("Sucre", Harbour.BRAISE, 12),
    FER("Fer", Harbour.BRAISE, 18),
    BOIS("Bois d'œuvre", Harbour.GALET, 14);

    private final String title;
    private final Harbour source;
    private final int basePrice;

    Commodity(String title, Harbour source, int basePrice) {
        this.title = title;
        this.source = source;
        this.basePrice = basePrice;
    }

    public String title() {
        return title;
    }

    /** Le seul port qui en vend, et le seul qui n'en achète pas. */
    public Harbour source() {
        return source;
    }

    /** Doublons la caisse, là où on la produit et quand rien n'a bougé. */
    public int basePrice() {
        return basePrice;
    }

    /** Le nom écrit sur les caisses et dans la sauvegarde. */
    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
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
