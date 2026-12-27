package fr.gabinsimond.waterline.core.port;

/**
 * Un contrat accepté par un joueur.
 *
 * <p>Son numéro est écrit sur chaque lettre et chaque caisse. Une marchandise d'un contrat
 * abandonné ou d'un autre joueur ne compte donc jamais, et on ne peut pas être payé deux fois.
 *
 * <p>Rien n'expire : aucune date ici, et c'est voulu.
 */
public record Contract(int id, ContractKind kind, String title, Harbour from, Harbour to,
                       int quantity, int delivered, int reward) {

    public Contract {
        if (quantity < 1 || delivered < 0 || delivered > quantity || reward < 0) {
            throw new IllegalArgumentException(
                "contrat incohérent : " + delivered + " sur " + quantity + ", " + reward);
        }
    }

    public static Contract accept(int id, Offer offer) {
        return new Contract(id, offer.kind(), offer.title(), offer.from(), offer.to(),
            offer.quantity(), 0, offer.reward());
    }

    public int missing() {
        return quantity - delivered;
    }

    public boolean complete() {
        return missing() == 0;
    }

    /** Livraison, en une ou plusieurs fois. Le port ne prend jamais plus que ce qu'il attend. */
    public Contract deliver(int count) {
        int taken = Math.max(0, Math.min(count, missing()));
        return new Contract(id, kind, title, from, to, quantity, delivered + taken, reward);
    }
}
