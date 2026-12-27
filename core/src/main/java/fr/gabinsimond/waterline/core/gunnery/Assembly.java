package fr.gabinsimond.waterline.core.gunnery;

/** Résultat de l'assemblage d'une pièce : prête, ou refusée avec une raison à afficher. */
public sealed interface Assembly {

    /** L'affût et ses tubes forment une pièce. */
    record Ready(GunSpec spec) implements Assembly {
    }

    /** Pas de pièce ; {@code reason} est montrée telle quelle au joueur. */
    record Refused(String reason) implements Assembly {
    }
}
