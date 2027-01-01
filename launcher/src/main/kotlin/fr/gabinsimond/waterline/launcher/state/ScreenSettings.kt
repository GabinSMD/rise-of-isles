package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Files
import java.nio.file.Path

/** La partie `[affichage]` des réglages de notre mod, côté joueur. */
internal object ScreenSettings {

    private val SECTION = Regex("""(?m)^[ \t]*\[affichage][ \t]*$""")

    fun file(gameDir: Path): Path = gameDir.resolve("config/waterline-client.toml")

    /** Ne change que cette ligne : le reste du fichier est au jeu, qui complète ce qui manque. */
    fun put(gameDir: Path, key: String, value: String) {
        val file = file(gameDir)
        val before = if (Files.exists(file)) Files.readString(file) else ""
        val line = "$key = $value"
        val known = Regex("""(?m)^([ \t]*)$key[ \t]*=[^\r\n]*""")
        val after = when {
            known.containsMatchIn(before) -> known.replaceFirst(before, "$1$line")
            SECTION.containsMatchIn(before) -> SECTION.replaceFirst(before, "[affichage]\n\t$line")
            else -> before + (if (before.isEmpty() || before.endsWith("\n")) "" else "\n") + "[affichage]\n\t$line\n"
        }
        Files.createDirectories(file.parent)
        Files.writeString(file, after)
    }
}
