package fr.gabinsimond.waterline.core.port;

import java.util.List;

/**
 * Ce qu'un port affiche à un joueur.
 *
 * <p>Tout se déduit du nombre de contrats déjà honorés : le tableau ne change pas quand on le
 * rouvre, il change quand on a livré. Personne ne peut donc rouvrir en boucle pour obtenir mieux.
 */
public final class ContractBoard {

    /** Vitesse mesurée du navire d'essai sous voiles, en blocs par seconde. */
    static final double SAILING_SPEED = 3.0;

    /** Une traversée très longue ne doit pas rendre tous les autres contrats ridicules. */
    static final int MAX_REWARD = 400;

    private static final List<String> LETTERS =
        List.of("Courrier pressé", "Les plis du notaire", "Lettres sans timbre");
    private static final List<String> FREIGHT =
        List.of("Fret pour le chantier", "Vivres attendus", "Caisses scellées");
    private static final List<String> WRECKS =
        List.of("L'épave du Goéland", "L'épave de la Sirène", "L'épave du Cormoran");

    private ContractBoard() {}

    /**
     * @param distance blocs entre les deux ports ; ignorée pour l'épave
     * @param honoured contrats déjà honorés par ce joueur
     */
    public static Offer offer(ContractKind kind, Harbour here, double distance, int honoured) {
        int turn = Math.floorMod(honoured, 3);
        int crossing = (int) Math.ceil(distance / SAILING_SPEED / 60.0);
        return switch (kind) {
            case COURRIER -> new Offer(kind, LETTERS.get(turn), here, here.other(),
                3 + turn, reward(20 + distance / 25), crossing + 1);
            case CARGAISON -> new Offer(kind, FREIGHT.get(turn), here, here.other(),
                6 + 2 * turn, reward(40 + 5 * turn + distance / 10), crossing + 5);
            case EPAVE -> new Offer(kind, WRECKS.get(turn), here, here,
                WreckSite.CRATES, 60, 10);
        };
    }

    private static int reward(double doubloons) {
        return Math.min(MAX_REWARD, (int) Math.round(doubloons));
    }
}
