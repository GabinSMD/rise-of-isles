package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Les choix du joueur. Un fichier illisible rend les choix de départ : rien ici n'empêche de jouer. */
@Serializable
data class Settings(
    /** En gigaoctets. `null` : ce que conseille le pack. */
    val memory: Int? = null,
    /** Arriver sur le serveur, sans passer par le menu du jeu. */
    val joinServer: Boolean = true,
    /** Ranger la fenêtre dès que le jeu s'ouvre. */
    val hideWhilePlaying: Boolean = true,
    /** `null` : jamais choisi, ses réglages du jeu restent ce qu'ils sont. */
    val graphics: Graphics? = null,
) {
    companion object {

        const val LEAST_MEMORY = 2
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; prettyPrint = true; encodeDefaults = true }

        /** Le système et le reste gardent toujours la moitié de la machine. */
        fun mostMemory(machine: Int): Int = (machine / 2).coerceIn(LEAST_MEMORY + 1, 16)

        fun read(file: Path): Settings =
            runCatching { json.decodeFromString(serializer(), Files.readString(file)) }.getOrDefault(Settings())

        fun write(file: Path, settings: Settings) {
            file.parent?.let { Files.createDirectories(it) }
            Files.writeString(file, json.encodeToString(serializer(), settings))
        }
    }
}
