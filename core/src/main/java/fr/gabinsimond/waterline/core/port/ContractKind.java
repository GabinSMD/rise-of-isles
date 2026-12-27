package fr.gabinsimond.waterline.core.port;

import java.util.Optional;

/** Les trois sortes de contrats qu'un port affiche toujours, dans l'ordre du tableau. */
public enum ContractKind {

    /** Des lettres à porter à l'autre port : court, sans poids, faisable en canot. */
    COURRIER,

    /** Des caisses lourdes à livrer à l'autre port, à bord d'un navire. */
    CARGAISON,

    /** Des caisses à repêcher par petit fond, puis à rapporter. Ne demande qu'un seul port. */
    EPAVE;

    /** Le nom tapé dans une commande et écrit dans la sauvegarde. */
    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Optional<ContractKind> byId(String id) {
        for (ContractKind kind : values()) {
            if (kind.id().equals(id)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }
}
