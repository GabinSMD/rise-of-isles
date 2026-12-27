package fr.gabinsimond.waterline.launcher.plan

import fr.gabinsimond.waterline.launcher.manifest.ModEntry

/**
 * Ce que le launcher va faire, fichier par fichier.
 *
 * Les cinq cas sont exhaustifs et nommés pour être lisibles tels quels dans l'interface :
 * « 2 à télécharger, 1 à remplacer, 3 conservés ». `Leave` mérite d'exister au même titre que
 * les autres — dire explicitement « je ne touche pas à ce fichier » vaut mieux que de le passer
 * sous silence.
 */
sealed interface Action {

    val file: String

    /** Absent du disque. */
    data class Download(val mod: ModEntry) : Action {
        override val file: String get() = mod.file
    }

    /** Présent, mais le contenu ne correspond pas. */
    data class Replace(val mod: ModEntry) : Action {
        override val file: String get() = mod.file
    }

    /** Posé par le launcher, disparu du manifeste. */
    data class Remove(override val file: String) : Action

    /** Présent et conforme. */
    data class Keep(override val file: String) : Action

    /** Étranger au launcher : on n'y touche pas. */
    data class Leave(override val file: String) : Action
}

/** Vrai si le plan modifie quoi que ce soit. Un plan sans travail lance le jeu tout de suite. */
fun List<Action>.hasWork(): Boolean =
    any { it is Action.Download || it is Action.Replace || it is Action.Remove }
