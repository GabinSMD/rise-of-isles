package fr.gabinsimond.waterline.core;

/**
 * Constantes physiques de l'écoulement.
 *
 * @param dischargeCoefficient coefficient de débit d'un orifice, ~0,6 pour un trou vif
 * @param gravity              accélération de la pesanteur, m/s²
 * @param rateMultiplier       ralentisseur de confort — la physique brute noie une cale en
 *                             13 s, ce qui ne laisse aucune place au jeu. À 0,15, trois trous
 *                             par cale coulaient le brick en 143 s, sans un second coup.
 * @param fillSeconds          le temps qu'il faut au moins à une cale pour se remplir, si éventrée soit-elle : c'est ce
 *                             qui empêche une seule bordée de couler un navire, quelle que soit sa taille
 * @param drainSeconds         le temps que met une cale pleine à se vider par les pompes du bord : une petite voie d'eau
 *                             dans une grande cale ne gagne pas sur elles, une cale criblée si. 0 pour s'en passer
 */
public record FloodConfig(double dischargeCoefficient, double gravity, double rateMultiplier, double fillSeconds,
                          double drainSeconds) {

    public static FloodConfig defaults() {
        return new FloodConfig(0.6, 9.81, 0.08, 100, 400);
    }
}
