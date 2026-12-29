package fr.gabinsimond.waterline.core.trade;

import fr.gabinsimond.waterline.core.port.Harbour;

/**
 * Ce qui agite un port en ce moment : une marchandise y manque, ou vient d'y arriver en nombre.
 *
 * @param port  le port touché
 * @param goods acheteuse, la marchandise y manque ; productrice, elle y déborde
 * @param ends  le tick où une autre nouvelle la remplace
 */
public record MarketNews(Harbour port, Commodity goods, long ends) {

    /** Vrai si le port paie plus cher, faux s'il vend moins cher. */
    public boolean shortage() {
        return goods.source() != port;
    }

    public String text() {
        return title() + (shortage() ? ", et paie plus cher." : " : prix cassés.");
    }

    /** Le même en court, pour le billet du comptoir. */
    public String title() {
        return shortage() ? port.title() + " manque " + goods.of()
            : "Arrivage " + goods.of() + " à " + port.title();
    }

    /** Arrondi au-dessus : jamais « encore 0 min ». */
    public long minutesLeft(long now) {
        return Math.max(1, (ends - now + MarketRules.MINUTE - 1) / MarketRules.MINUTE);
    }
}
