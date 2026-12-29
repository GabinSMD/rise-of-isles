package fr.gabinsimond.waterline.core;

/**
 * Constantes physiques de l'écoulement.
 *
 * @param dischargeCoefficient coefficient de débit d'un orifice, ~0,6 pour un trou vif
 * @param gravity              accélération de la pesanteur, m/s²
 * @param rateMultiplier       ralentisseur de confort — la physique brute noie une cale en
 *                             13 s, ce qui ne laisse aucune place au jeu. C'est le bouton
 *                             de réglage principal du mod.
 * @param fillSeconds          le temps qu'il faut au moins à une cale pour se remplir, si éventrée soit-elle : c'est ce
 *                             qui empêche une seule bordée de couler un navire, quelle que soit sa taille
 */
public record FloodConfig(double dischargeCoefficient, double gravity, double rateMultiplier, double fillSeconds) {

    public static FloodConfig defaults() {
        return new FloodConfig(0.6, 9.81, 0.15, 100);
    }
}
