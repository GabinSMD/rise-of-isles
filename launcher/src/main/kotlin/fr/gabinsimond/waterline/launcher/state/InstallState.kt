package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Ce que le launcher a posé, et lui seul.
 *
 * Ce fichier répond à une unique question, et c'est elle qui décide du sort des affaires du
 * joueur : ce fichier de `mods/`, est-ce nous qui l'avons mis ? Si oui et qu'il a disparu du
 * manifeste, on le retire. Sinon on n'y touche pas — une minimap ajoutée par un joueur doit
 * survivre à toutes les mises à jour.
 *
 * Un état illisible équivaut à un état vide. C'est délibéré : perdre ce journal fait simplement
 * oublier au launcher les fichiers qu'il a posés, ce qui les rend « étrangers » et donc
 * intouchables. Le pire résultat est un fichier orphelin ; l'inverse — planter, ou pire,
 * supposer qu'on possède tout — coûterait les mods du joueur.
 */
@Serializable
data class InstallState(
    val packVersion: Int = 0,
    val files: Set<String> = emptySet(),
    /**
     * Le Forge dont nous avons vu l'installation aller au bout. Son profil est écrit avant la fin :
     * sa seule présence ne prouve pas qu'une fenêtre fermée trop tôt n'a pas tout arrêté.
     */
    val forge: String? = null,
    /** Le jeu complet posé chez nous, pour le lancement direct. Même règle : écrit une fois tout fini. */
    val engine: String? = null,
) {

    fun owns(file: String): Boolean = file in files

    companion object {

        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

        fun read(path: Path): InstallState =
            try {
                if (Files.isRegularFile(path)) {
                    json.decodeFromString(serializer(), Files.readString(path))
                } else {
                    InstallState()
                }
            } catch (e: Exception) {
                InstallState()
            }

        fun write(path: Path, state: InstallState) {
            path.parent?.let { Files.createDirectories(it) }
            Files.writeString(path, json.encodeToString(serializer(), state))
        }
    }
}
