package fr.gabinsimond.waterline.core.trade;

import fr.gabinsimond.waterline.core.port.Harbour;

/**
 * La grande foire d'un port : pour un temps, une marchandise s'y paie bien plus cher.
 *
 * @param factor ce qu'elle ajoute au prix : 2 pour le doubler
 */
public record Fair(Harbour port, Commodity goods, double factor) {

    public Fair {
        if (goods.source() == port) {
            throw new IllegalArgumentException(port + " produit " + goods + " : il n'en achète pas");
        }
    }

    boolean lifts(Harbour where, Commodity what) {
        return port == where && goods == what;
    }

    /** « Foire à Port-Braise : épices ». */
    public String title() {
        return "Foire à " + port.title() + " : " + goods.title().toLowerCase(java.util.Locale.FRENCH);
    }
}
