package fr.gabinsimond.waterline.launcher.ui

import fr.gabinsimond.waterline.launcher.install.DiskFull
import fr.gabinsimond.waterline.launcher.install.PackRefused
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.official.OfficialLauncherAlreadyOpen
import fr.gabinsimond.waterline.launcher.official.OfficialLauncherMissing
import fr.gabinsimond.waterline.launcher.official.OfficialProfilesUnreadable
import java.nio.file.FileSystemException

/** Ce qui bloque, et quoi faire. Jamais « une erreur est survenue ». */
data class Problem(
    val title: String,
    val remedy: String,
    /** Pour qui voudra comprendre : copié d'un clic, pas affiché. */
    val details: String,
) {
    companion object {

        fun of(error: Throwable, step: Step): Problem {
            val (title, remedy) = when (error) {
                is PackRefused.NotAuthentic ->
                    "Pack refusé" to "Sa signature est fausse. Rien n'a été installé."
                is PackRefused.LauncherTooOld ->
                    "Launcher trop ancien" to "Il te faut la version ${error.required}."
                is DiskFull ->
                    "Disque plein" to "Libère ${error.missingBytes / 1_000_000 + 1} Mo."
                is OfficialLauncherMissing ->
                    "Minecraft introuvable" to "Installe le lanceur Minecraft et ouvre-le une fois."
                is OfficialLauncherAlreadyOpen ->
                    "Minecraft est déjà ouvert" to "Quitte son lanceur, puis réessaie."
                is OfficialProfilesUnreadable ->
                    "Profils illisibles" to "Ouvre le lanceur Minecraft, puis ferme-le."
                is FileSystemException ->
                    "Fichier occupé" to "Ferme Minecraft, puis réessaie."
                is DownloadException -> when (step) {
                    Step.PACK -> "Serveur injoignable" to "Tailscale est-il allumé ?"
                    Step.MODS -> "Téléchargement coupé" to "Ce qui est déjà là est gardé."
                    Step.FORGE -> "Forge n'a pas pu s'installer" to "Copie le détail et envoie-le."
                    Step.LAUNCH -> UNKNOWN
                }
                else -> UNKNOWN
            }
            return Problem(title, remedy, "$title ($step)\n${error.stackTraceToString()}")
        }

        private val UNKNOWN = "Imprévu en mer" to "Copie le détail et envoie-le."
    }
}

enum class Step { PACK, MODS, FORGE, LAUNCH }
