package fr.gabinsimond.waterline.core.trade;

import fr.gabinsimond.waterline.core.port.Harbour;

/**
 * Le prix d'une marchandise dans un port, et ce que les échanges lui font.
 *
 * <p>Un seul nombre décrit l'étal : l'encombrement, en caisses. Vendre l'augmente et fait baisser
 * le prix, acheter le diminue et le fait monter, le temps le ramène à zéro. Refaire dix fois la
 * même route rapporte donc de moins en moins, et une route délaissée redevient bonne.
 *
 * <p>Un port n'achète jamais ce qu'il produit : aucun aller-retour au même quai ne rapporte.
 */
public final class Market {

    /** Ce que l'acheteur paie par rapport au port producteur. C'est le salaire de la traversée. */
    static final double CROSSING_MARKUP = 1.8;

    /** Une caisse de plus ou de moins change le prix de 3 %. */
    static final double SLOPE = 0.03;

    /** Le prix reste entre la moitié et le double : ni ruine ni jackpot. */
    static final double LOWEST = 0.5;
    static final double HIGHEST = 2.0;

    /** L'encombrement diminue de moitié en quarante minutes de jeu. */
    static final double HALF_LIFE_TICKS = 40 * 60 * 20;

    private Market() {}

    public static boolean sells(Harbour port, Commodity commodity) {
        return commodity.source() == port;
    }

    /** Doublons pour la prochaine caisse, à l'achat dans le port producteur, à la vente ailleurs. */
    public static int price(Harbour port, Commodity commodity, double glut) {
        double factor = Math.max(LOWEST, Math.min(HIGHEST, Math.exp(-SLOPE * glut)));
        double base = commodity.basePrice() * (sells(port, commodity) ? 1.0 : CROSSING_MARKUP);
        return Math.max(1, (int) Math.round(base * factor));
    }

    /** Le total pour {@code count} caisses, chacune au prix laissé par la précédente. */
    public static int total(Harbour port, Commodity commodity, double glut, int count) {
        int sum = 0;
        for (int i = 0; i < count; i++) {
            sum += price(port, commodity, after(port, commodity, glut, i));
        }
        return sum;
    }

    /** L'encombrement après {@code count} caisses échangées dans le seul sens que ce port accepte. */
    public static double after(Harbour port, Commodity commodity, double glut, int count) {
        return sells(port, commodity) ? glut - count : glut + count;
    }

    /** L'encombrement après {@code ticks} sans échange. */
    public static double settle(double glut, long ticks) {
        return glut * Math.pow(0.5, Math.max(0, ticks) / HALF_LIFE_TICKS);
    }

    /** Ce que le joueur lit à côté du prix. */
    public static String mood(double glut) {
        return glut >= 5 ? "étal plein, prix bas" : glut <= -5 ? "rare, prix haut" : "prix courant";
    }
}
